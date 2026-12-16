package com.jerinex.pvpbot.client;

import com.mojang.brigadier.Command;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** One JSONL sample per client tick, plus discrete combat/block events. */
public final class CombatRecorder {
    private static BufferedWriter writer;
    private static Path activeFile;
    private static long tick;
    private static long startedAt;
    private static float previousTargetHealth = -1;
    private static int previousTargetHurtTime;
    private static boolean previousSwinging;
    private static boolean previousUsing;
    private static final Map<BlockPos, String> previousBlocks = new HashMap<>();

    private CombatRecorder() {}

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("record").executes(ctx -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null || mc.level == null) {
                    ctx.getSource().sendFeedback(Component.literal("§cJoin a world first."));
                    return 0;
                }
                if (writer != null) {
                    ctx.getSource().sendFeedback(Component.literal("§eAlready recording: " + activeFile));
                    return 0;
                }
                try {
                    Path dir = mc.gameDirectory.toPath().resolve("config").resolve("botrinex-recordings");
                    Files.createDirectories(dir);
                    String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
                    activeFile = dir.resolve("combat-" + stamp + ".jsonl");
                    writer = Files.newBufferedWriter(activeFile, StandardCharsets.UTF_8);
                    tick = 0;
                    startedAt = System.currentTimeMillis();
                    previousTargetHealth = -1;
                    previousTargetHurtTime = 0;
                    previousSwinging = false;
                    previousUsing = false;
                    previousBlocks.clear();
                    write("{\"type\":\"session_start\",\"started_at\":\"" + esc(LocalDateTime.now().toString()) + "\",\"format\":1}");
                    writer.flush();
                    ctx.getSource().sendFeedback(Component.literal("§a[BotRinex Recorder] Recording started."));
                    ctx.getSource().sendFeedback(Component.literal("§7File: " + activeFile));
                    return Command.SINGLE_SUCCESS;
                } catch (IOException e) {
                    ctx.getSource().sendFeedback(Component.literal("§cRecorder error: " + e.getMessage()));
                    return 0;
                }
            }));
            dispatcher.register(ClientCommandManager.literal("stoprecord").executes(ctx -> {
                if (writer == null) {
                    ctx.getSource().sendFeedback(Component.literal("§eNo recording is running."));
                    return 0;
                }
                Path file = activeFile;
                long count = tick;
                stop();
                ctx.getSource().sendFeedback(Component.literal("§a[BotRinex Recorder] Saved " + count + " ticks."));
                ctx.getSource().sendFeedback(Component.literal("§7File: " + file));
                return Command.SINGLE_SUCCESS;
            }));
            dispatcher.register(ClientCommandManager.literal("recordstatus").executes(ctx -> {
                ctx.getSource().sendFeedback(Component.literal(writer == null
                    ? "§eRecording OFF" : "§aRecording ON §7| ticks: §f" + tick + " §7| " + activeFile));
                return Command.SINGLE_SUCCESS;
            }));
        });
        ClientTickEvents.END_CLIENT_TICK.register(CombatRecorder::onTick);
    }

    private static void onTick(Minecraft mc) {
        if (writer == null) return;
        if (mc.player == null || mc.level == null) { stop(); return; }
        Player self = mc.player;
        Player target = nearestPlayer(mc, self, 12.0);
        Vec3 p = self.position();
        Vec3 v = self.getDeltaMovement();
        double distance = target == null ? -1 : self.distanceTo(target);
        boolean falling = !self.onGround() && v.y < -0.01;
        boolean rising = !self.onGround() && v.y > 0.01;
        boolean using = self.isUsingItem();
        ItemStack used = using ? self.getUseItem() : ItemStack.EMPTY;
        StringBuilder events = new StringBuilder("[");

        if (self.swinging && !previousSwinging) {
            event(events, "{\"event\":\"swing_started\",\"item\":\"" + item( self.getMainHandItem()) + "\"}");
        }
        if (using && !previousUsing) {
            event(events, "{\"event\":\"item_use_started\",\"item\":\"" + item(used) + "\"}");
        }
        if (target != null) {
            float hp = target.getHealth();
            if ((target.hurtTime > 0 && previousTargetHurtTime <= 0)
                || (previousTargetHealth >= 0 && hp < previousTargetHealth - 0.01F)) {
                event(events, "{\"event\":\"hit_confirmed\",\"target\":\"" + esc(target.getName().getString())
                    + "\",\"target_health_before\":" + num(previousTargetHealth)
                    + ",\"target_health_after\":" + num(hp)
                    + ",\"target_absorption\":" + num(target.getAbsorptionAmount())
                    + ",\"distance\":" + num(distance) + ",\"falling\":" + falling
                    + ",\"on_ground\":" + self.onGround() + ",\"sprinting\":" + self.isSprinting()
                    + ",\"crouching\":" + self.isCrouching() + ",\"using_item\":" + using + "}");
            }
            previousTargetHealth = hp;
            previousTargetHurtTime = target.hurtTime;
        } else {
            previousTargetHealth = -1;
            previousTargetHurtTime = 0;
        }

        recordBlocks(mc, self, events);
        events.append(']');
        double yawRadians = Math.toRadians(self.getYRot());
        double forwardMotion = -Math.sin(yawRadians) * v.x + Math.cos(yawRadians) * v.z;
        double strafeMotion = Math.cos(yawRadians) * v.x + Math.sin(yawRadians) * v.z;
        String targetJson = target == null ? "null" :
            "{\"name\":\"" + esc(target.getName().getString()) + "\",\"health\":" + num(target.getHealth())
            + ",\"max_health\":" + num(target.getMaxHealth()) + ",\"absorption\":" + num(target.getAbsorptionAmount())
            + ",\"hurt_time\":" + target.hurtTime + ",\"distance\":" + num(distance)
            + ",\"on_ground\":" + target.onGround() + ",\"falling\":" + (!target.onGround() && target.getDeltaMovement().y < -0.01)
            + ",\"sprinting\":" + target.isSprinting() + ",\"crouching\":" + target.isCrouching()
            + ",\"using_item\":" + target.isUsingItem() + ",\"main_hand\":\"" + item(target.getMainHandItem())
            + "\",\"off_hand\":\"" + item(target.getOffhandItem()) + "\"}";

        String line = "{\"type\":\"tick\",\"tick\":" + (++tick)
            + ",\"elapsed_ms\":" + (System.currentTimeMillis() - startedAt)
            + ",\"self\":{\"name\":\"" + esc(self.getName().getString()) + "\",\"health\":" + num(self.getHealth())
            + ",\"max_health\":" + num(self.getMaxHealth()) + ",\"absorption\":" + num(self.getAbsorptionAmount())
            + ",\"hunger\":" + self.getFoodData().getFoodLevel()
            + ",\"x\":" + num(p.x) + ",\"y\":" + num(p.y) + ",\"z\":" + num(p.z)
            + ",\"vx\":" + num(v.x) + ",\"vy\":" + num(v.y) + ",\"vz\":" + num(v.z)
            + ",\"horizontal_speed\":" + num(Math.sqrt(v.x*v.x + v.z*v.z))
            + ",\"yaw\":" + num(self.getYRot()) + ",\"pitch\":" + num(self.getXRot())
            + ",\"forward_motion\":" + num(forwardMotion) + ",\"strafe_motion\":" + num(strafeMotion)
            + ",\"keys\":{\"forward\":" + mc.options.keyUp.isDown()
            + ",\"back\":" + mc.options.keyDown.isDown() + ",\"left\":" + mc.options.keyLeft.isDown()
            + ",\"right\":" + mc.options.keyRight.isDown() + ",\"jump\":" + mc.options.keyJump.isDown()
            + ",\"sneak\":" + mc.options.keyShift.isDown() + ",\"sprint\":" + mc.options.keySprint.isDown()
            + ",\"attack\":" + mc.options.keyAttack.isDown() + ",\"use\":" + mc.options.keyUse.isDown() + "}"
            + ",\"on_ground\":" + self.onGround() + ",\"falling\":" + falling + ",\"rising\":" + rising
            + ",\"sprinting\":" + self.isSprinting() + ",\"crouching\":" + self.isCrouching()
            + ",\"blocking\":" + self.isBlocking() + ",\"swinging\":" + self.swinging
            + ",\"using_item\":" + using + ",\"used_item\":\"" + item(used) + "\""
            + ",\"main_hand\":\"" + item(self.getMainHandItem()) + "\",\"off_hand\":\"" + item(self.getOffhandItem())
            + "\",\"has_cobweb\":" + has(self, "minecraft:cobweb")
            + ",\"has_shield\":" + has(self, "minecraft:shield")
            + ",\"has_golden_apple\":" + (has(self, "minecraft:golden_apple") || has(self, "minecraft:enchanted_golden_apple"))
            + ",\"target\":" + targetJson + "},\"events\":" + events + "}";
        write(line);
        previousSwinging = self.swinging;
        previousUsing = using;
        if (tick % 20 == 0 && writer != null) {
            try { writer.flush(); } catch (IOException e) { stop(); }
        }
    }

    private static Player nearestPlayer(Minecraft mc, Player self, double max) {
        Player best = null;
        double bestDistance = max;
        for (Player candidate : mc.level.players()) {
            if (candidate == self || !candidate.isAlive() || candidate.isSpectator()) continue;
            double d = self.distanceTo(candidate);
            if (d < bestDistance) { best = candidate; bestDistance = d; }
        }
        return best;
    }

    private static void recordBlocks(Minecraft mc, Player self, StringBuilder events) {
        BlockPos center = self.blockPosition();
        Map<BlockPos, String> current = new HashMap<>();
        for (int x=-3; x<=3; x++) for (int y=-2; y<=3; y++) for (int z=-3; z<=3; z++) {
            BlockPos pos = center.offset(x,y,z).immutable();
            BlockState state = mc.level.getBlockState(pos);
            String now = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            current.put(pos, now);
            String old = previousBlocks.get(pos);
            if (old != null && !old.equals(now)) {
                String kind = "minecraft:air".equals(now) ? "block_removed_or_broken"
                    : "minecraft:air".equals(old) ? "block_placed" : "block_changed";
                event(events, "{\"event\":\"" + kind + "\",\"block\":\"" + now
                    + "\",\"previous_block\":\"" + old + "\",\"x\":" + pos.getX()
                    + ",\"y\":" + pos.getY() + ",\"z\":" + pos.getZ() + "}");
            }
        }
        previousBlocks.clear();
        previousBlocks.putAll(current);
    }

    private static boolean has(Player p, String id) {
        for (int slot = 0; slot < p.getInventory().getContainerSize(); slot++) {
            ItemStack stack = p.getInventory().getItem(slot);
            if (!stack.isEmpty() && id.equals(item(stack))) return true;
        }
        return !p.getOffhandItem().isEmpty() && id.equals(item(p.getOffhandItem()));
    }

    private static String item(ItemStack stack) {
        return stack == null || stack.isEmpty() ? "empty" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }
    private static String num(double n) {
        return Double.isFinite(n) ? String.format(Locale.ROOT, "%.3f", n) : "null";
    }
    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }
    private static void event(StringBuilder events, String value) {
        if (events.length() > 1) events.append(',');
        events.append(value);
    }
    private static void write(String line) {
        if (writer == null) return;
        try { writer.write(line); writer.newLine(); }
        catch (IOException e) {
            System.err.println("[BotRinex Recorder] Write failed: " + e.getMessage());
            stop();
        }
    }
    private static void stop() {
        if (writer == null) return;
        try {
            write("{\"type\":\"session_end\",\"ticks\":" + tick
                + ",\"duration_ms\":" + (System.currentTimeMillis() - startedAt) + "}");
            writer.flush();
            writer.close();
        } catch (IOException e) {
            System.err.println("[BotRinex Recorder] Close failed: " + e.getMessage());
        } finally {
            writer = null;
            previousBlocks.clear();
        }
    }
}
