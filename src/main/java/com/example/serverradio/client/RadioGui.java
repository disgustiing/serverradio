package com.example.serverradio.client;

import static com.example.serverradio.client.GuiHelper.in;
import static com.example.serverradio.client.GuiHelper.inCircle;
import static com.example.serverradio.client.GuiHelper.tr;

import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.example.serverradio.RadioNet;

/** Окно радио в стиле плеера: слева добавление трека и очередь, справа обложка, прогресс и управление. */
public class RadioGui extends GuiScreen {

    private static final String HINT = "https://youtu.be/...";

    private static final int PANEL_W = 380;
    private static final int PANEL_H = 200;
    private static final int LEFT_COL = 168; // отступ правой колонки от левого края панели
    private static final int ROW_H = 24;

    private static final int BG = 0x5A101512; // ФОН ОКНА: первые две цифры — непрозрачность (меньше = прозрачнее)
    private static final int BORDER = 0xAA1E8449;
    private static final int ACCENT = 0xFF31D26B;
    private static final int ACCENT_HOVER = 0xFF5BE38A;
    private static final int DIM = 0x902B332D;
    private static final int DIM_HOVER = 0xA03A453D;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFF9AA39C;
    private static final int DISABLED = 0xFF555B57;
    private static final int DARK_ICON = 0xFF0B1A10;

    private int px;
    private int py;
    private int pw;
    private int ph;
    private GuiTextField urlField;
    private int scroll = 0;
    private boolean draggingVolume = false;

    // ---------------- геометрия ----------------

    private int rx() {
        return px + LEFT_COL;
    }

    private int rw() {
        return pw - LEFT_COL - 10;
    }

    private int pauseCx() {
        return rx() + rw() / 2 - 14;
    }

    private int skipCx() {
        return pauseCx() + 40;
    }

    private int ctrlCy() {
        return py + 130;
    }

    private int volX() {
        return rx() + 56;
    }

    private int volW() {
        return Math.max(20, rw() - 56 - 34);
    }

    private int volY() {
        return py + 164;
    }

    private int listTop() {
        return py + 62;
    }

    private int visibleRows() {
        return Math.max(1, (ph - 62 - 8) / ROW_H);
    }

    private int addX() {
        return px + 100;
    }

    private int addY() {
        return py + 24;
    }

    private boolean can() {
        return RadioState.canControl;
    }

    private int clearWidth() {
        return fontRendererObj.getStringWidth(tr("screen.serverradio.clear"));
    }

    private int clearX() {
        return px + 154 - clearWidth();
    }

    private int clearY() {
        return py + 48;
    }

    // ---------------- жизненный цикл ----------------

    @Override
    public void initGui() {
        pw = Math.min(PANEL_W, width - 8);
        ph = Math.min(PANEL_H, height - 8);
        px = (width - pw) / 2;
        py = (height - ph) / 2;

        Keyboard.enableRepeatEvents(true);
        urlField = new GuiTextField(fontRendererObj, px + 8, py + 24, 88, 18);
        urlField.setMaxStringLength(200);
        urlField.setFocused(true);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    // В одиночной игре не ставим мир на паузу, иначе сервер не примет команды из этого окна
    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        urlField.updateCursorCounter();
        urlField.setEnabled(can());
    }

    // ---------------- отправка ----------------

    private void sendUrl() {
        String url = urlField.getText()
            .trim();
        if (url.isEmpty()) {
            return;
        }
        // Метаданные добирает и скачивает сам клиент, ссылку серверу шлём как раньше
        ClientDownloader.submitUrl(url);
        urlField.setText("");
    }

    private void sendSimple(byte kind) {
        RadioNet.CHANNEL.sendToServer(new RadioNet.Simple(kind));
    }

    // ---------------- ввод ----------------

