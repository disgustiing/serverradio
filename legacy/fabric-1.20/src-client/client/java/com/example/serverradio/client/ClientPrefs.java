package com.example.serverradio.client;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import net.fabricmc.loader.api.FabricLoader;

import com.example.serverradio.ServerRadio;

/** Настройки клиента: config/serverradio-client.properties. */
public final class ClientPrefs {

    private static final float DEFAULT_VOLUME = 0.65f;

    private static boolean loaded = false;
    private static boolean hideToolsPrompt = false;
    private static boolean hudVisible = true;
    private static float volume = DEFAULT_VOLUME;

    private ClientPrefs() {}

    private static Path path() {
        return FabricLoader.getInstance()
            .getConfigDir()
            .resolve("serverradio-client.properties");
    }

    private static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        Properties p = new Properties();
        try {
            if (Files.exists(path())) {
                try (Reader r = Files.newBufferedReader(path())) {
                    p.load(r);
                }
            }
        } catch (Exception e) {
            ServerRadio.LOGGER.warn("Не удалось прочитать клиентские настройки радио", e);
        }
        hideToolsPrompt = Boolean.parseBoolean(p.getProperty("hideToolsPrompt", "false"));
        hudVisible = Boolean.parseBoolean(p.getProperty("hudVisible", "true"));
        try {
            volume = Math.max(
                0f,
                Math.min(
                    1f,
                    Float.parseFloat(
                        p.getProperty("volume", String.valueOf(DEFAULT_VOLUME))
                            .trim())));
        } catch (NumberFormatException e) {
            volume = DEFAULT_VOLUME;
        }
    }

    private static synchronized void save() {
        Properties p = new Properties();
        p.setProperty("hideToolsPrompt", String.valueOf(hideToolsPrompt));
        p.setProperty("hudVisible", String.valueOf(hudVisible));
        p.setProperty("volume", String.valueOf(volume));
        try (Writer w = Files.newBufferedWriter(path())) {
            p.store(w, "Putin Radio client settings");
        } catch (Exception e) {
            ServerRadio.LOGGER.warn("Не удалось сохранить клиентские настройки радио", e);
        }
    }

    /** true = игрок попросил больше не показывать окно про yt-dlp/ffmpeg. */
    public static boolean hideToolsPrompt() {
        ensureLoaded();
        return hideToolsPrompt;
    }

    public static void setHideToolsPrompt(boolean value) {
        ensureLoaded();
        hideToolsPrompt = value;
        save();
    }

    /** Показывать ли маленькое окошко с текущим треком справа. */
    public static boolean hudVisible() {
        ensureLoaded();
        return hudVisible;
    }

    public static void setHudVisible(boolean value) {
        ensureLoaded();
        hudVisible = value;
        save();
    }

    /** Громкость радио (0..1), своя у каждого игрока. */
    public static float volume() {
        ensureLoaded();
        return volume;
    }

    public static void setVolume(float value) {
        ensureLoaded();
        volume = Math.max(0f, Math.min(1f, value));
        save();
    }
}
