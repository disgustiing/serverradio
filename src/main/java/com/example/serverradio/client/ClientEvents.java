package com.example.serverradio.client;

import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;

/** Клиентские события: тик (горячие клавиши, задачи), рисование окошка справа, отключение от сервера. */
public class ClientEvents {

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        ClientTasks.runAll();
        MediaCache.tick(); // часовая чистка кэша треков

        Minecraft mc = Minecraft.getMinecraft();
        while (ClientKeys.OPEN.isPressed()) {
            if (mc.thePlayer != null && mc.currentScreen == null) {
                mc.displayGuiScreen(new RadioGui());
            }
        }
        while (ClientKeys.TOGGLE_HUD.isPressed()) {
            boolean on = !ClientPrefs.hudVisible();
            ClientPrefs.setHudVisible(on);
            if (mc.ingameGUI != null) {
                mc.ingameGUI.setRecordPlayingMessage(
                    GuiHelper.tr(on ? "screen.serverradio.hud_on" : "screen.serverradio.hud_off"));
            }
        }
        // Окно про yt-dlp/ffmpeg: ждём, пока закончится загрузка мира и закроются другие экраны
        if (ToolsState.promptPending && mc.thePlayer != null && mc.currentScreen == null) {
            ToolsState.promptPending = false;
            mc.displayGuiScreen(new ToolsGui(null));
        }
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post e) {
        if (e.type == RenderGameOverlayEvent.ElementType.ALL) {
            HudOverlay.render(e.resolution);
        }
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent e) {
        YoutubePlayer.stop();
        RadioState.clear();
        MediaCache.unprotectAll(); // никого не защищаем: через час чистка удалит лишнее
        ClientTasks.post(new Runnable() {

            @Override
            public void run() {
                CoverCache.clear();
            }
        });
    }
}
