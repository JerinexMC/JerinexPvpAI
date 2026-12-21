package com.jerinex.pvpbot.client;

/**
 * Single owner for BotRinex food use. Inventory lookup and server commands are
 * supplied by the owning bot controller so this class does not depend on
 * Minecraft client internals.
 */
public final class EatController {
    public interface Bot {
        int findFoodSlot();          // 1-9, or -1
        int selectedSlot();          // 1-9
        boolean isEating();          // currently using a food item
        void cmd(String action);     // Carpet player command without player name
        void moveBackward();
        void stopMovement();
    }

    private enum State { IDLE, EQUIP, EATING }

    private State state = State.IDLE;
    private int ticks;
    private int previousSlot = -1;
    private int foodSlot = -1;
    private boolean sawEating;
    private boolean retreating;

    public boolean busy() {
        return state != State.IDLE;
    }

    public boolean request(Bot bot) {
        if (busy()) return true;
        return request(bot, bot == null ? -1 : bot.findFoodSlot(), -1);
    }

    public boolean request(Bot bot, int slot) {
        return request(bot, slot, -1);
    }

    /** returnSlot may be supplied by a preceding WCRUN/WCBUMP action. */
    public boolean request(Bot bot, int slot, int returnSlot) {
        if (busy()) return true;
        if (bot == null || slot < 1 || slot > 9) return false;

        int selected = bot.selectedSlot();
        previousSlot = returnSlot >= 1 && returnSlot <= 9
            ? returnSlot
            : (selected >= 1 && selected <= 9 ? selected : slot);
        foodSlot = slot;
        ticks = 0;
        sawEating = false;
        retreating = false;

        bot.cmd("stop");
        if (selected != foodSlot) bot.cmd("hotbar " + foodSlot);
        state = State.EQUIP;
        return true;
    }

    /** Returns true while this controller owns the bot for the current tick. */
    public boolean tick(Bot bot, double enemyDistance) {
        if (!busy() || bot == null) return false;

        ticks++;
        if (state == State.EQUIP) {
            if (ticks >= 2) {
                if (bot.selectedSlot() != foodSlot) bot.cmd("hotbar " + foodSlot);
                bot.cmd("use continuous");
                state = State.EATING;
                ticks = 0;
            }
            return true;
        }

        boolean eating = bot.isEating();
        if (eating) sawEating = true;

        // Allow the server a short window to acknowledge the use command.
        if (!sawEating && ticks > 12) {
            finish(bot);
            return true;
        }

        // A normal food/golden apple should finish naturally; never stop it
        // merely because the health/hunger snapshot changed during the bite.
        if (sawEating && !eating && ticks >= 24) {
            finish(bot);
            return true;
        }

        // Failsafe for lost server acknowledgements or a stuck use state.
        if (ticks >= 50) {
            finish(bot);
            return true;
        }

        if (enemyDistance <= 4.0 || (retreating && enemyDistance < 6.5)) {
            bot.moveBackward();
            retreating = true;
        } else if (retreating) {
            bot.stopMovement();
            retreating = false;
        }
        return true;
    }

    /** Adopt an already-running food use without restarting the bite. */
    public boolean adopt(Bot bot) {
        if (busy()) return true;
        if (bot == null || !bot.isEating()) return false;
        int selected = bot.selectedSlot();
        if (selected < 1 || selected > 9) return false;
        previousSlot = selected;
        foodSlot = selected;
        ticks = 0;
        sawEating = true;
        retreating = false;
        state = State.EATING;
        return true;
    }

    public void finish(Bot bot) {
        if (!busy()) return;
        if (bot != null) {
            bot.cmd("stop");
            if (retreating) bot.stopMovement();
            if (previousSlot >= 1 && previousSlot <= 9) {
                bot.cmd("hotbar " + previousSlot);
            }
        }
        reset();
    }

    public void reset() {
        state = State.IDLE;
        ticks = 0;
        previousSlot = -1;
        foodSlot = -1;
        sawEating = false;
        retreating = false;
    }
}
