package com.jerinex.pvpai.ai;

import com.jerinex.pvpai.bot.BotState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

public final class BotMovement {
    private BotMovement() {}

    public static double distanceSquared(BotState state, ServerPlayer target) {
        return state.entity().distanceToSqr(target);
    }

    public static void face(BotState state, ServerPlayer target) {
        var bot = state.entity();
        double dx = target.getX() - bot.getX();
        double dy = target.getEyeY() - bot.getEyeY();
        double dz = target.getZ() - bot.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        bot.setYRot((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        bot.setXRot((float) -Math.toDegrees(Math.atan2(dy, horizontal)));
    }

    public static void approach(BotState state, ServerPlayer target) {
        var bot = state.entity();
        double dx = target.getX() - bot.getX();
        double dz = target.getZ() - bot.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance < 0.001) return;

        double speed = state.difficulty().movementSpeed();
        Vec3 movement = new Vec3(dx / distance * speed, bot.getDeltaMovement().y, dz / distance * speed);
        bot.move(MoverType.SELF, movement);
    }
}
