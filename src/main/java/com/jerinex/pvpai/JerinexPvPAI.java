package com.jerinex.pvpai;

import com.jerinex.pvpai.bot.BotTicker;
import com.jerinex.pvpai.command.BotCommand;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class JerinexPvPAI implements ModInitializer {
    public static final String MOD_ID = "jerinexpvpai";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        BotTicker.register();
        BotCommand.register();
        LOGGER.info("JerinexPvPAI initialized.");
    }
}