    @Override
    protected void keyTyped(char c, int key) {
        // Клавиша открытия закрывает окно (Insert работает и при активном поле ввода)
        if (key == ClientKeys.OPEN.getKeyCode() && (key == Keyboard.KEY_INSERT || !urlField.isFocused())) {
            mc.displayGuiScreen(null);
            return;
        }
        if ((key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) && urlField.isFocused()) {
            if (can()) sendUrl();
            return;
        }
        if (key != Keyboard.KEY_ESCAPE && urlField.textboxKeyTyped(c, key)) {
            return;
        }
        super.keyTyped(c, key); // Esc закрывает окно
    }

    private void setVolumeFromMouse(int mx) {
        double v = Math.max(0.0, Math.min(1.0, (mx - volX()) / (double) volW()));
        YoutubePlayer.setVolume(Math.round(v * 100) / 100f);
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        urlField.mouseClicked(mx, my, button);
        if (button != 0) {
            return;
        }
        boolean can = can();

        if (in(mx, my, addX(), addY(), 54, 18)) {
            if (can) sendUrl();
            return;
        }
        if (in(mx, my, clearX(), clearY(), clearWidth(), 11)) {
            if (can && RadioState.queueTotal > 0) sendSimple(RadioNet.CLEAR);
            return;
        }
        if (inCircle(mx, my, pauseCx(), ctrlCy(), 15)) {
            if (can) sendSimple(RadioNet.PAUSE);
            return;
        }
        if (inCircle(mx, my, skipCx(), ctrlCy(), 12)) {
            if (can) sendSimple(RadioNet.SKIP);
            return;
        }
        if (in(mx, my, px + 8, py + ph - 17, 150, 11)) {
            // Строка инструментов внизу слева кликабельна всегда: missing — предупреждение, иначе просто ссылка
            mc.displayGuiScreen(new ToolsGui(this));
            return;
        }
        if (in(mx, my, volX() - 4, volY() - 6, volW() + 8, 16)) {
            draggingVolume = true;
            setVolumeFromMouse(mx);
        }
    }

    @Override
    protected void mouseClickMove(int mx, int my, int lastButton, long timeSinceClick) {
        if (draggingVolume) {
            setVolumeFromMouse(mx);
        }
    }

    @Override
    protected void mouseMovedOrUp(int mx, int my, int which) {
        if (which == 0 && draggingVolume) {
            draggingVolume = false;
            ClientPrefs.setVolume(YoutubePlayer.getVolume()); // запоминаем один раз, когда отпустили ползунок
        }
        super.mouseMovedOrUp(mx, my, which);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int d = Mouse.getEventDWheel();
        if (d != 0) {
            int mx = Mouse.getEventX() * width / mc.displayWidth;
            int my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            if (in(mx, my, px + 8, listTop(), 150, visibleRows() * ROW_H)) {
                int max = Math.max(0, RadioState.queue.size() - visibleRows());
                scroll = Math.max(0, Math.min(max, scroll - (d > 0 ? 1 : -1)));
            }
        }
    }

    // ---------------- рисование ----------------

    @Override
    @SuppressWarnings("unchecked")
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // Лёгкое затемнение вместо стандартного тёмного фона: за окном виден мир
        drawRect(0, 0, width, height, 0x14000000);

        boolean can = can();
        int rx = rx();
        int rw = rw();

        // Панель
        drawRect(px - 1, py - 1, px + pw + 1, py + ph + 1, BORDER);
        drawRect(px, py, px + pw, py + ph, BG);
        fontRendererObj.drawStringWithShadow(tr("screen.serverradio.title"), px + 10, py + 8, ACCENT);
        drawRect(px + 161, py + 22, px + 162, py + ph - 8, DIM);

