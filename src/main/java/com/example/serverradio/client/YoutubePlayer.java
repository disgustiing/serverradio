package com.example.serverradio.client;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ChatComponentText;

import com.example.serverradio.PutinRadio;

/**
 * Играет mp3 из локального кэша (файл качается своим yt-dlp), декодирует JLayer'ом
 * и выводит через javax.sound (отдельно от звукового движка Minecraft).
 * Синхронизация с сервером: трек должен играть «позицию 0» в серверное время zeroWallMs —
 * ждём этого момента, опоздавшие стартуют с перескоком. Позицию периодически поправляем
 * по данным сервера (correct), т.к. часы у всех чуть разъезжаются.
 */
public final class YoutubePlayer {

    private static volatile float volume = -1f; // -1 = ещё не загружена из настроек
    private static volatile Object token = new Object();
    private static volatile SourceDataLine activeLine;

    /** Позиция текущего воспроизведения: что-то играет только когда файл задан. */
    private static volatile File playingFile;
    /** Файл, который сейчас качается/играет: держим защиту от часовой чистки кэша. */
    private static volatile File lastFile;
    /** Локальное wall-время, когда позиция была равна baseOffsetMs. */
    private static volatile long baseAtMs;
    private static volatile long baseOffsetMs;
    /** Расхождение с сервером больше этого порога правим перескоком. */
    private static final long DRIFT_TOL_MS = 3000;
    /** Защита от разъехавшихся часов: не ждём старта дольше 15 секунд. */
    private static final long MAX_WAIT_MS = 15000;

    private YoutubePlayer() {}

    public static float getVolume() {
        if (volume < 0f) volume = ClientPrefs.volume();
        return volume;
    }

    public static void setVolume(float v) {
        volume = Math.max(0f, Math.min(1f, v));
    }

    /** Сервер сказал: трек id (ссылка url) должен играть позицию 0 в течение zeroWallMs (серверное время). */
    public static void onStart(final String id, final String url, final long zeroWallMs) {
        stop();
        final Object myToken = new Object();
        token = myToken;

        Thread t = new Thread(new Runnable() {

            @Override
            public void run() {
                try {
                    File f = ClientDownloader.ensure(id, url);
                    if (token != myToken) return; // пока качали, трек сменили
                    playAt(f, zeroWallMs, myToken);
                } catch (Exception e) {
                    PutinRadio.LOGGER.warn("Не удалось проиграть трек " + id, e);
                    if (token == myToken) {
                        chat("Не удалось проиграть трек: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
                    }
                }
            }
        }, "serverradio-stream");
        t.setDaemon(true);
        t.start();
    }

    public static void stop() {
        token = new Object();
        playingFile = null;
        File last = lastFile;
        lastFile = null;
        if (last != null) MediaCache.unprotect(last); // треку больше не играть — кэш может подчищать
        SourceDataLine line = activeLine;
        if (line != null) {
            line.close(); // разблокирует write() в потоке воспроизведения
        }
    }

    /** Ждёт zeroWall и запускает файл; опоздание превращается в перескок. */
    private static void playAt(File f, long zeroWallMs, Object myToken) throws Exception {
        MediaCache.protect(f); // файл играет — часовая чистка его не тронет, сколько бы он ни играл
        playingFile = f;
        lastFile = f;
        long waitMs = zeroWallMs - System.currentTimeMillis();
        if (waitMs > MAX_WAIT_MS) waitMs = MAX_WAIT_MS;
        if (waitMs > 0) {
            try {
                Thread.sleep(waitMs);
            } catch (InterruptedException ignored) {}
            if (token != myToken) return;
        }
        long offset = Math.max(0, System.currentTimeMillis() - zeroWallMs);

        InputStream in = new BufferedInputStream(new FileInputStream(f), 1 << 16);
        play(in, offset, myToken);
    }

    /** Позиция воспроизводимого трека в указанный локальный момент; -1 если ничего не играет. */
    public static long positionAt(long atMs) {
        if (playingFile == null) return -1;
        long delta = baseOffsetMs + (atMs - baseAtMs);
        return delta > 0 ? delta : 0;
    }

    /** Сервер сообщил авторитетную позицию (получена момент receivedAtMs) — сильно расходимся, поправим. */
    public static void correct(long serverElapsedMs, long receivedAtMs) {
        if (playingFile == null) return;
        long mine = positionAt(receivedAtMs);
        long diff = mine - serverElapsedMs;
        if (Math.abs(diff) <= DRIFT_TOL_MS) return;

        final File f = playingFile;
        final long target = Math.max(0, serverElapsedMs + (System.currentTimeMillis() - receivedAtMs));
        final Object myToken = new Object();
        token = myToken; // глушим старый цикл
        SourceDataLine line = activeLine;
        if (line != null) line.close();

        PutinRadio.LOGGER.info("[radio] поправляю позицию: было {} мс, становлюсь {} мс", mine, target);
        Thread t = new Thread(new Runnable() {

            @Override
            public void run() {
                try {
                    playAt(f, System.currentTimeMillis() - target, myToken);
                } catch (Exception e) {
                    PutinRadio.LOGGER.warn("Не удалось переиграть трек с новой позиции", e);
                }
            }
        }, "serverradio-sync");
        t.setDaemon(true);
        t.start();
    }

    private static void play(InputStream in, long offsetMs, Object myToken) throws Exception {
        Bitstream bs = new Bitstream(in);
        SourceDataLine line = null;
        try {
            Decoder decoder = new Decoder();

            // Перемотка к нужной секунде: пропускаем кадры без декодирования
            float skipped = 0;
            while (skipped < offsetMs) {
                Header h = bs.readFrame();
                if (h == null) return; // трек уже закончился
                skipped += h.ms_per_frame();
                bs.closeFrame();
            }

            // С этой минуты считаем базу позиции (± постоянная задержка буфера звука)
            baseAtMs = System.currentTimeMillis();
            baseOffsetMs = (long) skipped;

            while (token == myToken) {
                Header h = bs.readFrame();
                if (h == null) break;
                SampleBuffer buf = (SampleBuffer) decoder.decodeFrame(h, bs);

                if (line == null) {
                    AudioFormat fmt = new AudioFormat(
                        decoder.getOutputFrequency(),
                        16,
                        decoder.getOutputChannels(),
                        true,
                        false);
                    line = AudioSystem.getSourceDataLine(fmt);
                    line.open(fmt);
                    line.start();
                    activeLine = line;
                }

                short[] samples = buf.getBuffer();
                int n = buf.getBufferLength();
                float vol = getVolume();
                byte[] out = new byte[n * 2];
                for (int i = 0; i < n; i++) {
                    int v = (int) (samples[i] * vol);
                    out[2 * i] = (byte) v;
                    out[2 * i + 1] = (byte) (v >> 8);
                }
                line.write(out, 0, out.length);
                bs.closeFrame();
            }
            if (line != null && token == myToken) {
                line.drain();
            }
        } finally {
            if (line != null) {
                line.close();
                if (activeLine == line) activeLine = null;
            }
            try {
                bs.close();
            } catch (Exception ignored) {
                // не страшно
            }
            try {
                in.close();
            } catch (Exception ignored) {
                // не страшно
            }
        }
    }

    private static void chat(final String msg) {
        ClientTasks.post(new Runnable() {

            @Override
            public void run() {
                try {
                    Minecraft.getMinecraft().thePlayer.addChatMessage(new ChatComponentText("Радио: " + msg));
                } catch (Exception ignored) {}
            }
        });
    }
}
