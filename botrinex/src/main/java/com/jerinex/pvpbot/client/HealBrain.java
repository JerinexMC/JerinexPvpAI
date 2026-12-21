package com.jerinex.pvpbot.client;

/**
 * Chooses when BotRinex should eat. The EatController is the only component
 * that actually starts/stops food use.
 */
public final class HealBrain {
    public record Info(float hp, float maxHp, float enemyHp, int hunger, float saturation,
                       double distance, boolean inWeb, boolean inWater,
                       int windSlot, int webSlot) { }

    private final EatController eater = new EatController();

    public boolean busy() {
        return eater.busy();
    }

    public boolean request(EatController.Bot bot, int slot) {
        return eater.request(bot, slot);
    }

    public boolean request(EatController.Bot bot, int slot, int returnSlot) {
        return eater.request(bot, slot, returnSlot);
    }

    public boolean tick(EatController.Bot bot, Info info, boolean allowStart) {
        if (eater.busy()) return eater.tick(bot, info == null ? Double.POSITIVE_INFINITY : info.distance());
        if (!allowStart || bot == null || info == null) return false;

        boolean hurt = info.hp() < info.maxHp();
        boolean wantsFood = info.hp() <= 14.0F
            || (hurt && info.enemyHp() - info.hp() >= 4.0F && info.distance() >= 8.0)
            || info.hunger() <= 14 || info.saturation() < 18.0F;
        if (!wantsFood) return false;

        int slot = bot.findFoodSlot();
        return slot > 0 && eater.request(bot, slot);
    }

    public boolean adopt(EatController.Bot bot) {
        return eater.adopt(bot);
    }

    public void cancel(EatController.Bot bot) {
        eater.finish(bot);
    }

    public void reset() {
        eater.reset();
    }
}
