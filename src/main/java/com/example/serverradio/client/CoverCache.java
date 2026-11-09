package com.example.serverradio.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

/** Скачивает обложки с радио-сервера в фоне и превращает их в текстуры. Вызывать только из главного потока. */
public final class CoverCache {

    private static final int MAX = 40;

    private static final class Entry {

        volatile ResourceLocation loc;
        volatile boolean failed;
    }

    private static final Map<String, Entry> CACHE = new LinkedHashMap<String, Entry>(16, 0.75f, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CoverCache.Entry> eldest) {
            if (size() > MAX) {
                destroy(eldest.getValue());
                return true;
            }
            return false;
        }
    };

    private CoverCache() {}

    /** @return текстура обложки или null, если она ещё грузится / не получилось / обложки нет */
    public static ResourceLocation get(String url) {
        if (url == null || url.isEmpty()) return null;
        Entry e = CACHE.get(url);
        if (e == null) {
            e = new Entry();
            CACHE.put(url, e);
            load(url, e);
        }
        return e.loc;
    }

    public static void clear() {
        for (Entry e : CACHE.values()) destroy(e);
        CACHE.clear();
    }

    private static void destroy(Entry e) {
        ResourceLocation loc = e.loc;
        if (loc != null) {
            Minecraft.getMinecraft()
                .getTextureManager()
                .deleteTexture(loc);
            e.loc = null;
        }
    }

    private static void load(final String url, final Entry e) {
        Thread t = new Thread(new Runnable() {

            @Override
            public void run() {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(5000);
                    c.setReadTimeout(8000);
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    InputStream in = c.getInputStream();
                    try {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0 && bos.size() < (1 << 20)) { // обложки маленькие
                            bos.write(buf, 0, n);
                        }
                    } finally {
                        in.close();
                    }
                    final BufferedImage img = ImageIO.read(new ByteArrayInputStream(bos.toByteArray()));
                    if (img == null) {
                        e.failed = true;
                        return;
                    }
                    ClientTasks.post(new Runnable() {

                        @Override
                        public void run() {
                            Minecraft mc = Minecraft.getMinecraft();
                            DynamicTexture tex = new DynamicTexture(img);
                            e.loc = mc.getTextureManager()
                                .getDynamicTextureLocation("serverradio_cover", tex);
                        }
                    });
                } catch (Exception ex) {
                    e.failed = true;
                }
            }
        }, "serverradio-cover");
        t.setDaemon(true);
        t.start();
    }
}
