package com.example.serverradio.client;

import java.util.List;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import org.lwjgl.glfw.GLFW;

import com.example.serverradio.ServerRadio;

/** Окно радио в стиле плеера: слева добавление трека и очередь, справа обложка, прогресс и управление. */
public class RadioScreen extends Screen {

    private static final String HINT = "https://youtu.be/...";

    // Обложки приходят с сервера уже в размере 160x90
    private static final int COVER_TEX_W = 160;
    private static final int COVER_TEX_H = 90;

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
    private TextFieldWidget urlField;
    private int scroll = 0;
    private boolean draggingVolume = false;

    public RadioScreen() {
        super(Text.translatable("screen.serverradio.title"));
    }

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

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static boolean inCircle(double mx, double my, int cx, int cy, int r) {
        double dx = mx - cx;
        double dy = my - cy;
        return dx * dx + dy * dy <= (double) r * r;
    }

    private int clearWidth() {
        return textRenderer.getWidth(Text.translatable("screen.serverradio.clear"));
    }

    private int clearX() {
        return px + 154 - clearWidth();
    }

    private int clearY() {
        return py + 48;
    }

    // ---------------- init ----------------

    @Override
    protected void init() {
        pw = Math.min(PANEL_W, width - 8);
        ph = Math.min(PANEL_H, height - 8);
        px = (width - pw) / 2;
        py = (height - ph) / 2;

        urlField = new TextFieldWidget(
            textRenderer,
            px + 8,
            py + 24,
            88,
            18,
            Text.translatable("screen.serverradio.url"));
        urlField.setMaxLength(200);
        urlField.setSuggestion(HINT);
        urlField.setChangedListener(s -> urlField.setSuggestion(s.isEmpty() ? HINT : ""));
        addDrawableChild(urlField);
        setInitialFocus(urlField);
    }

    // В одиночной игре не ставим мир на паузу, иначе сервер не примет команды из этого окна
    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void tick() {
        if (urlField != null) {
            urlField.setEditable(can());
        }
    }

    // ---------------- отправка ----------------

    private void sendUrl() {
        String url = urlField.getText()
            .trim();
        if (url.isEmpty()) {
            return;
        }
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(url, 200);
        ClientPlayNetworking.send(ServerRadio.YT_REQUEST, buf);
        urlField.setText("");
    }

    private void sendSimple(Identifier channel) {
        ClientPlayNetworking.send(channel, PacketByteBufs.create());
    }

