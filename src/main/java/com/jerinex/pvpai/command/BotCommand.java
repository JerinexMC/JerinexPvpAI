package com.jerinex.pvpai.command;

import com.mojang.brigadier.Command;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

public final class BotCommand {
    private BotCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(
                Commands.literal("bot")
                    .executes(context -> {
                        context.getSource().sendSuccess(
                            () -> Component.literal("JerinexPvPAI: use /bot help"),
                            false
                        );
                        return Command.SINGLE_SUCCESS;
                    })
                    .then(Commands.literal("help")
                        .executes(context -> {
                            context.getSource().sendSuccess(
                                () -> Component.literal(
                                    "JerinexPvPAI commands: /bot help (more commands are coming)"
                                ),
                                false
                            );
                            return Command.SINGLE_SUCCESS;
                        })
                    )
            )
        );
    }
}
