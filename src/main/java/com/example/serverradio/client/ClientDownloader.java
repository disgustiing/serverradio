package com.example.serverradio.client;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ChatComponentText;

import com.example.serverradio.PutinRadio;
import com.example.serverradio.RadioConfig;
import com.example.serverradio.RadioNet;
import com.example.serverradio.YoutubeRadio;

/**
 * Клиентский загрузчик: качает mp3 своего текущего трека своим yt-dlp в локальный кэш
 * (.minecraft/serverradio/cache), добывает метаданные (название, исполнитель, длина)
 * и отдаёт их серверу — сервер сам не скачивает ничего. Загрузки идут по одной,
 * параллельные запросы одного трека дедуплицируются.
 */
final class ClientDownloader {

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(new ThreadFactory() {

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "serverradio-download");
            t.setDaemon(true);
            return t;
        }
    });

    private static final class Download {

        final String id;
        final String url;
        final CountDownLatch latch = new CountDownLatch(1);
        volatile Exception error;

        Download(String id, String url) {
            this.id = id;
            this.url = url;
        }
    }

    private static final Map<String, Download> ACTIVE = new HashMap<String, Download>();

    private ClientDownloader() {}

    private static Path cacheDir() {
        return new File(Minecraft.getMinecraft().mcDataDir, "serverradio/cache").toPath();
    }

    private static File fileFor(String id) {
        return cacheDir().resolve(id + ".mp3")
            .toFile();
    }

    /** Клик «Добавить» в GUI: отправляем ссылку серверу, в фоне добываем метаданные и качаем трек. */
    static void submitUrl(final String url) {
        final String id = YoutubeRadio.extractId(url);
        if (id == null) {
            if (Minecraft.getMinecraft().thePlayer != null) {
                Minecraft.getMinecraft().thePlayer
                    .addChatMessage(new ChatComponentText("Это не похоже на ссылку YouTube или SoundCloud."));
            }
            return;
        }
        final String source = url.trim();
        RadioNet.CHANNEL.sendToServer(new RadioNet.YtRequest(source));
        EXEC.submit(new Runnable() {

            @Override
            public void run() {
                try {
                    fetchMeta(id, source);
                    // Скачиваем заранее, чтобы к моменту YtStart файл был готов
                    ensure(id, source, false);
                } catch (Exception e) {
                    PutinRadio.LOGGER.warn("Не удалось подготовить трек " + id, e);
                    chat("Не удалось скачать трек (yt-dlp установлен?)");
                    ToolsState.promptedThisSession = false; // пусть окно про инструменты напомнит
                    ToolsState.promptPending = ToolsState.missing();
                }
            }
        });
    }

    /** Быстро узнаёт название, исполнителя, длину и обложку, не скачивая трек. */
    private static void fetchMeta(String id, String url) {
        Path tmp = null;
        try {
            tmp = Files.createTempFile("serverradio-meta", ".txt");
            List<String> cmd = new ArrayList<String>();
            cmd.add(RadioConfig.ytdlp);
            cmd.addAll(
                Arrays.asList(
                    "--skip-download",
                    "--no-playlist",
                    "--print",
                    "TITLE=%(title)s",
                    "--print",
                    "DURATION=%(duration)s",
                    "--print",
                    "ARTIST=%(artist,uploader,channel|)s",
                    "--print",
                    "COVER=%(thumbnail,thumbnails.0.url|)s",
                    "--",
                    url));
            ProcessBuilder pb = new ProcessBuilder(cmd).redirectOutput(tmp.toFile())
                .redirectError(YoutubeRadio.devNull());
            pb.environment()
                .put("PYTHONIOENCODING", "utf-8");
            pb.environment()
                .put("PYTHONUTF8", "1");
            Process proc;
            try {
                proc = pb.start();
            } catch (IOException e) {
                chat("Не найден yt-dlp — открой окно радио и установи инструменты.");
                ToolsState.promptPending = ToolsState.missing();
                return;
            }
            if (!proc.waitFor(60, TimeUnit.SECONDS)) {
                proc.destroyForcibly();
                return; // не дождались — метаданные подтянутся после загрузки
            }
            String[] lines = YoutubeRadio.decodeText(Files.readAllBytes(tmp))
                .split("\\r?\\n");
            String title = "", artist = "", cover = "";
            long duration = 0;
            for (String l : lines) {
                if (l.startsWith("TITLE=")) title = l.substring(6)
                    .trim();
                else if (l.startsWith("DURATION=")) {
                    try {
                        duration = (long) (Double.parseDouble(
                            l.substring(9)
                                .trim())
                            * 1000);
                    } catch (NumberFormatException ignored) {}
                } else if (l.startsWith("ARTIST=")) artist = l.substring(7)
                    .trim();
                else if (l.startsWith("COVER=")) cover = l.substring(6)
                    .trim();
            }
            RadioNet.CHANNEL.sendToServer(new RadioNet.YtMeta(id, title, artist, cover, duration));
        } catch (Exception e) {
            PutinRadio.LOGGER.warn("Не удалось узнать метаданные для " + id, e);
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {}
            }
        }
    }

    /**
     * Блокирует поток, пока файл трека не окажется в кэше (уже был / качается / стартует качаться).
     * Верни готовый файл или бросит ошибку.
     */
    static File ensure(String id, String url) throws Exception {
        return ensure(id, url, true);
    }

    private static File ensure(String id, String url, boolean sync) throws Exception {
        File f = fileFor(id);
        if (f.exists()) return f; // защита от чистки ставится в YoutubePlayer перед игрой
        Download job;
        synchronized (ACTIVE) {
            job = ACTIVE.get(id);
            if (job == null) {
                job = new Download(id, url);
                ACTIVE.put(id, job);
                EXEC.submit(new DownloadRun(job));
            }
        }
        if (!sync) return f; // фоновый прогрев: не ждём, файл понадобится позже
        job.latch.await();
        if (job.error != null) throw job.error;
        if (!f.exists()) throw new IOException("yt-dlp не создал файл");
        return f;
    }

    private static final class DownloadRun implements Runnable {

        final Download job;

        DownloadRun(Download job) {
            this.job = job;
        }

        @Override
        public void run() {
            Exception err = null;
            try {
                download(job.id, job.url);
            } catch (Exception e) {
                err = e;
                PutinRadio.LOGGER.warn("Загрузка трека не удалась: " + job.id, e);
                chat("Не удалось скачать трек: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
                ToolsState.promptPending = ToolsState.missing();
            }
            job.error = err;
            job.latch.countDown();
            synchronized (ACTIVE) {
                ACTIVE.remove(job.id);
            }
        }
    }

    /** Тихий предзагрев: трек из очереди качается заранее, чтобы к старту уже был готов. */
    static void preheat(final String id, final String url) {
        EXEC.submit(new Runnable() {

            @Override
            public void run() {
                try {
                    ensure(id, url, false);
                } catch (Exception e) {
                    PutinRadio.LOGGER.warn("Предзагрузка трека не удалась: " + id, e);
                }
            }
        });
    }

    /** Работает в потоке загрузок: качает трек своим yt-dlp (или берёт из кэша). */
    private static void download(String id, String url) throws Exception {
        Path dir = cacheDir();
        Files.createDirectories(dir);
        Path mp3 = dir.resolve(id + ".mp3");
        Path meta = dir.resolve(id + ".meta");

        if (!Files.exists(mp3)) {
            Path out = dir.resolve(id + ".out");
            try {
                MediaCache.protect(mp3.toFile());
                List<String> cmd = new ArrayList<String>();
                cmd.add(RadioConfig.ytdlp);
                if (!YoutubeRadio.isBlank(RadioConfig.ffmpeg)) {
                    cmd.add("--ffmpeg-location");
                    cmd.add(RadioConfig.ffmpeg);
                }
                cmd.addAll(
                    Arrays.asList(
                        "-x",
                        "--audio-format",
                        "mp3",
                        "--audio-quality",
                        String.valueOf(RadioConfig.audioQuality),
                        "--no-playlist"));
                if (RadioConfig.maxMb > 0) {
                    cmd.add("--max-filesize");
                    cmd.add(RadioConfig.maxMb + "M");
                }
                // прямые эфиры не качаем никогда; длина — только если задан лимит
                cmd.add("--match-filter");
                cmd.add(
                    RadioConfig.maxMinutes > 0 ? "!is_live & duration<=" + (RadioConfig.maxMinutes * 60) : "!is_live");
                cmd.addAll(
                    Arrays.asList(
                        "--print",
                        "%(title)s",
                        "--print",
                        "%(duration)s",
                        "--print",
                        "ARTIST=%(artist,uploader,channel|)s",
                        "--print",
                        "COVER=%(thumbnail,thumbnails.0.url|)s",
                        "--no-simulate",
                        "-o",
                        dir.resolve(id + ".%(ext)s")
                            .toString(),
                        "--",
                        url));

                ProcessBuilder pb = new ProcessBuilder(cmd).redirectOutput(out.toFile())
                    .redirectError(YoutubeRadio.devNull());
                pb.environment()
                    .put("PYTHONIOENCODING", "utf-8");
                pb.environment()
                    .put("PYTHONUTF8", "1");

                Process proc;
                try {
                    proc = pb.start();
                } catch (IOException e) {
                    throw new IOException("не найден yt-dlp — установи его в окне радио");
                }
                if (!proc.waitFor(RadioConfig.downloadTimeoutMinutes, TimeUnit.MINUTES)) {
                    proc.destroyForcibly();
                    throw new IOException("таймаут загрузки (" + RadioConfig.downloadTimeoutMinutes + " мин)");
                }
                if (!Files.exists(mp3)) {
                    throw new IOException("трек недоступен, это прямой эфир, слишком длинный или не найден ffmpeg");
                }
                if (RadioConfig.maxMb > 0 && Files.size(mp3) > RadioConfig.maxMb * 1024L * 1024L) {
                    Files.delete(mp3);
                    throw new IOException("файл слишком большой");
                }
                // Метаданные из той же загрузки: вдруг быстрый запрос их не дал
                sendMetaIfKnown(id, decodeLines(Files.readAllBytes(out)));
                Files.move(out, meta, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(out);
            }
        }
    }

    private static void sendMetaIfKnown(String id, String[] lines) {
        String title = lines.length > 0 ? lines[0].trim() : "";
        String artist = "";
        String cover = "";
        long duration = 0;
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].startsWith("ARTIST=")) artist = lines[i].substring(7)
                .trim();
            else if (lines[i].startsWith("COVER=")) cover = lines[i].substring(6)
                .trim();
            else if (i == 1) {
                try {
                    duration = (long) (Double.parseDouble(lines[i].trim()) * 1000);
                } catch (NumberFormatException ignored) {}
            }
        }
        if (YoutubeRadio.isBlank(title) && YoutubeRadio.isBlank(artist) && duration <= 0) return;
        RadioNet.CHANNEL.sendToServer(new RadioNet.YtMeta(id, title, artist, cover, duration));
    }

    private static String[] decodeLines(byte[] bytes) {
        return YoutubeRadio.decodeText(bytes)
            .split("\\r?\\n");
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
