package com.example.serverradio;

import java.util.List;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;

import com.mojang.authlib.GameProfile;

/** /lox <игрок> — опустить (забрать права пахана). Только для операторов. */
public class CommandLox extends CommandBase {

    @Override
    public String getCommandName() {
        return "lox";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/lox <игрок>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.addChatMessage(new ChatComponentText("Использование: /lox <игрок>"));
            return;
        }
        GameProfile profile = CommandPaxan.resolve(args[0]);
        if (profile == null) {
            sender.addChatMessage(new ChatComponentText("Игрок не найден: " + args[0]));
            return;
        }
        if (DjList.remove(profile)) {
            sender.addChatMessage(new ChatComponentText(profile.getName() + " теперь опущенный"));
            YoutubeRadio.refresh(profile.getId(), "Тебя опустили: права пахана забрали.");
        } else {
            sender.addChatMessage(new ChatComponentText(profile.getName() + " не был паханом"));
        }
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
