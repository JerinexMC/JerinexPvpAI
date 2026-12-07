package com.jerinex.pvpai.ai;

import com.jerinex.pvpai.bot.BotState;
import net.minecraft.server.level.ServerPlayer;

public final class BotBrain {
    private BotBrain() {}

    public static void tick(BotState state) {
        if (state.entity().isRemoved() || !state.entity().isAlive()) return;

        ServerPlayer target = state.target();
        if (target == null || !target.isAlive()
            || target.serverLevel() != state.entity().serverLevel()) {
            state.setAttacking(false);
            state.setFollowing(false);
            state.setTarget(null);
            return;
        }

        if (state.attacking()) {
            BotCombat.tick(state);
        } else if (state.following()) {
            BotMovement.face(state, target);
            if (BotMovement.distanceSquared(state, target) > 2.25) {
                BotMovement.approach(state, target);
            }
        }
    }
}
