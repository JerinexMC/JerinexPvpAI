package com.jerinex.pvpai.bot;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class BotManager {
    private static final Map<UUID, BotState> BOTS = new LinkedHashMap<>();

    private BotManager() {}

    public static BotState spawn(ServerPlayer owner, String name) {
        ServerLevel level = owner.serverLevel();
        String safeName = sanitizeName(name);
        UUID id = UUID.randomUUID();
        GameProfile profile = new GameProfile(id, safeName);
        JerinexBot bot = new JerinexBot(level, profile, safeName);
        bot.setPos(owner.getX() + 1.25, owner.getY(), owner.getZ() + 0.5);
        bot.setYRot(owner.getYRot());
        bot.setXRot(owner.getXRot());
        level.addNewPlayer(bot);
        BotState state = new BotState(bot);
        BOTS.put(id, state);
        return state;
    }

    public static boolean remove(String name) {
        BotState state = find(name);
        if (state == null) return false;
        remove(state);
        return true;
    }

    public static void remove(BotState state) {
        BOTS.remove(state.id());
        state.entity().serverLevel().removePlayerImmediately(
            state.entity(), Entity.RemovalReason.DISCARDED
        );
    }

    public static int removeAll() {
        int count = BOTS.size();
        for (BotState state : BOTS.values().toArray(BotState[]::new)) {
            remove(state);
        }
        return count;
    }

    public static BotState find(String name) {
        return BOTS.values().stream()
            .filter(state -> state.entity().getBotName().equalsIgnoreCase(name))
            .findFirst().orElse(null);
    }

    public static Collection<BotState> all() {
        return BOTS.values();
    }

    public static String sanitizeName(String name) {
        String cleaned = name.replaceAll("[^A-Za-z0-9_]", "");
        if (cleaned.isBlank()) throw new IllegalArgumentException("Bot name must contain letters, numbers, or underscores.");
        if (cleaned.length() > 16) cleaned = cleaned.substring(0, 16);
        return cleaned;
    }
}
