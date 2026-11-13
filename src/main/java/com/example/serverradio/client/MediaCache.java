package com.example.serverradio.client;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import net.minecraft.client.Minecraft;

/** Local media cache. Cleanup runs once per hour on a background thread. */
public final class MediaCache {

    private static final long CLEANUP_INTERVAL_TICKS = 20L * 60L * 60L;
    private static final long MAX_UNUSED_AGE_MS = 60L * 60L * 1000L;
    private static final Set<String> PROTECTED = Collections.synchronizedSet(new HashSet<String>());
    private static final AtomicBoolean CLEANING = new AtomicBoolean(false);
    private static long ticks;

    private MediaCache() {}

    /** Root folder: .minecraft/serverradio/cache */
    public static File root() {
        return new File(Minecraft.getMinecraft().mcDataDir, "serverradio/cache");
    }

    /** Protect a file while it is playing or being downloaded. */
    public static void protect(File file) {
        if (file == null) return;
        try {
            PROTECTED.add(file.getCanonicalPath());
        } catch (Exception ignored) {
            PROTECTED.add(file.getAbsolutePath());
        }
    }

    public static void unprotect(File file) {
        if (file == null) return;
        try {
            PROTECTED.remove(file.getCanonicalPath());
        } catch (Exception ignored) {
            PROTECTED.remove(file.getAbsolutePath());
        }
    }

    /** Снимает все защиты (например, при выходе с сервера) — кэш чистится по возрасту. */
    public static void unprotectAll() {
        PROTECTED.clear();
    }

    /** Call once from the END phase of the client tick. */
    public static void tick() {
        if (++ticks < CLEANUP_INTERVAL_TICKS) return;
        ticks = 0;
        if (!CLEANING.compareAndSet(false, true)) return;

        Thread worker = new Thread(new Runnable() {

            @Override
            public void run() {
                try {
                    cleanDirectory(root(), System.currentTimeMillis() - MAX_UNUSED_AGE_MS);
                } finally {
                    CLEANING.set(false);
                }
            }
        }, "serverradio-cache-cleanup");
        worker.setDaemon(true);
        worker.start();
    }

    private static void cleanDirectory(File directory, long cutoff) {
        File[] files = directory.listFiles();
        if (files == null) return;

        for (File file : files) {
            if (file.isDirectory()) {
                cleanDirectory(file, cutoff);
                String[] children = file.list();
                if (children != null && children.length == 0) file.delete();
                continue;
            }

            String path;
            try {
                path = file.getCanonicalPath();
            } catch (Exception ignored) {
                path = file.getAbsolutePath();
            }
            if (PROTECTED.contains(path)) continue;
            if (file.lastModified() > 0 && file.lastModified() < cutoff) file.delete();
        }
    }

    /**
     * Полная чистка кэша при закрытии игры: удаляет всё содержимое root без исключений
     * (в этот момент ничего не играет, защиты не нужны). Вызывается из shutdown-хука.
     */
    public static void wipeAll(File root) {
        if (root == null) return;
        File[] files = root.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isDirectory()) {
                wipeAll(file);
            }
            file.delete();
        }
    }
}
