package com.example.serverradio;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;

/**
 * Серверная часть радио — только координатор:
 * держит очередь и DJ-права, использует пакеты, чтобы всем сказать
 * «что играет и с какого серверного момента». Никакого звука: каждый клиент
 * качает трек своим yt-dlp и воспроизводит сам, синхронизируясь по серверному времени.
 * Включать треки, ставить на паузу и пропускать могут операторы и DJ.
 * Все публичные методы управления вызываются из серверного потока.
 */
public final class YoutubeRadio {

    // Берём только ID видео и сами строим ссылку: произвольные URL до yt-dlp не доходят
    private static final Pattern VIDEO_ID = Pattern
        .compile("(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:[^\\s]*&)?v=|shorts/|embed/|live/))([A-Za-z0-9_-]{11})");
    /** SoundCloud: обычные страницы треков и короткие ссылки on.soundcloud.com. */
    private static final Pattern SOUNDCLOUD_URL = Pattern
        .compile("(?:https?://)?(?:www\\.|m\\.)?(?:on\\.)?soundcloud\\.com/\\S+");

    /** Пауза между треками, чтобы клиенты успели доиграть хвост предыдущего. */
    private static final long GAP_MS = 2000;
    /** Запас на скачивание: новый трек стартует не сразу, а через столько секунд. */
    private static final long LEAD_MS = 3000;
    /** Если длина трека неизвестна, считаем его максимум таким (защита от зависшего трека). */
    private static final long UNKNOWN_DURATION_MS = 15 * 60 * 1000;
    /** Раз в столько периодически рассылаем позицию трека — клиенты подправляют дрейф часов. */
    private static final long SYNC_EVERY_MS = 10000;
    private static final int STATE_ITEMS = 20;

    /** Очередь ждущих треков. Трогаем только из серверного потока. */
    private static final ArrayDeque<Track> queue = new ArrayDeque<Track>();
    private static volatile Now now;
    /** Серверный поток: когда в последний раз рассылали состояние для синхронизации часов. */
    private static long lastSyncMs = System.currentTimeMillis();

    private static final class Track {

        final String id;
        /** Исходная ссылка (YouTube или SoundCloud) — клиенты качают именно её. */
        final String url;
        String title;
        String artist;
        long durationMs;
        final String by;
        /** URL обложки (для SoundCloud приходит метаданными; для YouTube строим по id). */
        volatile String cover = "";

        Track(String id, String url, String title, String artist, long durationMs, String by) {
            this.id = id;
            this.url = url;
            this.title = title;
            this.artist = artist;
            this.durationMs = durationMs;
            this.by = by;
        }

        /** Превью: у SoundCloud — из метаданных, у YouTube — прямая ссылка, 16:9, всегда существует. */
        String coverUrl() {
            if (!cover.isEmpty()) return cover;
            if (url.contains("soundcloud.")) return "";
            return "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg";
        }

        String display() {
            return artist.isEmpty() ? title : artist + " — " + title;
        }
    }

    private static final class Now {

        final Track track;
        /** Серверное время «нулевой секунды» трека (сдвигается при паузе). */
        long startMs;
        /** Сколько мс проиграно к моменту паузы; -1 = не на паузе. */
        long pausedAt = -1;

        Now(Track track, long startMs) {
            this.track = track;
            this.startMs = startMs;
        }

        boolean paused() {
            return pausedAt >= 0;
        }

        long elapsed() {
            return paused() ? pausedAt : System.currentTimeMillis() - startMs;
        }

        boolean alive() {
            if (paused()) return true;
            long d = track.durationMs > 0 ? track.durationMs : UNKNOWN_DURATION_MS;
            return elapsed() < d + GAP_MS;
        }
    }

    private YoutubeRadio() {}

