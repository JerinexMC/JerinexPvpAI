package com.jerinex.pvpai.ai;

import com.jerinex.pvpai.bot.BotState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

public final class BotCombat {
    private BotCombat() {}

    public static void tick(BotState state) {
        ServerPlayer target = state.target();
        if (!state.attacking() || target == null || !target.isAlive()
            || target.level() != state.entity().level()) return;

        BotMovement.face(state, target);
        double range = state.difficulty().attackRange();
        if (BotMovement.distanceSquared(state, target) > range * range) {
            BotMovement.approach(state, target);
            return;
        }
        if (state.attackCooldown() > 0) {
            state.setAttackCooldown(state.attackCooldown() - 1);
            return;
        }
        state.entity().attack(target);
        state.entity().swing(InteractionHand.MAIN_HAND);
        state.setAttackCooldown(state.difficulty().attackCooldownTicks());
    }
}
