package com.example.serverradio;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;

/**
 * Все пакеты мода.
 * Сервер только координирует: сообщает «что и с какого момента играет», весь звук каждый клиент
 * качает и воспроизводит сам. C2S — клиент серверу, S2C — сервер клиенту.
 */
public final class RadioNet {

    public static SimpleNetworkWrapper CHANNEL;

    public static final byte PAUSE = 1;
    public static final byte SKIP = 2;
    public static final byte CLEAR = 3;

    private RadioNet() {}

    public static void register() {
        CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(PutinRadio.MODID);
        CHANNEL.registerMessage(YtRequestHandler.class, YtRequest.class, 0, Side.SERVER);
        CHANNEL.registerMessage(SimpleHandler.class, Simple.class, 1, Side.SERVER);
        CHANNEL.registerMessage(StartHandler.class, YtStart.class, 2, Side.CLIENT);
        CHANNEL.registerMessage(StopHandler.class, YtStop.class, 3, Side.CLIENT);
        CHANNEL.registerMessage(StateHandler.class, YtState.class, 4, Side.CLIENT);
        CHANNEL.registerMessage(MetaHandler.class, YtMeta.class, 5, Side.SERVER);
    }

    // ---------------- C2S ----------------

    /** Ссылка на YouTube или SoundCloud (добавить в очередь). Метаданные прилетят позже пакетом YtMeta. */
    public static class YtRequest implements IMessage {

        public String url = "";

        public YtRequest() {}

        public YtRequest(String url) {
            this.url = url;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            url = ByteBufUtils.readUTF8String(buf);
        }

        @Override
        public void toBytes(ByteBuf buf) {
            ByteBufUtils.writeUTF8String(buf, url);
        }
    }

    public static class YtRequestHandler implements IMessageHandler<YtRequest, IMessage> {

        @Override
        public IMessage onMessage(final YtRequest msg, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            final String url = msg.url.length() > 200 ? msg.url.substring(0, 200) : msg.url;
            ServerTasks.post(new Runnable() {

                @Override
                public void run() {
                    YoutubeRadio.request(player, url);
                }
            });
            return null;
        }
    }

    /** Метаданные трека, добытые клиентом своим yt-dlp (название, исполнитель, длина, обложка). */
    public static class YtMeta implements IMessage {

        public String id = "";
        public String title = "";
        public String artist = "";
        public String cover = "";
        public long durationMs;

        public YtMeta() {}

        public YtMeta(String id, String title, String artist, String cover, long durationMs) {
            this.id = id;
            this.title = title;
            this.artist = artist;
            this.cover = cover == null ? "" : cover;
            this.durationMs = durationMs;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            id = ByteBufUtils.readUTF8String(buf);
            title = ByteBufUtils.readUTF8String(buf);
            artist = ByteBufUtils.readUTF8String(buf);
            cover = ByteBufUtils.readUTF8String(buf);
            durationMs = buf.readLong();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            ByteBufUtils.writeUTF8String(buf, id);
            ByteBufUtils.writeUTF8String(buf, title);
            ByteBufUtils.writeUTF8String(buf, artist);
            ByteBufUtils.writeUTF8String(buf, cover);
            buf.writeLong(durationMs);
        }
    }

    public static class MetaHandler implements IMessageHandler<YtMeta, IMessage> {

        @Override
        public IMessage onMessage(final YtMeta msg, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            ServerTasks.post(new Runnable() {

                @Override
                public void run() {
                    YoutubeRadio.applyMeta(player, msg);
                }
            });
            return null;
        }
    }

    /** Простая команда без данных: пауза, пропуск, очистка очереди. */
    public static class Simple implements IMessage {

        public byte kind;

        public Simple() {}

        public Simple(byte kind) {
            this.kind = kind;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            kind = buf.readByte();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeByte(kind);
        }
    }

    public static class SimpleHandler implements IMessageHandler<Simple, IMessage> {

        @Override
        public IMessage onMessage(final Simple msg, MessageContext ctx) {
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            ServerTasks.post(new Runnable() {

                @Override
                public void run() {
                    switch (msg.kind) {
                        case PAUSE:
                            YoutubeRadio.togglePause(player);
                            break;
                        case SKIP:
                            YoutubeRadio.skip(player);
                            break;
                        case CLEAR:
                            YoutubeRadio.clearQueue(player);
                            break;
                        default:
                            break;
                    }
                }
            });
            return null;
        }
    }

    // ---------------- S2C ----------------

