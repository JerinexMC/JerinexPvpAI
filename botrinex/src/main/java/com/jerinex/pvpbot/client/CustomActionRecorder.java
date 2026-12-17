package com.jerinex.pvpbot.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Independent player-input recorder and named action playback engine.
 * Recordings are client-local and stored as small tick-by-tick text files.
 */
public final class CustomActionRecorder {
    private static final int MAX_RECORDING_TICKS = 36_000;
    private static final Map<String, Playback> PLAYBACKS = new HashMap<>();
    private static final List<Frame> LAST_RECORDING = new ArrayList<>();
    private static boolean initialized;
    private static boolean recording;
    private static String recordingName = "";
    private static final List<Frame> RECORDING = new ArrayList<>();

    private CustomActionRecorder() {}

    public static void initialize() {
        if (initialized) return;
        initialized = true;
        registerCommands();
        ClientTickEvents.END_CLIENT_TICK.register(CustomActionRecorder::captureTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            PLAYBACKS.clear();
            recording = false;
            RECORDING.clear();
        });
    }

    private static void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("action")
                .then(ClientCommandManager.literal("record")
                    .then(ClientCommandManager.literal("start")
                        .then(ClientCommandManager.argument("name", StringArgumentType.word())
                            .executes(ctx -> {
                                String name = safeName(StringArgumentType.getString(ctx, "name"));
                                if (name == null) {
                                    feedback(ctx.getSource(), "§cName must be 1-32 letters, numbers, _ or -.");
                                    return 0;
                                }
                                if (recording) {
                                    feedback(ctx.getSource(), "§cA recording is already running.");
                                    return 0;
                                }
                                RECORDING.clear();
                                recordingName = name;
                                recording = true;
                                feedback(ctx.getSource(), "§aRecording '" + name + "'. Perform your sequence, then use /action record stop.");
                                return 1;
                            }))))
                    .then(ClientCommandManager.literal("stop")
                        .executes(ctx -> {
                            if (!recording) {
                                feedback(ctx.getSource(), "§cNo recording is running.");
                                return 0;
                            }
                            recording = false;
                            LAST_RECORDING.clear();
                            LAST_RECORDING.addAll(RECORDING);
                            boolean saved = save(recordingName, LAST_RECORDING);
                            feedback(ctx.getSource(), saved
                                ? "§aSaved action '" + recordingName + "' (" + LAST_RECORDING.size() + " ticks)."
                                : "§cCould not save action '" + recordingName + "'. Check the game log.");
                            RECORDING.clear();
                            return saved ? 1 : 0;
                        })))
                .then(ClientCommandManager.literal("save")
                    .then(ClientCommandManager.argument("name", StringArgumentType.word())
                        .executes(ctx -> {
                            String name = safeName(StringArgumentType.getString(ctx, "name"));
                            if (name == null || LAST_RECORDING.isEmpty()) {
                                feedback(ctx.getSource(), "§cNo completed recording to save, or invalid name.");
                                return 0;
                            }
                            boolean saved = save(name, LAST_RECORDING);
                            feedback(ctx.getSource(), saved ? "§aSaved last recording as '" + name + "'." : "§cSave failed.");
                            return saved ? 1 : 0;
                        })))
                .then(ClientCommandManager.literal("list")
                    .executes(ctx -> {
                        List<String> names = listActions();
                        feedback(ctx.getSource(), names.isEmpty() ? "§7No saved actions yet." : "§bSaved actions: §f" + String.join(", ", names));
                        return 1;
                    }))
                .then(ClientCommandManager.literal("play")
                    .then(ClientCommandManager.argument("bot", StringArgumentType.word())
                        .then(ClientCommandManager.argument("name", StringArgumentType.word())
                            .executes(ctx -> {
                                Minecraft client = Minecraft.getInstance();
                                String botName = StringArgumentType.getString(ctx, "bot");
                                String name = safeName(StringArgumentType.getString(ctx, "name"));
                                Player bot = findPlayer(client, botName);
                                List<Frame> frames = name == null ? null : load(name);
                                if (bot == null || frames == null || frames.isEmpty()) {
                                    feedback(ctx.getSource(), "§cBot not found or saved action is missing/empty.");
                                    return 0;
                                }
                                stopPlayback(client, botName);
                                float yawOffset = wrapDegrees(bot.getYRot() - frames.get(0).yaw());
                                PLAYBACKS.put(key(botName), new Playback(botName, frames, yawOffset));
                                send(client, "tag " + botName + " add botrinex_action_priority");
                                feedback(ctx.getSource(), "§aPlaying '" + name + "' on " + botName + ".");
                                return 1;
                            })))))
                .then(ClientCommandManager.literal("stop")
                    .then(ClientCommandManager.argument("bot", StringArgumentType.word())
                        .executes(ctx -> {
                            String botName = StringArgumentType.getString(ctx, "bot");
                            boolean stopped = stopPlayback(Minecraft.getInstance(), botName);
                            feedback(ctx.getSource(), stopped ? "§eStopped action playback for " + botName + "." : "§7That bot was not playing a recorded action.");
                            return stopped ? 1 : 0;
                        })))
                .then(ClientCommandManager.literal("delete")
                    .then(ClientCommandManager.argument("name", StringArgumentType.word())
                        .executes(ctx -> {
                            String name = safeName(StringArgumentType.getString(ctx, "name"));
                            boolean deleted = name != null && delete(name);
                            feedback(ctx.getSource(), deleted ? "§aDeleted action '" + name + "'." : "§cAction not found.");
                            return deleted ? 1 : 0;
                        })))
                .then(ClientCommandManager.literal("rename")
                    .then(ClientCommandManager.argument("old", StringArgumentType.word())
                        .then(ClientCommandManager.argument("new", StringArgumentType.word())
                            .executes(ctx -> {
                                String oldName = safeName(StringArgumentType.getString(ctx, "old"));
                                String newName = safeName(StringArgumentType.getString(ctx, "new"));
                                boolean renamed = oldName != null && newName != null && rename(oldName, newName);
                                feedback(ctx.getSource(), renamed ? "§aRenamed action to '" + newName + "'." : "§cRename failed: check both names and whether the target already exists.");
                                return renamed ? 1 : 0;
                            })))))
        );
    }

    private static void captureTick(Minecraft client) {
        if (!recording || client.player == null || client.level == null) return;
        if (RECORDING.size() >= MAX_RECORDING_TICKS) {
            recording = false;
            LAST_RECORDING.clear();
            LAST_RECORDING.addAll(RECORDING);
            save(recordingName, LAST_RECORDING);
            RECORDING.clear();
            client.player.displayClientMessage(Component.literal("§e[Action Recorder] Recording reached the 30-minute limit and was saved."), false);
            return;
        }
        if (client.screen != null) return;
        var options = client.options;
        RECORDING.add(new Frame(
            client.player.getYRot(),
            client.player.getXRot(),
            client.player.getInventory().getSelectedSlot(),
            options.keyUp.isDown(),
            options.keyDown.isDown(),
            options.keyLeft.isDown(),
            options.keyRight.isDown(),
            options.keyJump.isDown(),
            options.keySprint.isDown(),
            options.keyShift.isDown(),
            options.keyAttack.isDown(),
            options.keyUse.isDown()
        ));
    }

    /**
     * Called before BotRinex AI for each managed bot. True means playback owns its inputs.
     */
    public static boolean tick(Minecraft client, Player bot, String botName) {
        Playback playback = PLAYBACKS.get(key(botName));
        if (playback == null) return false;
        if (bot == null || !bot.isAlive() || playback.index >= playback.frames.size()) {
            stopPlayback(client, botName);
            return true;
        }

        Frame frame = playback.frames.get(playback.index++);
        float yaw = wrapDegrees(frame.yaw() + playback.yawOffset);
        if (playback.lastYaw == null || Math.abs(wrapDegrees(yaw - playback.lastYaw)) > 0.35F
            || Math.abs(frame.pitch() - playback.lastPitch) > 0.35F) {
            send(client, "player " + botName + " look " + String.format(Locale.ROOT, "%.2f %.2f", yaw, frame.pitch()));
            playback.lastYaw = yaw;
            playback.lastPitch = frame.pitch();
        }

        if (playback.lastSlot != frame.slot()) {
            send(client, "player " + botName + " hotbar " + (frame.slot() + 1));
            playback.lastSlot = frame.slot();
        }

        if (playback.last == null || movementChanged(playback.last, frame)) {
            send(client, "player " + botName + " stop");
            if (frame.up()) send(client, "player " + botName + " move forward");
            if (frame.down()) send(client, "player " + botName + " move backward");
            if (frame.left()) send(client, "player " + botName + " move left");
            if (frame.right()) send(client, "player " + botName + " move right");
        }

        if (playback.last == null || playback.last.sprint() != frame.sprint()) {
            send(client, "player " + botName + (frame.sprint() ? " sprint" : " unsprint"));
        }
        if (playback.last == null || playback.last.sneak() != frame.sneak()) {
            send(client, "player " + botName + (frame.sneak() ? " sneak" : " unsneak"));
        }
        if (frame.jump() && (playback.last == null || !playback.last.jump())) send(client, "player " + botName + " jump once");
        if (frame.attack() && (playback.last == null || !playback.last.attack())) send(client, "player " + botName + " attack once");
        if (frame.use() && (playback.last == null || !playback.last.use())) send(client, "player " + botName + " use once");

        playback.last = frame;
        return true;
    }

    private static boolean movementChanged(Frame a, Frame b) {
        return a.up() != b.up() || a.down() != b.down() || a.left() != b.left() || a.right() != b.right();
    }

    private static boolean stopPlayback(Minecraft client, String botName) {
        Playback playback = PLAYBACKS.remove(key(botName));
        if (playback == null) return false;
        send(client, "player " + botName + " stop");
        send(client, "player " + botName + " unsprint");
        send(client, "player " + botName + " unsneak");
        send(client, "tag " + botName + " remove botrinex_action_priority");
        return true;
    }

    private static void send(Minecraft client, String command) {
        if (client != null && client.getConnection() != null) client.getConnection().sendCommand(command);
    }

    private static Player findPlayer(Minecraft client, String name) {
        if (client == null || client.level == null) return null;
        for (Player player : client.level.players()) {
            if (player != client.player && player.getName().getString().equalsIgnoreCase(name)) return player;
        }
        return null;
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    private static String safeName(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_-]{1,32}")) return null;
        return name;
    }

    private static float wrapDegrees(float value) {
        value %= 360.0F;
        if (value >= 180.0F) value -= 360.0F;
        if (value < -180.0F) value += 360.0F;
        return value;
    }

    private static Path directory() {
        return FabricLoader.getInstance().getConfigDir().resolve("jerinex-actions");
    }

    private static Path actionPath(String name) {
        return directory().resolve(name + ".jxa");
    }

    private static boolean save(String name, List<Frame> frames) {
        try {
            Files.createDirectories(directory());
            List<String> lines = new ArrayList<>();
            lines.add("# Jerinex named action v1");
            for (Frame f : frames) {
                lines.add(String.join("\t",
                    Float.toString(f.yaw()), Float.toString(f.pitch()), Integer.toString(f.slot()),
                    Boolean.toString(f.up()), Boolean.toString(f.down()), Boolean.toString(f.left()),
                    Boolean.toString(f.right()), Boolean.toString(f.jump()), Boolean.toString(f.sprint()),
                    Boolean.toString(f.sneak()), Boolean.toString(f.attack()), Boolean.toString(f.use())));
            }
            Files.write(actionPath(name), lines, StandardCharsets.UTF_8);
            return true;
        } catch (IOException exception) {
            System.err.println("[Jerinex Action Recorder] Save failed: " + exception.getMessage());
            return false;
        }
    }

    private static List<Frame> load(String name) {
        Path path = actionPath(name);
        if (!Files.isRegularFile(path)) return null;
        List<Frame> frames = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] p = line.split("\\t");
                if (p.length != 12) return null;
                frames.add(new Frame(Float.parseFloat(p[0]), Float.parseFloat(p[1]), Integer.parseInt(p[2]),
                    Boolean.parseBoolean(p[3]), Boolean.parseBoolean(p[4]), Boolean.parseBoolean(p[5]),
                    Boolean.parseBoolean(p[6]), Boolean.parseBoolean(p[7]), Boolean.parseBoolean(p[8]),
                    Boolean.parseBoolean(p[9]), Boolean.parseBoolean(p[10]), Boolean.parseBoolean(p[11])));
                if (frames.size() > MAX_RECORDING_TICKS) return null;
            }
            return frames;
        } catch (Exception exception) {
            System.err.println("[Jerinex Action Recorder] Load failed: " + exception.getMessage());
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
        } catch (IOException exception) {
            return List.of();
        }
    }

    private static boolean delete(String name) {
        try {
            return Files.deleteIfExists(actionPath(name));
        } catch (IOException exception) {
            return false;
        }
    }

    private static boolean rename(String oldName, String newName) {
        try {
            Path oldPath = actionPath(oldName);
            Path newPath = actionPath(newName);
            if (!Files.isRegularFile(oldPath) || Files.exists(newPath)) return false;
            Files.move(oldPath, newPath);
            return true;
        } catch (IOException exception) {
            return false;
        }
    }

    private static void feedback(com.mojang.brigadier.context.CommandContext<?> context, String message) {
        context.getSource().sendFeedback(Component.literal("§8[§bAction Recorder§8] " + message));
    }

    private record Frame(float yaw, float pitch, int slot, boolean up, boolean down, boolean left,
                         boolean right, boolean jump, boolean sprint, boolean sneak, boolean attack, boolean use) {}

    private static final class Playback {
        private final String botName;
        private final List<Frame> frames;
        private final float yawOffset;
        private int index;
        private Frame last;
        private Float lastYaw;
        private float lastPitch;
        private int lastSlot = -1;

        private Playback(String botName, List<Frame> frames, float yawOffset) {
            this.botName = botName;
            this.frames = frames;
            this.yawOffset = yawOffset;
        }
    }
}
