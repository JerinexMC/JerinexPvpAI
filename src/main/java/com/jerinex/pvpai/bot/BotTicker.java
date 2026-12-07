package com.jerinex.pvpai.bot;

import com.jerinex.pvpai.ai.BotBrain;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

public final class BotTicker {
    private BotTicker() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (BotState state : BotManager.all().toArray(BotState[]::new)) {
                if (state.entity().isRemoved() || !state.entity().isAlive()) {
                    BotManager.remove(state);
                    continue;
                }
                BotBrain.tick(state);
            }
        });
    }
}
