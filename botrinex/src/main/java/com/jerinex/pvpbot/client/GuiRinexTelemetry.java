package com.jerinex.pvpbot.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Client-side observer for GuiRinex. It records only information available to this client.
 * It cannot inspect a remote player's private inventory, key presses, or hidden state.
 */
public final class GuiRinexTelemetry {
    private static boolean enabled;
    private static boolean recording;
    private static boolean showCombat = true;
    private static boolean showMovement = true;
    private static boolean showTarget = true;
    private static boolean showItems = true;
    private static boolean showBps = true;

    private static long tick;
    private static double previousX, previousY, previousZ;
    private static boolean hasPreviousPosition;
    private static boolean previousAttackDown;
    private static boolean previousJumpDown;
    private static boolean previousUsing;
    private static boolean previousShieldUse;
    private static float previousHealth = -1.0F;
    private static float previousTargetHealth = -1.0F;
    private static int ticksSinceAttack = 999;
    private static int ticksSinceJump = 999;
    private static String previousHealthBand = "unknown";
    private static String previousTargetWeapon = "unknown";
    private static String lastAttackContext = "none";
    private static boolean hitThisTick;
    private static String lastEvent = "none";
    private static String lastHitType = "none";
    private static String lastOpponentHitType = "unknown";
    private static String lastUsedItem = "none";
    private static String lastAim = "none";
    private static double lastHitRange = -1.0;
    private static double lastOpponentHitRange = -1.0;
    private static String previousMainItem = "";
    private static int previousMainCount = -1;
    private static String previousOffItem = "";
    private static int previousOffCount = -1;
    private static int placementsThisSecond;
    private static int blocksPerSecond;
    private static int bpsWindowTicks;
    private static final List<String> pendingRows = new ArrayList<>();
    private static Path activeFile;

    private GuiRinexTelemetry() {}

    public static void init() {
        registerCommands();
        registerEvents();
    }