    /**
     * Начать играть трек: позиция 0 трека наступит в серверное время zeroWallMs.
     * Клиенты качают файл каждый своим yt-dlp, ждут zeroWall и стартуют (опоздавшие — с перескоком).
     */
    public static class YtStart implements IMessage {

        public String id = "";
        /** Ссылка на источник (YouTube или SoundCloud) — клиент качает именно её. */
        public String url = "";
        public long durationMs;
        /** Серверное System.currentTimeMillis, в которое позиция трека равна 0. */
        public long zeroWallMs;

        public YtStart() {}

        public YtStart(String id, String url, long durationMs, long zeroWallMs) {
            this.id = id;
            this.url = url == null ? "" : url;
            this.durationMs = durationMs;
            this.zeroWallMs = zeroWallMs;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            id = ByteBufUtils.readUTF8String(buf);
            url = ByteBufUtils.readUTF8String(buf);
            durationMs = buf.readLong();
            zeroWallMs = buf.readLong();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            ByteBufUtils.writeUTF8String(buf, id);
            ByteBufUtils.writeUTF8String(buf, url);
            buf.writeLong(durationMs);
            buf.writeLong(zeroWallMs);
        }
    }

    public static class StartHandler implements IMessageHandler<YtStart, IMessage> {

        @Override
        public IMessage onMessage(YtStart msg, MessageContext ctx) {
            PutinRadio.proxy.onStart(msg);
            return null;
        }
    }

    /** Замолчать (пауза, пропуск последнего трека). */
    public static class YtStop implements IMessage {

        public YtStop() {}

        @Override
        public void fromBytes(ByteBuf buf) {}

        @Override
        public void toBytes(ByteBuf buf) {}
    }

    public static class StopHandler implements IMessageHandler<YtStop, IMessage> {

        @Override
        public IMessage onMessage(YtStop msg, MessageContext ctx) {
            PutinRadio.proxy.onStop();
            return null;
        }
    }

    /** Состояние радио: что играет, пауза, очередь и права игрока. elapsed — авторитетная позиция сервера. */
    public static class YtState implements IMessage {

        public boolean canControl;
        public boolean paused;
        public String nowTitle = "";
        public String nowBy = "";
        public String nowArtist = "";
        public String nowCover = "";
        public long elapsed;
        public long duration;
        public int total;
        /** Элементы очереди: {id, название, кто добавил, исполнитель, обложка, ссылка}. */
        public List<String[]> items = new ArrayList<String[]>();

        public YtState() {}

        @Override
        public void fromBytes(ByteBuf buf) {
            canControl = buf.readBoolean();
            paused = buf.readBoolean();
            nowTitle = ByteBufUtils.readUTF8String(buf);
            nowBy = ByteBufUtils.readUTF8String(buf);
            nowArtist = ByteBufUtils.readUTF8String(buf);
            nowCover = ByteBufUtils.readUTF8String(buf);
            elapsed = buf.readLong();
            duration = buf.readLong();
            total = buf.readInt();
            int count = Math.min(buf.readInt(), 50);
            items = new ArrayList<String[]>();
            for (int i = 0; i < count; i++) {
                items.add(
                    new String[] { ByteBufUtils.readUTF8String(buf), ByteBufUtils.readUTF8String(buf),
                        ByteBufUtils.readUTF8String(buf), ByteBufUtils.readUTF8String(buf),
                        ByteBufUtils.readUTF8String(buf), ByteBufUtils.readUTF8String(buf) });
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeBoolean(canControl);
            buf.writeBoolean(paused);
            ByteBufUtils.writeUTF8String(buf, nowTitle);
            ByteBufUtils.writeUTF8String(buf, nowBy);
            ByteBufUtils.writeUTF8String(buf, nowArtist);
            ByteBufUtils.writeUTF8String(buf, nowCover);
            buf.writeLong(elapsed);
            buf.writeLong(duration);
            buf.writeInt(total);
            buf.writeInt(items.size());
            for (String[] it : items) {
                ByteBufUtils.writeUTF8String(buf, it[0]);
                ByteBufUtils.writeUTF8String(buf, it[1]);
                ByteBufUtils.writeUTF8String(buf, it[2]);
                ByteBufUtils.writeUTF8String(buf, it[3]);
                ByteBufUtils.writeUTF8String(buf, it[4]);
                ByteBufUtils.writeUTF8String(buf, it[5]);
            }
        }
    }

    public static class StateHandler implements IMessageHandler<YtState, IMessage> {

        @Override
        public IMessage onMessage(YtState msg, MessageContext ctx) {
            PutinRadio.proxy.onState(msg);
            return null;
        }
    }
}
