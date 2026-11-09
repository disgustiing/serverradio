package com.example.serverradio.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import com.example.serverradio.ServerRadio;

/**
 * Окно «нужны yt-dlp и ffmpeg». Операторам предлагает установить их на сервере, остальным — просто сообщает
 * (на компьютерах обычных игроков ничего ставить не нужно). Окно можно закрыть.
 */
public class ToolsScreen extends Screen {

    private static final int BG = 0x5A101512;
    private static final int BORDER = 0xFF1E8449;
    private static final int ACCENT = 0xFF31D26B;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFF9AA39C;
    private static final int RED = 0xFFFF7777;
    private static final int YELLOW = 0xFFFFCC55;

    private final Screen parent;
    private int px;
    private int py;
    private int pw;
    private int ph;
    private ButtonWidget installBtn;
    private ButtonWidget haveBtn;

    public ToolsScreen(Screen parent) {
        super(Text.translatable("screen.serverradio.tools_title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        pw = Math.min(330, width - 8);
        ph = 160;
        px = (width - pw) / 2;
        py = (height - ph) / 2;

        int by = py + ph - 28;
        int gap = 4;
        if (ToolsState.canInstall) {
            int bw = (pw - 20 - 2 * gap) / 3;
            installBtn = addDrawableChild(
                ButtonWidget
                    .builder(
                        Text.translatable("screen.serverradio.tools_install"),
                        b -> ClientPlayNetworking.send(ServerRadio.TOOLS_INSTALL, PacketByteBufs.create()))
                    .dimensions(px + 10, by, bw, 20)
                    .build());
            haveBtn = addDrawableChild(
                ButtonWidget.builder(Text.translatable("screen.serverradio.tools_have"), b -> onHave())
                    .dimensions(px + 10 + bw + gap, by, bw, 20)
                    .build());
            addDrawableChild(
                ButtonWidget.builder(Text.translatable("screen.serverradio.tools_close"), b -> close())
                    .dimensions(px + 10 + 2 * (bw + gap), by, bw, 20)
                    .build());
        } else {
            int bw = (pw - 20 - gap) / 2;
            addDrawableChild(
                ButtonWidget.builder(Text.translatable("screen.serverradio.tools_close"), b -> close())
                    .dimensions(px + 10, by, bw, 20)
                    .build());
            addDrawableChild(
                ButtonWidget.builder(Text.translatable("screen.serverradio.tools_hide"), b -> onHide())
                    .dimensions(px + 10 + bw + gap, by, bw, 20)
                    .build());
        }
    }

    @Override
    public void tick() {
        boolean busy = ToolsState.installing;
        if (installBtn != null) installBtn.active = !busy && ToolsState.missing();
        if (haveBtn != null) haveBtn.active = !busy;
    }

    // Не ставим мир на паузу, иначе сервер не примет запрос на установку
    @Override
    public boolean shouldPause() {
        return false;
    }

    // «Уже установлено»: больше не напоминаем, подсказываем, как указать пути вручную
    private void onHave() {
        ClientPrefs.setHideToolsPrompt(true);
        if (client != null) {
            client.inGameHud.getChatHud()
                .addMessage(Text.translatable("screen.serverradio.tools_have_hint"));
        }
        close();
    }

    private void onHide() {
        ClientPrefs.setHideToolsPrompt(true);
        close();
    }

    @Override
    public void close() {
        if (client != null) {
            client.setScreen(parent);
        }
    }

    private int drawStatus(DrawContext ctx, String name, boolean ok, int y) {
        Text label = Text.literal(name + ": ");
        ctx.drawTextWithShadow(textRenderer, label, px + 10, y, GRAY);
        ctx.drawTextWithShadow(
            textRenderer,
            Text.translatable(ok ? "screen.serverradio.tools_found" : "screen.serverradio.tools_missing"),
            px + 10 + textRenderer.getWidth(label),
            y,
            ok ? ACCENT : RED);
        return y + 11;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Лёгкое затемнение вместо стандартного тёмного фона: за окном виден мир
        if (client != null && client.world != null) {
            ctx.fill(0, 0, width, height, 0x14000000);
        } else {
            renderBackground(ctx);
        }
        ctx.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, BORDER);
        ctx.fill(px, py, px + pw, py + ph, BG);
        super.render(ctx, mouseX, mouseY, delta);

        boolean ready = ToolsState.checked && !ToolsState.missing();
        ctx.drawTextWithShadow(
            textRenderer,
            Text.translatable(ready ? "screen.serverradio.tools_done_title" : "screen.serverradio.tools_title"),
            px + 10,
            py + 8,
            ACCENT);

        int y = py + 24;
        String bodyKey = ready ? "screen.serverradio.tools_text_done"
            : (ToolsState.canInstall ? "screen.serverradio.tools_text_host" : "screen.serverradio.tools_text_guest");
        for (OrderedText line : textRenderer.wrapLines(Text.translatable(bodyKey), pw - 20)) {
            ctx.drawTextWithShadow(textRenderer, line, px + 10, y, WHITE);
            y += 10;
        }
        y += 4;
        y = drawStatus(ctx, "yt-dlp", ToolsState.ytdlpOk, y);
        y = drawStatus(ctx, "ffmpeg", ToolsState.ffmpegOk, y);

        String msg = ToolsState.message;
        if (!msg.isEmpty()) {
            y += 3;
            int color = ready ? ACCENT : YELLOW;
            int lines = 0;
            for (OrderedText line : textRenderer.wrapLines(Text.literal(msg), pw - 20)) {
                if (lines++ >= 2) break;
                ctx.drawTextWithShadow(textRenderer, line, px + 10, y, color);
                y += 10;
            }
        }
    }
}
