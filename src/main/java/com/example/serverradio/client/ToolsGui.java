package com.example.serverradio.client;

import static com.example.serverradio.client.GuiHelper.tr;

import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ChatComponentText;

/**
 * Окно «нужны yt-dlp и ffmpeg». Каждый игрок слушает треки со своего компьютера,
 * поэтому инструменты нужны лично ему. Предлагает установить их автоматически (около 200 МБ).
 */
public class ToolsGui extends GuiScreen {

    private static final int BG = 0x5A101512;
    private static final int BORDER = 0xAA1E8449;
    private static final int ACCENT = 0xFF31D26B;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFF9AA39C;
    private static final int RED = 0xFFFF7777;
    private static final int YELLOW = 0xFFFFCC55;

    private static final int ID_INSTALL = 1;
    private static final int ID_HAVE = 2;
    private static final int ID_CLOSE = 3;

    private final GuiScreen parent;
    private int px;
    private int py;
    private int pw;
    private int ph;
    private GuiButton installBtn;
    private GuiButton haveBtn;

    public ToolsGui(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        pw = Math.min(330, width - 8);
        ph = 160;
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        buttonList.clear();

        int by = py + ph - 28;
        int gap = 4;
        installBtn = null;
        haveBtn = null;
        int bw = (pw - 20 - 2 * gap) / 3;
        installBtn = new GuiButton(ID_INSTALL, px + 10, by, bw, 20, tr("screen.serverradio.tools_install"));
        haveBtn = new GuiButton(ID_HAVE, px + 10 + bw + gap, by, bw, 20, tr("screen.serverradio.tools_have"));
        buttonList.add(installBtn);
        buttonList.add(haveBtn);
        buttonList
            .add(new GuiButton(ID_CLOSE, px + 10 + 2 * (bw + gap), by, bw, 20, tr("screen.serverradio.tools_close")));
    }

    @Override
    public void updateScreen() {
        boolean busy = ToolsState.installing;
        if (installBtn != null) installBtn.enabled = !busy; // кнопка всегда доступна: нашлось — просто перепроверяет
        if (haveBtn != null) haveBtn.enabled = !busy;
    }

    // Не ставим мир на паузу: загрузка файлов идёт в фоне
    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    protected void actionPerformed(GuiButton b) {
        switch (b.id) {
            case ID_INSTALL:
                // Инструменты ставятся локально, на компьютере игрока — сеть не нужна
                ToolInstaller.install();
                break;
            case ID_HAVE:
                // «Уже установлено»: больше не напоминаем, подсказываем, как указать пути вручную
                ClientPrefs.setHideToolsPrompt(true);
                if (mc.thePlayer != null) {
                    mc.thePlayer.addChatMessage(new ChatComponentText(tr("screen.serverradio.tools_have_hint")));
                }
                mc.displayGuiScreen(parent);
                break;
            case ID_CLOSE:
                mc.displayGuiScreen(parent);
                break;
            default:
                break;
        }
    }

    private int drawStatus(String name, boolean ok, int y) {
        String label = name + ": ";
        fontRendererObj.drawStringWithShadow(label, px + 10, y, GRAY);
        fontRendererObj.drawStringWithShadow(
            tr(ok ? "screen.serverradio.tools_found" : "screen.serverradio.tools_missing"),
            px + 10 + fontRendererObj.getStringWidth(label),
            y,
            ok ? ACCENT : RED);
        return y + 11;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(0, 0, width, height, 0x14000000);
        drawRect(px - 1, py - 1, px + pw + 1, py + ph + 1, BORDER);
        drawRect(px, py, px + pw, py + ph, BG);

        boolean ready = ToolsState.checked && !ToolsState.missing();
        fontRendererObj.drawStringWithShadow(
            tr(ready ? "screen.serverradio.tools_done_title" : "screen.serverradio.tools_title"),
            px + 10,
            py + 8,
            ACCENT);

        int y = py + 24;
        String bodyKey = ready ? "screen.serverradio.tools_text_done" : "screen.serverradio.tools_text_host";
        List<String> body = fontRendererObj.listFormattedStringToWidth(tr(bodyKey), pw - 20);
        for (String line : body) {
            fontRendererObj.drawStringWithShadow(line, px + 10, y, WHITE);
            y += 10;
        }
        y += 4;
        y = drawStatus("yt-dlp", ToolsState.ytdlpOk, y);
        y = drawStatus("ffmpeg", ToolsState.ffmpegOk, y);

        String msg = ToolsState.message;
        if (!msg.isEmpty()) {
            y += 3;
            int color = ready ? ACCENT : YELLOW;
            int lines = 0;
            List<String> msgLines = fontRendererObj.listFormattedStringToWidth(msg, pw - 20);
            for (String line : msgLines) {
                if (lines++ >= 2) break;
                fontRendererObj.drawStringWithShadow(line, px + 10, y, color);
                y += 10;
            }
        }

        super.drawScreen(mouseX, mouseY, partialTicks); // кнопки
    }
}