    /**
     * ID трека: у YouTube — 11-символьный код видео, у SoundCloud — sc- + md5 от ссылки.
     * null, если это не ссылка на поддерживаемый сервис.
     */
    public static String extractId(String url) {
        if (url == null) return null;
        String trimmed = url.trim();
        Matcher m = VIDEO_ID.matcher(trimmed);
        if (m.find()) return m.group(1);
        if (SOUNDCLOUD_URL.matcher(trimmed)
            .matches()) {
            try {
                MessageDigest md = MessageDigest.getInstance("MD5");
                byte[] d = md.digest(trimmed.getBytes(StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder("sc-");
                for (byte b : d) sb.append(String.format("%02x", b));
                return sb.toString();
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static List<EntityPlayerMP> players() {
        return (List<EntityPlayerMP>) MinecraftServer.getServer()
            .getConfigurationManager().playerEntityList;
    }

    private static void say(EntityPlayerMP player, String msg) {
        player.addChatMessage(new ChatComponentText(msg));
    }

    /** Сообщение всем в чат + строка в логе сервера. */
    private static void announce(String msg) {
        for (EntityPlayerMP p : players()) {
            say(p, msg);
        }
        PutinRadio.LOGGER.info("[radio] {}", msg);
    }

    public static boolean isBlank(String s) {
        return s == null || s.trim()
            .isEmpty();
    }

    /** Права: оператор, DJ, либо единственный игрок в одиночном мире. */
    public static boolean canControl(EntityPlayerMP p) {
        MinecraftServer server = MinecraftServer.getServer();
        return p.canCommandSenderUseCommand(2, "") || DjList.contains(p.getUniqueID())
            || (server.isSinglePlayer() && server.getCurrentPlayerCount() <= 1);
    }

    /** Остановка сервера (в том числе выход из одиночного мира): сбрасываем всё состояние. */
    public static void shutdown() {
        queue.clear();
        now = null;
    }

    // ---------------- управление ----------------

    public static void request(EntityPlayerMP player, String url) {
        if (!canControl(player)) {
            say(
                player,
                "Включать треки могут только паханы. Попроси оператора: /paxan " + player.getCommandSenderName());
            return;
        }
        String id = extractId(url);
        if (id == null) {
            say(player, "Это не похоже на ссылку YouTube или SoundCloud.");
            return;
        }
        // Один и тот же трек можно ставить сколько угодно — ограничение на повторы убрано
        Now n = now;
        if (queue.size() >= RadioConfig.maxQueue) {
            say(player, "Очередь заполнена (максимум " + RadioConfig.maxQueue + ").");
            return;
        }
        Track t = new Track(id, url.trim(), "", "", 0, player.getCommandSenderName());
        if (n == null) {
            play(t);
        } else {
            queue.add(t);
            say(player, "Трек добавлен в очередь (метаданные подтянутся).");
            broadcastState();
        }
    }

    /** Метаданные от того, кто добавил трек: сохраняем в очереди/текущем треке. */
    public static void applyMeta(EntityPlayerMP sender, RadioNet.YtMeta m) {
        String who = sender.getCommandSenderName();
        Track t = null;
        Now n = now;
        if (n != null && n.track.id.equals(m.id) && n.track.by.equals(who)) t = n.track;
        if (t == null) {
            Track q = findQueued(m.id);
            if (q != null && q.by.equals(who)) t = q;
        }
        if (t == null) return; // не тот игрок или трек уже не существует
        boolean firstTitle = t.title.isEmpty();
        if (!isBlank(m.title)) t.title = m.title.length() > 100 ? m.title.substring(0, 100) : m.title;
        if (!isBlank(m.artist)) t.artist = m.artist.length() > 80 ? m.artist.substring(0, 80) : m.artist;
        if (m.durationMs > 0) t.durationMs = m.durationMs;
        if (!isBlank(m.cover)) t.cover = m.cover;
        if (firstTitle && !t.title.isEmpty()) { // второй раз не спамим: название только что узнали
            if (n != null && n.track == t) {
                announce("♪ Прокладываем имя: " + t.display());
            } else {
                announce("➕ В очередь №" + (indexOf(t) + 1) + ": " + t.display());
            }
        }
        broadcastState();
    }

    private static Track findQueued(String id) {
        for (Track t : queue) {
            if (t.id.equals(id)) return t;
        }
        return null;
    }

    private static int indexOf(Track needle) {
        int i = 0;
        for (Track t : queue) {
            if (t == needle) return i;
            i++;
        }
        return -1;
    }

    private static void play(Track t) {
        // Даём всем запас на скачивание: позиция 0 настанет через LEAD_MS
        Now n = new Now(t, System.currentTimeMillis() + LEAD_MS);
        now = n;
        String shown = t.title.isEmpty() ? t.url : t.display();
        announce("♪ Сейчас играет: " + shown + " (включил " + t.by + ")");
        sendStartAll(n);
        broadcastState();
    }

    /** Следующий трек из очереди или тишина. */
    private static void next() {
        Track t = queue.poll();
        if (t != null) {
            play(t);
            return;
        }
        now = null;
        sendStopAll();
        broadcastState();
    }

    public static void skip(EntityPlayerMP player) {
        if (!canControl(player)) {
            say(player, "Пропускать треки могут только паханы.");
            return;
        }
        Now n = now;
        if (n == null) {
            say(player, "Сейчас ничего не играет.");
            return;
        }
        announce("⏭ " + player.getCommandSenderName() + " пропустил: " + n.track.display());
        next();
    }

    /** Пауза для всех игроков; повторное нажатие продолжает с того же места. */
    public static void togglePause(EntityPlayerMP player) {
        if (!canControl(player)) {
            say(player, "Ставить радио на паузу могут только паханы.");
            return;
        }
        Now n = now;
        if (n == null) {
            say(player, "Сейчас ничего не играет.");
            return;
        }
        String who = player.getCommandSenderName();
        if (!n.paused()) {
            n.pausedAt = Math.max(0, System.currentTimeMillis() - n.startMs);
            if (n.pausedAt > n.track.durationMs && n.track.durationMs > 0) n.pausedAt = n.track.durationMs;
            sendStopAll(); // клиенты замолкают, позицию помнит сервер
            broadcastState();
            announce("⏸ " + who + " поставил радио на паузу");
        } else {
            // «Нулевая секунда» сдвигается так, чтобы все продолжили с места паузы
            n.startMs = System.currentTimeMillis() - n.pausedAt;
            n.pausedAt = -1;
            sendStartAll(n); // все стартуют заново с места паузы
            broadcastState();
            announce("▶ " + who + " продолжил воспроизведение");
        }
    }

    /** Очищает очередь, текущий трек играет дальше. */
    public static void clearQueue(EntityPlayerMP player) {
        if (!canControl(player)) {
            say(player, "Очищать очередь могут только паханы.");
            return;
        }
        if (queue.isEmpty()) {
            say(player, "Очередь и так пуста.");
            return;
        }
        int count = queue.size();
        queue.clear();
        broadcastState();
        announce("🗑 " + player.getCommandSenderName() + " очистил очередь (" + count + ")");
    }

    /** Каждый тик сервера: переключает трек, когда текущий доиграл (на паузе — ждёт). */
    public static void tick() {
        Now n = now;
        if (n != null && !n.alive()) {
            next();
        }
        // Периодическая рассылка позиции, чтобы клиенты корректировали дрейф часов
        long t = System.currentTimeMillis();
        if (n != null && t - lastSyncMs >= SYNC_EVERY_MS) {
            lastSyncMs = t;
            broadcastState();
        }
    }

    public static void onJoin(EntityPlayerMP player) {
        Now n = now;
        if (n != null && !n.paused() && n.alive()) {
            sendStart(player, n);
        }
        sendState(player);
    }

    /** Обновить состояние у игрока (например, после /paxan или /lox) и, если он онлайн, написать ему. */
    public static void refresh(UUID uuid, String message) {
        for (EntityPlayerMP p : players()) {
            if (p.getUniqueID()
                .equals(uuid)) {
                sendState(p);
                if (message != null) say(p, message);
            }
        }
    }

    // ---------------- пакеты ----------------

    private static void sendStart(EntityPlayerMP p, Now n) {
        RadioNet.CHANNEL.sendTo(new RadioNet.YtStart(n.track.id, n.track.url, n.track.durationMs, n.startMs), p);
    }

    private static void sendStartAll(Now n) {
        for (EntityPlayerMP p : players()) {
            sendStart(p, n);
        }
    }

    private static void sendStopAll() {
        for (EntityPlayerMP p : players()) {
            RadioNet.CHANNEL.sendTo(new RadioNet.YtStop(), p);
        }
    }

    private static void sendState(EntityPlayerMP p) {
        Now n = now;
        RadioNet.YtState m = new RadioNet.YtState();
        m.canControl = canControl(p);
        m.paused = n != null && n.paused();
        if (n != null) {
            m.nowTitle = n.track.title;
            m.nowBy = n.track.by;
            m.nowArtist = n.track.artist;
            m.nowCover = n.track.coverUrl();
            m.elapsed = n.elapsed();
            m.duration = n.track.durationMs;
        }
        m.total = queue.size();
        int i = 0;
        for (Track t : queue) {
            if (i++ >= STATE_ITEMS) break;
            m.items.add(new String[] { t.id, t.title, t.by, t.artist, t.coverUrl(), t.url });
        }
        RadioNet.CHANNEL.sendTo(m, p);
    }

    private static void broadcastState() {
        for (EntityPlayerMP p : players()) {
            sendState(p);
        }
    }

    // ---------------- помощники (используются и клиентом) ----------------

    /** Заглушка для вывода процесса (в Java 8 нет Redirect.DISCARD). */
    public static ProcessBuilder.Redirect devNull() {
        boolean win = System.getProperty("os.name", "")
            .toLowerCase()
            .contains("win");
        return ProcessBuilder.Redirect.to(new File(win ? "NUL" : "/dev/null"));
    }

    /**
     * Название от yt-dlp может прийти в кодировке консоли, а не UTF-8.
     * Сначала пробуем строгий UTF-8, при неудаче — кодировку системы.
     */
    public static String decodeText(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString();
        } catch (CharacterCodingException e) {
            Charset fallback = Charset.defaultCharset();
            return new String(bytes, fallback);
        }
    }
}
