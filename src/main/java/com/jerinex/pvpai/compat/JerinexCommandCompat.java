package com.jerinex.pvpai.compat;

import com.jerinex.pvpai.JerinexPvPAI;
import com.mojang.brigadier.tree.CommandNode;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/**
 * Adds Jerinex's preferred command root while retaining the upstream command tree.
 * The bundled upstream mod is a declared dependency, so its /pvpbot root is
 * registered before this compatibility callback is invoked.
 */
public final class JerinexCommandCompat {
    private JerinexCommandCompat() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            CommandNode<CommandSourceStack> upstream = dispatcher.getRoot().getChild("pvpbot");
            if (upstream == null) {
                JerinexPvPAI.LOGGER.error("Could not create /bot alias: upstream /pvpbot command was not registered.");
                return;
            }
            dispatcher.register(Commands.literal("bot").redirect(upstream));
            JerinexPvPAI.LOGGER.info("Registered /bot compatibility alias for the upstream PvP Bot command tree.");
        });
    }
}
