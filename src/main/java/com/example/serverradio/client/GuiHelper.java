package com.example.serverradio.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

/** Мелкие помощники для рисования окон радио. */
final class GuiHelper {

    private GuiHelper() {}

    static String tr(String key, Object... args) {
        return I18n.format(key, args);
    }

    static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    static boolean inCircle(int mx, int my, int cx, int cy, int r) {
        double dx = mx - cx;
        double dy = my - cy;
        return dx * dx + dy * dy <= (double) r * r;
    }

    static void circle(int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.round(Math.sqrt((double) r * r - (double) dy * dy));
            Gui.drawRect(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    static void pauseIcon(int cx, int cy, int color) {
        Gui.drawRect(cx - 5, cy - 6, cx - 2, cy + 7, color);
        Gui.drawRect(cx + 2, cy - 6, cx + 5, cy + 7, color);
    }

    static void playIcon(int cx, int cy, int color) {
        for (int dy = -6; dy <= 6; dy++) {
            int len = 11 - Math.abs(dy) * 11 / 7;
            Gui.drawRect(cx - 3, cy + dy, cx - 3 + len, cy + dy + 1, color);
        }
    }

    static void skipIcon(int cx, int cy, int color) {
        for (int dy = -5; dy <= 5; dy++) {
            int len = 9 - Math.abs(dy) * 9 / 6;
            Gui.drawRect(cx - 5, cy + dy, cx - 5 + len, cy + dy + 1, color);
        }
        Gui.drawRect(cx + 4, cy - 5, cx + 6, cy + 6, color);
    }

    /** Рисует текстуру растянутой на прямоугольник. */
    static void texture(ResourceLocation loc, int x, int y, int w, int h) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(loc);
        GL11.glColor4f(1f, 1f, 1f, 1f);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertexWithUV(x, y + h, 0, 0, 1);
        t.addVertexWithUV(x + w, y + h, 0, 1, 1);
        t.addVertexWithUV(x + w, y, 0, 1, 0);
        t.addVertexWithUV(x, y, 0, 0, 0);
        t.draw();
    }

    /** Обложка или тёмный квадрат, пока она грузится / её нет. */
    static void cover(String url, int x, int y, int w, int h, int placeholder) {
        ResourceLocation loc = CoverCache.get(url);
        if (loc != null) {
            texture(loc, x, y, w, h);
        } else {
            Gui.drawRect(x, y, x + w, y + h, placeholder);
        }
    }

    static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%d:%02d", m, sec);
    }
}
