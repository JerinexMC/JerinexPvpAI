package com.jerinex.pvpai.bot;

public enum BotDifficulty {
    EASY(0.075, 3.5, 24),
    NORMAL(0.105, 3.0, 16),
    HARD(0.135, 2.7, 10),
    INSANE(0.165, 2.4, 6);

    private final double movementSpeed;
    private final double attackRange;
    private final int attackCooldownTicks;

    BotDifficulty(double movementSpeed, double attackRange, int attackCooldownTicks) {
        this.movementSpeed = movementSpeed;
        this.attackRange = attackRange;
        this.attackCooldownTicks = attackCooldownTicks;
    }

    public double movementSpeed() { return movementSpeed; }
    public double attackRange() { return attackRange; }
    public int attackCooldownTicks() { return attackCooldownTicks; }

    public static BotDifficulty fromString(String value) {
        try {
            return valueOf(value.toUpperCase());
        } catch (IllegalArgumentException exception) {
            return NORMAL;
        }
    }
}
