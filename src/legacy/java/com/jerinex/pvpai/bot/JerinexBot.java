package com.jerinex.pvpai.bot;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.server.level.ServerLevel;

/** A dedicated ServerPlayer-backed bot entity. */
public final class JerinexBot extends FakePlayer {
    private final String botName;

    public JerinexBot(ServerLevel level, GameProfile profile, String botName) {
        super(level, profile);
        this.botName = botName;
    }

    public String getBotName() {
        return botName;
    }
}
