package com.example.serverradio;

import java.util.List;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;

import com.mojang.authlib.GameProfile;

/** /paxan [игрок] — выдать права пахана (без ника — список). Только для операторов. */
public class CommandPaxan extends CommandBase {

    @Override
    public String getCommandName() {
        return "paxan";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/paxan [игрок]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    /** Ищет игрока: сначала среди онлайн, потом в кэше профилей сервера. */
    static GameProfile resolve(String name) {
        MinecraftServer server = MinecraftServer.getServer();
        for (Object o : server.getConfigurationManager().playerEntityList) {
            EntityPlayerMP p = (EntityPlayerMP) o;
            if (p.getCommandSenderName()
                .equalsIgnoreCase(name)) {
                return p.getGameProfile();
            }
        }
        return server.func_152358_ax()
            .func_152655_a(name);
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            List<String> names = DjList.names();
            sender.addChatMessage(
                new ChatComponentText(
                    names.isEmpty() ? "Паханы радио: список пуст (операторы и так могут всё)"
                        : "Паханы радио: " + join(names)));
            return;
        }
        GameProfile profile = resolve(args[0]);
        if (profile == null) {
            sender.addChatMessage(new ChatComponentText("Игрок не найден: " + args[0]));
            return;
        }
        if (DjList.add(profile)) {
            sender.addChatMessage(new ChatComponentText(profile.getName() + " теперь пахан"));
            YoutubeRadio.refresh(profile.getId(), "Ты теперь пахан: можешь включать треки радио.");
        } else {
            sender.addChatMessage(new ChatComponentText(profile.getName() + " уже пахан"));
        }
    }

    static String join(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(s);
        }
        return sb.toString();
    }

    @Override
    @SuppressWarnings("rawtypes")
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        return args.length == 1 ? getListOfStringsMatchingLastWord(
            args,
            MinecraftServer.getServer()
                .getAllUsernames())
            : null;
    }
}
