package com.example.serverradio.client;

/** Что сервер сообщил про yt-dlp и ffmpeg. */
public final class ToolsState {

    public static volatile boolean checked = false;
    public static volatile boolean ytdlpOk = false;
    public static volatile boolean ffmpegOk = false;
    public static volatile boolean installing = false;
    public static volatile boolean canInstall = false;
    public static volatile String message = "";

    /** Окно-предложение ещё не показывали в этом подключении. */
    public static boolean promptedThisSession = false;
    /** Показать окно при ближайшей возможности (когда нет другого экрана). */
    public static boolean promptPending = false;

    private ToolsState() {}

    public static boolean missing() {
        return checked && !(ytdlpOk && ffmpegOk);
    }

    public static void clear() {
        checked = false;
        ytdlpOk = false;
        ffmpegOk = false;
        installing = false;
        canInstall = false;
        message = "";
        promptedThisSession = false;
        promptPending = false;
    }
}
