package com.jerinex.pvpai.command;

import com.jerinex.pvpai.bot.BotDifficulty;
import com.jerinex.pvpai.bot.BotManager;
import com.jerinex.pvpai.bot.BotState;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class BotCommand {
    private BotCommand() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("bot")
                .executes(context -> help(context.getSource().getPlayerOrException()))
                .then(Commands.literal("help")
                    .executes(context -> help(context.getSource().getPlayerOrException())))
                .then(Commands.literal("spawn").then(Commands.argument("name", StringArgumentType.word())
                    .executes(context -> {
                        ServerPlayer player = context.getSource().getPlayerOrException();
                        String name = StringArgumentType.getString(context, "name");
                        try {
                            BotState state = BotManager.spawn(player, name);
                            context.getSource().sendSuccess(
                                () -> Component.literal("Spawned bot " + state.entity().getBotName()), false);
                            return 1;
                        } catch (IllegalArgumentException exception) {
                            context.getSource().sendFailure(Component.literal(exception.getMessage()));
                            return 0;
                        }
                    })))
                .then(Commands.literal("remove").then(Commands.argument("name", StringArgumentType.word())
                    .executes(context -> {
                        String name = StringArgumentType.getString(context, "name");
                        boolean removed = BotManager.remove(name);
                        if (removed) context.getSource().sendSuccess(() -> Component.literal("Removed " + name), false);
                        else context.getSource().sendFailure(Component.literal("No bot named " + name));
                        return removed ? 1 : 0;
                    })))
                .then(Commands.literal("removeall").executes(context -> {
                    int count = BotManager.removeAll();
                    context.getSource().sendSuccess(() -> Component.literal("Removed " + count + " bot(s)."), false);
                    return count;
                }))
                .then(Commands.literal("list").executes(context -> {
                    var bots = BotManager.all();
                    String names = bots.isEmpty() ? "No active bots."
                        : "Active bots: " + String.join(", ", bots.stream()
                            .map(s -> s.entity().getBotName()).toList());
                    context.getSource().sendSuccess(() -> Component.literal(names), false);
                    return bots.size();
                }))
                .then(Commands.literal("attack").then(Commands.argument("name", StringArgumentType.word())
                    .executes(context -> setMode(context.getSource().getPlayerOrException(),
                        StringArgumentType.getString(context, "name"), true, false))))
                .then(Commands.literal("follow").then(Commands.argument("name", StringArgumentType.word())
                    .executes(context -> setMode(context.getSource().getPlayerOrException(),
                        StringArgumentType.getString(context, "name"), false, true))))
                .then(Commands.literal("stop").then(Commands.argument("name", StringArgumentType.word())
                    .executes(context -> setMode(context.getSource().getPlayerOrException(),
                        StringArgumentType.getString(context, "name"), false, false))))
                .then(Commands.literal("difficulty")
                    .then(Commands.argument("name", StringArgumentType.word())
                    .then(Commands.argument("level", StringArgumentType.word()).executes(context -> {
                        String name = StringArgumentType.getString(context, "name");
                        String level = StringArgumentType.getString(context, "level");
                        BotState state = BotManager.find(name);
                        if (state == null) {
                            context.getSource().sendFailure(Component.literal("Bot not found: " + name));
                            return 0;
                        }
                        BotDifficulty difficulty = BotDifficulty.fromString(level);
                        state.setDifficulty(difficulty);
                        context.getSource().sendSuccess(
                            () -> Component.literal(name + " difficulty: " + difficulty.name()), false);
                        return 1;
                    }))))
            )
        );
    }

    private static int setMode(ServerPlayer owner, String name, boolean attack, boolean follow) {
        BotState state = BotManager.find(name);
        if (state == null) {
            owner.sendSystemMessage(Component.literal("Bot not found: " + name));
            return 0;
        }
        state.setTarget(owner);
        state.setAttacking(attack);
        state.setFollowing(follow);
        state.setAttackCooldown(0);
        owner.sendSystemMessage(Component.literal(name + (attack ? " is attacking you."
            : follow ? " is following you." : " stopped.")));
        return 1;
    }

    private static int help(ServerPlayer player) {
        player.sendSystemMessage(Component.literal(
            "JerinexPvPAI: /bot spawn <name>, /bot remove <name>, /bot removeall, /bot list, "
            + "/bot attack <name>, /bot follow <name>, /bot stop <name>, "
            + "/bot difficulty <name> <easy|normal|hard|insane>"));
        return 1;
    }
}
