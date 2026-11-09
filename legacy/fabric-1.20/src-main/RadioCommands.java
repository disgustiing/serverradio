package com.example.serverradio;

import java.util.Collection;
import java.util.List;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.argument.GameProfileArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

import com.mojang.authlib.GameProfile;

/** /paxan <игрок> — выдать права DJ, /lox <игрок> — забрать. Только для операторов. */
public final class RadioCommands {

    private RadioCommands() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(
                CommandManager.literal("paxan")
                    .requires(src -> src.hasPermissionLevel(2))
                    .executes(ctx -> list(ctx.getSource()))
                    .then(
                        CommandManager.argument("player", GameProfileArgumentType.gameProfile())
                            .executes(
                                ctx -> add(
                                    ctx.getSource(),
                                    GameProfileArgumentType.getProfileArgument(ctx, "player")))));

            dispatcher.register(
                CommandManager.literal("lox")
                    .requires(src -> src.hasPermissionLevel(2))
                    .then(
                        CommandManager.argument("player", GameProfileArgumentType.gameProfile())
                            .executes(
                                ctx -> remove(
                                    ctx.getSource(),
                                    GameProfileArgumentType.getProfileArgument(ctx, "player")))));
        });
    }

    private static int add(ServerCommandSource src, Collection<GameProfile> profiles) {
        int changed = 0;
        for (GameProfile p : profiles) {
            if (DjList.add(p)) {
                changed++;
                src.sendFeedback(() -> Text.literal(p.getName() + " теперь пахан"), true);
                YoutubeRadio.refresh(src.getServer(), p.getId(), "Ты теперь пахан: можно включать треки.");
            } else {
                src.sendFeedback(() -> Text.literal(p.getName() + " уже пахан"), false);
            }
        }
        return changed;
    }

    private static int remove(ServerCommandSource src, Collection<GameProfile> profiles) {
        int changed = 0;
        for (GameProfile p : profiles) {
            if (DjList.remove(p)) {
                changed++;
                src.sendFeedback(() -> Text.literal(p.getName() + " теперь опущенный"), true);
                YoutubeRadio.refresh(src.getServer(), p.getId(), "Ты теперь вафля");
            } else {
                src.sendFeedback(() -> Text.literal(p.getName() + " не был паханом"), false);
            }
        }
        return changed;
    }

    private static int list(ServerCommandSource src) {
        List<String> names = DjList.names();
        String text = names.isEmpty() ? "паханы: список пуст (операторы могут включать треки всегда)"
            : "паханы: " + String.join(", ", names);
        src.sendFeedback(() -> Text.literal(text), false);
        return names.size();
    }
}
