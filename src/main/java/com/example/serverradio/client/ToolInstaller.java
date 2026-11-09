package com.example.serverradio.client;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import net.minecraft.client.Minecraft;

import com.example.serverradio.PutinRadio;
import com.example.serverradio.RadioConfig;
import com.example.serverradio.YoutubeRadio;

/**
 * Проверка и автоустановка yt-dlp и ffmpeg НА КОМПЬЮТЕРЕ ИГРОКА.
 * Клиент сам качает и воспроизводит треки, поэтому инструменты нужны каждому слушателю,
 * а не только серверу. Статус виден в ToolsState (локально, без сетевых пакетов).
 */
final class ToolInstaller {

    // Ссылки на скачивание (если когда-нибудь изменятся, поменяй здесь)
    private static final String YTDLP_WIN = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp.exe";
    private static final String YTDLP_LINUX = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp_linux";
    private static final String YTDLP_MAC = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp_macos";
    private static final String FFMPEG_WIN = "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-win64-gpl.zip";
    private static final String FFMPEG_LINUX = "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-linux64-gpl.tar.xz";
    private static final String FFMPEG_LINUX_ARM = "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-linuxarm64-gpl.tar.xz";

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(new ThreadFactory() {

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "serverradio-tools");
            t.setDaemon(true);
            return t;
        }
    });

    private ToolInstaller() {}

    private static boolean isWindows() {
        return System.getProperty("os.name", "")
            .toLowerCase()
            .contains("win");
    }

    /** Путь к ffmpeg: из конфига (папка или файл) либо просто «ffmpeg» из PATH. */
    static String ffmpegExe() {
        String f = RadioConfig.ffmpeg;
        if (YoutubeRadio.isBlank(f)) return "ffmpeg";
        File p = new File(f);
        if (p.isDirectory()) {
            return new File(p, isWindows() ? "ffmpeg.exe" : "ffmpeg").getPath();
        }
        return f;
    }

    private static boolean runOk(String exe, String arg) {
        try {
            Process p = new ProcessBuilder(exe, arg).redirectOutput(YoutubeRadio.devNull())
                .redirectError(YoutubeRadio.devNull())
                .start();
            if (!p.waitFor(20, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static String clip(String s) {
        if (s == null) return "";
        return s.length() > 200 ? s.substring(0, 200) : s;
    }

    /** Фоновая проверка при старте клиента (и перепроверка по кнопке Install). */
    static void checkAsync() {
        WORKER.submit(new Runnable() {

            @Override
            public void run() {
                boolean yt = runOk(RadioConfig.ytdlp, "--version");
                boolean ff = runOk(ffmpegExe(), "-version");
                apply(yt, ff, "");
                PutinRadio.LOGGER
                    .info("[radio] yt-dlp: {}, ffmpeg: {}", yt ? "найден" : "НЕ найден", ff ? "найден" : "НЕ найден");
            }
        });
    }

    private static void apply(boolean yt, boolean ff, String message) {
        ToolsState.checked = true;
        ToolsState.ytdlpOk = yt;
        ToolsState.ffmpegOk = ff;
        ToolsState.message = clip(message);
        // Окно-предложение: один раз за подключение, если инструменты не найдены
        if (ToolsState.missing() && !ToolsState.promptedThisSession && !ClientPrefs.hideToolsPrompt()) {
            ToolsState.promptedThisSession = true;
            ToolsState.promptPending = true;
        }
    }

    // ---------------- установка (вызывается из GUI) ----------------

    static void install() {
        if (ToolsState.installing) return;
        if (ToolsState.checked && ToolsState.ytdlpOk && ToolsState.ffmpegOk) {
            // Всё уже есть — кнопка просто перепроверяет (и глаз радуется)
            ToolsState.message = "Перепроверяю yt-dlp и ffmpeg...";
            checkAsync();
            return;
        }
        ToolsState.installing = true;
        ToolsState.message = "Начинаю установку...";

        WORKER.submit(new Runnable() {

            @Override
            public void run() {
                String result;
                try {
                    doInstall();
                    result = "Установка завершена";
                } catch (Exception e) {
                    PutinRadio.LOGGER.warn("Установка yt-dlp/ffmpeg не удалась", e);
                    result = "Ошибка установки: " + clip(e.getMessage() == null ? e.toString() : e.getMessage());
                }
                boolean yt = runOk(RadioConfig.ytdlp, "--version");
                boolean ff = runOk(ffmpegExe(), "-version");
                ToolsState.installing = false;
                apply(yt, ff, (yt && ff) ? "Готово: yt-dlp и ffmpeg установлены" : result);
            }
        });
    }

    private static void doInstall() throws Exception {
        String os = System.getProperty("os.name", "")
            .toLowerCase();
        boolean win = os.contains("win");
        boolean mac = os.contains("mac");
        Path dir = new File(Minecraft.getMinecraft().mcDataDir, "serverradio-tools").toPath();
        Files.createDirectories(dir);

        Path yt = dir.resolve(win ? "yt-dlp.exe" : "yt-dlp");
        Path ffDir = dir.resolve("ffmpeg");
        Path ffmpegBin = ffDir.resolve(win ? "ffmpeg.exe" : "ffmpeg");
        Path ffprobeBin = ffDir.resolve(win ? "ffprobe.exe" : "ffprobe");

        if (!ToolsState.ytdlpOk) {
            if (Files.exists(yt) && runOk(yt.toString(), "--version")) {
                // уже скачан раньше: качать заново не нужно, просто возвращаем путь в конфиг
                message("Нашёл скачанный ранее yt-dlp, подключаю");
                RadioConfig.ytdlp = yt.toAbsolutePath()
                    .toString();
            } else {
                String url = win ? YTDLP_WIN : (mac ? YTDLP_MAC : YTDLP_LINUX);
                download(url, yt, "Скачиваю yt-dlp");
                yt.toFile()
                    .setExecutable(true);
                RadioConfig.ytdlp = yt.toAbsolutePath()
                    .toString();
            }
        }

        if (!ToolsState.ffmpegOk) {
            if (Files.exists(ffmpegBin) && Files.exists(ffprobeBin) && runOk(ffmpegBin.toString(), "-version")) {
                message("Нашёл скачанный ранее ffmpeg, подключаю");
                RadioConfig.ffmpeg = ffDir.toAbsolutePath()
                    .toString();
            } else {
                if (!win) {
                    installFfmpegUnix(dir, ffDir, ffmpegBin, ffprobeBin, mac);
                    RadioConfig.save();
                    return;
                }
                Path zip = dir.resolve("ffmpeg.zip");
                download(FFMPEG_WIN, zip, "Скачиваю ffmpeg");
                message("Распаковываю ffmpeg...");
                Files.createDirectories(ffDir);
                int extracted = 0;
                ZipInputStream zis = new ZipInputStream(Files.newInputStream(zip));
                try {
                    ZipEntry e;
                    while ((e = zis.getNextEntry()) != null) {
                        if (e.isDirectory()) continue;
                        String name = e.getName()
                            .replace('\\', '/');
                        String file = name.substring(name.lastIndexOf('/') + 1);
                        // пишем только два известных файла в свою папку — путь из архива не используется
                        if (name.contains("/bin/") && (file.equals("ffmpeg.exe") || file.equals("ffprobe.exe"))) {
                            Files.copy(zis, ffDir.resolve(file), StandardCopyOption.REPLACE_EXISTING);
                            extracted++;
                        }
                    }
                } finally {
                    zis.close();
                }
                Files.deleteIfExists(zip);
                if (extracted < 2) {
                    throw new IOException("в архиве не нашлись ffmpeg.exe и ffprobe.exe");
                }
                RadioConfig.ffmpeg = ffDir.toAbsolutePath()
                    .toString();
            }
        }

        RadioConfig.save(); // пути запомнятся и после перезапуска
    }

    /** Linux: скачивает готовую сборку ffmpeg и распаковывает системным tar (root и apt не нужны). */
    private static void installFfmpegUnix(Path dir, Path ffDir, Path ffmpegBin, Path ffprobeBin, boolean mac)
        throws Exception {
        if (mac) {
            throw new IOException("на macOS установи ffmpeg командой: brew install ffmpeg");
        }
        String arch = System.getProperty("os.arch", "")
            .toLowerCase();
        String url;
        if (arch.contains("aarch64") || arch.contains("arm64")) {
            url = FFMPEG_LINUX_ARM;
        } else if (arch.contains("64")) {
            url = FFMPEG_LINUX;
        } else {
            throw new IOException("неизвестная архитектура процессора (" + arch + "), установи ffmpeg вручную");
        }

        Path archive = dir.resolve("ffmpeg.tar.xz");
        download(url, archive, "Скачиваю ffmpeg");
        message("Распаковываю ffmpeg...");
        Files.createDirectories(ffDir);

        // Архив лежит как <папка>/bin/ffmpeg: берём только два нужных файла без вложенных папок
        Process p = new ProcessBuilder(
            "tar",
            "-xJf",
            archive.toString(),
            "-C",
            ffDir.toString(),
            "--strip-components=2",
            "--wildcards",
            "*/bin/ffmpeg",
            "*/bin/ffprobe").redirectOutput(YoutubeRadio.devNull())
                .redirectError(YoutubeRadio.devNull())
                .start();
        if (!p.waitFor(300, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new IOException("распаковка ffmpeg зависла");
        }
        Files.deleteIfExists(archive);
        if (p.exitValue() != 0 || !Files.exists(ffmpegBin) || !Files.exists(ffprobeBin)) {
            throw new IOException(
                "не удалось распаковать ffmpeg: нужны программы tar и xz (sudo apt install xz-utils)");
        }
        ffmpegBin.toFile()
            .setExecutable(true);
        ffprobeBin.toFile()
            .setExecutable(true);
        RadioConfig.ffmpeg = ffDir.toAbsolutePath()
            .toString();
    }

    private static void download(String url, Path target, String label) throws IOException {
        Path part = target.resolveSibling(target.getFileName() + ".part");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "serverradio");
        long total = c.getContentLengthLong();
        long done = 0;
        long lastReport = 0;
        InputStream in = c.getInputStream();
        OutputStream out = Files.newOutputStream(part);
        try {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                long t = System.currentTimeMillis();
                if (t - lastReport > 1500) {
                    lastReport = t;
                    message(label + ": " + (done >> 20) + (total > 0 ? " из " + (total >> 20) : "") + " МБ");
                }
            }
        } finally {
            in.close();
            out.close();
        }
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void message(String text) {
        ToolsState.message = clip(text);
    }
}
