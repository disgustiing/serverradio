package com.example.serverradio.client;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import com.example.serverradio.ServerRadio;

/** Скачивает обложки с радио-сервера в фоне и превращает их в текстуры. Вызывать только из главного потока. */
public final class CoverCache {

    private static final int MAX = 40;

    private static final class Entry {

        volatile Identifier id;
        volatile boolean failed;
    }

    private static final Map<String, Entry> CACHE = new LinkedHashMap<>(16, 0.75f, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) {
            if (size() > MAX) {
                destroy(eldest.getValue());
                return true;
            }
            return false;
        }
    };
    private static int counter = 0;

    private CoverCache() {}

    /** @return текстура обложки или null, если она ещё грузится / не получилось / обложки нет */
    public static Identifier get(String url) {
        if (url == null || url.isEmpty()) return null;
        Entry e = CACHE.get(url);
        if (e == null) {
            e = new Entry();
            CACHE.put(url, e);
            load(url, e);
        }
        return e.id;
    }

    public static void clear() {
        for (Entry e : CACHE.values()) destroy(e);
        CACHE.clear();
    }

    private static void destroy(Entry e) {
        Identifier id = e.id;
        if (id != null) {
            MinecraftClient.getInstance()
                .getTextureManager()
                .destroyTexture(id);
            e.id = null;
        }
    }

    private static void load(String url, Entry e) {
        Thread t = new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(5000);
                c.setReadTimeout(8000);
                byte[] data;
                try (InputStream in = c.getInputStream()) {
                    data = in.readNBytes(1 << 20); // обложки маленькие, больше 1 МБ не читаем
                }
                MinecraftClient mc = MinecraftClient.getInstance();
                mc.execute(() -> {
                    try {
                        NativeImage img = NativeImage.read(new ByteArrayInputStream(data));
                        Identifier id = new Identifier(ServerRadio.MOD_ID, "cover/" + (counter++));
                        mc.getTextureManager()
                            .registerTexture(id, new NativeImageBackedTexture(img));
                        e.id = id;
                    } catch (Exception ex) {
                        e.failed = true;
                    }
                });
            } catch (Exception ex) {
                e.failed = true;
            }
        }, "serverradio-cover");
        t.setDaemon(true);
        t.start();
    }
}