        // ----- левая колонка: добавить + очередь -----
        urlField.drawTextBox();
        if (urlField.getText()
            .isEmpty()) {
            fontRendererObj.drawString(HINT, px + 12, py + 29, 0xFF6B746E);
        }
        boolean overAdd = in(mouseX, mouseY, addX(), addY(), 54, 18);
        drawRect(addX(), addY(), addX() + 54, addY() + 18, can ? (overAdd ? ACCENT_HOVER : ACCENT) : DIM);
        String addText = tr("screen.serverradio.play");
        fontRendererObj.drawString(
            addText,
            addX() + (54 - fontRendererObj.getStringWidth(addText)) / 2,
            addY() + 5,
            can ? DARK_ICON : DISABLED);

        List<RadioState.Item> queue = RadioState.queue;
        int total = RadioState.queueTotal;
        fontRendererObj.drawStringWithShadow(tr("screen.serverradio.queue", total), px + 8, py + 50, GRAY);
        boolean clearActive = can && total > 0;
        boolean overClear = in(mouseX, mouseY, clearX(), clearY(), clearWidth(), 11);
        fontRendererObj.drawString(
            tr("screen.serverradio.clear"),
            clearX(),
            py + 50,
            clearActive ? (overClear ? WHITE : GRAY) : DISABLED);

        int rows = visibleRows();
        int maxScroll = Math.max(0, queue.size() - rows);
        scroll = Math.max(0, Math.min(maxScroll, scroll));

        if (queue.isEmpty()) {
            fontRendererObj
                .drawStringWithShadow(tr("screen.serverradio.queue_empty"), px + 10, listTop() + 4, DISABLED);
        }
        for (int i = 0; i < rows; i++) {
            int idx = scroll + i;
            if (idx >= queue.size()) break;
            RadioState.Item item = queue.get(idx);
            int y0 = listTop() + i * ROW_H;
            if (in(mouseX, mouseY, px + 8, y0, 146, ROW_H - 2)) {
                drawRect(px + 8, y0, px + 154, y0 + ROW_H - 2, DIM);
            }
            GuiHelper.cover(item.coverUrl, px + 10, y0 + 2, 32, 18, DIM);
            fontRendererObj.drawStringWithShadow(
                fontRendererObj.trimStringToWidth((idx + 1) + ". " + item.title, 106),
                px + 46,
                y0 + 3,
                WHITE);
            fontRendererObj.drawStringWithShadow(
                fontRendererObj.trimStringToWidth(item.artist.isEmpty() ? item.by : item.artist, 106),
                px + 46,
                y0 + 13,
                GRAY);
        }
        if (queue.size() > rows) {
            int trackH = rows * ROW_H;
            int thumbH = Math.max(8, trackH * rows / queue.size());
            int thumbY = listTop() + (trackH - thumbH) * scroll / maxScroll;
            drawRect(px + 156, listTop(), px + 158, listTop() + trackH, DIM);
            drawRect(px + 156, thumbY, px + 158, thumbY + thumbH, GRAY);
        }

        // ----- правая колонка: что играет -----
        String nowTitle = RadioState.nowTitle;
        boolean playing = !nowTitle.isEmpty();
        GuiHelper.cover(playing ? RadioState.nowCoverUrl : "", rx, py + 24, 112, 63, DIM);

        int tx = rx + 118;
        int tw = Math.max(30, rw - 118);
        if (playing) {
            int ly = py + 26;
            List<String> lines = fontRendererObj.listFormattedStringToWidth(nowTitle, tw);
            for (int i = 0; i < Math.min(lines.size(), 3); i++) {
                fontRendererObj.drawStringWithShadow(lines.get(i), tx, ly, ACCENT);
                ly += 10;
            }
            ly += 3;
            String artist = RadioState.nowArtist;
            if (!artist.isEmpty()) {
                fontRendererObj.drawStringWithShadow(fontRendererObj.trimStringToWidth(artist, tw), tx, ly, WHITE);
                ly += 11;
            }
            List<String> by = fontRendererObj
                .listFormattedStringToWidth(tr("screen.serverradio.by", RadioState.nowBy), tw);
            for (int i = 0; i < Math.min(by.size(), 2); i++) {
                fontRendererObj.drawStringWithShadow(by.get(i), tx, ly, GRAY);
                ly += 10;
            }
        } else {
            fontRendererObj.drawStringWithShadow(tr("screen.serverradio.nothing"), tx, py + 50, DISABLED);
        }

