package com.example.serverradio.client;

import java.util.Collections;
import java.util.List;

/** То, что сервер прислал о радио: что играет, пауза, очередь и есть ли у игрока права DJ. */
public final class RadioState {

    public static final class Item {

        public final String id;
        public final String title;
        public final String by;
        public final String artist;
        public final String coverUrl;
        public final String url;

        public Item(String id, String title, String by, String artist, String coverUrl, String url) {
            this.id = id;
            this.title = title;
            this.by = by;
            this.artist = artist;
            this.coverUrl = coverUrl;
            this.url = url;
        }
    }

    public static volatile boolean canControl = false;
    public static volatile boolean paused = false;
    public static volatile String nowTitle = "";
    public static volatile String nowBy = "";
    public static volatile String nowArtist = "";
    public static volatile String nowCoverUrl = "";
    /** Сколько проиграно к моменту получения состояния и общая длина (0 = неизвестна). */
    public static volatile long nowElapsedMs = 0;
    public static volatile long nowDurationMs = 0;
    public static volatile long stateTimeMs = 0;
    public static volatile List<Item> queue = Collections.emptyList();
    public static volatile int queueTotal = 0;

    private RadioState() {}

    /** Текущая позиция трека: на паузе стоит на месте, иначе идёт вместе со временем. */
    public static long elapsedNow() {
        long e = nowElapsedMs;
        if (!paused && !nowTitle.isEmpty()) {
            e += System.currentTimeMillis() - stateTimeMs;
        }
        long d = nowDurationMs;
        return d > 0 ? Math.min(e, d) : e;
    }

    public static void clear() {
        canControl = false;
        paused = false;
        nowTitle = "";
        nowBy = "";
        nowArtist = "";
        nowCoverUrl = "";
        nowElapsedMs = 0;
        nowDurationMs = 0;
        queue = Collections.emptyList();
        queueTotal = 0;
    }
}
