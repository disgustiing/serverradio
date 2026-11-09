package com.example.serverradio.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;

import org.lwjgl.opengl.GL11;

/** Маленькое окошко с текущим треком справа по центру экрана. Включается и выключается горячей клавишей. */
public final class HudOverlay {

    private static final int W = 150;
    private static final int H = 48;
    private static final int MARGIN = 6;

    private static final int BG = 0x60101512; // фон: первые две цифры — непрозрачность (меньше = прозрачнее)
    private static final int BORDER = 0xAA1E8449; // рамка
    private static final int ACCENT = 0xFF31D26B;
    private static final int DIM = 0x902B332D; // подложка обложки и полосы прогресса
    private static final int WHITE = 0xFFFFFFFF;
    private static final int YELLOW = 0xFFFFCC55;

    private HudOverlay() {}

    public static void render(ScaledResolution res) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!ClientPrefs.hudVisible()) return;
        if (mc.thePlayer == null || mc.gameSettings.hideGUI) return; // не рисуем при F1
        if (mc.currentScreen instanceof RadioGui) return; // в самом окне радио оно не нужно

        String title = RadioState.nowTitle;
        if (title.isEmpty()) return; // ничего не играет

        FontRenderer fr = mc.fontRenderer;
        int x = res.getScaledWidth() - W - MARGIN;
        int y = res.getScaledHeight() / 2 - H / 2;

        Gui.drawRect(x - 1, y - 1, x + W + 1, y + H + 1, BORDER);
        Gui.drawRect(x, y, x + W, y + H, BG);

        // Обложка
        GuiHelper.cover(RadioState.nowCoverUrl, x + 4, y + 4, 56, 32, DIM);

        // Название и исполнитель
        int tx = x + 64;
        int tw = W - 64 - 4;
        fr.drawStringWithShadow(fr.trimStringToWidth(title, tw), tx, y + 5, ACCENT);
        String artist = RadioState.nowArtist;
        if (!artist.isEmpty()) {
            fr.drawStringWithShadow(fr.trimStringToWidth(artist, tw), tx, y + 16, WHITE);
        }
        if (RadioState.paused) {
            fr.drawStringWithShadow(GuiHelper.tr("screen.serverradio.paused"), tx, y + 27, YELLOW);
        }

        // Прогресс
        int barY = y + H - 8;
        Gui.drawRect(x + 4, barY, x + W - 4, barY + 3, DIM);
        long duration = RadioState.nowDurationMs;
        if (duration > 0) {
            double part = Math.min(1.0, (double) RadioState.elapsedNow() / duration);
            Gui.drawRect(x + 4, barY, x + 4 + (int) ((W - 8) * part), barY + 3, RadioState.paused ? YELLOW : ACCENT);
        }
        GL11.glColor4f(1f, 1f, 1f, 1f);
    }
}