        // Прогресс
        int barY = py + 98;
        long duration = RadioState.nowDurationMs;
        long elapsed = playing ? RadioState.elapsedNow() : 0;
        int fillW = duration > 0 ? (int) (rw * Math.min(1.0, (double) elapsed / duration)) : 0;
        drawRect(rx, barY, rx + rw, barY + 4, DIM);
        drawRect(rx, barY, rx + fillW, barY + 4, ACCENT);
        if (playing) {
            drawRect(rx + fillW - 3, barY - 2, rx + fillW + 3, barY + 6, WHITE);
        }
        fontRendererObj.drawStringWithShadow(GuiHelper.time(elapsed), rx, barY + 10, GRAY);
        if (duration > 0) {
            String end = GuiHelper.time(duration);
            fontRendererObj.drawStringWithShadow(end, rx + rw - fontRendererObj.getStringWidth(end), barY + 10, GRAY);
        }
        if (playing && RadioState.paused) {
            String pausedText = tr("screen.serverradio.paused");
            fontRendererObj.drawStringWithShadow(
                pausedText,
                rx + (rw - fontRendererObj.getStringWidth(pausedText)) / 2,
                barY + 10,
                0xFFFFCC55);
        }

        // Управление: пауза / продолжить и пропуск
        int cy = ctrlCy();
        boolean overPause = inCircle(mouseX, mouseY, pauseCx(), cy, 15);
        GuiHelper.circle(pauseCx(), cy, 15, can ? (overPause ? ACCENT_HOVER : ACCENT) : DIM);
        int icon = can ? DARK_ICON : DISABLED;
        if (RadioState.paused) {
            GuiHelper.playIcon(pauseCx() + 1, cy, icon);
        } else {
            GuiHelper.pauseIcon(pauseCx(), cy, icon);
        }
        boolean overSkip = inCircle(mouseX, mouseY, skipCx(), cy, 12);
        GuiHelper.circle(skipCx(), cy, 12, can && overSkip ? DIM_HOVER : DIM);
        GuiHelper.skipIcon(skipCx(), cy, can ? WHITE : DISABLED);

        // Громкость (у каждого игрока своя)
        float vol = YoutubePlayer.getVolume();
        fontRendererObj.drawStringWithShadow(tr("screen.serverradio.volume"), rx, volY() - 3, GRAY);
        drawRect(volX(), volY(), volX() + volW(), volY() + 4, DIM);
        drawRect(volX(), volY(), volX() + (int) (volW() * vol), volY() + 4, ACCENT);
        drawRect(volX() + (int) (volW() * vol) - 3, volY() - 3, volX() + (int) (volW() * vol) + 3, volY() + 7, WHITE);
        fontRendererObj.drawStringWithShadow(Math.round(vol * 100) + "%", volX() + volW() + 8, volY() - 3, GRAY);

        if (ToolsState.missing()) {
            fontRendererObj.drawStringWithShadow(
                fontRendererObj.trimStringToWidth(tr("screen.serverradio.tools_warn"), 150),
                px + 8,
                py + ph - 16,
                0xFFFFAA33);
        } else {
            fontRendererObj.drawStringWithShadow(
                fontRendererObj.trimStringToWidth(tr("screen.serverradio.tools_link"), 150),
                px + 8,
                py + ph - 16,
                0xFF4FA375);
        }
        if (!can) {
            fontRendererObj.drawStringWithShadow(
                fontRendererObj.trimStringToWidth(tr("screen.serverradio.no_dj"), rw),
                rx,
                py + ph - 16,
                0xFFFF7777);
        }
    }
}