    private static void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("guirinex")
                .then(ClientCommandManager.literal("true").executes(ctx -> {
                    enabled = true;
                    ctx.getSource().sendFeedback(Component.literal("§8[§bGuiRinex§8] §aHUD enabled."));
                    return 1;
                }))
                .then(ClientCommandManager.literal("false").executes(ctx -> {
                    enabled = false;
                    ctx.getSource().sendFeedback(Component.literal("§8[§bGuiRinex§8] §cHUD disabled."));
                    return 1;
                }))
                .then(ClientCommandManager.literal("customize").executes(ctx -> {
                    Minecraft.getInstance().execute(() -> Minecraft.getInstance().setScreen(new CustomizeScreen()));
                    return 1;
                }))
                .executes(ctx -> {
                    enabled = !enabled;
                    ctx.getSource().sendFeedback(Component.literal("§8[§bGuiRinex§8] §7HUD: " + (enabled ? "§aON" : "§cOFF")));
                    return 1;
                })
            );
            dispatcher.register(ClientCommandManager.literal("record")
                .then(ClientCommandManager.literal("true").executes(ctx -> {
                    startRecording();
                    ctx.getSource().sendFeedback(Component.literal("§8[§bGuiRinex§8] §aRecording started."));
                    return 1;
                }))
                .then(ClientCommandManager.literal("false").executes(ctx -> {
                    stopRecording();
                    ctx.getSource().sendFeedback(Component.literal("§8[§bGuiRinex§8] §cRecording stopped."));
                    return 1;
                }))
                .executes(ctx -> {
                    if (recording) stopRecording(); else startRecording();
                    ctx.getSource().sendFeedback(Component.literal("§8[§bGuiRinex§8] §7Recording: " + (recording ? "§aON" : "§cOFF")));
                    return 1;
                })
            );
        });
    }

    private static void registerEvents() {
        AttackEntityCallback.EVENT.register((attacker, level, hand, target, hitResult) -> {
            if (!level.isClientSide() || attacker != Minecraft.getInstance().player) return InteractionResult.PASS;
            hitThisTick = true;
            if (target instanceof Player opponent) {
                lastHitRange = attacker.distanceTo(opponent);
                lastHitType = classifyHit(attacker);
                lastAttackContext = "self_hp=" + oneDecimal(attacker.getHealth())
                    + "|target_hp=" + oneDecimal(opponent.getHealth())
                    + "|self_weapon=" + itemName(attacker.getMainHandItem())
                    + "|target_weapon=" + itemName(opponent.getMainHandItem())
                    + "|fall=" + oneDecimal(attacker.fallDistance)
                    + "|vy=" + oneDecimal(attacker.getDeltaMovement().y);
                ticksSinceAttack = 0;
                lastEvent = "ATTACK_ATTEMPT:" + lastHitType;
            } else {
                lastHitType = "entity";
                lastEvent = "HIT_ENTITY";
            }
            return InteractionResult.PASS;
        });

        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (world.isClientSide() && player == Minecraft.getInstance().player) {
                ItemStack used = player.getItemInHand(hand);
                if (used.getItem() instanceof BlockItem) {
                    placementsThisSecond++;
                    lastUsedItem = itemName(used);
                    lastEvent = "PLACE:" + lastUsedItem;
                }
            }
            return InteractionResult.PASS;
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) {
                hasPreviousPosition = false;
                previousHealth = -1.0F;
                return;
            }
            tick++;
            Player player = client.player;
            hitThisTick = false;

            Entity aimed = client.hitResult instanceof EntityHitResult entityHit ? entityHit.getEntity() : null;
            Player opponent = aimed instanceof Player p && p != player ? p : nearestVisiblePlayer(client, player);
            updateAim(client);
            boolean attackDown = client.options.keyAttack.isDown();
            boolean jumpDown = client.options.keyJump.isDown();
            if (attackDown && !previousAttackDown && !hitThisTick) {
                lastEvent = "SWING_OR_MISS";
                lastHitType = "miss";
            }
            if (jumpDown && !previousJumpDown) {
                ticksSinceJump = 0;
                lastEvent = ticksSinceAttack <= 4 ? "UPPERCUT_JUMP_AFTER_ATTACK" : "JUMP";
            }
            if (ticksSinceAttack < 999) ticksSinceAttack++;
            if (ticksSinceJump < 999) ticksSinceJump++;
            previousAttackDown = attackDown;
            previousJumpDown = jumpDown;

            boolean using = player.isUsingItem();
            ItemStack usedStack = using ? player.getUseItem() : ItemStack.EMPTY;
            boolean shieldUse = using && (usedStack.getItem() instanceof ShieldItem);
            if (using && !previousUsing) {
                lastUsedItem = itemName(usedStack);
                lastEvent = shieldUse ? "SHIELD_USE_START" : "USE_START:" + lastUsedItem;
            } else if (!using && previousUsing) {
                lastEvent = "USE_STOP:" + lastUsedItem;
            }
            if (shieldUse && !previousShieldUse) lastEvent = "SHIELD_RAISE";
            if (!shieldUse && previousShieldUse) lastEvent = "SHIELD_RELEASE";
            previousUsing = using;
            previousShieldUse = shieldUse;

            boolean tookDamage = previousHealth >= 0 && player.getHealth() < previousHealth;
            if (tookDamage) {
                String incomingWeapon = opponent == null ? "unknown" : weaponClass(opponent.getMainHandItem());
                lastEvent = "TOOK_DAMAGE_FROM:" + incomingWeapon;
                if (opponent != null) {
                    lastOpponentHitType = classifyHit(opponent);
                    lastOpponentHitRange = player.distanceTo(opponent);
                } else {
                    lastOpponentHitType = "unknown_attacker";
                    lastOpponentHitRange = -1.0;
                }
            }
            previousHealth = player.getHealth();
            String currentHealthBand = healthBand(player.getHealth());
            if (!currentHealthBand.equals(previousHealthBand)) {
                if (!tookDamage) lastEvent = "SELF_HP_BAND:" + currentHealthBand;
                previousHealthBand = currentHealthBand;
            }

            ItemStack mainNow = player.getMainHandItem();
            ItemStack offNow = player.getOffhandItem();
            String mainName = itemName(mainNow), offName = itemName(offNow);
            if (previousMainItem.equals(mainName) && previousMainCount > mainNow.getCount()) {
                lastUsedItem = mainName;
                lastEvent = "ITEM_USE:" + mainName;
            }
            if (previousOffItem.equals(offName) && previousOffCount > offNow.getCount()) {
                lastUsedItem = offName;
                lastEvent = "OFFHAND_USE:" + offName;
            }
            previousMainItem = mainName; previousMainCount = mainNow.getCount();
            previousOffItem = offName; previousOffCount = offNow.getCount();

            if (opponent != null) {
                String targetWeapon = weaponClass(opponent.getMainHandItem());
                if (!targetWeapon.equals(previousTargetWeapon)) {
                    lastEvent = "OPPONENT_WEAPON_CHANGE:" + targetWeapon;
                    previousTargetWeapon = targetWeapon;
                }
                if (previousTargetHealth >= 0 && opponent.getHealth() < previousTargetHealth) {
                    lastEvent = "OPPONENT_HP_LOSS";
                }
                previousTargetHealth = opponent.getHealth();
            } else {
                previousTargetHealth = -1.0F;
                previousTargetWeapon = "unknown";
            }

            double x = player.getX(), y = player.getY(), z = player.getZ();
            double dx = hasPreviousPosition ? x - previousX : 0.0;
            double dy = hasPreviousPosition ? y - previousY : 0.0;
            double dz = hasPreviousPosition ? z - previousZ : 0.0;
            double movementBps = Math.sqrt(dx * dx + dz * dz) * 20.0;
            previousX = x; previousY = y; previousZ = z; hasPreviousPosition = true;

            bpsWindowTicks++;
            if (bpsWindowTicks >= 20) {
                blocksPerSecond = placementsThisSecond;
                placementsThisSecond = 0;
                bpsWindowTicks = 0;
            }

            if (recording) {
                pendingRows.add(buildRow(client, player, opponent, dx, dy, dz, movementBps));
                if (pendingRows.size() >= 20) flushRows();
            }
        });

        HudRenderCallback.EVENT.register((graphics, tickCounter) -> {
            if (!enabled) return;
            Minecraft client = Minecraft.getInstance();
            if (client.player == null) return;
            renderHud(graphics, client);
        });
    }

    private static Player nearestVisiblePlayer(Minecraft client, Player self) {
        if (client.level == null) return null;
        Player best = null;
        double bestDistance = 12.0;
        for (Player candidate : client.level.players()) {
            if (candidate == self || !candidate.isAlive()) continue;
            double distance = self.distanceTo(candidate);
            if (distance < bestDistance) { best = candidate; bestDistance = distance; }
        }
        return best;
    }

    private static void updateAim(Minecraft client) {
        HitResult hit = client.hitResult;
        if (hit == null || hit.getType() == HitResult.Type.MISS) {
            lastAim = "air";
        } else if (hit instanceof EntityHitResult entityHit) {
            Entity entity = entityHit.getEntity();
            lastAim = "entity:" + entity.getName().getString();
        } else if (hit instanceof BlockHitResult blockHit && client.level != null) {
            lastAim = "block:" + client.level.getBlockState(blockHit.getBlockPos()).getBlock().getName().getString();
        } else {
            lastAim = hit.getType().name().toLowerCase(Locale.ROOT);
        }
    }

    private static String classifyHit(Player player) {
        // Falling + positive fall distance at attack time is a candidate, not server confirmation.
        if (!player.onGround() && player.fallDistance > 0.0F
                && player.getDeltaMovement().y < 0.0 && !player.isInWater()
                && !player.isPassenger() && !player.isFallFlying()) return "falling_crit_candidate";
        if (player.isSprinting()) return "sprint";
        return "normal";
    }

    private static String healthBand(float health) {
        if (health <= 2.0F) return "0-2";
        if (health <= 4.0F) return "2-4";
        if (health <= 6.0F) return "4-6";
        if (health <= 8.0F) return "6-8";
        if (health <= 10.0F) return "8-10";
        if (health <= 14.0F) return "10-14";
        if (health <= 18.0F) return "14-18";
        return "18-20+";
    }

    private static String weaponClass(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "empty";
        String id = stack.getItem().toString().toLowerCase(Locale.ROOT);
        if (id.contains("axe")) return "axe";
        if (id.contains("sword")) return "sword";
        if (id.contains("mace")) return "mace";
        if (id.contains("trident")) return "trident";
        if (id.contains("spear")) return "spear";
        return "other:" + clean(id);
    }

    private static String buildRow(Minecraft client, Player player, Player opponent,
                                   double dx, double dy, double dz, double movementBps) {
        String targetName = opponent == null ? "none" : clean(opponent.getName().getString());
        double distance = opponent == null ? -1.0 : player.distanceTo(opponent);
        String targetItem = opponent == null ? "unknown" : itemName(opponent.getMainHandItem());
        String targetState = opponent == null ? "unknown" :
            "hp=" + oneDecimal(opponent.getHealth()) + ",blocking=" + opponent.isBlocking()
            + ",using=" + opponent.isUsingItem() + ",hurt=" + opponent.hurtTime;
        String movement = String.join("+",
            client.options.keyUp.isDown() ? "W" : "",
            client.options.keyDown.isDown() ? "S" : "",
            client.options.keyLeft.isDown() ? "A" : "",
            client.options.keyRight.isDown() ? "D" : "",
            client.options.keyJump.isDown() ? "JUMP" : "",
            client.options.keyShift.isDown() ? "SNEAK" : "",
            client.options.keySprint.isDown() ? "SPRINT" : "");
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        boolean holdingFood = main.has(net.minecraft.core.component.DataComponents.FOOD)
            || off.has(net.minecraft.core.component.DataComponents.FOOD);
        boolean baitLikely = holdingFood && opponent != null && distance >= 3.0 && distance <= 6.0
            && player.getHealth() >= opponent.getHealth();
        double verticalVelocity = player.getDeltaMovement().y;
        boolean falling = !player.onGround() && verticalVelocity < 0.0 && player.fallDistance > 0.0F;
        boolean rising = !player.onGround() && verticalVelocity > 0.0;
        String movementPhase = player.onGround() ? "grounded" : falling ? "falling" : rising ? "rising" : "airborne";
        String targetWeaponClass = opponent == null ? "unknown" : weaponClass(opponent.getMainHandItem());
        String selfWeaponClass = weaponClass(main);
        String actionContext = "hp_band=" + healthBand(player.getHealth())
            + "|self_weapon=" + selfWeaponClass
            + "|opp_weapon=" + targetWeaponClass
            + "|opp_blocking=" + (opponent != null && opponent.isBlocking())
            + "|opp_using=" + (opponent != null && opponent.isUsingItem())
            + "|falling=" + falling + "|rising=" + rising
            + "|ticks_since_jump=" + ticksSinceJump
            + "|ticks_since_attack=" + ticksSinceAttack
            + "|bait_likely=" + baitLikely;
        return tick + "," + System.currentTimeMillis() + "," + oneDecimal(player.getX()) + ","
            + oneDecimal(player.getY()) + "," + oneDecimal(player.getZ()) + ","
            + oneDecimal(dx) + "," + oneDecimal(dy) + "," + oneDecimal(dz) + ","
            + oneDecimal(movementBps) + "," + blocksPerSecond + "," + clean(movement) + ","
            + oneDecimal(player.getHealth()) + "," + player.getFoodData().getFoodLevel() + ","
            + itemName(main) + "," + itemName(off) + "," + player.isUsingItem() + ","
            + clean(lastUsedItem) + "," + clean(lastAim) + "," + clean(lastEvent) + ","
            + clean(lastHitType) + "," + clean(lastOpponentHitType) + "," + oneDecimal(lastHitRange) + "," + oneDecimal(lastOpponentHitRange) + ","
            + targetName + "," + oneDecimal(distance) + "," + (opponent == null ? -1 : oneDecimal(opponent.getHealth())) + ","
            + targetItem + "," + clean(targetState) + "," + baitLikely + ","
            + player.onGround() + "," + oneDecimal(verticalVelocity) + "," + oneDecimal(player.fallDistance) + ","
            + movementPhase + "," + falling + "," + rising + "," + ticksSinceJump + "," + ticksSinceAttack + ","
            + healthBand(player.getHealth()) + "," + selfWeaponClass + "," + targetWeaponClass + ","
            + clean(lastAttackContext) + "," + clean(actionContext);
    }

    private static void renderHud(GuiGraphics g, Minecraft client) {
        Player p = client.player;
        Player opponent = nearestVisiblePlayer(client, p);
        int x = 8, y = 8, width = 210, line = 11;
        int rows = 1 + (showCombat ? 4 : 0) + (showMovement ? 2 : 0) + (showTarget ? 3 : 0) + (showItems ? 2 : 0) + (showBps ? 1 : 0);
        g.fill(x - 4, y - 4, x + width, y + rows * line + 4, 0x99070712);
        g.drawString(client.font, "GuiRinex " + (recording ? "§cREC" : "§7LIVE"), x, y, 0x55DDFF, false);
        y += line;
        if (showCombat) {
            g.drawString(client.font, "Last: " + lastEvent, x, y, 0xFFFFFF, false); y += line;
            g.drawString(client.font, "My hit: " + lastHitType + "  Opp: " + lastOpponentHitType, x, y, 0xFFFFFF, false); y += line;
            g.drawString(client.font, "Hit range: " + oneDecimal(lastHitRange) + "  Type: " + lastHitType, x, y, 0xFFFFFF, false); y += line;
            g.drawString(client.font, "Fall: " + oneDecimal(p.fallDistance) + " Vy: " + oneDecimal(p.getDeltaMovement().y)
                + " " + (!p.onGround() && p.getDeltaMovement().y < 0 ? "FALLING" : p.onGround() ? "GROUND" : "RISING"), x, y, 0xFFFFFF, false); y += line;
        }
        if (showMovement) {
            g.drawString(client.font, "Movement: " + movementLabel(client), x, y, 0xFFFFFF, false); y += line;
            g.drawString(client.font, "HP: " + oneDecimal(p.getHealth()) + "  Food: " + p.getFoodData().getFoodLevel(), x, y, 0xFFFFFF, false); y += line;
        }
        if (showTarget) {
            g.drawString(client.font, "Target: " + (opponent == null ? "none" : opponent.getName().getString()), x, y, 0xFFFFFF, false); y += line;
            g.drawString(client.font, "Distance: " + (opponent == null ? "--" : oneDecimal(p.distanceTo(opponent))) + " blocks", x, y, 0xFFFFFF, false); y += line;
            g.drawString(client.font, "Target HP: " + (opponent == null ? "--" : oneDecimal(opponent.getHealth())), x, y, 0xFFFFFF, false); y += line;
        }
        if (showItems) {
            g.drawString(client.font, "Main: " + itemName(p.getMainHandItem()), x, y, 0xFFFFFF, false); y += line;
            g.drawString(client.font, "Off: " + itemName(p.getOffhandItem()) + "  Using: " + p.isUsingItem(), x, y, 0xFFFFFF, false); y += line;
        }
        if (showBps) g.drawString(client.font, "Blocks/s: " + blocksPerSecond, x, y, 0xFFFFFF, false);
    }

    private static String movementLabel(Minecraft c) {
        List<String> keys = new ArrayList<>();
        if (c.options.keyUp.isDown()) keys.add("W");
        if (c.options.keyDown.isDown()) keys.add("S");
        if (c.options.keyLeft.isDown()) keys.add("A");
        if (c.options.keyRight.isDown()) keys.add("D");
        if (c.options.keyJump.isDown()) keys.add("JUMP");
        if (c.options.keyShift.isDown()) keys.add("SNEAK");
        if (c.options.keySprint.isDown()) keys.add("SPRINT");
        return keys.isEmpty() ? "idle" : String.join("+", keys);
    }

    private static void startRecording() {
        if (recording) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            Path dir = mc.gameDirectory.toPath().resolve("guirinex").resolve("recordings");
            Files.createDirectories(dir);
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            activeFile = dir.resolve("guirinex-" + stamp + ".csv");
            Files.writeString(activeFile,
                "tick,time_ms,x,y,z,dx,dy,dz,movement_blocks_per_second,blocks_placed_per_second,keys,hp,hunger,main_hand,offhand,using_item,last_used_item,aim,last_event,my_hit_type,opponent_hit_type,my_hit_range,opponent_hit_range,target_name,target_distance,target_hp,target_main_hand,target_observed_state,bait_likely,on_ground,vertical_velocity,fall_distance,movement_phase,is_falling,is_rising,ticks_since_jump,ticks_since_attack,self_hp_band,self_weapon_class,target_weapon_class,last_attack_context,action_context\n",
                StandardCharsets.UTF_8);
            recording = true;
        } catch (IOException e) {
            System.err.println("[GuiRinex] Could not start recording: " + e.getMessage());
        }
    }

    private static void stopRecording() {
        if (!recording) return;
        flushRows();
        recording = false;
        activeFile = null;
    }

    private static void flushRows() {
        if (activeFile == null || pendingRows.isEmpty()) return;
        try {
            Files.write(activeFile, pendingRows, StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.APPEND);
            pendingRows.clear();
        } catch (IOException e) {
            System.err.println("[GuiRinex] Could not write recording: " + e.getMessage());
        }
    }

    private static String itemName(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "empty";
        return clean(stack.getItem().toString());
    }

    private static String clean(String value) {
        if (value == null) return "";
        return value.replace(",", "_").replace("\n", " ").replace("\r", " ").replace("\"", "'");
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static final class CustomizeScreen extends Screen {
        protected CustomizeScreen() { super(Component.literal("GuiRinex Customize")); }

        @Override
        protected void init() {
            int x = this.width / 2 - 100;
            int y = this.height / 4;
            addRenderableWidget(Button.builder(label("HUD", enabled), b -> { enabled = !enabled; b.setMessage(label("HUD", enabled)); }).bounds(x, y, 200, 20).build());
            y += 25;
            addRenderableWidget(Button.builder(label("Combat", showCombat), b -> { showCombat = !showCombat; b.setMessage(label("Combat", showCombat)); }).bounds(x, y, 200, 20).build());
            y += 25;
            addRenderableWidget(Button.builder(label("Movement", showMovement), b -> { showMovement = !showMovement; b.setMessage(label("Movement", showMovement)); }).bounds(x, y, 200, 20).build());
            y += 25;
            addRenderableWidget(Button.builder(label("Target", showTarget), b -> { showTarget = !showTarget; b.setMessage(label("Target", showTarget)); }).bounds(x, y, 200, 20).build());
            y += 25;
            addRenderableWidget(Button.builder(label("Items", showItems), b -> { showItems = !showItems; b.setMessage(label("Items", showItems)); }).bounds(x, y, 200, 20).build());
            y += 25;
            addRenderableWidget(Button.builder(label("Blocks/s", showBps), b -> { showBps = !showBps; b.setMessage(label("Blocks/s", showBps)); }).bounds(x, y, 200, 20).build());
            y += 30;
            addRenderableWidget(Button.builder(Component.literal(recording ? "Stop recording" : "Start recording"), b -> {
                if (recording) stopRecording(); else startRecording();
                b.setMessage(Component.literal(recording ? "Stop recording" : "Start recording"));
            }).bounds(x, y, 200, 20).build());
            y += 25;
            addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(x, y, 200, 20).build());
        }

        private static Component label(String name, boolean value) {
            return Component.literal(name + ": " + (value ? "ON" : "OFF"));
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics, mouseX, mouseY, partialTick);
            graphics.drawCenteredString(font, title, width / 2, 24, 0xFFFFFF);
            super.render(graphics, mouseX, mouseY, partialTick);
        }
    }
}
