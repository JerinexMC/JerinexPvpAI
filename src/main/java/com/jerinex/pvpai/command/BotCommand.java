package com.jerinex.pvpai.command;

import com.jerinex.pvpai.bot.BotDifficulty;
import com.jerinex.pvpai.bot.BotManager;
import com.jerinex.pvpai.bot.BotState;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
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
                        ServerPlayer owner = context.getSource().getPlayerOrException();
                        String name = StringArgumentType.getString(context, "name");
                        try {
                            BotState state = BotManager.spawn(owner, name);
                            context.getSource().sendSuccess(
                                () -> Component.literal("Spawned bot " + state.entity().getBotName()), false);
                            return Command.SINGLE_SUCCESS;
                        } catch (IllegalArgumentException exception) {
                            context.getSource().sendFailure(Component.literal(exception.getMessage()));
                            return 0;
                        }
                    })))
                .then(Commands.literal("remove").then(Commands.argument("name", StringArgumentType.word())
                    .executes(context -> {
                        String name = StringArgumentType.getString(context, "name");
                        if (!BotManager.remove(name)) {
                            context.getSource().sendFailure(Component.literal("No bot named " + name + " exists."));
                            return 0;
                        }
                        context.getSource().sendSuccess(() -> Component.literal("Removed bot " + name + "."), false);
                        return Command.SINGLE_SUCCESS;
                    })))
                .then(Commands.literal("removeall").executes(context -> {
                    int count = BotManager.removeAll();
                    context.getSource().sendSuccess(() -> Component.literal("Removed " + count + " bot(s)."), false);
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("list").executes(context -> {
                    var bots = BotManager.all();
                    String names = bots.isEmpty() ? "There are no active bots."
                        : "Active bots: " + String.join(", ", bots.stream()
                            .map(state -> state.entity().getBotName()).toList());
                    context.getSource().sendSuccess(() -> Component.literal(names), false);
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("attack")
                    .then(Commands.argument("bot", StringArgumentType.word())
                        .then(Commands.argument("target", EntityArgument.player())
                            .executes(context -> {
                                BotState state = requireBot(context.getSource(),
                                    StringArgumentType.getString(context, "bot"));
                                if (state == null) return 0;
                                ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                state.setTarget(target);
                                state.setFollowing(false);
                                state.setAttacking(true);
                                state.setAttackCooldown(0);
                                context.getSource().sendSuccess(
                                    () -> Component.literal(state.entity().getBotName() + " is attacking " + target.getGameProfile().getName() + "."),
                                    false);
                                return Command.SINGLE_SUCCESS;
                            }))))
                .then(Commands.literal("follow")
                    .then(Commands.argument("bot", StringArgumentType.word())
                        .then(Commands.argument("target", EntityArgument.player())
                            .executes(context -> {
                                BotState state = requireBot(context.getSource(),
                                    StringArgumentType.getString(context, "bot"));
                                if (state == null) return 0;
                                ServerPlayer target = EntityArgument.getPlayer(context, "target");
                                state.setTarget(target);
                                state.setAttacking(false);
                                state.setFollowing(true);
                                context.getSource().sendSuccess(
                                    () -> Component.literal(state.entity().getBotName() + " is following " + target.getGameProfile().getName() + "."),
                                    false);
                                return Command.SINGLE_SUCCESS;
                            }))))
                .then(Commands.literal("stop").then(Commands.argument("bot", StringArgumentType.word())
                    .executes(context -> {
                        BotState state = requireBot(context.getSource(),
                            StringArgumentType.getString(context, "bot"));
                        if (state == null) return 0;
                        state.setAttacking(false);
                        state.setFollowing(false);
                        state.setTarget(null);
                        context.getSource().sendSuccess(
                            () -> Component.literal(state.entity().getBotName() + " stopped."), false);
                        return Command.SINGLE_SUCCESS;
                    })))
                .then(Commands.literal("difficulty")
                    .then(Commands.argument("bot", StringArgumentType.word())
                        .then(Commands.argument("level", StringArgumentType.word())
                            .executes(context -> {
                                BotState state = requireBot(context.getSource(),
                                    StringArgumentType.getString(context, "bot"));
                                if (state == null) return 0;
                                String raw = StringArgumentType.getString(context, "level");
                                BotDifficulty difficulty;
                                try {
                                    difficulty = BotDifficulty.valueOf(raw.toUpperCase());
                                } catch (IllegalArgumentException exception) {
                                    context.getSource().sendFailure(
                                        Component.literal("Difficulty must be easy, normal, hard, or insane."));
                                    return 0;
                                }
                                state.setDifficulty(difficulty);
                                context.getSource().sendSuccess(
                                    () -> Component.literal(state.entity().getBotName() + " difficulty set to " + difficulty.name().toLowerCase() + "."),
                                    false);
                                return Command.SINGLE_SUCCESS;
                            }))))
            )
        );
    }

    private static int help(ServerPlayer player) {
        player.sendSystemMessage(Component.literal(
            "JerinexPvPAI commands: /bot spawn <name>, /bot remove <name>, /bot removeall, /bot list, "
            + "/bot attack <bot> <player>, /bot follow <bot> <player>, /bot stop <bot>, "
            + "/bot difficulty <bot> <easy|normal|hard|insane>"));
        return Command.SINGLE_SUCCESS;
    }

    private static BotState requireBot(net.minecraft.commands.CommandSourceStack source, String name) {
        BotState state = BotManager.find(name);
        if (state == null) source.sendFailure(Component.literal("No bot named " + name + " exists."));
        return state;
    }
}
