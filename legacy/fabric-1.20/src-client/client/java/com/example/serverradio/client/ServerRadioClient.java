package com.example.serverradio.client;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;

import org.lwjgl.glfw.GLFW;

import com.example.serverradio.ServerRadio;

public class ServerRadioClient implements ClientModInitializer {

    private static KeyBinding openRadioKey;
    private static KeyBinding toggleHudKey;

    /** Адрес радио-сервера: тот, что задан в publicHost, иначе тот, к которому игрок подключился. */
    private static String baseUrl(MinecraftClient client, String host, int port) {
        String h = host;
        if (h.isEmpty()) {
            ServerInfo info = client.getCurrentServerEntry();
            h = info != null ? ServerAddress.parse(info.address)
                .getAddress() : "127.0.0.1";
        }
        if (h.contains(":")) h = "[" + h + "]"; // IPv6
        return "http://" + h + ":" + port;
    }

    /** Нажата ли клавиша открытия радио (учитывает переназначение). */
    public static boolean isOpenKey(int keyCode, int scanCode) {
        return openRadioKey != null && openRadioKey.matchesKey(keyCode, scanCode);
    }

    @Override
    public void onInitializeClient() {
        YoutubePlayer.setVolume(ClientPrefs.volume()); // громкость, сохранённая в прошлый раз
        openRadioKey = KeyBindingHelper.registerKeyBinding(
            new KeyBinding(
                "key.serverradio.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_INSERT,
                "category.serverradio"));
        // Показать / скрыть маленькое окошко с текущим треком (по умолчанию Home)
        toggleHudKey = KeyBindingHelper.registerKeyBinding(
            new KeyBinding(
                "key.serverradio.toggle_hud",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_HOME,
                "category.serverradio"));
        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> HudOverlay.render(drawContext));
        ServerRadio.openScreenHook = () -> MinecraftClient.getInstance()
            .setScreen(new RadioScreen());
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openRadioKey.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    client.setScreen(new RadioScreen());
                }
            }
            while (toggleHudKey.wasPressed()) {
                boolean on = !ClientPrefs.hudVisible();
                ClientPrefs.setHudVisible(on);
                client.inGameHud.setOverlayMessage(
                    Text.translatable(on ? "screen.serverradio.hud_on" : "screen.serverradio.hud_off"),
                    false);
            }
            // Окно про yt-dlp/ffmpeg: ждём, пока закончится загрузка мира и закроются другие экраны
            if (ToolsState.promptPending && client.player != null && client.currentScreen == null) {
                ToolsState.promptPending = false;
                client.setScreen(new ToolsScreen(null));
            }
        });

        // Включить трек (или продолжить после паузы) с нужной секунды
        ClientPlayNetworking.registerGlobalReceiver(ServerRadio.YT_STREAM, (client, handler, buf, sender) -> {
            buf.readString(32); // id видео (клиенту не нужен)
            String title = buf.readString(256);
            String host = buf.readString(255);
            int port = buf.readInt();
            String path = buf.readString(100);
            long offset = buf.readLong();
            client.execute(() -> YoutubePlayer.onStream(title, baseUrl(client, host, port) + path, offset));
        });

        // Состояние радио: что играет, пауза, очередь, права DJ
        ClientPlayNetworking.registerGlobalReceiver(ServerRadio.YT_STATE, (client, handler, buf, sender) -> {
            boolean can = buf.readBoolean();
            boolean paused = buf.readBoolean();
            String host = buf.readString(255);
            int port = buf.readInt();
            String nowTitle = buf.readString(256);
            String nowBy = buf.readString(64);
            String nowArtist = buf.readString(128);
            String nowCover = buf.readString(100);
            long elapsed = buf.readLong();
            long duration = buf.readLong();
            int total = buf.readVarInt();
            int count = Math.min(buf.readVarInt(), 50);
            List<String[]> raw = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                raw.add(
                    new String[] { buf.readString(256), buf.readString(64), buf.readString(128), buf.readString(100) });
            }
            client.execute(() -> {
                String base = baseUrl(client, host, port);
                List<RadioState.Item> items = new ArrayList<>();
                for (String[] r : raw) {
                    items.add(new RadioState.Item(r[0], r[1], r[2], r[3].isEmpty() ? "" : base + r[3]));
                }
                RadioState.canControl = can;
                RadioState.paused = paused;
                RadioState.nowTitle = nowTitle;
                RadioState.nowBy = nowBy;
                RadioState.nowArtist = nowArtist;
                RadioState.nowCoverUrl = nowCover.isEmpty() ? "" : base + nowCover;
                RadioState.nowElapsedMs = elapsed;
                RadioState.nowDurationMs = duration;
                RadioState.stateTimeMs = System.currentTimeMillis();
                RadioState.queue = items;
                RadioState.queueTotal = total;
            });
        });

        // Статус yt-dlp и ffmpeg на сервере
        ClientPlayNetworking.registerGlobalReceiver(ServerRadio.TOOLS_STATUS, (client, handler, buf, sender) -> {
            boolean checked = buf.readBoolean();
            boolean ytdlpOk = buf.readBoolean();
            boolean ffmpegOk = buf.readBoolean();
            boolean installing = buf.readBoolean();
            boolean canInstall = buf.readBoolean();
            String message = buf.readString(300);
            client.execute(() -> {
                ToolsState.checked = checked;
                ToolsState.ytdlpOk = ytdlpOk;
                ToolsState.ffmpegOk = ffmpegOk;
                ToolsState.installing = installing;
                ToolsState.canInstall = canInstall;
                ToolsState.message = message;
                if (ToolsState.missing() && !ToolsState.promptedThisSession && !ClientPrefs.hideToolsPrompt()) {
                    ToolsState.promptedThisSession = true;
                    ToolsState.promptPending = true;
                }
            });
        });

        // Замолчать (пауза, пропуск последнего трека)
        ClientPlayNetworking.registerGlobalReceiver(
            ServerRadio.YT_STOP,
            (client, handler, buf, sender) -> client.execute(YoutubePlayer::stop));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            YoutubePlayer.stop();
            RadioState.clear();
            ToolsState.clear();
            client.execute(CoverCache::clear);
        });
    }
}
