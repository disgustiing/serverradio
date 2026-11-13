package com.example.serverradio;

import java.io.File;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Конфиг: config/serverradio.properties (создаётся при первом запуске). */
public final class RadioConfig {

    public static File configDir;

    public static String ytdlp = "yt-dlp";
    public static String ffmpeg = ""; // пусто = ffmpeg берётся из PATH
    public static int maxQueue = 10;
    public static int maxMinutes = 0; // 0 = без ограничения
    public static int maxMb = 0; // 0 = без ограничения
    public static int downloadTimeoutMinutes = 30;
    /** Качество mp3 при конвертации: VBR-шкала yt-dlp, 0 ≈ 245 kbps ... 7 ≈ 100 kbps ... 9 ≈ 65 kbps. */
    public static int audioQuality = 7;

    private RadioConfig() {}

    private static Path file() {
        return configDir.toPath()
            .resolve("serverradio.properties");
    }

    public static void load(File dir) {
        configDir = dir;
        Properties p = new Properties();
        try {
            Path path = file();
            if (Files.exists(path)) {
                try (Reader r = Files.newBufferedReader(path)) {
                    p.load(r);
                }
            }
            ytdlp = p.getProperty("ytdlp", ytdlp)
                .trim();
            ffmpeg = p.getProperty("ffmpeg", ffmpeg)
                .trim();
            maxQueue = Math.max(1, intOr(p.getProperty("maxQueue"), maxQueue));
            maxMinutes = Math.max(0, intOr(p.getProperty("maxMinutes"), maxMinutes));
            maxMb = Math.max(0, intOr(p.getProperty("maxMb"), maxMb));
            downloadTimeoutMinutes = Math
                .max(1, intOr(p.getProperty("downloadTimeoutMinutes"), downloadTimeoutMinutes));
            audioQuality = Math.min(9, Math.max(0, intOr(p.getProperty("audioQuality"), audioQuality)));
            save();
        } catch (Exception e) {
            PutinRadio.LOGGER.warn("Не удалось прочитать конфиг, используются значения по умолчанию", e);
        }
    }

    private static int intOr(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    /** Сохраняет текущие значения (в том числе после автоустановки yt-dlp/ffmpeg). */
    public static void save() {
        Properties p = new Properties();
        p.setProperty("ytdlp", ytdlp);
        p.setProperty("ffmpeg", ffmpeg);
        p.setProperty("maxQueue", String.valueOf(maxQueue));
        p.setProperty("maxMinutes", String.valueOf(maxMinutes));
        p.setProperty("maxMb", String.valueOf(maxMb));
        p.setProperty("downloadTimeoutMinutes", String.valueOf(downloadTimeoutMinutes));
        p.setProperty("audioQuality", String.valueOf(audioQuality));
        try (Writer w = Files.newBufferedWriter(file())) {
            p.store(w, "Putin Radio config (0 = без ограничения)");
        } catch (Exception e) {
            PutinRadio.LOGGER.warn("Не удалось сохранить конфиг", e);
        }
    }
}
