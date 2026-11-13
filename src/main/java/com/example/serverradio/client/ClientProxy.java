package com.example.serverradio.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraftforge.common.MinecraftForge;

import com.example.serverradio.CommonProxy;
import com.example.serverradio.RadioNet;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;

public class ClientProxy extends CommonProxy {

    @Override
    public void preInit() {
        ClientRegistry.registerKeyBinding(ClientKeys.OPEN);
        ClientRegistry.registerKeyBinding(ClientKeys.TOGGLE_HUD);

        ClientEvents events = new ClientEvents();
        FMLCommonHandler.instance()
            .bus()
            .register(events); // тики и отключение (шина FML)
        MinecraftForge.EVENT_BUS.register(events); // рисование поверх интерфейса (шина Forge)

        YoutubePlayer.setVolume(ClientPrefs.volume()); // громкость, сохранённая в прошлый раз
        ToolInstaller.checkAsync(); // в фоне проверяем свои yt-dlp/ffmpeg

        // Полная чистка кэша при закрытии игры (не при выходе в меню и не при дисконнекте):
        // сработает только когда процесс Minecraft завершается сам (кнопка «Выйти», краш).
        Runtime.getRuntime()
            .addShutdownHook(new Thread(new Runnable() {

                @Override
                public void run() {
                    try {
                        File cache = new File(Minecraft.getMinecraft().mcDataDir, "serverradio/cache");
                        MediaCache.wipeAll(cache);
                    } catch (Exception ignored) {
                        // игра закрывается — что не удалилось, подберёт часовая чистка
                    }
                }
            }, "serverradio-cache-wipe"));
    }

    @Override
    public void openRadioGui() {
        Minecraft.getMinecraft()
            .displayGuiScreen(new RadioGui());
    }

    @Override
    public void onStart(final RadioNet.YtStart m) {
        ClientTasks.post(new Runnable() {

            @Override
            public void run() {
                YoutubePlayer.onStart(m.id, m.url, m.zeroWallMs);
            }
        });
    }

    @Override
    public void onStop() {
        ClientTasks.post(new Runnable() {

            @Override
            public void run() {
                YoutubePlayer.stop();
            }
        });
    }

    @Override
    public void onState(final RadioNet.YtState m) {
        ClientTasks.post(new Runnable() {

            @Override
            public void run() {
                List<RadioState.Item> items = new ArrayList<RadioState.Item>();
                for (String[] r : m.items) {
                    items.add(new RadioState.Item(r[0], r[1], r[2], r[3], r[4], r[5]));
                }
                RadioState.canControl = m.canControl;
                RadioState.paused = m.paused;
                RadioState.nowTitle = m.nowTitle;
                RadioState.nowBy = m.nowBy;
                RadioState.nowArtist = m.nowArtist;
                RadioState.nowCoverUrl = m.nowCover;
                RadioState.nowElapsedMs = Math.max(0, m.elapsed);
                RadioState.nowDurationMs = m.duration;
                RadioState.stateTimeMs = System.currentTimeMillis();
                RadioState.queue = items;
                RadioState.queueTotal = m.total;

                if (!m.paused && !m.nowTitle.isEmpty()) {
                    // Проверяем дрейф по авторитетной позиции сервера
                    YoutubePlayer.correct(m.elapsed, System.currentTimeMillis());
                }
                // Следующий трек качаем заранее, чтобы успеть к его старту
                if (!m.paused && !items.isEmpty()) {
                    RadioState.Item next = items.get(0);
                    ClientDownloader.preheat(next.id, next.url);
                }
            }
        });
    }
}
