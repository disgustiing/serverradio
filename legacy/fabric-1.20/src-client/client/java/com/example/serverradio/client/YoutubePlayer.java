package com.example.serverradio.client;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import com.example.serverradio.ServerRadio;

/**
 * Стримит mp3 с HTTP-сервера радио, декодирует JLayer'ом и играет через javax.sound
 * (отдельно от звукового движка Minecraft).
 */
public final class YoutubePlayer {

    /** Название для GUI */
    public static volatile String nowPlaying;

    private static volatile Object token = new Object();
    private static volatile SourceDataLine activeLine;

    private static volatile float radioVolume = 0.65f;

    public static void setVolume(float volume) {
        radioVolume = Math.max(0.0f, Math.min(1.0f, volume));
    }

    public static float getVolume() {
        return radioVolume;
    }

    private YoutubePlayer() {}

    public static void onStream(String title, String url, long offsetMs) {
        stop();
        nowPlaying = title;
        Object myToken = new Object();
        token = myToken;

        Thread t = new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(15000);
                InputStream in = new BufferedInputStream(c.getInputStream(), 1 << 16);
                run(in, offsetMs, myToken);
            } catch (Exception e) {
                ServerRadio.LOGGER.warn("Не удалось подключиться к радио-серверу", e);
                if (token == myToken) {
                    nowPlaying = null;
                    MinecraftClient mc = MinecraftClient.getInstance();
                    mc.execute(
                        () -> mc.inGameHud.getChatHud()
                            .addMessage(Text.literal("Радио: не удалось подключиться к серверу трека (порт закрыт?)")));
                }
            }
        }, "serverradio-stream");
        t.setDaemon(true);
        t.start();
    }

    public static void stop() {
        token = new Object();
        nowPlaying = null;
        SourceDataLine line = activeLine;
        if (line != null) {
            line.close(); // разблокирует write() в потоке воспроизведения
        }
    }

    private static float volume() {
        return radioVolume;
    }

    private static void run(InputStream in, long offsetMs, Object myToken) {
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
                float vol = volume();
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
        } catch (Exception e) {
            if (token == myToken) {
                ServerRadio.LOGGER.warn("Ошибка воспроизведения трека", e);
            }
        } finally {
            if (line != null) {
                line.close();
                if (activeLine == line) activeLine = null;
            }
            try {
                bs.close();
            } catch (Exception ignored) {}
            if (token == myToken) nowPlaying = null;
        }
    }
}
