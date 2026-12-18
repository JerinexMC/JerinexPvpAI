package com.jerinex.pvpbot.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Experimental, recording-driven jump-style mimic. It only issues the bot's jump command;
 * it never reads remote-player private state and never claims to reproduce unseen inputs.
 */
public final class GuiRinexTestMode {
    private static final List<JumpExample> EXAMPLES = new ArrayList<>();
    private static String activeBot = null;
    private static int jumpCooldown = 0;
    private static int ticks = 0;
    private static int decisions = 0;
    private static int previousOpponentHurtTime = 0;

    private GuiRinexTestMode() {}

    public static void init() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("testmode")
                .then(ClientCommandManager.literal("player")
                    .then(ClientCommandManager.argument("bot", StringArgumentType.word())
                        .executes(ctx -> {
                            String bot = StringArgumentType.getString(ctx, "bot");
                            int loaded = loadExamples(Minecraft.getInstance());
                            if (loaded == 0) {
                                ctx.getSource().sendFailure(Component.literal(
                                    "§c[TestMode] No jump examples found. Record fights with /record first."));
                                return 0;
                            }
                            activeBot = bot;
                            jumpCooldown = 0;
                            ticks = 0;
                            decisions = 0;
                            previousOpponentHurtTime = 0;
                            ctx.getSource().sendFeedback(Component.literal(
                                "§a[TestMode] Mimic enabled for " + bot + ". Loaded " + loaded
                                    + " jump examples. Experimental jump timing only."));
                            return 1;
                        })))
                .then(ClientCommandManager.literal("stop")
                    .then(ClientCommandManager.argument("bot", StringArgumentType.word())
                        .executes(ctx -> {
                            String bot = StringArgumentType.getString(ctx, "bot");
                            if (activeBot != null && activeBot.equalsIgnoreCase(bot)) {
                                activeBot = null;
                                ctx.getSource().sendFeedback(Component.literal("§c[TestMode] Stopped for " + bot + "."));
                            } else {
                                ctx.getSource().sendFailure(Component.literal("§7[TestMode] That bot is not active."));
                            }
                            return 1;
                        })))
            )
        );

        ClientTickEvents.END_CLIENT_TICK.register(GuiRinexTestMode::tick);
    }

    private static int loadExamples(Minecraft client) {
        EXAMPLES.clear();
        if (client == null) return 0;
        Path dir = client.gameDirectory.toPath().resolve("guirinex").resolve("recordings");
        if (!Files.isDirectory(dir)) return 0;
        try (var paths = Files.list(dir)) {
            List<Path> files = paths.filter(p -> p.getFileName().toString().endsWith(".csv"))
                .sorted(Comparator.comparingLong(GuiRinexTestMode::modified).reversed()).toList();
            for (Path file : files) {
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                if (lines.size() < 2) continue;
                String[] header = lines.get(0).split(",", -1);
                int event = index(header, "last_event");
                int hp = index(header, "hp");
                int dist = index(header, "target_distance");
                int targetHp = index(header, "target_hp");
                int selfWeapon = index(header, "self_weapon_class");
                int targetWeapon = index(header, "target_weapon_class");
                int falling = index(header, "is_falling");
                int jumpTicks = index(header, "ticks_since_jump");
                if (event < 0 || hp < 0 || dist < 0 || selfWeapon < 0 || targetWeapon < 0) continue;
                for (int n = 1; n < lines.size(); n++) {
                    String[] c = lines.get(n).split(",", -1);
                    if (c.length <= Math.max(targetWeapon, event)) continue;
                    String ev = c[event];
                    boolean uppercut = ev.contains("UPPERCUT_JUMP_AFTER_ATTACK");
                    boolean jump = uppercut || (ev.equals("JUMP") && jumpTicks >= 0
                        && parseInt(value(c, jumpTicks), 999) <= 1);
                    if (!jump) continue;
                    double health = parseDouble(value(c, hp), -1);
                    double distance = parseDouble(value(c, dist), -1);
                    double enemyHealth = targetHp < 0 ? -1 : parseDouble(value(c, targetHp), -1);
                    if (health < 0 || distance < 0 || distance > 12) continue;
                    boolean fallingState = falling >= 0 && Boolean.parseBoolean(value(c, falling));
                    EXAMPLES.add(new JumpExample(health, distance, enemyHealth,
                        value(c, selfWeapon), value(c, targetWeapon), uppercut, fallingState));
                }
            }
        } catch (IOException ignored) {
            return 0;
        }
        return EXAMPLES.size();
    }

    private static void tick(Minecraft client) {
        if (activeBot == null || client.player == null || client.level == null) return;
        if (jumpCooldown > 0) jumpCooldown--;
        if (++ticks % 2 != 0) return;

        Player bot = null;
        for (Player candidate : client.level.players()) {
            if (candidate.getName().getString().equalsIgnoreCase(activeBot)) {
                bot = candidate;
                break;
            }
        }
        if (bot == null || !bot.isAlive()) return;

        Player opponent = null;
        double nearest = 9.0;
        for (Player candidate : client.level.players()) {
            if (candidate == bot || candidate == client.player || !candidate.isAlive()) continue;
            double d = bot.distanceTo(candidate);
            if (d < nearest) { nearest = d; opponent = candidate; }
        }
        if (opponent == null) { previousOpponentHurtTime = 0; return; }
        if (!bot.onGround() || bot.isUsingItem() || jumpCooldown > 0) {
            previousOpponentHurtTime = opponent.hurtTime;
            return;
        }

        String ownWeapon = weapon(bot);
        String enemyWeapon = weapon(opponent);
        double hp = bot.getHealth();
        double enemyHp = opponent.getHealth();
        boolean newlyHurt = opponent.hurtTime > 0 && previousOpponentHurtTime <= 0;
        previousOpponentHurtTime = opponent.hurtTime;
        if (newlyHurt && hasMatchingUppercut(hp, nearest, enemyHp, ownWeapon, enemyWeapon)) {
            client.player.connection.sendCommand("player " + activeBot + " jump once");
            jumpCooldown = 7;
            decisions++;
            client.player.displayClientMessage(Component.literal("§b[TestMode] Recorded-style uppercut #" + decisions), true);
            return;
        }

        // Nearest-neighbour matching over recorded jump moments. HP is deliberately
        // continuous: no single hard-coded HP threshold determines whether to jump.
        double best = Double.MAX_VALUE;
        JumpExample selected = null;
        for (JumpExample sample : EXAMPLES) {
            if (sample.uppercut) continue; // uppercuts require a confirmed recent bot hit; don't invent one.
            double score = Math.abs(sample.hp - hp) * 0.75
                + Math.abs(sample.distance - nearest) * 1.8
                + (sample.enemyHp >= 0 ? Math.abs(sample.enemyHp - enemyHp) * 0.25 : 0)
                + (sample.selfWeapon.equals(ownWeapon) ? 0 : 1.5)
                + (sample.targetWeapon.equals(enemyWeapon) ? 0 : 1.0);
            if (score < best) { best = score; selected = sample; }
        }

        // Only act when a reasonably similar recorded situation exists.
        if (selected != null && best <= 5.5 && nearest <= 7.0) {
            client.player.connection.sendCommand("player " + activeBot + " jump once");
            jumpCooldown = 7;
            decisions++;
            if (decisions == 1 || decisions % 10 == 0) {
                client.player.displayClientMessage(Component.literal(
                    "§b[TestMode] Recorded-style jump #" + decisions + " (match " + String.format(Locale.ROOT, "%.1f", best) + ")"), true);
            }
        }
    }

    private static boolean hasMatchingUppercut(double hp, double distance, double enemyHp,
                                               String ownWeapon, String enemyWeapon) {
        for (JumpExample sample : EXAMPLES) {
            if (!sample.uppercut) continue;
            double score = Math.abs(sample.hp - hp) * 0.75
                + Math.abs(sample.distance - distance) * 1.8
                + (sample.enemyHp >= 0 ? Math.abs(sample.enemyHp - enemyHp) * 0.25 : 0)
                + (sample.selfWeapon.equals(ownWeapon) ? 0 : 1.5)
                + (sample.targetWeapon.equals(enemyWeapon) ? 0 : 1.0);
            if (score <= 5.5) return true;
        }
        return false;
    }

    private static String weapon(Player player) {
        String item = player.getMainHandItem().getItem().toString().toLowerCase(Locale.ROOT);
        if (item.contains("axe")) return "axe";
        if (item.contains("sword")) return "sword";
        if (item.contains("mace")) return "mace";
        if (item.contains("trident")) return "trident";
        if (item.contains("spear")) return "spear";
        return item.contains("air") ? "empty" : "other";
    }

    private static int index(String[] header, String name) {
        for (int i = 0; i < header.length; i++) if (header[i].trim().equals(name)) return i;
        return -1;
    }
    private static String value(String[] values, int i) { return i >= 0 && i < values.length ? values[i].trim() : ""; }
    private static int parseInt(String value, int fallback) {
        try { return Integer.parseInt(value); } catch (NumberFormatException e) { return fallback; }
    }
    private static double parseDouble(String value, double fallback) {
        try { return Double.parseDouble(value); } catch (NumberFormatException e) { return fallback; }
    }
    private static long modified(Path path) {
        try { return Files.getLastModifiedTime(path).toMillis(); } catch (IOException e) { return 0; }
    }

    private record JumpExample(double hp, double distance, double enemyHp,
                               String selfWeapon, String targetWeapon,
                               boolean uppercut, boolean falling) {}
}
