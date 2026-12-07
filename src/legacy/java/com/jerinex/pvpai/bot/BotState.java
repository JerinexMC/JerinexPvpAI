package com.jerinex.pvpai.bot;

import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

public final class BotState {
    private final UUID id;
    private final JerinexBot entity;
    private ServerPlayer target;
    private boolean following;
    private boolean attacking;
    private BotDifficulty difficulty = BotDifficulty.NORMAL;
    private int attackCooldown;

    public BotState(JerinexBot entity) {
        this.id = entity.getUUID();
        this.entity = entity;
    }

    public UUID id() { return id; }
    public JerinexBot entity() { return entity; }
    public ServerPlayer target() { return target; }
    public void setTarget(ServerPlayer target) { this.target = target; }
    public boolean following() { return following; }
    public void setFollowing(boolean following) { this.following = following; }
    public boolean attacking() { return attacking; }
    public void setAttacking(boolean attacking) { this.attacking = attacking; }
    public BotDifficulty difficulty() { return difficulty; }
    public void setDifficulty(BotDifficulty difficulty) { this.difficulty = difficulty; }
    public int attackCooldown() { return attackCooldown; }
    public void setAttackCooldown(int attackCooldown) { this.attackCooldown = attackCooldown; }
}
