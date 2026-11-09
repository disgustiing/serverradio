package com.example.serverradio.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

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

    public static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!ClientPrefs.hudVisible()) return;
        if (mc.player == null || mc.options.hudHidden) return; // не рисуем при F1
        if (mc.currentScreen instanceof RadioScreen) return; // в самом окне радио оно не нужно

        String title = RadioState.nowTitle;
        if (title.isEmpty()) return; // ничего не играет

        TextRenderer tr = mc.textRenderer;
        int x = mc.getWindow()
            .getScaledWidth() - W
            - MARGIN;
        int y = mc.getWindow()
            .getScaledHeight() / 2 - H / 2;

        ctx.fill(x - 1, y - 1, x + W + 1, y + H + 1, BORDER);
        ctx.fill(x, y, x + W, y + H, BG);

        // Обложка
        Identifier cover = CoverCache.get(RadioState.nowCoverUrl);
        if (cover != null) {
            ctx.drawTexture(cover, x + 4, y + 4, 56, 32, 0f, 0f, 160, 90, 160, 90);
        } else {
            ctx.fill(x + 4, y + 4, x + 60, y + 36, DIM);
        }

        // Название и исполнитель
        int tx = x + 64;
        int tw = W - 64 - 4;
        ctx.drawTextWithShadow(tr, Text.literal(tr.trimToWidth(title, tw)), tx, y + 5, ACCENT);
        String artist = RadioState.nowArtist;
        if (!artist.isEmpty()) {
            ctx.drawTextWithShadow(tr, Text.literal(tr.trimToWidth(artist, tw)), tx, y + 16, WHITE);
        }
        if (RadioState.paused) {
            ctx.drawTextWithShadow(tr, Text.translatable("screen.serverradio.paused"), tx, y + 27, YELLOW);
        }

        // Прогресс
        int barY = y + H - 8;
        ctx.fill(x + 4, barY, x + W - 4, barY + 3, DIM);
        long duration = RadioState.nowDurationMs;
        if (duration > 0) {
            double part = Math.min(1.0, (double) RadioState.elapsedNow() / duration);
            ctx.fill(x + 4, barY, x + 4 + (int) ((W - 8) * part), barY + 3, RadioState.paused ? YELLOW : ACCENT);
        }
    }
}
