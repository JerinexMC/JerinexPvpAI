package com.jerinex.pvpai;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import org.stepan1411.pvp_bot.bot.BotCombat;

public final class JerinexBotCommand {
    private JerinexBotCommand() {}

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("bot")
            .requires(source -> true)
            .then(CommandManager.literal("spawn")
                .executes(ctx -> run(ctx.getSource(), "pvpbot spawn"))
                .then(CommandManager.argument("name", StringArgumentType.word())
                    .executes(ctx -> run(ctx.getSource(), "pvpbot spawn " + StringArgumentType.getString(ctx, "name")))))
            .then(CommandManager.literal("remove")
                .then(CommandManager.argument("name", StringArgumentType.word())
                    .executes(ctx -> run(ctx.getSource(), "pvpbot remove " + StringArgumentType.getString(ctx, "name")))))
            .then(CommandManager.literal("removeall")
                .executes(ctx -> run(ctx.getSource(), "pvpbot removeall")))
            .then(CommandManager.literal("list")
                .executes(ctx -> run(ctx.getSource(), "pvpbot bot-management list")))
            .then(CommandManager.literal("attack")
                .then(CommandManager.argument("bot", StringArgumentType.word())
                    .then(CommandManager.argument("player", StringArgumentType.word())
                        .executes(ctx -> run(ctx.getSource(), "pvpbot bot-management attack "
                            + StringArgumentType.getString(ctx, "bot") + " "
                            + StringArgumentType.getString(ctx, "player"))))))
            .then(CommandManager.literal("follow")
                .then(CommandManager.argument("bot", StringArgumentType.word())
                    .suggests((ctx, builder) -> {
                        for (String name : org.stepan1411.pvp_bot.bot.BotManager.getAllBots()) builder.suggest(name);
                        return builder.buildFuture();
                    })
                    .then(CommandManager.argument("player", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            for (var player : ctx.getSource().getServer().getPlayerManager().getPlayerList()) {
                                builder.suggest(player.getName().getString());
                            }
                            return builder.buildFuture();
                        })
                        .executes(ctx -> {
                            String bot = StringArgumentType.getString(ctx, "bot");
                            String player = StringArgumentType.getString(ctx, "player");
                            if (!org.stepan1411.pvp_bot.bot.BotManager.getAllBots().contains(bot)) {
                                ctx.getSource().sendError(Text.literal("Bot '" + bot + "' was not found."));
                                return 0;
                            }
                            if (ctx.getSource().getServer().getPlayerManager().getPlayer(player) == null) {
                                ctx.getSource().sendError(Text.literal("Player '" + player + "' was not found."));
                                return 0;
                            }
                            BotFollowManager.follow(bot, player);
                            ctx.getSource().sendFeedback(() -> Text.literal("Bot '" + bot + "' is now following " + player + "."), true);
                            return 1;
                        }))))
            .then(CommandManager.literal("stop")
                .then(CommandManager.argument("bot", StringArgumentType.word())
                    .suggests((ctx, builder) -> {
                        for (String name : org.stepan1411.pvp_bot.bot.BotManager.getAllBots()) builder.suggest(name);
                        return builder.buildFuture();
                    })
                    .executes(ctx -> {
                        String bot = StringArgumentType.getString(ctx, "bot");
                        BotFollowManager.stop(bot);
                        BotCombat.clearTarget(bot);
                        ctx.getSource().sendFeedback(() -> Text.literal("Stopped bot '" + bot + "'."), true);
                        return 1;
                    })))
            .then(CommandManager.literal("difficulty")
                .then(CommandManager.argument("bot", StringArgumentType.word())
                    .suggests((ctx, builder) -> {
                        for (String name : org.stepan1411.pvp_bot.bot.BotManager.getAllBots()) builder.suggest(name);
                        return builder.buildFuture();
                    })
                    .then(CommandManager.argument("level", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            builder.suggest("easy");
                            builder.suggest("normal");
                            builder.suggest("hard");
                            builder.suggest("insane");
                            return builder.buildFuture();
                        })
                        .executes(ctx -> {
                            String bot = StringArgumentType.getString(ctx, "bot");
                            String level = StringArgumentType.getString(ctx, "level").toLowerCase(java.util.Locale.ROOT);
                            if (!org.stepan1411.pvp_bot.bot.BotManager.getAllBots().contains(bot)) {
                                ctx.getSource().sendError(Text.literal("Bot '" + bot + "' was not found."));
                                return 0;
                            }
                            if (!java.util.Set.of("easy", "normal", "hard", "insane").contains(level)) {
                                ctx.getSource().sendError(Text.literal("Difficulty must be easy, normal, hard, or insane."));
                                return 0;
                            }
                            BotCombat.setDifficulty(bot, level);
                            ctx.getSource().sendFeedback(() -> Text.literal("Set " + bot + "'s difficulty to " + level + "."), true);
                            return 1;
                        }))))
        );
    }

    private static int run(ServerCommandSource source, String command) {
        try {
            return source.getServer().getCommandManager().getDispatcher().execute(command, source);
        } catch (Exception exception) {
            source.sendError(Text.literal("Command failed: " + exception.getMessage()));
            return 0;
        }
    }
}
