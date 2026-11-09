package com.example.serverradio;

import net.minecraft.block.Block;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** Putin Radio для Minecraft 1.7.10 (Forge). Серверная часть — координатор очереди, клиентская качает и играет звук. */
@Mod(modid = PutinRadio.MODID, name = "Putin Radio", version = "1.0.0", acceptedMinecraftVersions = "[1.7.10]")
public class PutinRadio {

    public static final String MODID = "serverradio";
    public static final Logger LOGGER = LogManager.getLogger(MODID);

    @SidedProxy(
        clientSide = "com.example.serverradio.client.ClientProxy",
        serverSide = "com.example.serverradio.CommonProxy")
    public static CommonProxy proxy;

    public static Block radioBlock;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        RadioConfig.load(event.getModConfigurationDirectory());
        DjList.load();

        radioBlock = new RadioBlock();
        GameRegistry.registerBlock(radioBlock, "radio");

        RadioNet.register();
        FMLCommonHandler.instance()
            .bus()
            .register(new ServerEvents());
        proxy.preInit();
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new CommandPaxan());
        event.registerServerCommand(new CommandLox());
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {}

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        YoutubeRadio.shutdown();
    }
}
