package com.example.serverradio;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ServerRadio implements ModInitializer {

    public static final String MOD_ID = "serverradio";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** C2S: String ссылка на YouTube (добавить в очередь) */
    public static final Identifier YT_REQUEST = id("yt_request");
    /** C2S: пусто (пауза / продолжить) */
    public static final Identifier PAUSE_REQUEST = id("pause_request");
    /** C2S: пусто (очистить очередь, текущий трек не трогать) */
    public static final Identifier CLEAR_REQUEST = id("clear_request");
    /** C2S: пусто (пропустить текущий трек) */
    public static final Identifier SKIP_REQUEST = id("skip_request");
    /** S2C: String id, String title, String host, int port, String path, long смещение в мс */
    public static final Identifier YT_STREAM = id("yt_stream");
    /** S2C: пусто */
    public static final Identifier YT_STOP = id("yt_stop");
    /**
     * S2C: boolean canControl, boolean paused, String host, int port, String nowTitle, String nowBy, String nowArtist,
     * String nowCover, long elapsedMs, long durationMs,
     * varint всего в очереди, varint n, n x (String title, String by, String artist, String cover)
     */
    public static final Identifier YT_STATE = id("yt_state");
    /** S2C: boolean checked, ytdlpOk, ffmpegOk, installing, canInstall, String message */
    public static final Identifier TOOLS_STATUS = id("tools_status");
    /** C2S: пусто (установить yt-dlp и ffmpeg на сервере; только операторы / хозяин одиночного мира) */
    public static final Identifier TOOLS_INSTALL = id("tools_install");

    public static final Block RADIO_BLOCK = new RadioBlock(Block.Settings.copy(Blocks.JUKEBOX));
    public static final BlockItem RADIO_ITEM = new BlockItem(RADIO_BLOCK, new FabricItemSettings());

    /** Хук, который клиент подменяет на открытие GUI */
    public static Runnable openScreenHook = () -> {};

    private static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        RadioConfig.load();
        DjList.load();

        Identifier blockId = id("radio");
        Registry.register(Registries.BLOCK, blockId, RADIO_BLOCK);
        Registry.register(Registries.ITEM, blockId, RADIO_ITEM);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.FUNCTIONAL)
            .register(entries -> entries.add(RADIO_ITEM));

        RadioCommands.register();

        // Добавить трек в очередь (права проверяются внутри)
        ServerPlayNetworking.registerGlobalReceiver(YT_REQUEST, (server, player, handler, buf, responseSender) -> {
            String url = buf.readString(200);
            server.execute(() -> YoutubeRadio.request(server, player, url));
        });

        // Кнопка «Пауза / Продолжить»
        ServerPlayNetworking.registerGlobalReceiver(
            PAUSE_REQUEST,
            (server, player, handler, buf, responseSender) -> server
                .execute(() -> YoutubeRadio.togglePause(server, player)));

        // Кнопка «Очистить» (очередь)
        ServerPlayNetworking.registerGlobalReceiver(
            CLEAR_REQUEST,
            (server, player, handler, buf, responseSender) -> server
                .execute(() -> YoutubeRadio.clearQueue(server, player)));

        // Кнопка «Пропустить»
        ServerPlayNetworking.registerGlobalReceiver(
            SKIP_REQUEST,
            (server, player, handler, buf, responseSender) -> server.execute(() -> YoutubeRadio.skip(server, player)));

        // Запрос на установку yt-dlp и ffmpeg
        ServerPlayNetworking.registerGlobalReceiver(
            TOOLS_INSTALL,
            (server, player, handler, buf, responseSender) -> server.execute(() -> RadioTools.install(server, player)));

        // HTTP-сервер раздачи треков (порт из конфига, по умолчанию 1488) и проверка yt-dlp/ffmpeg
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            YoutubeRadio.startHttp();
            RadioTools.check(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            YoutubeRadio.shutdown();
            RadioTools.reset();
        });

        // Автопереключение на следующий трек
        ServerTickEvents.END_SERVER_TICK.register(YoutubeRadio::tick);

        // Новому игроку включаем то, что сейчас играет, и отправляем состояние очереди
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            YoutubeRadio.onJoin(server, handler.player);
            RadioTools.onJoin(server, handler.player);
        });
    }
}
