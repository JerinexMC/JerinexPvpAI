package org.stepan1411.pvp_bot.bot;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.stepan1411.pvp_bot.stats.StatsReporter;

public class BotTicker {

    private static int tickCounter = 0;
    private static int autoSaveCounter = 0;
    private static int heroBotCommandCounter = 0;
    private static int statsReportCounter = 0;
    private static final int AUTO_SAVE_INTERVAL = 1200;
    private static final int HERO_BOT_COMMAND_INTERVAL = 20;
    private static final int STATS_REPORT_INTERVAL = 100;

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(BotTicker::onServerTick);
    }

    private static void onServerTick(MinecraftServer server) {
        BotManager.tickSkinApplications(server);
        tickCounter++;
        autoSaveCounter++;
        
        int interval = BotSettings.get().getCheckInterval();
        

        if (tickCounter % 10 == 0) {
            BotManager.cleanupDeadBots(server);

        }
        


        if (autoSaveCounter >= AUTO_SAVE_INTERVAL) {
            BotManager.updateBotData(server);
            BotManager.saveBots();
            autoSaveCounter = 0;
        }
        

        BotPathVisualizer.update(server);
        
        for (String botName : BotManager.getAllBots()) {
            ServerPlayerEntity bot = BotManager.getBot(server, botName);
            if (bot != null && bot.isAlive()) {

                // Mole mode disables BotRinex automation. Original PvPBot combat and
                // navigation below remain active and continue to control the bot.
                boolean moleMode = bot.getCommandTags().contains("botrinex_mole_mode");
                if (!moleMode) {
                    // BotRinex's client-side HealBrain/EatController is the sole food-use
                    // owner. Running the legacy server healer here races hotbar selection,
                    // use input, and action-priority handoffs.
                    if (BotRegear.update(bot, server)) continue;
                    BotUtils.update(bot, server);
                    org.stepan1411.pvp_bot.fixes.EatingMovementFix.apply(bot);
                }

                // BotRinex special actions (wind charge, spear, pearl, etc.) temporarily
                // own the hotbar and use input. Do not let server-side systems steal them.
                boolean actionPriority = bot.getCommandTags().contains("botrinex_action_priority");
                if (actionPriority) {
                    BotUtils.cancelEatingForActionPriority(bot, server);
                    continue;
                }

                boolean isElytraMacing = BotCombat.isElytraMaceActive(botName);
                boolean isWindBursting = BotCombat.isWindBurstActive(botName);

                boolean isFollowingWithoutAttack = BotPath.isFollowing(botName) && !BotPath.shouldAttack(botName);
                if (!isFollowingWithoutAttack) {
                    BotCombat.update(bot, server);
                }

                if (BotPath.isFollowing(botName)) {
                    boolean shouldAttack = BotPath.shouldAttack(botName);
                    var target = BotCombat.getTarget(botName);
                    boolean hasTarget = target != null && target.isAlive();
                    

                    if (shouldAttack && hasTarget) {
                        Vec3d nextPoint = BotPath.getNextPoint(botName);
                        

                        if (!BotPath.isInCombat(botName)) {
                            BotPath.startCombat(botName, nextPoint);
                        }
                        


                        
                    } else {

                        

                        if (BotPath.isInCombat(botName)) {
                            BotPath.endCombat(botName);
                        }
                        

                        Vec3d pausedPoint = BotPath.getPausedPoint(botName);
                        if (pausedPoint != null) {
                            Vec3d botPos = new Vec3d(bot.getX(), bot.getY(), bot.getZ());
                            double distanceToPaused = botPos.distanceTo(pausedPoint);
                            

                            if (distanceToPaused < 1.5) {
                                BotPath.clearPausedPoint(botName);
                            } else {

                                BotNavigation.lookAtPosition(bot, pausedPoint);
                                BotNavigation.moveTowardPosition(bot, pausedPoint, 1.0);
                            }
                        } else {

                            Vec3d nextPoint = BotPath.getNextPoint(botName);
                            if (nextPoint != null) {
                                Vec3d botPos = new Vec3d(bot.getX(), bot.getY(), bot.getZ());
                                double distance = botPos.distanceTo(nextPoint);
                                

                                if (distance < 1.5) {
                                    BotPath.advanceToNextPoint(botName);
                                } else {

                                    BotNavigation.lookAtPosition(bot, nextPoint);
                                    BotNavigation.moveTowardPosition(bot, nextPoint, 1.0);
                                }
                            }
                        }
                    }
                }
                

                if (!moleMode && tickCounter >= interval) {
                    var utilsState = BotUtils.getState(botName);
                    if (!utilsState.isEating && !BotCombat.isElytraMaceActive(botName) && !BotCombat.isWindBurstActive(botName)) {
                        BotEquipment.autoEquip(bot);
                    }
                }
            }
        }
        
        if (tickCounter >= interval) {
            tickCounter = 0;
        }

        statsReportCounter++;
        if (statsReportCounter >= STATS_REPORT_INTERVAL) {
            statsReportCounter = 0;
            StatsReporter.sendHeartbeat();
        }

        heroBotCommandCounter++;
        if (heroBotCommandCounter >= HERO_BOT_COMMAND_INTERVAL) {
            heroBotCommandCounter = 0;
            try {
                var src = server.getCommandSource();
                var silent = new net.minecraft.server.command.ServerCommandSource(
                    new net.minecraft.server.command.CommandOutput() {
                        public void sendMessage(net.minecraft.text.Text message) {}
                        public boolean shouldReceiveFeedback() { return false; }
                        public boolean shouldTrackOutput() { return false; }
                        public boolean shouldBroadcastConsoleToOps() { return false; }
                    },
                    src.getPosition(),
                    src.getRotation(),
                    src.getWorld(),
                    s -> true,
                    src.getName(),
                    src.getDisplayName(),
                    src.getServer(),
                    src.getEntity()
                );
                boolean value = BotSettings.get().isBotLeaveOnDeath();
                server.getCommandManager().getDispatcher().execute("herobot botLeaveOnDeath " + value, silent);
            } catch (Exception e) {
            }
        }
    }
}