    // ---------------- ввод ----------------

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // Клавиша открытия закрывает окно (Insert работает и при активном поле ввода)
        if (ServerRadioClient.isOpenKey(keyCode, scanCode)
            && (keyCode == GLFW.GLFW_KEY_INSERT || !urlField.isFocused())) {
            close();
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && urlField.isFocused() && can()) {
            sendUrl();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void setVolumeFromMouse(double mx) {
        double v = Math.max(0.0, Math.min(1.0, (mx - volX()) / (double) volW()));
        YoutubePlayer.setVolume(Math.round(v * 100) / 100f);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true; // поле ввода
        }
        if (button != 0) {
            return false;
        }
        boolean can = can();

        if (in(mx, my, addX(), addY(), 54, 18)) {
            if (can) sendUrl();
            return true;
        }
        if (in(mx, my, clearX(), clearY(), clearWidth(), 11)) {
            if (can && RadioState.queueTotal > 0) sendSimple(ServerRadio.CLEAR_REQUEST);
            return true;
        }
        if (inCircle(mx, my, pauseCx(), ctrlCy(), 15)) {
            if (can) sendSimple(ServerRadio.PAUSE_REQUEST);
            return true;
        }
        if (inCircle(mx, my, skipCx(), ctrlCy(), 12)) {
            if (can) sendSimple(ServerRadio.SKIP_REQUEST);
            return true;
        }
        if (ToolsState.missing() && in(mx, my, px + 8, py + ph - 17, 150, 11)) {
            client.setScreen(new ToolsScreen(this));
            return true;
        }
        if (in(mx, my, volX() - 4, volY() - 6, volW() + 8, 16)) {
            draggingVolume = true;
            setVolumeFromMouse(mx);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (draggingVolume) {
            setVolumeFromMouse(mx);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (draggingVolume) {
            draggingVolume = false;
            ClientPrefs.setVolume(YoutubePlayer.getVolume()); // запоминаем один раз, когда отпустили ползунок
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double amount) {
        if (in(mx, my, px + 8, listTop(), 150, visibleRows() * ROW_H)) {
            int max = Math.max(0, RadioState.queue.size() - visibleRows());
            scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(amount)));
            return true;
        }
        return super.mouseScrolled(mx, my, amount);
    }

    // ---------------- рисование ----------------

    private static void fillCircle(DrawContext c, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.round(Math.sqrt((double) r * r - (double) dy * dy));
            c.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    private static void drawPauseIcon(DrawContext c, int cx, int cy, int color) {
        c.fill(cx - 5, cy - 6, cx - 2, cy + 7, color);
        c.fill(cx + 2, cy - 6, cx + 5, cy + 7, color);
    }

    private static void drawPlayIcon(DrawContext c, int cx, int cy, int color) {
        for (int dy = -6; dy <= 6; dy++) {
            int len = 11 - Math.abs(dy) * 11 / 7;
            c.fill(cx - 3, cy + dy, cx - 3 + len, cy + dy + 1, color);
        }
    }

    private static void drawSkipIcon(DrawContext c, int cx, int cy, int color) {
        for (int dy = -5; dy <= 5; dy++) {
            int len = 9 - Math.abs(dy) * 9 / 6;
            c.fill(cx - 5, cy + dy, cx - 5 + len, cy + dy + 1, color);
        }
        c.fill(cx + 4, cy - 5, cx + 6, cy + 6, color);
    }

    // Обложка или тёмный квадрат, пока она грузится / её нет
    private void drawCover(DrawContext c, String url, int x, int y, int w, int h) {
        Identifier id = CoverCache.get(url);
        if (id != null) {
            c.drawTexture(id, x, y, w, h, 0f, 0f, COVER_TEX_W, COVER_TEX_H, COVER_TEX_W, COVER_TEX_H);
        } else {
            c.fill(x, y, x + w, y + h, DIM);
        }
    }

    private static String formatTime(long ms) {
        long s = Math.max(0, ms / 1000);
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%d:%02d", m, sec);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Лёгкое затемнение вместо стандартного тёмного фона: за окном виден мир
        if (client != null && client.world != null) {
            ctx.fill(0, 0, width, height, 0x14000000); // затемнение всего экрана за окном (0x00 = выключено)
        } else {
            renderBackground(ctx);
        }

        boolean can = can();
        int rx = rx();
        int rw = rw();

        // Панель
        ctx.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, BORDER);
        ctx.fill(px, py, px + pw, py + ph, BG);
        ctx.drawTextWithShadow(textRenderer, title, px + 10, py + 8, ACCENT);
        ctx.fill(px + 161, py + 22, px + 162, py + ph - 8, DIM);

        // Поле ввода (виджет) рисуем поверх панели
        super.render(ctx, mouseX, mouseY, delta);

        // ----- левая колонка: добавить + очередь -----
        boolean overAdd = in(mouseX, mouseY, addX(), addY(), 54, 18);
        ctx.fill(addX(), addY(), addX() + 54, addY() + 18, can ? (overAdd ? ACCENT_HOVER : ACCENT) : DIM);
        Text addText = Text.translatable("screen.serverradio.play");
        ctx.drawText(
            textRenderer,
            addText,
            addX() + (54 - textRenderer.getWidth(addText)) / 2,
            addY() + 5,
            can ? DARK_ICON : DISABLED,
            false);

        List<RadioState.Item> queue = RadioState.queue;
        int total = RadioState.queueTotal;
        ctx.drawTextWithShadow(
            textRenderer,
            Text.translatable("screen.serverradio.queue", total),
            px + 8,
            py + 50,
            GRAY);
        boolean clearActive = can && total > 0;
        boolean overClear = in(mouseX, mouseY, clearX(), clearY(), clearWidth(), 11);
        ctx.drawText(
            textRenderer,
            Text.translatable("screen.serverradio.clear"),
            clearX(),
            py + 50,
            clearActive ? (overClear ? WHITE : GRAY) : DISABLED,
            false);

        int rows = visibleRows();
        int maxScroll = Math.max(0, queue.size() - rows);
        scroll = Math.max(0, Math.min(maxScroll, scroll));

        if (queue.isEmpty()) {
            ctx.drawTextWithShadow(
                textRenderer,
                Text.translatable("screen.serverradio.queue_empty"),
                px + 10,
                listTop() + 4,
                DISABLED);
        }
        for (int i = 0; i < rows; i++) {
            int idx = scroll + i;
            if (idx >= queue.size()) break;
            RadioState.Item item = queue.get(idx);
            int y0 = listTop() + i * ROW_H;
            if (in(mouseX, mouseY, px + 8, y0, 146, ROW_H - 2)) {
                ctx.fill(px + 8, y0, px + 154, y0 + ROW_H - 2, DIM);
            }
            drawCover(ctx, item.coverUrl(), px + 10, y0 + 2, 32, 18);
            ctx.drawTextWithShadow(
                textRenderer,
                Text.literal(textRenderer.trimToWidth((idx + 1) + ". " + item.title(), 106)),
                px + 46,
                y0 + 3,
                WHITE);
            ctx.drawTextWithShadow(
                textRenderer,
                Text.literal(
                    textRenderer.trimToWidth(
                        item.artist()
                            .isEmpty() ? item.by() : item.artist(),
                        106)),
                px + 46,
                y0 + 13,
                GRAY);
        }
        if (queue.size() > rows) {
            int trackH = rows * ROW_H;
            int thumbH = Math.max(8, trackH * rows / queue.size());
            int thumbY = listTop() + (trackH - thumbH) * scroll / maxScroll;
            ctx.fill(px + 156, listTop(), px + 158, listTop() + trackH, DIM);
            ctx.fill(px + 156, thumbY, px + 158, thumbY + thumbH, GRAY);
        }

        // ----- правая колонка: что играет -----
        String nowTitle = RadioState.nowTitle;
        boolean playing = !nowTitle.isEmpty();
        drawCover(ctx, playing ? RadioState.nowCoverUrl : "", rx, py + 24, 112, 63);

        int tx = rx + 118;
        int tw = Math.max(30, rw - 118);
        if (playing) {
            int ly = py + 26;
            List<OrderedText> lines = textRenderer.wrapLines(Text.literal(nowTitle), tw);
            for (int i = 0; i < Math.min(lines.size(), 3); i++) {
                ctx.drawTextWithShadow(textRenderer, lines.get(i), tx, ly, ACCENT);
                ly += 10;
            }
            ly += 3;
            String artist = RadioState.nowArtist;
            if (!artist.isEmpty()) {
                ctx.drawTextWithShadow(textRenderer, Text.literal(textRenderer.trimToWidth(artist, tw)), tx, ly, WHITE);
                ly += 11;
            }
            List<OrderedText> by = textRenderer
                .wrapLines(Text.translatable("screen.serverradio.by", RadioState.nowBy), tw);
            for (int i = 0; i < Math.min(by.size(), 2); i++) {
                ctx.drawTextWithShadow(textRenderer, by.get(i), tx, ly, GRAY);
                ly += 10;
            }
        } else {
            ctx.drawTextWithShadow(
                textRenderer,
                Text.translatable("screen.serverradio.nothing"),
                tx,
                py + 50,
                DISABLED);
        }

        // Прогресс
        int barY = py + 98;
        long duration = RadioState.nowDurationMs;
        long elapsed = playing ? RadioState.elapsedNow() : 0;
        int fillW = duration > 0 ? (int) (rw * Math.min(1.0, (double) elapsed / duration)) : 0;
        ctx.fill(rx, barY, rx + rw, barY + 4, DIM);
        ctx.fill(rx, barY, rx + fillW, barY + 4, ACCENT);
        if (playing) {
            ctx.fill(rx + fillW - 3, barY - 2, rx + fillW + 3, barY + 6, WHITE);
        }
        ctx.drawTextWithShadow(textRenderer, Text.literal(formatTime(elapsed)), rx, barY + 10, GRAY);
        if (duration > 0) {
            String end = formatTime(duration);
            ctx.drawTextWithShadow(
                textRenderer,
                Text.literal(end),
                rx + rw - textRenderer.getWidth(end),
                barY + 10,
                GRAY);
        }

        if (playing && RadioState.paused) {
            Text pausedText = Text.translatable("screen.serverradio.paused");
            ctx.drawTextWithShadow(
                textRenderer,
                pausedText,
                rx + (rw - textRenderer.getWidth(pausedText)) / 2,
                barY + 10,
                0xFFFFCC55);
        }

        // Управление: пауза / продолжить и пропуск
        int cy = ctrlCy();
        boolean overPause = inCircle(mouseX, mouseY, pauseCx(), cy, 15);
        fillCircle(ctx, pauseCx(), cy, 15, can ? (overPause ? ACCENT_HOVER : ACCENT) : DIM);
        int icon = can ? DARK_ICON : DISABLED;
        if (RadioState.paused) {
            drawPlayIcon(ctx, pauseCx() + 1, cy, icon);
        } else {
            drawPauseIcon(ctx, pauseCx(), cy, icon);
        }
        boolean overSkip = inCircle(mouseX, mouseY, skipCx(), cy, 12);
        fillCircle(ctx, skipCx(), cy, 12, can && overSkip ? DIM_HOVER : DIM);
        drawSkipIcon(ctx, skipCx(), cy, can ? WHITE : DISABLED);

        // Громкость (у каждого игрока своя)
        float vol = YoutubePlayer.getVolume();
        ctx.drawTextWithShadow(textRenderer, Text.translatable("screen.serverradio.volume"), rx, volY() - 3, GRAY);
        ctx.fill(volX(), volY(), volX() + volW(), volY() + 4, DIM);
        ctx.fill(volX(), volY(), volX() + (int) (volW() * vol), volY() + 4, ACCENT);
        ctx.fill(volX() + (int) (volW() * vol) - 3, volY() - 3, volX() + (int) (volW() * vol) + 3, volY() + 7, WHITE);
        ctx.drawTextWithShadow(
            textRenderer,
            Text.literal(Math.round(vol * 100) + "%"),
            volX() + volW() + 8,
            volY() - 3,
            GRAY);

        if (ToolsState.missing()) {
            ctx.drawTextWithShadow(
                textRenderer,
                Text.literal(
                    textRenderer.trimToWidth(
                        Text.translatable("screen.serverradio.tools_warn")
                            .getString(),
                        150)),
                px + 8,
                py + ph - 16,
                0xFFFFAA33);
        }

        if (!can) {
            ctx.drawTextWithShadow(
                textRenderer,
                Text.literal(
                    textRenderer.trimToWidth(
                        Text.translatable("screen.serverradio.no_dj")
                            .getString(),
                        rw)),
                rx,
                py + ph - 16,
                0xFFFF7777);
        }
    }
}
