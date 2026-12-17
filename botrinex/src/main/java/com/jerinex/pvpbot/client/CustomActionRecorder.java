package com.jerinex.pvpbot.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Records and replays named player input sequences for locally managed bots.
 * Clicks are replayed as HeroBot player commands; item selection is matched
 * against the bot's own hotbar rather than copying the player's inventory.
 */
public final class CustomActionRecorder {
    private static final int MAX_TICKS = 36_000;
    private static final List<Frame> RECORDING = new ArrayList<>();
    private static boolean recording;
    private static String recordingName = "";

    private CustomActionRecorder() {}

    public static void initialize() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("action")
                .then(ClientCommandManager.literal("record")
                    .then(ClientCommandManager.literal("start")
                        .then(ClientCommandManager.argument("name", StringArgumentType.word())
                            .executes(ctx -> {
                                String name = safeName(StringArgumentType.getString(ctx, "name"));
                                if (name == null || recording) {
                                    feedback(ctx.getSource(), "§cInvalid name or a recording is already running.");
                                    return 0;
                                }
                                RECORDING.clear();
                                recordingName = name;
                                recording = true;
                                feedback(ctx.getSource(), "§aRecording " + name + ". Use /action record stop when finished.");
                                return 1;
                            })))
                    .then(ClientCommandManager.literal("stop")
                        .executes(ctx -> {
                            if (!recording) {
                                feedback(ctx.getSource(), "§cNo recording is running.");
                                return 0;
                            }
                            recording = false;
                            boolean saved = save(recordingName, RECORDING);
                            feedback(ctx.getSource(), saved
                                ? "§aSaved " + recordingName + " (" + RECORDING.size() + " ticks)."
                                : "§cCould not save recording.");
                            RECORDING.clear();
                            return saved ? 1 : 0;
                        })))
                .then(ClientCommandManager.literal("list")
                    .executes(ctx -> {
                        List<String> names = listActions();
                        feedback(ctx.getSource(), names.isEmpty() ? "§7No saved actions." : "§bSaved: §f" + String.join(", ", names));
                        return 1;
                    }))
                .then(ClientCommandManager.literal("play")
                    .then(ClientCommandManager.argument("bot", StringArgumentType.word())
                        .then(ClientCommandManager.argument("name", StringArgumentType.word())
                            .executes(ctx -> {
                                String bot = StringArgumentType.getString(ctx, "bot");
                                String name = safeName(StringArgumentType.getString(ctx, "name"));
                                List<Frame> frames = name == null ? null : load(name);
                                Player entity = findPlayer(Minecraft.getInstance(), bot);
                                if (entity == null || frames == null || frames.isEmpty()) {
                                    feedback(ctx.getSource(), "§cBot not found or action missing.");
                                    return 0;
                                }
                                Playback.start(bot, frames);
                                feedback(ctx.getSource(), "§aPlaying movement action " + name + " on " + bot + ".");
                                return 1;
                            }))))
                .then(ClientCommandManager.literal("stop")
                    .then(ClientCommandManager.argument("bot", StringArgumentType.word())
                        .executes(ctx -> {
                            boolean stopped = Playback.stop(StringArgumentType.getString(ctx, "bot"));
                            feedback(ctx.getSource(), stopped ? "§eStopped playback." : "§7No playback for that bot.");
                            return stopped ? 1 : 0;
                        })))
                .then(ClientCommandManager.literal("delete")
                    .then(ClientCommandManager.argument("name", StringArgumentType.word())
                        .executes(ctx -> {
                            String name = safeName(StringArgumentType.getString(ctx, "name"));
                            boolean deleted = name != null && delete(name);
                            feedback(ctx.getSource(), deleted ? "§aDeleted " + name + "." : "§cAction not found.");
                            return deleted ? 1 : 0;
                        })))
                .then(ClientCommandManager.literal("rename")
                    .then(ClientCommandManager.argument("old", StringArgumentType.word())
                        .then(ClientCommandManager.argument("new", StringArgumentType.word())
                            .executes(ctx -> {
                                String oldName = safeName(StringArgumentType.getString(ctx, "old"));
                                String newName = safeName(StringArgumentType.getString(ctx, "new"));
                                boolean renamed = oldName != null && newName != null && rename(oldName, newName);
                                feedback(ctx.getSource(), renamed ? "§aRenamed action to " + newName + "." : "§cRename failed.");
                                return renamed ? 1 : 0;
                            })))))
        );
        ClientTickEvents.END_CLIENT_TICK.register(CustomActionRecorder::capture);
    }

    private static void capture(Minecraft client) {
        if (!recording || client.player == null || client.level == null || client.screen != null) return;
        if (RECORDING.size() >= MAX_TICKS) {
            recording = false;
            save(recordingName, RECORDING);
            client.player.displayClientMessage(Component.literal("§e[Action] 30-minute limit reached; recording saved."), false);
            RECORDING.clear();
            return;
        }
        var keys = client.options;
        RECORDING.add(new Frame(client.player.getYRot(), client.player.getXRot(),
            client.player.getInventory().getSelectedSlot(),
            keys.keyUp.isDown(), keys.keyDown.isDown(), keys.keyLeft.isDown(), keys.keyRight.isDown(),
            keys.keyJump.isDown(), keys.keySprint.isDown(), keys.keyShift.isDown(),
            BuiltInRegistries.ITEM.getKey(client.player.getMainHandItem().getItem()).toString(),
            client.player.getMainHandItem() instanceof ItemStack stack && !stack.isEmpty()
                && stack.getItem() instanceof BlockItem,
            keys.keyAttack.isDown(), keys.keyUse.isDown()));
    }

    /** Called at the beginning of a managed bot tick. */
    public static boolean tick(Minecraft client, String botName) {
        return Playback.tick(client, botName);
    }

    private static Player findPlayer(Minecraft client, String name) {
        if (client == null || client.level == null) return null;
        for (Player player : client.level.players()) {
            if (player != client.player && player.getName().getString().equalsIgnoreCase(name)) return player;
        }
        return null;
    }

    private static String safeName(String name) {
        return name != null && name.matches("[A-Za-z0-9_-]{1,32}") ? name : null;
    }

    private static Path directory() {
        return FabricLoader.getInstance().getConfigDir().resolve("jerinex-actions");
    }

    private static Path path(String name) {
        return directory().resolve(name + ".jxa");
    }

    private static boolean save(String name, List<Frame> frames) {
        try {
            Files.createDirectories(directory());
            List<String> lines = new ArrayList<>();
            lines.add("# Jerinex action v2");
            for (Frame f : frames) {
                lines.add(String.join("\t", Float.toString(f.yaw()), Float.toString(f.pitch()),
                    Integer.toString(f.slot()), Boolean.toString(f.forward()), Boolean.toString(f.back()),
                    Boolean.toString(f.left()), Boolean.toString(f.right()), Boolean.toString(f.jump()),
                    Boolean.toString(f.sprint()), Boolean.toString(f.sneak()), f.itemId(),
                    Boolean.toString(f.blockItem()), Boolean.toString(f.attack()), Boolean.toString(f.use())));
            }
            Files.write(path(name), lines, StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            System.err.println("[Jerinex Action] Save failed: " + e.getMessage());
            return false;
        }
    }

    private static List<Frame> load(String name) {
        if (!Files.isRegularFile(path(name))) return null;
        List<Frame> frames = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(path(name), StandardCharsets.UTF_8)) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] p = line.split("\\t");
                if (p.length != 10 && p.length != 14) return null;
                frames.add(new Frame(Float.parseFloat(p[0]), Float.parseFloat(p[1]), Integer.parseInt(p[2]),
                    Boolean.parseBoolean(p[3]), Boolean.parseBoolean(p[4]), Boolean.parseBoolean(p[5]),
                    Boolean.parseBoolean(p[6]), Boolean.parseBoolean(p[7]), Boolean.parseBoolean(p[8]),
                    Boolean.parseBoolean(p[9]), p.length == 14 ? p[10] : "",
                    p.length == 14 && Boolean.parseBoolean(p[11]),
                    p.length == 14 && Boolean.parseBoolean(p[12]),
                    p.length == 14 && Boolean.parseBoolean(p[13])));
                if (frames.size() > MAX_TICKS) return null;
            }
            return frames;
        } catch (Exception e) {
            System.err.println("[Jerinex Action] Load failed: " + e.getMessage());
            return null;
        }
    }

    private static List<String> listActions() {
        try {
            Files.createDirectories(directory());
            try (Stream<Path> paths = Files.list(directory())) {
                return paths.filter(p -> p.getFileName().toString().endsWith(".jxa"))
                    .map(p -> p.getFileName().toString().replaceFirst("\\.jxa$", ""))
                    .sorted(String.CASE_INSENSITIVE_ORDER).toList();
            }
        } catch (IOException e) {
            return List.of();
        }
    }

    private static boolean delete(String name) {
        try {
            return Files.deleteIfExists(path(name));
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean rename(String oldName, String newName) {
        try {
            Path from = path(oldName), to = path(newName);
            if (!Files.isRegularFile(from) || Files.exists(to)) return false;
            Files.move(from, to);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static void feedback(FabricClientCommandSource source, String message) {
        source.sendFeedback(Component.literal("§8[§bAction§8] " + message));
    }

    private record Frame(float yaw, float pitch, int slot, boolean forward, boolean back,
                         boolean left, boolean right, boolean jump, boolean sprint, boolean sneak,
                         String itemId, boolean blockItem, boolean attack, boolean use) {}

    private static final class Playback {
        private static final java.util.Map<String, Playback> ACTIVE = new java.util.HashMap<>();
        private final String bot;
        private final List<Frame> frames;
        private int index;
        private Frame previous;
        private float yawOffset;
        private boolean attackHeld;
        private boolean useHeld;
        private int attackTicks;
        private int useTicks;

        private Playback(String bot, List<Frame> frames, float yawOffset) {
            this.bot = bot;
            this.frames = frames;
            this.yawOffset = yawOffset;
        }

        static void start(String bot, List<Frame> frames) {
            Minecraft client = Minecraft.getInstance();
            Player player = findPlayer(client, bot);
            if (player == null) return;
            stop(bot);
            ACTIVE.put(bot.toLowerCase(Locale.ROOT),
                new Playback(bot, frames, wrap(player.getYRot() - frames.get(0).yaw())));
        }

        static boolean stop(String bot) {
            Playback p = ACTIVE.remove(bot.toLowerCase(Locale.ROOT));
            if (p == null) return false;
            send(Minecraft.getInstance(), "player " + bot + " stop");
            send(Minecraft.getInstance(), "player " + bot + " unsprint");
            send(Minecraft.getInstance(), "player " + bot + " unsneak");
            send(Minecraft.getInstance(), "player " + bot + " unsneak");
            return true;
        }

        static boolean tick(Minecraft client, String bot) {
            Playback p = ACTIVE.get(bot.toLowerCase(Locale.ROOT));
            if (p == null) return false;
            if (p.index >= p.frames.size() || findPlayer(client, bot) == null) {
                stop(bot);
                return true;
            }
            Frame f = p.frames.get(p.index++);
            Player botPlayer = findPlayer(client, bot);
            send(client, "player " + bot + " look " + String.format(Locale.ROOT, "%.2f %.2f",
                wrap(f.yaw() + p.yawOffset), f.pitch()));
            if (p.previous == null || !p.previous.itemId().equals(f.itemId()) || p.previous.slot() != f.slot()) {
                int matchedSlot = findMatchingHotbarSlot(botPlayer, f);
                if (matchedSlot >= 0) send(client, "player " + bot + " hotbar " + (matchedSlot + 1));
            }
            if (p.previous == null || movementChanged(p.previous, f)) {
                send(client, "player " + bot + " stop");
                if (f.forward()) send(client, "player " + bot + " move forward");
                if (f.back()) send(client, "player " + bot + " move backward");
                if (f.left()) send(client, "player " + bot + " move left");
                if (f.right()) send(client, "player " + bot + " move right");
            }
            if (p.previous == null || p.previous.sprint() != f.sprint())
                send(client, "player " + bot + (f.sprint() ? " sprint" : " unsprint"));
            if (p.previous == null || p.previous.sneak() != f.sneak())
                send(client, "player " + bot + (f.sneak() ? " sneak" : " unsneak"));
            if (f.jump() && (p.previous == null || !p.previous.jump()))
                send(client, "player " + bot + " jump once");

            // A one-tick press is a click; a hold of two or more ticks becomes continuous.
            if (f.attack()) {
                p.attackTicks++;
                if (p.attackTicks == 1) p.attackHeld = true;
                if (p.attackTicks == 2) send(client, "player " + bot + " attack continuous");
            } else if (p.attackHeld) {
                if (p.attackTicks == 1) send(client, "player " + bot + " attack once");
                else send(client, "player " + bot + " stop");
                p.attackHeld = false;
                p.attackTicks = 0;
            }

            if (f.use()) {
                p.useTicks++;
                if (p.useTicks == 1) p.useHeld = true;
                if (p.useTicks == 2) send(client, "player " + bot + " use continuous");
            } else if (p.useHeld) {
                if (p.useTicks == 1) send(client, "player " + bot + " use once");
                else send(client, "player " + bot + " stop");
                p.useHeld = false;
                p.useTicks = 0;
            }
            p.previous = f;
            return true;
        }

        private static int findMatchingHotbarSlot(Player bot, Frame frame) {
            if (bot == null || frame.itemId().isEmpty()) return -1;
            for (int slot = 0; slot < 9; slot++) {
                ItemStack stack = bot.getInventory().getItem(slot);
                if (!stack.isEmpty()
                    && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(frame.itemId())) {
                    return slot;
                }
            }
            // For recorded block placement, any available block is an acceptable fallback.
            if (frame.blockItem()) {
                for (int slot = 0; slot < 9; slot++) {
                    ItemStack stack = bot.getInventory().getItem(slot);
                    if (!stack.isEmpty() && stack.getItem() instanceof BlockItem) return slot;
                }
            }
            return -1;
        }

        private static boolean movementChanged(Frame a, Frame b) {
            return a.forward() != b.forward() || a.back() != b.back()
                || a.left() != b.left() || a.right() != b.right();
        }
    }

    private static void send(Minecraft client, String command) {
        if (client != null && client.getConnection() != null) client.getConnection().sendCommand(command);
    }

    private static float wrap(float value) {
        value %= 360.0F;
        if (value >= 180.0F) value -= 360.0F;
        if (value < -180.0F) value += 360.0F;
        return value;
    }
}
