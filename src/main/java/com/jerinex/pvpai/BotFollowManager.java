package com.jerinex.pvpai;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import org.stepan1411.pvp_bot.bot.BotManager;
import org.stepan1411.pvp_bot.bot.BotNavigation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class BotFollowManager {
    private static final Map<String, String> FOLLOW_TARGETS = new ConcurrentHashMap<>();
    private BotFollowManager() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(BotFollowManager::tick);
    }

    public static void follow(String botName, String playerName) {
        FOLLOW_TARGETS.put(botName, playerName);
    }

    public static void stop(String botName) {
        FOLLOW_TARGETS.remove(botName);
    }

    private static void tick(MinecraftServer server) {
        for (var entry : FOLLOW_TARGETS.entrySet()) {
            var bot = BotManager.getBot(server, entry.getKey());
            var target = server.getPlayerManager().getPlayer(entry.getValue());
            if (bot == null || !bot.isAlive() || target == null || !target.isAlive()) {
                FOLLOW_TARGETS.remove(entry.getKey());
                continue;
            }
            double distance = bot.distanceTo(target);
            if (distance > 2.5) {
                BotNavigation.lookAt(bot, target);
                BotNavigation.moveToward(bot, target, 1.0);
            } else {
                bot.forwardSpeed = 0;
                bot.sidewaysSpeed = 0;
                bot.setSprinting(false);
            }
        }
    }
}
