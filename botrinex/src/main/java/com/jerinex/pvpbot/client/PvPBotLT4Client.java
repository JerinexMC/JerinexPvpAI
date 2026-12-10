package com.jerinex.pvpbot.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.Collection;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class PvPBotLT4Client implements ClientModInitializer {

    // 7.127 blocks/sec at 20 TPS -> 7.127 / 20.0 = 0.35635 base movement_speed
    private static final double FORWARD_SPEED_7127_BASE = 7.127 / 20.0;
    private static final double DEFAULT_MOVEMENT_SPEED_BASE = 0.10;

    private static boolean strafeEnabled = true;
    private static boolean critEnabled = true;
    private static boolean spacingEnabled = false;
    private static boolean stunEnabled = false;
    private static boolean aggroEnabled = true;
    private static boolean cobwebEnabled = true;
    private static boolean jumpResetEnabled = true;
    private static boolean dodgeWebEnabled = true;
    private static boolean anklesEnabled = true;
    private static boolean jumpCopyEnabled = true;
    private static boolean headWebbingEnabled = true;
    private static boolean webBubbleEnabled = true;
    private static boolean windChargesEnabled = true;
    private static boolean spearEnabled = true;
    private static boolean pearlAggroEnabled = true;

    private static final int MAX_CONTROLLED_BOTS = 10;
    private static String botName = "Bot";
    private static final Set<String> botExceptions = new HashSet<>(Set.of("Jerinex", "Mugm_"));
    private static final Set<UUID> controlledBotUuids = new HashSet<>();
    private static final Map<UUID, BotControllerState> botControllerStates = new HashMap<>();
    private static BotControllerState defaultBotControllerState;
    private static int axeShieldReleaseCooldownTicks = 0;
    private static UUID lockedOpponentUuid = null;
    private static final Set<UUID> aggressiveOpponents = new HashSet<>();

    // Single movement command arbiter state per tick
    private static String activeMoveCommand = null;
    private static boolean forwardSpeed7127Active = false;

    // Temporary cobweb timers (1.2s = 24 ticks)
    private static final List<TimedCobweb> timedCobwebs = new ArrayList<>();

    private record TimedCobweb(BlockPos pos, int ticksRemaining) {
    }

    // PearlAggro state
    private static int pearlAggroCooldownTicks = 0;
    private static boolean botPearlInFlight = false;
    private static int botPearlFlightTicks = 0;
    private static boolean botPearlJumpedOnLanding = false;

    // Hitselect state

    // Headwebbing & pressure plate trap
    private static final int HEADWEBBING_COOLDOWN_TICKS = 60;
    private static int headWebbingCooldownRemaining = 0;
    private static int pressurePlateTrapCooldown = 0;
    private static boolean sneakingForHeadweb = false;
    private static float prevOpponentHealth = -1.0F;

    // WebBubble state
    private static final int WEBBUBBLE_COOLDOWN_TICKS = 200;
    private static int webBubbleCooldownRemaining = 0;
    private static int webBubblePhase = 0;
    private static int webBubblePhaseTicks = 0;
    private static BlockPos webBubbleTargetBlock = null;

    // Eating sound illusion state
    private static int foodEatSoundTicks = 0;

    // WindCharge & Spear tech state
    private static final int WINDCHARGE_TECH_COOLDOWN_TICKS = 80;
    private static final int SPEAR_TECH_COOLDOWN_TICKS = 80;
    private static int windChargeTechCooldownRemaining = 0;
    private static int spearTechCooldownRemaining = 0;
    private static int lowHpAutoFoodCooldown = 0;
    private static int lowHpGappleCycleCooldownTicks = 0;
    private static int lowHpGappleHoldTicksRemaining = 0;
    private static boolean lowHpGappleHoldActive = false;
    private static int lowHpGappleReturnHotbarIndex = -1;
    private static int lowHpGappleMovedInventorySlot = -1;
    private static int lowHpGappleStorageSlot = -1;
    private static int lowHpGappleHotbarIndex = -1;
    private static boolean spearAttackSpeedApplied = false;

    private static int windChargeTechStep = 0;
    private static int windChargeHotbarSlot = -1;
    private static int windChargeHoldGappleTicks = 0;
    private static int windChargeStrafeTicks = 0;
    private static String windChargeStrafeDir = null;
    private static int pendingPostWindChargeSpearTicks = -1;

    private static int spearTechStep = 0;
    private static int spearHoldTicksElapsed = 0;
    private static int spearActiveSlot = -1;
    private static int spearReturnFoodSlot = -1;

    // Elytra + wind-charge retreat sequence (only against an Elytra opponent).
    private static int elytraRetreatStep = 0;
    private static int elytraRetreatTicks = 0;
    private static int elytraRetreatSlot = -1;
    private static int elytraRetreatTempSlot = -1;
    private static int elytraRetreatWindSlot = -1;
    private static int elytraRetreatFoodSlot = -1;


    // Strafe & post-hit tap-back states
    private static int strafeTicksRemaining = 0;
    private static String strafeSideDir = null;
    private static int postHitBackStep = 0;

    // Spin around opponent state (no jump continuous; uses move left)
    private static int spinTicksRemaining = 0;
    private static int spinCooldownTicks = 40;

    // Un-surround backward step state
    private static int surroundEscapeTicks = 0;
    private static int surroundEscapeCooldown = 0;
    private static String surroundEscapeSideDir = null;

    // Aggro & spacing states
    private static int aggroActiveTicks = 0;
    private static int aggroCooldownTicks = 0;
    private static int aggroJumpCooldownTicks = 0;
    private static String aggroSideMoveDir = null;
    private static String webCombatSideDir = "move left";
    private static boolean wasBothWebbed = false;
    private static int idleJumpCooldownTicks = 0;
    private static boolean webJumpLeftActive = false;
    private static boolean superSpacingMode = false;
    private static boolean superSpacingBacking = false;

    // Dodgeweb state
    private static int dodgeMoveTicksRemaining = 0;
    private static boolean dodgeMovingLeft = false;
    private static boolean dodgeMovingRight = false;
    private static int dodgeCooldownTicks = 0;

    // Counter-web / windcharge state (no water escape)
    private static final int WEB_COUNTER_COOLDOWN_TICKS = 100;
    private static int webCounterCooldownRemaining = 0;
    private static int pendingCounterCobTicks = -1;
    private static int pendingWindChargeStep = 0;
    private static int pendingWindChargeSlot = -1;

    // Ankles breaker & random WASD juke state
    private static int anklesTicksRemaining = 0;
    private static int anklesCooldownTicks = 0;
    private static String anklesMoveDir = null;
    private static int randomWasdTicksRemaining = 0;
    private static int randomWasdCooldownTicks = 25;

    // Spacing / low-HP cobweb + gapple retreat state
    private static final int SPACING_COOLDOWN_TICKS = 400;
    private static int spacingCooldownRemaining = 0;
    private static int cobwebDelayTicks = -1;
    private static boolean spacingRetreatingWithGapple = false;
    private static int gappleRetreatTicks = 0;

    // Cobweb, hitweb & stunweb state
    private static final Map<Integer, Integer> trackedCobwebSlots = new HashMap<>();
    private static int estimatedOpponentCobwebs = 64;
    private static int cobwebCooldownTicks = 0;
    private static int closeCobwebCooldownTicks = 0;
    private static int botHitCounter = 0;
    private static int nextHitwebThreshold = 6;
    private static int pendingHitwebTicks = -1;
    private static boolean pendingHitwebBehindDown = false;
    private static boolean pendingStunWeb = false;
    private static boolean prevOpponentOnGround = true;

    // Bot shielding state
    private static boolean botForcedShieldActive = false;
    private static int botShieldHoldTicks = 0;
    private static int botShieldCooldownTicks = 0;
    private static int lastShieldJumpTick = -100;
    private static boolean wasBotBlocking = false;
    private static int pendingShieldReholdTicks = -1;
    private static int shieldPunishCooldownTicks = 0;
    private static int shieldFullChargeTapCooldownTicks = 0;
    private static boolean wasOpponentShielding = false;
    private static UUID shieldObservedOpponentUuid = null;
    private static boolean wasOpponentSwingingAtShield = false;
    private static int shieldBreakAttackDelay = -1;
    private static int stunWebAttackDelay = -1;
    private static int stunWebPlaceDelay = -1;
    private static int pendingPunishWebTicks = -1;
    private static boolean wasBotTouchingCobweb = false;
    private static boolean healWebAttemptedThisJump = false;
    private static boolean predictWebAttemptedThisJump = false;
    private static int critJumpCooldownTicks = 0;
    private static boolean pendingCritJumpAfterLanding = false;
    private static boolean pendingCritJumpSawAirborne = false;
    private static int blockClimbCooldownTicks = 0;
    private static int blockClimbStep = 0;
    private static int blockClimbDelay = -1;
    private static int blockClimbSlot = -1;
    private static int blockClimbReturnHotbarIndex = -1;
    private static int blockClimbMovedInventorySlot = -1;
    private static int blockClimbStorageSlot = -1;
    private static int blockClimbHotbarIndex = -1;

    // Jumpreset state
    private static int pendingJumpResetTicks = -1;

    // Food buff trigger tracking
    private static boolean wasHoldingGapples = false;
    private static boolean wasHoldingOtherFood = false;
    private static int foodBuffCooldownTicks = 0;

    // Swing & hit tracking
    private static int lastBotSwingTick = -100;
    private static UUID lastTrackedHitTargetUuid = null;
    private static float lastTrackedHitTargetHealth = -1.0F;
    private static int lastTrackedHitTargetHurtTime = 0;
    private static float prevBotHealth = -1.0F;
    private static int clientTicks = 0;
    private static final Random RANDOM = new Random();

    private enum CobwebType {
        PREDICT_JUMP,
        HITWEB,
        STUNWEB,
        HEALWEB,
        PUNISHWEB,
        SPACING_LOW_HP,
        HEADWEBBING,
        WEBBUBBLE
    }

    @Override
    public void onInitializeClient() {
        loadBotExceptions();
        registerCommands();
        registerDisconnectCleanup();
        registerHitListener();
        registerTickLoop();
    }

    private void loadBotExceptions() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("jerinexpvpai-exceptions.txt");
        try {
            if (Files.exists(file)) {
                botExceptions.clear();
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    String name = line.trim();
                    if (!name.isEmpty() && !name.startsWith("#")) botExceptions.add(name);
                }
            } else {
                saveBotExceptions();
            }
        } catch (IOException exception) {
            System.err.println("[JerinexPvPAI] Could not load bot exceptions: " + exception.getMessage());
        }
    }

    private void saveBotExceptions() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("jerinexpvpai-exceptions.txt");
        try {
            Files.createDirectories(file.getParent());
            List<String> lines = new ArrayList<>();
            lines.add("# Players excluded from automatic bot control; one username per line.");
            botExceptions.stream().sorted(String.CASE_INSENSITIVE_ORDER).forEach(lines::add);
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            System.err.println("[JerinexPvPAI] Could not save bot exceptions: " + exception.getMessage());
        }
    }

    private String findExceptionName(String name) {
        for (String existing : botExceptions) {
            if (existing.equalsIgnoreCase(name)) return existing;
        }
        return null;
    }

    private void registerDisconnectCleanup() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> resetAllState(client));
    }

    private void resetAllState(Minecraft client) {
        cancelStrafe(client);
        stopSpinAround(client);
        stopSurroundEscape(client);
        clearWebCombatStates(client);
        stopBotForcedShield(client);
        stopAnklesBreaker(client);
        stopRandomWasd(client);
        stopBotMove(client);
        clearSpearAttackSpeed(client);
        timedCobwebs.clear();
        controlledBotUuids.clear();
        botControllerStates.clear();
        defaultBotControllerState = null;
        pearlAggroCooldownTicks = 0;
        botPearlInFlight = false;
        botPearlFlightTicks = 0;
        botPearlJumpedOnLanding = false;
        postHitBackStep = 0;
        closeCobwebCooldownTicks = 0;
        if (sneakingForHeadweb && client != null && client.player != null) {
            sendCommand(client, "player " + botName + " unsneak");
        }
        sneakingForHeadweb = false;
        webBubbleCooldownRemaining = 0;
        webBubblePhase = 0;
        webBubblePhaseTicks = 0;
        webBubbleTargetBlock = null;
        foodEatSoundTicks = 0;
        windChargeTechCooldownRemaining = 0;
        spearTechCooldownRemaining = 0;
        lowHpAutoFoodCooldown = 0;
        lowHpGappleCycleCooldownTicks = 0;
        lowHpGappleHoldTicksRemaining = 0;
        lowHpGappleHoldActive = false;
        lowHpGappleReturnHotbarIndex = -1;
        lowHpGappleMovedInventorySlot = -1;
        lowHpGappleStorageSlot = -1;
        lowHpGappleHotbarIndex = -1;
        windChargeTechStep = 0;
        windChargeHotbarSlot = -1;
        windChargeHoldGappleTicks = 0;
        windChargeStrafeTicks = 0;
        windChargeStrafeDir = null;
        pendingPostWindChargeSpearTicks = -1;
        spearTechStep = 0;
        spearHoldTicksElapsed = 0;
        spearActiveSlot = -1;
        spearReturnFoodSlot = -1;
        headWebbingCooldownRemaining = 0;
        pressurePlateTrapCooldown = 0;
        prevOpponentHealth = -1.0F;
        aggroActiveTicks = 0;
        aggroCooldownTicks = 0;
        aggroSideMoveDir = null;
        idleJumpCooldownTicks = 0;
        dodgeMoveTicksRemaining = 0;
        dodgeMovingLeft = false;
        dodgeMovingRight = false;
        dodgeCooldownTicks = 0;
        webCounterCooldownRemaining = 0;
        pendingCounterCobTicks = -1;
        pendingWindChargeStep = 0;
        pendingWindChargeSlot = -1;
        botShieldCooldownTicks = 0;
        aggressiveOpponents.clear();
        spacingRetreatingWithGapple = false;
        gappleRetreatTicks = 0;
        cobwebDelayTicks = -1;
        pendingJumpResetTicks = -1;
        pendingHitwebTicks = -1;
        pendingStunWeb = false;
        wasBotBlocking = false;
        pendingShieldReholdTicks = -1;
        shieldPunishCooldownTicks = 0;
        shieldFullChargeTapCooldownTicks = 0;
        wasOpponentShielding = false;
        shieldObservedOpponentUuid = null;
        wasOpponentSwingingAtShield = false;
        shieldBreakAttackDelay = -1;
        stunWebAttackDelay = -1;
        stunWebPlaceDelay = -1;
        pendingPunishWebTicks = -1;
        wasBotTouchingCobweb = false;
        healWebAttemptedThisJump = false;
        predictWebAttemptedThisJump = false;
        critJumpCooldownTicks = 0;
        pendingCritJumpAfterLanding = false;
        pendingCritJumpSawAirborne = false;
        blockClimbCooldownTicks = 0;
        blockClimbStep = 0;
        blockClimbDelay = -1;
        blockClimbSlot = -1;
        blockClimbReturnHotbarIndex = -1;
        blockClimbMovedInventorySlot = -1;
        blockClimbStorageSlot = -1;
        blockClimbHotbarIndex = -1;
        wasHoldingGapples = false;
        wasHoldingOtherFood = false;
        foodBuffCooldownTicks = 0;
        spacingCooldownRemaining = 0;
        cobwebCooldownTicks = 0;
        lockedOpponentUuid = null;
        trackedCobwebSlots.clear();
        estimatedOpponentCobwebs = 64;
        botHitCounter = 0;
        nextHitwebThreshold = randomRange(3, 10);
        prevOpponentOnGround = true;
        prevBotHealth = -1.0F;
        clientTicks = 0;
        lastBotSwingTick = -100;
        lastTrackedHitTargetUuid = null;
        lastTrackedHitTargetHealth = -1.0F;
        lastTrackedHitTargetHurtTime = 0;
        lastShieldJumpTick = -100;
    }

    private static Map<String, Boolean> getSettingsSnapshot() {
        Map<String, Boolean> map = new LinkedHashMap<>();
        map.put("strafe", strafeEnabled);
        map.put("crit", critEnabled);
        map.put("spacing", spacingEnabled);
        map.put("stun", stunEnabled);
        map.put("aggro", aggroEnabled);
        map.put("cobweb", cobwebEnabled);
        map.put("jumpreset", jumpResetEnabled);
        map.put("dodgeweb", dodgeWebEnabled);
        map.put("ankles", anklesEnabled);
        map.put("jumpcopy", jumpCopyEnabled);
        map.put("headwebbing", headWebbingEnabled);
        map.put("webubble", webBubbleEnabled);
        map.put("windcharges", windChargesEnabled);
        map.put("spear", spearEnabled);
        map.put("pearlaggro", pearlAggroEnabled);
        return map;
    }

    private static void setSettingByName(String key, boolean val, Minecraft client) {
        switch (key) {
            case "strafe" -> {
                strafeEnabled = val;
                if (!val) {
                    cancelStrafe(client);
                }
            }
            case "crit" -> critEnabled = val;
            case "spacing" -> {
                spacingEnabled = val;
                if (!val && spacingRetreatingWithGapple) {
                    spacingRetreatingWithGapple = false;
                    stopBotMove(client);
                }
            }
            case "stun" -> stunEnabled = val;
            case "aggro" -> {
                aggroEnabled = val;
                if (!val) {
                    stopAggroMovement(client);
                }
            }
            case "cobweb" -> {
                cobwebEnabled = val;
                if (!val) {
                    clearWebCombatStates(client);
                }
            }
            case "jumpreset" -> {
                jumpResetEnabled = val;
                if (!val) {
                    pendingJumpResetTicks = -1;
                }
            }
            case "dodgeweb" -> {
                dodgeWebEnabled = val;
                if (!val && (dodgeMovingLeft || dodgeMovingRight)) {
                    dodgeMovingLeft = false;
                    dodgeMovingRight = false;
                    dodgeMoveTicksRemaining = 0;
                    stopBotMove(client);
                }
            }
            case "ankles" -> {
                anklesEnabled = val;
                if (!val) {
                    stopAnklesBreaker(client);
                }
            }
            case "jumpcopy" -> jumpCopyEnabled = val;
            case "headwebbing" -> {
                headWebbingEnabled = val;
                if (!val) {
                    headWebbingCooldownRemaining = 0;
                }
            }
            case "webubble" -> {
                webBubbleEnabled = val;
                if (!val) {
                    webBubblePhase = 0;
                    webBubblePhaseTicks = 0;
                    webBubbleTargetBlock = null;
                }
            }
            case "windcharges" -> {
                windChargesEnabled = val;
                if (!val) {
                    windChargeTechStep = 0;
                    windChargeHotbarSlot = -1;
                    windChargeHoldGappleTicks = 0;
                    windChargeStrafeTicks = 0;
                    windChargeStrafeDir = null;
                    pendingPostWindChargeSpearTicks = -1;
                }
            }
            case "spear" -> {
                spearEnabled = val;
                if (!val) {
                    spearTechStep = 0;
                    spearHoldTicksElapsed = 0;
                    spearActiveSlot = -1;
                    pendingPostWindChargeSpearTicks = -1;
                    clearSpearAttackSpeed(client);
                }
            }
            case "pearlaggro" -> {
                pearlAggroEnabled = val;
                if (!val) {
                    botPearlInFlight = false;
                    botPearlFlightTicks = 0;
                    botPearlJumpedOnLanding = false;
                }
            }
            default -> {
            }
        }
    }

    private void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(
                ClientCommandManager.literal("botrinex")
                    .then(ClientCommandManager.literal("exception")
                        .then(ClientCommandManager.literal("add")
                            .then(ClientCommandManager.argument("player", StringArgumentType.word())
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "player");
                                    String existing = findExceptionName(name);
                                    if (existing != null) {
                                        ctx.getSource().sendFeedback(Component.literal("§8[§bBot§8] §e" + existing + " is already exempt."));
                                        return 0;
                                    }
                                    botExceptions.add(name);
                                    saveBotExceptions();
                                    ctx.getSource().sendFeedback(Component.literal("§8[§bBot§8] §aAdded §f" + name + " §ato the exception list."));
                                    return 1;
                                })
                            )
                        )
                        .then(ClientCommandManager.literal("remove")
                            .then(ClientCommandManager.argument("player", StringArgumentType.word())
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "player");
                                    String existing = findExceptionName(name);
                                    if (existing == null) {
                                        ctx.getSource().sendFeedback(Component.literal("§8[§bBot§8] §c" + name + " is not in the exception list."));
                                        return 0;
                                    }
                                    botExceptions.remove(existing);
                                    saveBotExceptions();
                                    ctx.getSource().sendFeedback(Component.literal("§8[§bBot§8] §aRemoved §f" + existing + " §afrom the exception list."));
                                    return 1;
                                })
                            )
                        )
                        .then(ClientCommandManager.literal("list")
                            .executes(ctx -> {
                                ctx.getSource().sendFeedback(Component.literal("§8[§bBot§8] §7Bot exceptions:"));
                                if (botExceptions.isEmpty()) {
                                    ctx.getSource().sendFeedback(Component.literal("  §7(none)"));
                                } else {
                                    botExceptions.stream().sorted(String.CASE_INSENSITIVE_ORDER).forEach(name ->
                                        ctx.getSource().sendFeedback(Component.literal("  §f- " + name)));
                                }
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("pearlaggro")
                        .then(ClientCommandManager.literal("true")
                            .executes(ctx -> {
                                setSettingByName("pearlaggro", true, Minecraft.getInstance());
                                ctx.getSource().sendFeedback(Component.literal(
                                    "§8[§bBot§8] §7pearlaggro: §aENABLED §8(Target: §f" + botName + "§8)"
                                ));
                                return 1;
                            })
                        )
                        .then(ClientCommandManager.literal("false")
                            .executes(ctx -> {
                                setSettingByName("pearlaggro", false, Minecraft.getInstance());
                                ctx.getSource().sendFeedback(Component.literal(
                                    "§8[§bBot§8] §7pearlaggro: §cDISABLED"
                                ));
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("enable")
                        .then(ClientCommandManager.literal("all")
                            .executes(ctx -> {
                                Minecraft mc = Minecraft.getInstance();
                                for (String key : getSettingsSnapshot().keySet()) {
                                    setSettingByName(key, true, mc);
                                }
                                ctx.getSource().sendFeedback(Component.literal(
                                    "§8[§bBot§8] §aAll settings ENABLED §8(Target: §f" + botName + "§8)"
                                ));
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("setting")
                        .then(toggleBranch("strafe", val -> setSettingByName("strafe", val, Minecraft.getInstance())))
                        .then(toggleBranch("crit", val -> setSettingByName("crit", val, Minecraft.getInstance())))
                        .then(toggleBranch("spacing", val -> setSettingByName("spacing", val, Minecraft.getInstance())))
                        .then(toggleBranch("stun", val -> setSettingByName("stun", val, Minecraft.getInstance())))
                        .then(toggleBranch("aggro", val -> setSettingByName("aggro", val, Minecraft.getInstance())))
                        .then(toggleBranch("cobweb", val -> setSettingByName("cobweb", val, Minecraft.getInstance())))
                        .then(toggleBranch("jumpreset", val -> setSettingByName("jumpreset", val, Minecraft.getInstance())))
                        .then(toggleBranch("dodgeweb", val -> setSettingByName("dodgeweb", val, Minecraft.getInstance())))
                        .then(toggleBranch("ankles", val -> setSettingByName("ankles", val, Minecraft.getInstance())))
                        .then(toggleBranch("jumpcopy", val -> setSettingByName("jumpcopy", val, Minecraft.getInstance())))
                        .then(toggleBranch("headwebbing", val -> setSettingByName("headwebbing", val, Minecraft.getInstance())))
                        .then(toggleBranch("webubble", val -> setSettingByName("webubble", val, Minecraft.getInstance())))
                        .then(toggleBranch("windcharges", val -> setSettingByName("windcharges", val, Minecraft.getInstance())))
                        .then(toggleBranch("spear", val -> setSettingByName("spear", val, Minecraft.getInstance())))
                        .then(toggleBranch("pearlaggro", val -> setSettingByName("pearlaggro", val, Minecraft.getInstance())))
                    )
                    .then(ClientCommandManager.literal("list")
                        .executes(ctx -> {
                            ctx.getSource().sendFeedback(Component.literal(
                                "§8[§bBot§8] §7Settings for §f" + botName + "§7:"
                            ));
                            for (Map.Entry<String, Boolean> entry : getSettingsSnapshot().entrySet()) {
                                String status = entry.getValue() ? "§atrue" : "§cfalse";
                                ctx.getSource().sendFeedback(Component.literal(
                                    "  §7- §f" + entry.getKey() + "§7: " + status
                                ));
                            }
                            return 1;
                        })
                        .then(ClientCommandManager.literal("gui")
                            .executes(ctx -> {
                                Minecraft mc = Minecraft.getInstance();
                                mc.execute(() -> mc.setScreen(new BotSettingsScreen()));
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("name")
                        .then(ClientCommandManager.argument("botname", StringArgumentType.word())
                            .executes(ctx -> {
                                botName = StringArgumentType.getString(ctx, "botname");
                                lockedOpponentUuid = null;
                                sneakingForHeadweb = false;
                                webBubblePhase = 0;
                                webBubblePhaseTicks = 0;
                                webBubbleTargetBlock = null;
                                foodEatSoundTicks = 0;
                                windChargeTechStep = 0;
                                windChargeHotbarSlot = -1;
                                windChargeHoldGappleTicks = 0;
                                windChargeStrafeTicks = 0;
                                windChargeStrafeDir = null;
                                pendingPostWindChargeSpearTicks = -1;
                                spearTechStep = 0;
                                spearHoldTicksElapsed = 0;
                                spearActiveSlot = -1;
                                spearAttackSpeedApplied = false;
                                aggroActiveTicks = 0;
                                aggroCooldownTicks = 0;
                                aggroSideMoveDir = null;
                                spinTicksRemaining = 0;
                                surroundEscapeTicks = 0;
                                surroundEscapeSideDir = null;
                                postHitBackStep = 0;
                                botPearlInFlight = false;
                                botPearlFlightTicks = 0;
                                botPearlJumpedOnLanding = false;
                                activeMoveCommand = null;
                                forwardSpeed7127Active = false;
                                headWebbingCooldownRemaining = 0;
                                pressurePlateTrapCooldown = 0;
                                prevOpponentHealth = -1.0F;
                                trackedCobwebSlots.clear();
                                estimatedOpponentCobwebs = 64;
                                botHitCounter = 0;
                                prevBotHealth = -1.0F;
                                ctx.getSource().sendFeedback(Component.literal(
                                    "§8[§bBot§8] §7Bot target: §f" + botName
                                ));
                                return 1;
                            })
                        )
                    )
            );
        });
    }

    private com.mojang.brigadier.builder.LiteralArgumentBuilder<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> toggleBranch(
        String label,
        java.util.function.Consumer<Boolean> setter
    ) {
        return ClientCommandManager.literal(label)
            .then(ClientCommandManager.literal("true")
                .executes(ctx -> {
                    setter.accept(true);
                    ctx.getSource().sendFeedback(Component.literal(
                        "§8[§bBot§8] §7" + label + ": §aENABLED §8(Target: §f" + botName + "§8)"
                    ));
                    return 1;
                })
            )
            .then(ClientCommandManager.literal("false")
                .executes(ctx -> {
                    setter.accept(false);
                    ctx.getSource().sendFeedback(Component.literal(
                        "§8[§bBot§8] §7" + label + ": §cDISABLED"
                    ));
                    return 1;
                })
            );
    }

    private void registerHitListener() {
        AttackEntityCallback.EVENT.register((player, level, hand, target, hitResult) -> {
            if (!level.isClientSide()) {
                return InteractionResult.PASS;
            }

            if (target instanceof Player targetPlayer && !isBotEntity(targetPlayer) && !isRealPlayer(targetPlayer)) {
                lockedOpponentUuid = targetPlayer.getUUID();
            }

            if (!strafeEnabled || strafeTicksRemaining > 0) {
                return InteractionResult.PASS;
            }

            if (isRealPlayer(target)) {
                return InteractionResult.PASS;
            }

            triggerStrafe(target instanceof Player tp ? tp : null);
            return InteractionResult.PASS;
        });
    }

    private void registerTickLoop() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) {
                return;
            }

            if (defaultBotControllerState == null) {
                defaultBotControllerState = BotControllerState.capture();
            }

            List<Player> bots = discoverManagedBots(client);
            Set<UUID> nextManagedIds = new HashSet<>();
            for (Player bot : bots) {
                nextManagedIds.add(bot.getUUID());
            }

            // Stop any bot that was previously managed but is now exempt, offline, or beyond the 10-bot cap.
            for (UUID previousId : new HashSet<>(controlledBotUuids)) {
                if (!nextManagedIds.contains(previousId)) {
                    Player previousBot = findPlayerByUuid(client, previousId);
                    if (previousBot != null) {
                        sendCommand(client, "player " + previousBot.getName().getString() + " stop");
                    }
                    botControllerStates.remove(previousId);
                }
            }

            controlledBotUuids.clear();
            controlledBotUuids.addAll(nextManagedIds);

            for (Player bot : bots) {
                UUID botUuid = bot.getUUID();
                BotControllerState state = botControllerStates.computeIfAbsent(
                    botUuid, ignored -> BotControllerState.copyOf(defaultBotControllerState)
                );

                String previousBotName = botName;
                try {
                    state.restore();
                    botName = bot.getName().getString();
                    processBotTick(client, bot);
                } catch (RuntimeException exception) {
                    System.err.println("[JerinexPvPAI] BotRinex tick failed for " + bot.getName().getString()
                        + ": " + exception.getMessage());
                } finally {
                    state.captureCurrent();
                    botControllerStates.put(botUuid, state);
                    botName = previousBotName;
                }
            }
        });
    }

    private List<Player> discoverManagedBots(Minecraft client) {
        List<Player> candidates = new ArrayList<>();
        if (client == null || client.level == null) {
            return candidates;
        }

        for (Player player : client.level.players()) {
            if (player == null || player == client.player || !player.isAlive() || isRealPlayer(player)) {
                continue;
            }
            if (isExceptionName(player.getName().getString())) {
                continue;
            }
            candidates.add(player);
        }

        // Keep the manually selected target first when it is present, then use a stable name order.
        candidates.sort((first, second) -> {
            boolean firstSelected = first.getName().getString().equalsIgnoreCase(botName);
            boolean secondSelected = second.getName().getString().equalsIgnoreCase(botName);
            if (firstSelected != secondSelected) {
                return firstSelected ? -1 : 1;
            }
            return first.getName().getString().compareToIgnoreCase(second.getName().getString());
        });

        if (candidates.size() > MAX_CONTROLLED_BOTS) {
            return new ArrayList<>(candidates.subList(0, MAX_CONTROLLED_BOTS));
        }
        return candidates;
    }

    private boolean isExceptionName(String playerName) {
        for (String exception : botExceptions) {
            if (exception.equalsIgnoreCase(playerName)) {
                return true;
            }
        }
        return false;
    }

    private Player findPlayerByUuid(Minecraft client, UUID uuid) {
        if (client == null || client.level == null || uuid == null) {
            return null;
        }
        for (Player player : client.level.players()) {
            if (player.getUUID().equals(uuid)) {
                return player;
            }
        }
        return null;
    }

    private void processBotTick(Minecraft client, Player bot) {
            clientTicks++;

            if (spacingCooldownRemaining > 0) spacingCooldownRemaining--;
            if (cobwebCooldownTicks > 0) cobwebCooldownTicks--;
            if (closeCobwebCooldownTicks > 0) closeCobwebCooldownTicks--;
            if (webCounterCooldownRemaining > 0) webCounterCooldownRemaining--;
            if (headWebbingCooldownRemaining > 0) headWebbingCooldownRemaining--;
            if (pressurePlateTrapCooldown > 0) pressurePlateTrapCooldown--;
            if (webBubbleCooldownRemaining > 0) webBubbleCooldownRemaining--;
            if (windChargeTechCooldownRemaining > 0) windChargeTechCooldownRemaining--;
            if (spearTechCooldownRemaining > 0) spearTechCooldownRemaining--;
            if (pearlAggroCooldownTicks > 0) pearlAggroCooldownTicks--;
            if (lowHpAutoFoodCooldown > 0) lowHpAutoFoodCooldown--;
            if (aggroCooldownTicks > 0) aggroCooldownTicks--;
            if (aggroJumpCooldownTicks > 0) aggroJumpCooldownTicks--;
            if (spinCooldownTicks > 0) spinCooldownTicks--;
            if (surroundEscapeCooldown > 0) surroundEscapeCooldown--;
            if (idleJumpCooldownTicks > 0) idleJumpCooldownTicks--;
            if (foodBuffCooldownTicks > 0) foodBuffCooldownTicks--;
            if (dodgeCooldownTicks > 0) dodgeCooldownTicks--;
            if (anklesCooldownTicks > 0) anklesCooldownTicks--;
            if (botShieldCooldownTicks > 0) botShieldCooldownTicks--;
            if (shieldPunishCooldownTicks > 0) shieldPunishCooldownTicks--;
            if (shieldFullChargeTapCooldownTicks > 0) shieldFullChargeTapCooldownTicks--;
            if (axeShieldReleaseCooldownTicks > 0) axeShieldReleaseCooldownTicks--;
            if (critJumpCooldownTicks > 0) critJumpCooldownTicks--;
            if (blockClimbCooldownTicks > 0) blockClimbCooldownTicks--;

            tickTimedCobwebs(client);

            if (bot == null || !bot.isAlive()) {
                return;
            }

            // A queued crit jump is released only on the grounded transition after a confirmed hit.
            tickQueuedCritJump(client, bot);

            boolean botTouchingCobweb = isEntityTouchingAnyCobweb(client.level, bot);
            Player opponent = findLockedOpponent(client, bot);
            boolean botTookDamage = bot.hurtTime > 0 || (prevBotHealth >= 0 && bot.getHealth() < prevBotHealth - 0.01F);
            prevBotHealth = bot.getHealth();

            tickBlockClimb(client, bot, opponent);
            tickShieldPunish(client, bot, opponent, botTookDamage);
            tickShieldBreakStun(client, bot, opponent);
            tickCritOpening(client, bot, opponent);

            // Never spam sword while touching cobweb
            if (botTouchingCobweb) {
                // Deliberately avoid Carpet's toggled attack command; it can leave the fake player unable to attack.
            }

            // Fast spear attack speed while holding a spear; reset when not holding a spear
            syncSpearAttackSpeedAttribute(client, bot);

            // Eating illusion sound cycle whenever bot holds food
            tickFoodEatingSoundIllusion(client, bot);
            tickLowHealthGappleHold(client, bot);

            // Automatic best-food equip when bot is at 3 hearts (6.0F) or lower
            if (!lowHpGappleHoldActive && bot.getHealth() <= 6.0F && lowHpAutoFoodCooldown <= 0
                && windChargeTechStep == 0 && spearTechStep == 0 && webBubblePhase == 0) {
                if (!isHoldingFood(bot)) {
                    int bestFoodSlot = findBestFoodHotbarSlot(bot);
                    if (bestFoodSlot != -1) {
                        lowHpAutoFoodCooldown = 12;
                        sendCommand(client, "player " + botName + " hotbar " + bestFoodSlot);
                    }
                }
            }

            tickWindChargeAndSpearTechs(client, bot, botTouchingCobweb);

            if (isHoldingGoldenApple(bot) && !lowHpGappleHoldActive
                && windChargeTechStep == 0 && spearTechStep == 0 && webBubblePhase == 0) {
                handleHoldingGappleTechs(client, bot);
            }

            handleAutomaticFoodBuffs(client, bot);
            scanBotInventoryCobwebs(bot);
            if (opponent != null && opponent.getMainHandItem().is(Items.COBWEB)) {
                estimatedOpponentCobwebs = Math.max(opponent.getMainHandItem().getCount(), estimatedOpponentCobwebs);
            }

            trackAggressivePlayers(client, bot);

            boolean oppTookDamage = false;
            if (opponent != null && opponent.isAlive()) {
                oppTookDamage = opponent.hurtTime > 0 || (prevOpponentHealth >= 0 && opponent.getHealth() < prevOpponentHealth - 0.01F);
                prevOpponentHealth = opponent.getHealth();
            } else {
                prevOpponentHealth = -1.0F;
            }

            boolean isBotFalling = !bot.onGround() && bot.getDeltaMovement().y < -0.04;
            boolean oppTouchingCobweb = opponent != null && opponent.isAlive() && isEntityTouchingAnyCobweb(client.level, opponent);
            boolean oppHeadWebbed = opponent != null && opponent.isAlive() && isOpponentHeadWebbed(client.level, opponent);
            tickSpecialCobwebs(client, bot, opponent, botTouchingCobweb);

            // Counter-web / windcharge in cobweb (no water-bucket head-water escape)
            tickCobwebCounterWithoutWater(client, bot, opponent, botTouchingCobweb);
            tickPendingCounterCob(client, bot, opponent);
            tickPendingWindCharge(client, bot, botTouchingCobweb);

            // PearlAggro tick & thrown pearl tracking
            if (pearlAggroEnabled) {
                handlePearlAggro(client, bot, opponent);
            } else {
                botPearlInFlight = false;
                botPearlFlightTicks = 0;
                botPearlJumpedOnLanding = false;
            }

            // Delayed hitweb (3-6 ticks after hit)
            if (pendingHitwebTicks > 0) {
                pendingHitwebTicks--;
                if (pendingHitwebTicks == 0) {
                    pendingHitwebTicks = -1;
                    if (webBubblePhase == 0 && cobwebEnabled && getEffectiveCobwebCount(bot) > 0
                        && opponent != null && opponent.isAlive() && isInCobwebRange(bot, opponent)) {
                        BlockPos targetPos = getBehindOpponentLandingPos(opponent, pendingHitwebBehindDown);
                        executeCob(client, bot, opponent, targetPos, CobwebType.HITWEB);
                    }
                }
            }

            // Spacing cobweb delay: 3 ticks after bot gets hit under heavy low-HP trade
            if (cobwebDelayTicks > 0) {
                cobwebDelayTicks--;
                if (cobwebDelayTicks == 0 && webBubblePhase == 0) {
                    executeCobwebAndGappleRetreat(client, bot, opponent);
                }
            }

            // Gapple retreat timer
            if (spacingRetreatingWithGapple) {
                gappleRetreatTicks--;
                boolean stillHoldingGapple = isHoldingGoldenApple(bot);
                if (!stillHoldingGapple || gappleRetreatTicks <= 0 || bot.getHealth() >= bot.getMaxHealth() - 0.5F) {
                    spacingRetreatingWithGapple = false;
                    gappleRetreatTicks = 0;
                }
            }

            // WebBubble logic
            boolean webBubbleActiveThisTick = false;
            if (webBubbleEnabled || webBubblePhase > 0) {
                webBubbleActiveThisTick = handleWebBubbleLogic(client, bot, opponent, botTookDamage);
            }

            // Headwebbed opponent interactions
            if (!webBubbleActiveThisTick && oppHeadWebbed && opponent != null && opponent.isAlive()) {
                double oppDist = bot.distanceTo(opponent);
                if (oppDist <= 3.2) {
                    String oppName = opponent.getName().getString();
                    sendCommand(client, "player " + botName + " look upon " + oppName + " feet");
                }
                if (oppDist <= 4.0) {
                    sneakingForHeadweb = true;
                    sendCommand(client, "player " + botName + " sneak");
                    tryHeadwebPressurePlateTrap(client, bot, opponent);
                } else if (sneakingForHeadweb) {
                    sneakingForHeadweb = false;
                    sendCommand(client, "player " + botName + " unsneak");
                }
            } else if (sneakingForHeadweb) {
                sneakingForHeadweb = false;
                sendCommand(client, "player " + botName + " unsneak");
            }

            if (botTookDamage && anklesTicksRemaining > 0) {
                stopAnklesBreaker(client);
            }

            // Headwebbing
            if (!webBubbleActiveThisTick && headWebbingEnabled && oppTookDamage && headWebbingCooldownRemaining <= 0 && cobwebCooldownTicks <= 0
                && opponent != null && opponent.isAlive()
                && bot.distanceTo(opponent) <= 4.0
                && !isHoldingFood(bot)
                && getEffectiveCobwebCount(bot) > 0) {
                tryHeadWebbing(client, bot, opponent);
            }

            // Low-HP (<= 4 hearts = 8.0F) close-range (2-4 blocks) cobweb inside opp (60% chance, 1.2s = 24 ticks)
            if (!webBubbleActiveThisTick && opponent != null && opponent.isAlive() && closeCobwebCooldownTicks <= 0 && getEffectiveCobwebCount(bot) > 0) {
                double dist = bot.distanceTo(opponent);
                if (opponent.getHealth() <= 8.0F && dist >= 2.0 && dist <= 4.0) {
                    closeCobwebCooldownTicks = 26;
                    if (RANDOM.nextFloat() < 0.60F) {
                        tryPlaceLowHpInsideCobweb(client, bot, opponent);
                    }
                }
            }

            // Close-range (2-4 blocks) opponent on cobweb -> 30% chance to cobweb opp without overwriting existing cobweb
            if (!webBubbleActiveThisTick && opponent != null && opponent.isAlive() && oppTouchingCobweb && closeCobwebCooldownTicks <= 0 && getEffectiveCobwebCount(bot) > 0) {
                double dist = bot.distanceTo(opponent);
                if (dist >= 2.0 && dist <= 4.0) {
                    closeCobwebCooldownTicks = 20;
                    if (RANDOM.nextFloat() < 0.30F) {
                        tryPlaceOpponentCobwebWithoutOverwrite(client, bot, opponent);
                    }
                }
            }

            // Hitselect logic (no sword spam in cobwebs)
    
            // Jumpcopy logic
            if (jumpCopyEnabled && opponent != null && opponent.isAlive()) {
                if (!opponent.onGround() && bot.distanceTo(opponent) <= 2.3) {
                    sendCommand(client, "player " + botName + " jump once");
                }
            }

            // Controlled idle opponent jump
            handleIdleOpponentJump(client, bot, opponent);

            // Spin around opponent (no jump continuous)
            if (!webBubbleActiveThisTick) {
                handleSpinAroundOpponent(client, bot, opponent);
            }

            // Step backward if surrounded by cobwebs until not surrounded
            if (!webBubbleActiveThisTick) {
                handleSurroundBackwardStep(client, bot);
            }

            // Upgraded aggro
            if (!webBubbleActiveThisTick) {
                if (aggroEnabled) {
                    handleUpgradedAggro(client, bot, opponent, oppTouchingCobweb);
                } else if (aggroActiveTicks > 0) {
                    stopAggroMovement(client);
                }
            }

            // Dodgeweb setting
            if (!webBubbleActiveThisTick && dodgeWebEnabled) {
                handleDodgeWeb(client, bot, botTookDamage);
            }

            // Ankles / jukes + random WASD movement
            if (!webBubbleActiveThisTick && anklesEnabled) {
                handleAnklesAndJukes(client, bot, opponent, botTookDamage);
            }
            if (!webBubbleActiveThisTick) {
                handleRandomWasdMovement(client, bot);
            }

            // Jumpreset
            if (jumpResetEnabled) {
                float chance = bot.getHealth() <= 5.0F ? 0.50F : 0.60F;
                if (botTookDamage && pendingJumpResetTicks < 0 && RANDOM.nextFloat() < chance) {
                    pendingJumpResetTicks = randomRange(1, 3);
                }
                if (pendingJumpResetTicks > 0) {
                    pendingJumpResetTicks--;
                    if (pendingJumpResetTicks == 0) {
                        sendCommand(client, "player " + botName + " jump once");
                    }
                }
            } else {
                pendingJumpResetTicks = -1;
            }

            // Shielding & use actions: never shield a webbed, eating, or fleeing opponent.
            if (opponent != null && opponent.isAlive()
                && (oppTouchingCobweb || isHoldingFood(opponent) || isOpponentRunningAway(opponent, bot))) {
                if (botForcedShieldActive || bot.isBlocking()) {
                    stopBotForcedShield(client);
                    sendCommand(client, "player " + botName + " stop");
                }
            } else {
                handleBotShieldingLogic(client, bot, opponent, botTookDamage);
            }

            // Detect opponent jumping toward bot for predicted jump cobweb
            if (!webBubbleActiveThisTick && cobwebEnabled && getEffectiveCobwebCount(bot) > 0 && opponent != null && opponent.isAlive()) {
                if (opponent.onGround()) {
                    predictWebAttemptedThisJump = false;
                    healWebAttemptedThisJump = false;
                }
                prevOpponentOnGround = opponent.onGround();
                double predictDistance = bot.distanceTo(opponent);
                if (!predictWebAttemptedThisJump && !opponent.onGround() && opponent.getDeltaMovement().y < -0.12
                    && predictDistance >= 2.4 && predictDistance <= 4.0 && cobwebCooldownTicks <= 0) {
                    predictWebAttemptedThisJump = true;
                    if (RANDOM.nextFloat() < 0.25F) {
                        Vec3 velocity = opponent.getDeltaMovement();
                        BlockPos landingPos = BlockPos.containing(opponent.getX() + velocity.x * 2.0,
                            opponent.getY() + velocity.y * 2.0, opponent.getZ() + velocity.z * 2.0);
                        if (client.level.getBlockState(landingPos.below()).isAir()) landingPos = opponent.blockPosition();
                        executeCob(client, bot, opponent, landingPos, CobwebType.PREDICT_JUMP);
                    }
                }
                boolean opponentPressuring = opponent.swinging || opponent.isSprinting()
                    || opponent.hurtTime > 0 || bot.hurtTime > 0
                    || aggressiveOpponents.contains(opponent.getUUID());
                if (!healWebAttemptedThisJump && isBotEatingOrHealing(bot) && opponentPressuring && !opponent.onGround()
                    && predictDistance >= 1.0 && predictDistance <= 4.0) {
                    healWebAttemptedThisJump = true;
                    if (RANDOM.nextFloat() < 0.35F)
                        executeCob(client, bot, opponent, opponent.blockPosition(), CobwebType.HEALWEB);
                }
                handleOpponentOnCobwebState(client, bot, opponent);
            } else if (opponent != null && opponent.isAlive()) {
                prevOpponentOnGround = opponent.onGround();
                handleOpponentOnCobwebState(client, bot, opponent);
            }

            // Detect bot landing a hit on locked opponent (never while touching cobweb)
            Player hitOpponent = detectBotHitOpponent(client, bot, opponent, botTouchingCobweb);
            if (hitOpponent != null) {
                lockedOpponentUuid = hitOpponent.getUUID();
                opponent = hitOpponent;
                onBotHitOpponent(client, bot, hitOpponent, botTouchingCobweb);
            }

            // Spacing trigger on low-HP hit (gapple retreat only)
            if (spacingEnabled && botTookDamage && cobwebDelayTicks < 0 && !spacingRetreatingWithGapple && spacingCooldownRemaining <= 0) {
                if (opponent != null && opponent.isAlive() && isInCobwebRange(bot, opponent) && bot.getHealth() <= 8.0F && opponent.getHealth() > bot.getHealth()) {
                    if (getEffectiveCobwebCount(bot) > 0 && canUseCobwebByConservation(bot, CobwebType.SPACING_LOW_HP)) {
                        cobwebDelayTicks = 3;
                        spacingCooldownRemaining = SPACING_COOLDOWN_TICKS;
                    }
                }
            }

            // Single movement arbiter for this tick (no overlapping move / stop fights)
            arbitrateMovementForTick(client, bot, opponent, oppTouchingCobweb, webBubbleActiveThisTick);
    }


    /**
     * The original LT4 controller uses static fields. Snapshotting its mutable controller fields around
     * each bot's tick gives every fake player an isolated state while keeping the existing combat routines.
     * Global feature toggles and exception/configuration data remain shared.
     */
    private static final class BotControllerState {
        private static final Set<String> SHARED_FIELDS = Set.of(
            "botName", "botExceptions", "controlledBotUuids", "botControllerStates",
            "defaultBotControllerState", "strafeEnabled", "critEnabled", "spacingEnabled",
            "stunEnabled", "aggroEnabled", "cobwebEnabled", "jumpResetEnabled",
            "dodgeWebEnabled", "anklesEnabled", "jumpCopyEnabled", "headWebbingEnabled",
            "webBubbleEnabled", "windChargesEnabled", "spearEnabled", "pearlAggroEnabled"
        );
        private static final List<Field> FIELDS = buildStateFields();

        private final Map<Field, Object> values;

        private BotControllerState(Map<Field, Object> values) {
            this.values = values;
        }

        private static List<Field> stateFields() {
            return FIELDS;
        }

        private static List<Field> buildStateFields() {
            List<Field> fields = new ArrayList<>();
            for (Field field : PvPBotLT4Client.class.getDeclaredFields()) {
                int modifiers = field.getModifiers();
                if (!Modifier.isStatic(modifiers) || field.isSynthetic() || SHARED_FIELDS.contains(field.getName())) {
                    continue;
                }
                if (Modifier.isFinal(modifiers)
                    && !Collection.class.isAssignableFrom(field.getType())
                    && !Map.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    fields.add(field);
                } catch (RuntimeException ignored) {
                    // Ignore fields that the runtime does not allow us to snapshot.
                }
            }
            return fields;
        }

        private static Object copyValue(Object value) {
            if (value instanceof Map<?, ?> map) {
                return new LinkedHashMap<>(map);
            }
            if (value instanceof Set<?> set) {
                return new HashSet<>(set);
            }
            if (value instanceof List<?> list) {
                return new ArrayList<>(list);
            }
            return value;
        }

        private static BotControllerState capture() {
            Map<Field, Object> snapshot = new LinkedHashMap<>();
            for (Field field : stateFields()) {
                try {
                    snapshot.put(field, copyValue(field.get(null)));
                } catch (IllegalAccessException exception) {
                    throw new IllegalStateException("Unable to snapshot BotRinex state field " + field.getName(), exception);
                }
            }
            return new BotControllerState(snapshot);
        }

        private void captureCurrent() {
            for (Field field : stateFields()) {
                try {
                    values.put(field, copyValue(field.get(null)));
                } catch (IllegalAccessException exception) {
                    throw new IllegalStateException("Unable to snapshot BotRinex state field " + field.getName(), exception);
                }
            }
        }

        private static BotControllerState copyOf(BotControllerState source) {
            Map<Field, Object> snapshot = new LinkedHashMap<>();
            for (Map.Entry<Field, Object> entry : source.values.entrySet()) {
                snapshot.put(entry.getKey(), copyValue(entry.getValue()));
            }
            return new BotControllerState(snapshot);
        }

        @SuppressWarnings({"rawtypes", "unchecked"})
        private void restore() {
            for (Map.Entry<Field, Object> entry : values.entrySet()) {
                Field field = entry.getKey();
                Object savedValue = copyValue(entry.getValue());
                try {
                    if (Modifier.isFinal(field.getModifiers())) {
                        Object currentValue = field.get(null);
                        if (currentValue instanceof Map currentMap && savedValue instanceof Map savedMap) {
                            currentMap.clear();
                            currentMap.putAll(savedMap);
                        } else if (currentValue instanceof Collection currentCollection
                            && savedValue instanceof Collection savedCollection) {
                            currentCollection.clear();
                            currentCollection.addAll(savedCollection);
                        }
                    } else {
                        field.set(null, savedValue);
                    }
                } catch (IllegalAccessException exception) {
                    throw new IllegalStateException("Unable to restore BotRinex state field " + field.getName(), exception);
                }
            }
        }
    }

    private void arbitrateMovementForTick(
        Minecraft client,
        Player bot,
        Player opponent,
        boolean oppTouchingCobweb,
        boolean webBubbleActiveThisTick
    ) {
        if (webBubbleActiveThisTick) {
            applyMoveCommand(client, webBubbleMoveCommand, false);
            return;
        }

        // Priority 1: Gapple retreat backward
        if (spacingRetreatingWithGapple) {
            applyMoveCommand(client, "move left", false);
            return;
        }

        // Web combat overrides every ordinary strafe/juke. Approach while strafing left;
        // if both fighters are webbed, choose a side and keep it until the state changes.
        if (oppTouchingCobweb && opponent != null && opponent.isAlive()) {
            boolean botAlsoWebbed = client.level != null && isEntityTouchingAnyCobweb(client.level, bot);
            if (botAlsoWebbed) {
                if (webCombatSideDir == null) webCombatSideDir = RANDOM.nextBoolean() ? "move left" : "move right";
            } else {
                webCombatSideDir = "move left";
            }
            strafeTicksRemaining = 0; strafeSideDir = null;
            windChargeStrafeTicks = 0; windChargeStrafeDir = null;
            surroundEscapeTicks = 0; surroundEscapeSideDir = null;
            dodgeMoveTicksRemaining = 0; dodgeMovingLeft = false; dodgeMovingRight = false;
            spinTicksRemaining = 0; anklesTicksRemaining = 0; anklesMoveDir = null;
            randomWasdTicksRemaining = 0; randomWasdDir = null;
            sendCommand(client, "player " + botName + " move forward");
            sendCommand(client, "player " + botName + " " + webCombatSideDir);
            return;
        } else {
            webCombatSideDir = "move left";
        }

        // Aggro mode is opponent-only and suppresses all lateral movement.
        if (opponent != null && opponent.isAlive() && shouldAggroOpponent(bot, opponent)) {
            double aggroDistance = bot.distanceTo(opponent);
            strafeTicksRemaining = 0; strafeSideDir = null;
            windChargeStrafeTicks = 0; windChargeStrafeDir = null;
            surroundEscapeTicks = 0; surroundEscapeSideDir = null;
            dodgeMoveTicksRemaining = 0; dodgeMovingLeft = false; dodgeMovingRight = false;
            spinTicksRemaining = 0; anklesTicksRemaining = 0; anklesMoveDir = null;
            randomWasdTicksRemaining = 0; randomWasdDir = null;
            aggroActiveTicks = Math.max(aggroActiveTicks, 2);
            if (aggroDistance > 5.0) {
                applyMoveCommand(client, "move forward", false);
                if (bot.onGround() && aggroJumpCooldownTicks <= 0) {
                    sendCommand(client, "player " + botName + " jump once");
                    aggroJumpCooldownTicks = 6;
                }
            } else {
                applyMoveCommand(client, "move forward", false);
            }
            return;
        }

        // Priority 3: Active strafe from hit/attack
        if (strafeTicksRemaining > 0) {
            strafeTicksRemaining--;
            String cmd = strafeSideDir;
            if (strafeTicksRemaining == 0) {
                strafeSideDir = null;
            }
            applyMoveCommand(client, cmd, false);
            return;
        }

        // Priority 4: WindCharge post-throw strafe
        if (windChargeStrafeTicks > 0) {
            windChargeStrafeTicks--;
            String cmd = windChargeStrafeDir;
            if (windChargeStrafeTicks == 0) {
                windChargeStrafeDir = null;
            }
            applyMoveCommand(client, cmd, false);
            return;
        }

        // Priority 5: Surround escape
        if (surroundEscapeTicks > 0) {
            surroundEscapeTicks--;
            String cmd = surroundEscapeSideDir != null ? surroundEscapeSideDir : "move left";
            if (surroundEscapeTicks == 0) {
                surroundEscapeSideDir = null;
            }
            applyMoveCommand(client, cmd, false);
            return;
        }

        // Priority 6: Dodgeweb movement
        if (dodgeMoveTicksRemaining > 0) {
            dodgeMoveTicksRemaining--;
            String cmd = dodgeMovingLeft ? "move left" : (dodgeMovingRight ? "move right" : null);
            if (dodgeMoveTicksRemaining == 0) {
                dodgeMovingLeft = false;
                dodgeMovingRight = false;
            }
            applyMoveCommand(client, cmd, false);
            return;
        }

        // Priority 7: Upgraded aggro lateral movement
        if (aggroActiveTicks > 0) {
            aggroActiveTicks--;
            String cmd = aggroSideMoveDir;
            if (aggroActiveTicks == 0) {
                aggroSideMoveDir = null;
            }
            applyMoveCommand(client, cmd, false);
            return;
        }

        // Priority 8: Spin around opponent (move left, no jump continuous)
        if (spinTicksRemaining > 0) {
            if (opponent != null && opponent.isAlive() && (isOpponentRunningAway(opponent, bot) || isHoldingFood(opponent))) {
                spinTicksRemaining = 0;
                applyMoveCommand(client, null, false);
                return;
            }
            spinTicksRemaining--;
            applyMoveCommand(client, "move left", false);
            return;
        }

        // Priority 9: Ankles breaker juke
        if (anklesTicksRemaining > 0) {
            anklesTicksRemaining--;
            String cmd = anklesMoveDir;
            if (anklesTicksRemaining == 0) {
                anklesMoveDir = null;
            }
            applyMoveCommand(client, cmd, false);
            return;
        }

        // Priority 10: Random WASD juke
        if (randomWasdTicksRemaining > 0) {
            randomWasdTicksRemaining--;
            applyMoveCommand(client, randomWasdDir, false);
            if (randomWasdTicksRemaining == 0) {
                randomWasdDir = null;
            }
            return;
        }

        // Priority 11: Opponent on cobweb spacing/strafe
        if (oppTouchingCobweb && opponent != null && opponent.isAlive()) {
            if (webJumpLeftActive) {
                applyMoveCommand(client, "move left", false);
                return;
            }
            if (superSpacingMode) {
                double dist = bot.distanceTo(opponent);
                if (dist <= 2.85) {
                    superSpacingBacking = true;
                    applyMoveCommand(client, RANDOM.nextBoolean() ? "move left" : "move right", false);
                    return;
                } else if (dist >= 3.0 && dist <= 4.0) {
                    superSpacingBacking = false;
                }
            }
        }

        // Default: no movement command this tick
        applyMoveCommand(client, null, false);
    }

    private static String webBubbleMoveCommand = null;
    private static String randomWasdDir = null;

    private static void applyMoveCommand(Minecraft client, String moveDirOrNull, boolean forwardSpeedCap7127) {
        if (client == null || client.player == null) {
            return;
        }

        boolean wantsForward = "move forward".equals(moveDirOrNull) && forwardSpeedCap7127;
        if (wantsForward && !forwardSpeed7127Active) {
            forwardSpeed7127Active = true;
            sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set " + String.format(Locale.ROOT, "%.5f", FORWARD_SPEED_7127_BASE));
        } else if (!wantsForward && forwardSpeed7127Active) {
            forwardSpeed7127Active = false;
            sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set " + String.format(Locale.ROOT, "%.2f", DEFAULT_MOVEMENT_SPEED_BASE));
        }

        if (moveDirOrNull == null) {
            if (activeMoveCommand != null) {
                activeMoveCommand = null;
                sendCommand(client, "player " + botName + " move");
            }
            return;
        }

        if (!moveDirOrNull.equals(activeMoveCommand)) {
            activeMoveCommand = moveDirOrNull;
            sendCommand(client, "player " + botName + " " + moveDirOrNull);
        }
    }

    private static void stopBotMove(Minecraft client) {
        webBubbleMoveCommand = null;
        randomWasdDir = null;
        if (forwardSpeed7127Active) {
            forwardSpeed7127Active = false;
            if (client != null && client.player != null) {
                sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set " + String.format(Locale.ROOT, "%.2f", DEFAULT_MOVEMENT_SPEED_BASE));
            }
        }
        if (activeMoveCommand != null) {
            activeMoveCommand = null;
            if (client != null && client.player != null) {
                sendCommand(client, "player " + botName + " move");
            }
        }
    }

    private void startPostHitStopAndTapBack(Minecraft client, Player bot) {
        // Keep pressure after a confirmed hit: take a short lateral angle,
        // never stop or tap backward.
        postHitBackStep = 0;
        if (bot.onGround()) {
            strafeSideDir = RANDOM.nextBoolean() ? "move left" : "move right";
            strafeTicksRemaining = randomRange(2, 4);
            applyMoveCommand(client, strafeSideDir, false);
        }
    }

    private void handleSpinAroundOpponent(Minecraft client, Player bot, Player opponent) {
        if (spinTicksRemaining > 0) {
            if (opponent != null && opponent.isAlive() && (isOpponentRunningAway(opponent, bot) || isHoldingFood(opponent))) {
                spinTicksRemaining = 0;
            }
            return;
        }

        if (spinCooldownTicks > 0) {
            return;
        }

        if (opponent != null && opponent.isAlive()
            && !isOpponentRunningAway(opponent, bot)
            && !isHoldingFood(opponent)
            && bot.distanceTo(opponent) <= 5.5
            && RANDOM.nextFloat() < 0.05F) {
            spinTicksRemaining = randomRange(60, 100);
            spinCooldownTicks = randomRange(130, 200);
        }
    }

    private static void stopSpinAround(Minecraft client) {
        spinTicksRemaining = 0;
    }

    private void handleSurroundBackwardStep(Minecraft client, Player bot) {
        Level level = client.level;
        if (level == null) return;

        if (surroundEscapeTicks > 0) {
            if (!isSurroundedByCobwebs(level, bot)) {
                surroundEscapeTicks = 0;
                surroundEscapeSideDir = null;
            }
            return;
        }

        if (surroundEscapeCooldown > 0 || spacingRetreatingWithGapple) {
            return;
        }

        if (isSurroundedByCobwebs(level, bot) && RANDOM.nextFloat() < 0.14F) {
            surroundEscapeTicks = randomRange(4, 8);
            surroundEscapeCooldown = randomRange(28, 50);
            surroundEscapeSideDir = chooseSideAwayFromCobwebs(level, bot);
        }
    }

    private static void stopSurroundEscape(Minecraft client) {
        surroundEscapeTicks = 0;
        surroundEscapeSideDir = null;
    }

    private boolean isSurroundedByCobwebs(Level level, Player bot) {
        BlockPos base = bot.blockPosition();
        int webSides = 0;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos p = base.relative(dir);
            if (level.getBlockState(p).is(Blocks.COBWEB) || level.getBlockState(p.above()).is(Blocks.COBWEB)) {
                webSides++;
            }
        }
        return webSides >= 2;
    }

    private String chooseSideAwayFromCobwebs(Level level, Player bot) {
        Vec3 look = bot.getLookAngle().normalize();
        Vec3 flatLook = new Vec3(look.x, 0, look.z);
        if (flatLook.lengthSqr() < 0.001) flatLook = new Vec3(0, 0, 1);
        else flatLook = flatLook.normalize();
        Vec3 flatRight = new Vec3(-flatLook.z, 0, flatLook.x);

        BlockPos leftPos = BlockPos.containing(bot.getX() - flatRight.x * 1.2, bot.getY(), bot.getZ() - flatRight.z * 1.2);
        BlockPos rightPos = BlockPos.containing(bot.getX() + flatRight.x * 1.2, bot.getY(), bot.getZ() + flatRight.z * 1.2);

        boolean webOnLeft = level.getBlockState(leftPos).is(Blocks.COBWEB) || level.getBlockState(leftPos.above()).is(Blocks.COBWEB);
        boolean webOnRight = level.getBlockState(rightPos).is(Blocks.COBWEB) || level.getBlockState(rightPos.above()).is(Blocks.COBWEB);

        if (webOnLeft && !webOnRight) return "move right";
        if (webOnRight && !webOnLeft) return "move left";
        return RANDOM.nextBoolean() ? "move left" : "move right";
    }

    private void tryPlaceLowHpInsideCobweb(Minecraft client, Player bot, Player opponent) {
        Level level = client.level;
        if (level == null || cobwebCooldownTicks > 0 || !isInCobwebRange(bot, opponent)) return;
        BlockPos targetPos = opponent.blockPosition();
        if (level.getBlockState(targetPos.below()).isAir() || !level.getBlockState(targetPos.below()).isSolidRender()) {
            return;
        }
        if (!level.getBlockState(targetPos).isAir() || level.getBlockState(targetPos).is(Blocks.COBWEB)) {
            return;
        }

        if (placeOpponentCobweb(client, bot, opponent, targetPos, true)) {
            timedCobwebs.add(new TimedCobweb(targetPos, 24));
        }
    }

    private void tryPlaceOpponentCobwebWithoutOverwrite(Minecraft client, Player bot, Player opponent) {
        Level level = client.level;
        if (level == null || cobwebCooldownTicks > 0 || !isInCobwebRange(bot, opponent)) return;

        BlockPos oppFoot = opponent.blockPosition();
        if (level.getBlockState(oppFoot).is(Blocks.COBWEB) || level.getBlockState(oppFoot.above()).is(Blocks.COBWEB)) {
            return;
        }

        List<BlockPos> candidates = new ArrayList<>();
        candidates.add(oppFoot);
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            candidates.add(oppFoot.relative(dir));
        }

        for (BlockPos cand : candidates) {
            if (cand.equals(bot.blockPosition()) || cand.equals(bot.blockPosition().above())) continue;
            if (level.getBlockState(cand).is(Blocks.COBWEB)) continue;
            if (!level.getBlockState(cand).isAir()) continue;
            if (level.getBlockState(cand.below()).isAir() || !level.getBlockState(cand.below()).isSolidRender()) continue;

            if (placeOpponentCobweb(client, bot, opponent, cand, true)) return;
        }
    }

    private void tickTimedCobwebs(Minecraft client) {
        if (timedCobwebs.isEmpty() || client.level == null) return;
        ListIterator<TimedCobweb> it = timedCobwebs.listIterator();
        while (it.hasNext()) {
            TimedCobweb tc = it.next();
            int nextTicks = tc.ticksRemaining() - 1;
            if (nextTicks <= 0) {
                BlockPos p = tc.pos();
                if (client.level.getBlockState(p).is(Blocks.COBWEB)) {
                    sendCommand(client, "setblock " + p.getX() + " " + p.getY() + " " + p.getZ() + " minecraft:air replace");
                }
                it.remove();
            } else {
                it.set(new TimedCobweb(tc.pos(), nextTicks));
            }
        }
    }

    private void handlePearlAggro(Minecraft client, Player bot, Player opponent) {
        Level level = client.level;
        if (level == null) return;

        // When bot's pearl is in flight, jump once right before it touches the ground
        if (botPearlInFlight) {
            botPearlFlightTicks++;
            Entity botPearl = findNearestThrownPearl(level, bot.position(), 36.0);
            boolean nearGround = false;
            if (botPearl != null) {
                Vec3 vel = botPearl.getDeltaMovement();
                BlockPos below = BlockPos.containing(botPearl.getX() + vel.x, botPearl.getY() + vel.y - 0.35, botPearl.getZ() + vel.z);
                nearGround = vel.y < -0.08 && (!level.getBlockState(below).isAir() || botPearl.onGround());
            } else if (botPearlFlightTicks >= 7) {
                nearGround = true;
            }

            if (nearGround && !botPearlJumpedOnLanding) {
                botPearlJumpedOnLanding = true;
                sendCommand(client, "player " + botName + " jump once");
                botPearlInFlight = false;
                botPearlFlightTicks = 0;
            } else if (botPearlFlightTicks >= 35) {
                botPearlInFlight = false;
                botPearlFlightTicks = 0;
            }
        }

        if (pearlAggroCooldownTicks > 0 || opponent == null || !opponent.isAlive()) {
            return;
        }

        // Skip pearl chase when bot has Elytra + Mace + Fireworks
        if (hasElytraMaceAndFireworks(bot)) {
            return;
        }

        Entity oppPearl = findNearestThrownPearl(level, opponent.position(), 28.0);
        boolean oppThrewPearl = oppPearl != null;
        boolean oppLowWithBotHigherHp = opponent.getHealth() <= 8.0F && bot.getHealth() > opponent.getHealth();

        if (!oppLowWithBotHigherHp && !oppThrewPearl) {
            return;
        }

        if (RANDOM.nextFloat() > 0.95F) {
            return;
        }

        int pearlSlot = findPearlHotbarSlot(bot);
        if (pearlSlot == -1) {
            return;
        }

        Vec3 aimTarget = predictPearlTrajectoryTarget(level, opponent, oppPearl);
        float[] rot = computeLookYawPitch(bot.getEyePosition(1.0F), aimTarget);

        pearlAggroCooldownTicks = 45;
        consumeOnePearlFromInventory(bot);
        sendCommand(client, "player " + botName + " hotbar " + pearlSlot);
        sendCommand(client, "execute as " + botName + " at " + botName + " run rotate @s " + String.format(Locale.ROOT, "%.1f %.1f", rot[0], rot[1]));
        sendCommand(client, "player " + botName + " use once");

        botPearlInFlight = true;
        botPearlFlightTicks = 0;
        botPearlJumpedOnLanding = false;
    }

    private Entity findNearestThrownPearl(Level level, Vec3 nearPos, double radius) {
        List<Entity> pearls = level.getEntitiesOfClass(
            Entity.class,
            new AABB(nearPos.x - radius, nearPos.y - radius, nearPos.z - radius, nearPos.x + radius, nearPos.y + radius, nearPos.z + radius),
            entity -> entity.isAlive() && entity.getType() == EntityType.ENDER_PEARL
        );
        Entity best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (Entity p : pearls) {
            double dSq = p.position().distanceToSqr(nearPos);
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                best = p;
            }
        }
        return best;
    }

    private Vec3 predictPearlTrajectoryTarget(Level level, Player opponent, Entity oppPearl) {
        if (oppPearl != null) {
            Vec3 pos = oppPearl.position();
            Vec3 vel = oppPearl.getDeltaMovement();
            for (int t = 0; t < 14; t++) {
                Vec3 nextPos = pos.add(vel);
                BlockPos bp = BlockPos.containing(nextPos);
                if (!level.getBlockState(bp).isAir()) {
                    return Vec3.atCenterOf(bp);
                }
                pos = nextPos;
                vel = new Vec3(vel.x * 0.99, vel.y * 0.99 - 0.03, vel.z * 0.99);
            }
            return pos;
        }
        return opponent.getEyePosition(1.0F);
    }

    private float[] computeLookYawPitch(Vec3 from, Vec3 to) {
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        double horiz = Math.hypot(dx, dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        double arcLift = Math.min(0.35, horiz * 0.025);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy + arcLift, Math.max(0.001, horiz)));
        return new float[]{yaw, pitch};
    }

    private boolean hasElytraMaceAndFireworks(Player bot) {
        boolean hasElytra = bot.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
        boolean hasMace = false;
        boolean hasFirework = false;
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack st = bot.getInventory().getItem(i);
            if (st.isEmpty()) continue;
            if (st.is(Items.ELYTRA)) hasElytra = true;
            if (st.getItem() instanceof MaceItem || st.is(Items.MACE)) hasMace = true;
            if (st.is(Items.FIREWORK_ROCKET)) hasFirework = true;
        }
        return hasElytra && hasMace && hasFirework;
    }

    private int findPearlHotbarSlot(Player bot) {
        for (int i = 0; i < 9; i++) {
            ItemStack st = bot.getInventory().getItem(i);
            if (!st.isEmpty() && st.is(Items.ENDER_PEARL) && st.getCount() > 0) {
                return i + 1;
            }
        }
        return -1;
    }

    private void consumeOnePearlFromInventory(Player bot) {
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack st = bot.getInventory().getItem(i);
            if (!st.isEmpty() && st.is(Items.ENDER_PEARL) && st.getCount() > 0) {
                st.shrink(1);
                return;
            }
        }
    }

    private boolean isOpponentRunningAway(Player opponent, Player bot) {
        if (opponent == null || bot == null || !opponent.isAlive()) return false;
        double distance = bot.distanceTo(opponent);
        if (distance < 3.0) return false;

        Vec3 awayFromBot = opponent.position().subtract(bot.position());
        Vec3 horizontalMotion = new Vec3(
            opponent.getDeltaMovement().x, 0.0, opponent.getDeltaMovement().z
        );
        double movingAwaySpeed = horizontalMotion.dot(
            new Vec3(awayFromBot.x, 0.0, awayFromBot.z).normalize()
        );

        // Sprinting triggers pursuit at range; velocity also catches backpedaling runners.
        return opponent.isSprinting()
            || (horizontalMotion.lengthSqr() > 0.004 && movingAwaySpeed > 0.025);
    }

    private boolean shouldAggroOpponent(Player bot, Player opponent) {
        if (bot == null || opponent == null || !opponent.isAlive()) return false;
        return isHoldingFood(opponent)
            || isOpponentRunningAway(opponent, bot)
            || opponent.swinging
            || aggressiveOpponents.contains(opponent.getUUID())
            || (bot.hurtTime > 0 && bot.distanceTo(opponent) <= 8.0);
    }

    private void handleUpgradedAggro(
        Minecraft client,
        Player bot,
        Player opponent,
        boolean oppTouchingCobweb
    ) {
        if (opponent == null || !opponent.isAlive() || oppTouchingCobweb) {
            stopAggroMovement(client);
            return;
        }

        if (shouldAggroOpponent(bot, opponent) && bot.distanceTo(opponent) >= 4.0) {
            aggroActiveTicks = Math.max(aggroActiveTicks, 2);
            aggroSideMoveDir = "move forward";
            if (bot.distanceTo(opponent) > 5.0 && bot.onGround() && aggroJumpCooldownTicks <= 0) {
                sendCommand(client, "player " + botName + " jump once");
                aggroJumpCooldownTicks = 6;
            }
        } else {
            stopAggroMovement(client);
        }
    }

    private static void stopAggroMovement(Minecraft client) {
        aggroActiveTicks = 0;
        aggroSideMoveDir = null;
        aggroJumpCooldownTicks = 0;
    }

    private void tickFoodEatingSoundIllusion(Minecraft client, Player bot) {
        if (!isHoldingFood(bot)) {
            foodEatSoundTicks = 0;
            return;
        }

        foodEatSoundTicks++;
        if (foodEatSoundTicks <= 35) {
            if ((foodEatSoundTicks - 1) % 5 == 0) {
                sendCommand(client, "execute as " + botName + " at " + botName + " run playsound minecraft:entity.generic.eat master @a ~ ~ ~ 1 1");
            }
        } else if (foodEatSoundTicks == 36) {
            sendCommand(client, "execute as " + botName + " at " + botName + " run playsound minecraft:entity.player.burp master @a ~ ~ ~ 1 1");
            foodEatSoundTicks = 0;
        }
    }

    private void syncSpearAttackSpeedAttribute(Minecraft client, Player bot) {
        boolean holdingSpear = isSpearItem(bot.getMainHandItem()) || spearTechStep >= 2;
        if (holdingSpear && !spearAttackSpeedApplied) {
            spearAttackSpeedApplied = true;
            sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 10");
        } else if (!holdingSpear && spearAttackSpeedApplied) {
            clearSpearAttackSpeed(client);
        }
    }

    private static void clearSpearAttackSpeed(Minecraft client) {
        if (spearAttackSpeedApplied) {
            spearAttackSpeedApplied = false;
            if (client != null && client.player != null) {
                sendCommand(client, "attribute " + botName + " minecraft:attack_speed modifier remove pvpbot_spear_spd");
                sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 4");
            }
        }
    }

    private void handleHoldingGappleTechs(Minecraft client, Player bot) {
        Player opponent = findLockedOpponent(client, bot);
        int elytraSlot = findInventorySlot(bot, stack -> !stack.isEmpty() && stack.is(Items.ELYTRA));
        boolean alreadyWearingElytra = bot.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
        int windSlotForElytra = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
        int spearSlotForElytra = findOrMoveHotbarSlot(bot, this::isSpearWithLunge, 2);
        boolean opponentHasElytra = opponent != null && opponent.isAlive()
            && opponent.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
        if (opponentHasElytra && (alreadyWearingElytra || elytraSlot >= 0)
            && windSlotForElytra >= 0 && spearSlotForElytra >= 0
            && elytraRetreatStep == 0 && startElytraWindChargeRetreat(client, bot, elytraSlot, windSlotForElytra)) {
            return;
        }

        int wcSlot = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
        boolean canWindCharge = windChargesEnabled
            && windChargeTechCooldownRemaining <= 0
            && (wcSlot != -1 || hasAnyInInventory(bot, stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE)))
            && !hasRoofWithin7Blocks(client.level, bot);

        int spearHotbar = findOrMoveHotbarSlot(bot, this::isSpearWithLunge, 2);
        boolean canSpear = spearEnabled
            && spearTechCooldownRemaining <= 0
            && (spearHotbar != -1 || hasAnyInInventory(bot, this::isSpearWithLunge));

        if (!canWindCharge && !canSpear) {
            return;
        }

        if (canWindCharge && canSpear) {
            if (RANDOM.nextBoolean()) {
                startWindChargeSequence(client, bot, wcSlot != -1 ? wcSlot : 2, true);
            } else {
                startSpearSequence(client, bot, spearHotbar != -1 ? spearHotbar : 3);
            }
        } else if (canWindCharge) {
            startWindChargeSequence(client, bot, wcSlot != -1 ? wcSlot : 2, false);
        } else {
            startSpearSequence(client, bot, spearHotbar != -1 ? spearHotbar : 3);
        }
    }

    private int findInventorySlot(Player bot, java.util.function.Predicate<ItemStack> matcher) {
        for (int i = 0; i < 36; i++) {
            if (matcher.test(bot.getInventory().getItem(i))) return i;
        }
        return -1;
    }

    private int findEmptyInventorySlot(Player bot) {
        for (int i = 9; i < 36; i++) {
            if (bot.getInventory().getItem(i).isEmpty()) return i;
        }
        for (int i = 0; i < 9; i++) {
            if (bot.getInventory().getItem(i).isEmpty()) return i;
        }
        return -1;
    }

    private boolean startElytraWindChargeRetreat(Minecraft client, Player bot, int elytraSlot, int windSlot) {
        boolean alreadyWearingElytra = bot.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
        int tempSlot = alreadyWearingElytra ? -1 : findEmptyInventorySlot(bot);
        if (windSlot < 1 || (!alreadyWearingElytra && (tempSlot < 0 || elytraSlot < 0))) return false;
        elytraRetreatSlot = alreadyWearingElytra ? -1 : elytraSlot;
        elytraRetreatTempSlot = tempSlot;
        elytraRetreatWindSlot = windSlot;
        elytraRetreatFoodSlot = findBestFoodHotbarSlot(bot);
        elytraRetreatTicks = 0;

        // Preserve the chest item before equipping an inventory Elytra. If already worn,
        // leave the armor slot untouched and only run the jump/boost sequence.
        if (!alreadyWearingElytra) {
            sendCommand(client, "item replace entity " + botName + " container." + tempSlot
                + " from entity " + botName + " armor.chest");
            sendCommand(client, "item replace entity " + botName + " armor.chest from entity "
                + botName + " container." + elytraSlot);
            sendCommand(client, "item replace entity " + botName + " container." + elytraSlot + " with air");
        }
        sendCommand(client, "player " + botName + " jump once");
        elytraRetreatStep = 1;
        windChargeTechCooldownRemaining = WINDCHARGE_TECH_COOLDOWN_TICKS;
        spearTechCooldownRemaining = SPEAR_TECH_COOLDOWN_TICKS;
        return true;
    }

    private void tickElytraWindChargeRetreat(Minecraft client, Player bot) {
        elytraRetreatTicks++;
        if (elytraRetreatStep == 1) {
            // Second jump press helps initiate the Elytra takeoff sequence.
            sendCommand(client, "player " + botName + " jump once");
            elytraRetreatStep = 2;
            return;
        }
        if (elytraRetreatStep == 2) {
            if (elytraRetreatTicks > 80) {
                restoreElytraRetreatArmor(client);
                return;
            }
            if (!bot.onGround() && bot.getDeltaMovement().y < 0.0) {
                BlockPos groundFeet = resolveGroundWebPos(client.level, bot.blockPosition());
                double groundGap = groundFeet == null ? Double.MAX_VALUE : bot.getY() - groundFeet.getY();
                if (groundGap >= 0.0 && groundGap <= 0.5) {
                    sendCommand(client, "player " + botName + " look down");
                    sendCommand(client, "player " + botName + " hotbar " + elytraRetreatWindSlot);
                    sendCommand(client, "player " + botName + " use once");
                    sendCommand(client, "player " + botName + " look straight");
                    if (elytraRetreatFoodSlot > 0) {
                        sendCommand(client, "player " + botName + " hotbar " + elytraRetreatFoodSlot);
                    }
                    elytraRetreatStep = 3;
                }
            }
            return;
        }
        if (elytraRetreatStep == 3 && bot.onGround()) {
            restoreElytraRetreatArmor(client);
        }
    }

    private void restoreElytraRetreatArmor(Minecraft client) {
        if (elytraRetreatSlot >= 0 && elytraRetreatTempSlot >= 0) {
            // Return Elytra to its original inventory slot and restore the saved chest item.
            sendCommand(client, "item replace entity " + botName + " container." + elytraRetreatSlot
                + " from entity " + botName + " armor.chest");
            sendCommand(client, "item replace entity " + botName + " armor.chest from entity "
                + botName + " container." + elytraRetreatTempSlot);
            sendCommand(client, "item replace entity " + botName + " container." + elytraRetreatTempSlot + " with air");
        }
        elytraRetreatStep = 0;
        elytraRetreatTicks = 0;
        elytraRetreatSlot = -1;
        elytraRetreatTempSlot = -1;
        elytraRetreatWindSlot = -1;
        elytraRetreatFoodSlot = -1;
    }

    private boolean hasAnyInInventory(Player bot, java.util.function.Predicate<ItemStack> matcher) {
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack st = bot.getInventory().getItem(i);
            if (!st.isEmpty() && matcher.test(st)) {
                return true;
            }
        }
        return false;
    }

    private void startWindChargeSequence(Minecraft client, Player bot, int wcSlot, boolean allowSpearCombo) {
        windChargeTechCooldownRemaining = WINDCHARGE_TECH_COOLDOWN_TICKS;
        windChargeHotbarSlot = wcSlot;
        sendCommand(client, "player " + botName + " hotbar " + wcSlot);
        sendCommand(client, "execute as " + botName + " at " + botName + " run rotate @s ~ 90");
        windChargeTechStep = 2;

        if (allowSpearCombo && spearEnabled && spearTechCooldownRemaining <= 0 && RANDOM.nextFloat() < 0.10F) {
            pendingPostWindChargeSpearTicks = 8;
        } else {
            pendingPostWindChargeSpearTicks = -1;
        }
    }

    private void startSpearSequence(Minecraft client, Player bot, int spearHotbar) {
        spearTechCooldownRemaining = SPEAR_TECH_COOLDOWN_TICKS;
        int gapSlot = findBestFoodHotbarSlot(bot);
        spearReturnFoodSlot = gapSlot != -1 ? gapSlot : 1;
        spearActiveSlot = spearHotbar;
        spearHoldTicksElapsed = 0;

        sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 10");
        spearAttackSpeedApplied = true;
        sendCommand(client, "player " + botName + " hotbar " + spearHotbar);
        sendCommand(client, "player " + botName + " jump once");
        spearTechStep = 2;
    }

    private void tickWindChargeAndSpearTechs(Minecraft client, Player bot, boolean botTouchingCobweb) {
        if (elytraRetreatStep > 0) {
            tickElytraWindChargeRetreat(client, bot);
            return;
        }
        if (windChargeHoldGappleTicks > 0) {
            windChargeHoldGappleTicks--;
            int gapSlot = findBestFoodHotbarSlot(bot);
            if (gapSlot != -1 && spearTechStep == 0) {
                sendCommand(client, "player " + botName + " hotbar " + gapSlot);
            }
        }

        if (windChargeTechStep == 2) {
            int slot = windChargeHotbarSlot != -1
                ? windChargeHotbarSlot
                : findHotbarSlot(bot, stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE));
            if (slot != -1) {
                windChargeHotbarSlot = slot;
                sendCommand(client, "player " + botName + " hotbar " + slot);
                if (!botTouchingCobweb) {
                    sendCommand(client, "player " + botName + " jump once");
                }
                windChargeTechStep = 3;
            } else {
                windChargeTechStep = 0;
                windChargeHotbarSlot = -1;
            }
        } else if (windChargeTechStep == 3) {
            sendCommand(client, "player " + botName + " use once");

            String[] dirs = {"move left", "move right"};
            windChargeStrafeDir = dirs[RANDOM.nextInt(dirs.length)];
            windChargeStrafeTicks = 20;

            int gapSlot = findBestFoodHotbarSlot(bot);
            if (gapSlot != -1) {
                sendCommand(client, "player " + botName + " hotbar " + gapSlot);
            }
            windChargeHoldGappleTicks = 36;
            windChargeTechStep = 0;
            windChargeHotbarSlot = -1;
        }

        if (pendingPostWindChargeSpearTicks > 0) {
            pendingPostWindChargeSpearTicks--;
            if (pendingPostWindChargeSpearTicks == 0 && spearEnabled && spearTechCooldownRemaining <= 0) {
                int spearHotbar = findSpearHotbarSlot(bot);
                startSpearSequence(client, bot, spearHotbar != -1 ? spearHotbar : 3);
            }
        }

        if (spearTechStep == 2) {
            int slot = spearActiveSlot != -1 ? spearActiveSlot : findSpearHotbarSlot(bot);
            if (slot != -1) {
                spearActiveSlot = slot;
                sendCommand(client, "player " + botName + " hotbar " + slot);
                if (!botTouchingCobweb) {
                    sendCommand(client, "player " + botName + " use once");
                }
                spearHoldTicksElapsed = 1;
                spearTechStep = 3;
            } else {
                spearTechStep = 0;
            }
        } else if (spearTechStep == 3) {
            if (spearHoldTicksElapsed >= 1) {
                // One committed spear attack, then immediately return to food.
                sendCommand(client, "player " + botName + " attack once");
                int foodSlot = spearReturnFoodSlot != -1 ? spearReturnFoodSlot : findBestFoodHotbarSlot(bot);
                if (foodSlot != -1) {
                    sendCommand(client, "player " + botName + " hotbar " + foodSlot);
                }
                spearTechStep = 0;
                spearHoldTicksElapsed = 0;
                spearActiveSlot = -1;
                spearReturnFoodSlot = -1;
                clearSpearAttackSpeed(client);
            } else {
                spearHoldTicksElapsed++;
            }
        }
    }

    private boolean hasRoofWithin7Blocks(Level level, Player bot) {
        if (level == null || bot == null) return true;
        BlockPos start = bot.blockPosition().above();
        for (int dy = 0; dy <= 7; dy++) {
            BlockPos check = start.above(dy);
            BlockState state = level.getBlockState(check);
            if (!state.isAir() && !state.is(Blocks.COBWEB)) {
                return true;
            }
        }
        return false;
    }

    private int findOrMoveHotbarSlot(Player bot, java.util.function.Predicate<ItemStack> matcher, int preferredHotbarIndex) {
        for (int i = 0; i < 9; i++) {
            if (matcher.test(bot.getInventory().getItem(i))) return i + 1;
        }
        for (int i = 9; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (!matcher.test(stack)) continue;
            ItemStack displaced = bot.getInventory().getItem(preferredHotbarIndex);
            bot.getInventory().setItem(preferredHotbarIndex, stack);
            bot.getInventory().setItem(i, displaced);
            return preferredHotbarIndex + 1;
        }
        return -1;
    }

    private int findSpearHotbarSlot(Player bot) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (isSpearWithLunge(stack)) {
                return i + 1;
            }
        }
        for (int i = 0; i < 9; i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (isSpearItem(stack)) {
                return i + 1;
            }
        }
        return -1;
    }

    private boolean isSpearItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Identifier itemKey = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return itemKey.getPath().contains("spear");
    }

    private boolean isSpearWithLunge(ItemStack stack) {
        if (!isSpearItem(stack)) {
            return false;
        }
        ItemEnchantments enchantments = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        for (Holder<Enchantment> holder : enchantments.keySet()) {
            String enchId = holder.getRegisteredName();
            if (enchId != null && enchId.contains("lunge") && enchantments.getLevel(holder) > 0) {
                return true;
            }
        }
        return false;
    }

    private int findBestFoodHotbarSlot(Player bot) {
        int egapple = findHotbarSlot(bot, stack -> !stack.isEmpty() && stack.is(Items.ENCHANTED_GOLDEN_APPLE));
        if (egapple != -1) return egapple;
        int gapple = findHotbarSlot(bot, stack -> !stack.isEmpty() && stack.is(Items.GOLDEN_APPLE));
        if (gapple != -1) return gapple;
        return findHotbarSlot(bot, stack -> !stack.isEmpty() && stack.has(DataComponents.FOOD));
    }

    private boolean handleWebBubbleLogic(Minecraft client, Player bot, Player opponent, boolean botTookDamage) {
        Level level = client.level;
        webBubbleMoveCommand = null;
        if (level == null) return false;

        if (webBubblePhase > 0) {
            switch (webBubblePhase) {
                case 1 -> {
                    webBubblePhaseTicks--;
                    if (webBubbleTargetBlock == null) {
                        webBubblePhase = 0;
                        return false;
                    }
                    double targetX = webBubbleTargetBlock.getX() + 0.5;
                    double targetZ = webBubbleTargetBlock.getZ() + 0.5;
                    double dx = targetX - bot.getX();
                    double dz = targetZ - bot.getZ();
                    double horizDist = Math.hypot(dx, dz);

                    if (horizDist <= 0.16) {
                        webBubblePhase = 2;
                        webBubblePhaseTicks = 2;
                        return true;
                    }

                    if (webBubblePhaseTicks <= 0) {
                        webBubblePhase = 0;
                        webBubbleTargetBlock = null;
                        return false;
                    }

                    float yawRad = (float) Math.toRadians(bot.getYRot());
                    double forwardX = -Math.sin(yawRad);
                    double forwardZ = Math.cos(yawRad);
                    double rightX = Math.cos(yawRad);
                    double rightZ = Math.sin(yawRad);

                    double forwardDot = dx * forwardX + dz * forwardZ;
                    double rightDot = dx * rightX + dz * rightZ;

                    if (Math.abs(forwardDot) >= Math.abs(rightDot)) {
                        webBubbleMoveCommand = forwardDot > 0 ? "move forward" : (rightDot >= 0 ? "move right" : "move left");
                    } else {
                        webBubbleMoveCommand = rightDot > 0 ? "move right" : "move left";
                    }
                    return true;
                }
                case 2 -> {
                    webBubblePhaseTicks--;
                    if (webBubblePhaseTicks <= 0) {
                        // Self-webbing is disabled: COB tech may only target the locked opponent.
                        webBubblePhase = 3;
                        webBubblePhaseTicks = randomRange(2, 4);
                    }
                    return true;
                }
                case 3 -> {
                    webBubblePhaseTicks--;
                    if (webBubblePhaseTicks <= 0) {
                        // Do not place webs on the bot or surrounding players.
                        int foodSlot = findBestFoodHotbarSlot(bot);
                        if (foodSlot != -1) {
                            sendCommand(client, "player " + botName + " hotbar " + foodSlot);
                        }
                        webBubblePhase = 4;
                        webBubblePhaseTicks = 36;
                    }
                    return true;
                }
                case 4 -> {
                    int foodSlot = findBestFoodHotbarSlot(bot);
                    if (foodSlot != -1) {
                        sendCommand(client, "player " + botName + " hotbar " + foodSlot);
                    }

                    webBubblePhaseTicks--;
                    if (webBubblePhaseTicks <= 0) {
                        webBubblePhase = 0;
                        webBubbleTargetBlock = null;
                        return false;
                    }
                    return true;
                }
            }
        }

        if (!webBubbleEnabled || webBubbleCooldownRemaining > 0) {
            return false;
        }
        if (getEffectiveCobwebCount(bot) <= 0) {
            return false;
        }
        if (bot.getHealth() > 6.0F) {
            return false;
        }

        float triggerChance = 0.35F;
        if (opponent != null && opponent.isAlive() && isOpponentMissingHelmetWithOtherArmor(opponent)) {
            triggerChance = 0.60F;
        }

        if (botTookDamage || RANDOM.nextInt(15) == 0) {
            webBubbleCooldownRemaining = WEBBUBBLE_COOLDOWN_TICKS;
            if (RANDOM.nextFloat() < triggerChance) {
                BlockPos bestSpot = findBestWebBubbleSpot(level, bot);
                if (bestSpot != null) {
                    webBubbleTargetBlock = bestSpot;
                    webBubblePhase = 1;
                    webBubblePhaseTicks = 20;
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isOpponentMissingHelmetWithOtherArmor(Player opponent) {
        if (opponent == null) return false;
        boolean noHelmet = opponent.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
        boolean hasOtherArmor = !opponent.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
            || !opponent.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
            || !opponent.getItemBySlot(EquipmentSlot.FEET).isEmpty();
        return noHelmet && hasOtherArmor;
    }

    private BlockPos findBestWebBubbleSpot(Level level, Player bot) {
        BlockPos origin = bot.blockPosition();
        BlockPos best = null;
        int bestScore = Integer.MIN_VALUE;

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos candidate = origin.offset(dx, 0, dz);
                if (!level.getBlockState(candidate).isAir() && !level.getBlockState(candidate).is(Blocks.COBWEB)) {
                    continue;
                }
                if (!level.getBlockState(candidate.above()).isAir() && !level.getBlockState(candidate.above()).is(Blocks.COBWEB)) {
                    continue;
                }
                if (level.getBlockState(candidate.below()).isAir()) {
                    continue;
                }

                int wallScore = 0;
                for (Direction dir : Direction.Plane.HORIZONTAL) {
                    if (!level.getBlockState(candidate.relative(dir)).isAir()) wallScore += 2;
                    if (!level.getBlockState(candidate.above().relative(dir)).isAir()) wallScore += 2;
                }
                if (dx == 0 && dz == 0) wallScore += 3;

                if (wallScore > bestScore) {
                    bestScore = wallScore;
                    best = candidate;
                }
            }
        }
        return best;
    }

    private boolean isOpponentHeadWebbed(Level level, Player opponent) {
        if (level == null || opponent == null) return false;
        BlockPos headPos = opponent.blockPosition().above();
        return level.getBlockState(headPos).is(Blocks.COBWEB)
            || level.getBlockState(BlockPos.containing(opponent.getX(), opponent.getEyeY(), opponent.getZ())).is(Blocks.COBWEB);
    }

    private void tryHeadwebPressurePlateTrap(Minecraft client, Player bot, Player opponent) {
        Level level = client.level;
        if (level == null || opponent == null || !opponent.isAlive()) return;
        if (pressurePlateTrapCooldown > 0) return;
        if (bot.distanceTo(opponent) > 4.0) return;

        int plateInvSlot = findPressurePlateInventorySlot(bot);
        if (plateInvSlot == -1) return;

        BlockPos oppFeet = opponent.blockPosition();
        BlockPos targetFloorPos = null;

        if (!level.getBlockState(oppFeet.below()).isAir() && level.getBlockState(oppFeet.below()).isSolidRender()) {
            targetFloorPos = oppFeet;
        } else if (level.getBlockState(oppFeet).isAir() && !level.getBlockState(oppFeet.below(2)).isAir()) {
            targetFloorPos = oppFeet.below();
        } else if (!level.getBlockState(oppFeet.below()).isAir()) {
            targetFloorPos = oppFeet;
        }

        if (targetFloorPos == null) {
            return;
        }

        BlockState existingState = level.getBlockState(targetFloorPos);
        if (existingState.is(Blocks.COBWEB) || existingState.getBlock().getDescriptionId().contains("pressure_plate")) {
            return;
        }
        if (level.getBlockState(targetFloorPos.below()).isAir()) {
            return;
        }

        ItemStack plateStack = bot.getInventory().getItem(plateInvSlot);
        String plateId = BuiltInRegistries.BLOCK.getKey(
            ((net.minecraft.world.item.BlockItem) plateStack.getItem()).getBlock()
        ).toString();

        pressurePlateTrapCooldown = 80;
        plateStack.shrink(1);

        if (plateInvSlot >= 0 && plateInvSlot < 9) {
            sendCommand(client, "player " + botName + " hotbar " + (plateInvSlot + 1));
        }

        if (!existingState.isAir()) {
            sendCommand(client, "playsound minecraft:block.stone.break block @a " + targetFloorPos.getX() + " " + targetFloorPos.getY() + " " + targetFloorPos.getZ() + " 1.0 1.0");
            sendCommand(client, "setblock " + targetFloorPos.getX() + " " + targetFloorPos.getY() + " " + targetFloorPos.getZ() + " minecraft:air replace");
        }
        sendCommand(client, "setblock " + targetFloorPos.getX() + " " + targetFloorPos.getY() + " " + targetFloorPos.getZ() + " " + plateId + " replace");
        sendCommand(client, "playsound minecraft:block.wood.place block @a " + targetFloorPos.getX() + " " + targetFloorPos.getY() + " " + targetFloorPos.getZ() + " 1.0 1.0");
        equipPreferredShieldWeapon(client, bot);
    }

    private int findPressurePlateInventorySlot(Player bot) {
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.getCount() > 0 && stack.getItem() instanceof net.minecraft.world.item.BlockItem) {
                Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
                if (key.getPath().endsWith("_pressure_plate")) {
                    return i;
                }
            }
        }
        return -1;
    }

    private boolean hasWallOrCeilingSupport(Level level, BlockPos pos) {
        if (level == null || pos == null) return false;
        for (Direction direction : Direction.values()) {
            BlockState support = level.getBlockState(pos.relative(direction));
            if (!support.isAir() && !support.canBeReplaced() && support.getFluidState().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private boolean isOpponentCollidingWallOrCorner(Level level, Player opponent) {
        if (level == null || opponent == null) return false;
        if (opponent.horizontalCollision) {
            return true;
        }
        BlockPos feet = opponent.blockPosition();
        BlockPos head = feet.above();
        int solidSides = 0;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            if (!level.getBlockState(feet.relative(dir)).isAir() || !level.getBlockState(head.relative(dir)).isAir()) {
                solidSides++;
            }
        }
        return solidSides >= 1;
    }

    private void tryHeadWebbing(Minecraft client, Player bot, Player opponent) {
        Level level = client.level;
        if (level == null || opponent == null || !opponent.isAlive()) return;
        if (!isInCobwebRange(bot, opponent) || isHoldingFood(bot)) return;
        if (!isOpponentCollidingWallOrCorner(level, opponent)) return;

        BlockPos headPos = opponent.blockPosition().above();
        if (!level.getBlockState(headPos).isAir()) return;
        if (!hasWallOrCeilingSupport(level, headPos)) return;
        if (!isSafeCobwebPos(bot, headPos) || !hasWallOrCeilingSupport(level, headPos) || cobwebCooldownTicks > 0) return;

        if (placeOpponentCobweb(client, bot, opponent, headPos, true)) {
            headWebbingCooldownRemaining = HEADWEBBING_COOLDOWN_TICKS;
        }
    }

    private boolean isInCobwebRange(Player bot, Player opponent) {
        if (bot == null || opponent == null || !opponent.isAlive()) {
            return false;
        }
        double dist = bot.distanceTo(opponent);
        return dist >= 1.0 && dist <= 4.0;
    }

    private boolean isSafeCobwebPos(Player bot, BlockPos pos) {
        if (bot == null || pos == null) return false;
        BlockPos botPos = bot.blockPosition();
        return !pos.equals(botPos) && !pos.equals(botPos.above());
    }

    private boolean isGroundWebReplaceable(BlockState state) {
        // COB is air-only: never replace plants, liquids, or existing blocks.
        return state != null && state.isAir();
    }

    private BlockPos resolveGroundWebPos(Level level, BlockPos requested) {
        if (level == null || requested == null) return null;

        // Try the requested feet cell, then one, two, and three blocks lower.
        // A valid placement must have two air cells and a real neighboring anchor.
        for (int drop = 0; drop <= 3; drop++) {
            BlockPos candidate = requested.below(drop);
            if (candidate.getY() < level.getMinY() || candidate.getY() >= level.getMaxY() - 1) {
                continue;
            }
            if (!isGroundWebReplaceable(level.getBlockState(candidate))
                || !isGroundWebReplaceable(level.getBlockState(candidate.above()))) {
                continue;
            }
            if (!hasWallOrCeilingSupport(level, candidate)) {
                continue;
            }
            return candidate;
        }
        return null;
    }



    private void handleIdleOpponentJump(Minecraft client, Player bot, Player opponent) {
        if (opponent == null || !opponent.isAlive()) {
            return;
        }

        double dist = bot.distanceTo(opponent);
        boolean opponentEngaging = opponent.swinging
            || opponent.hurtTime > 0
            || bot.hurtTime > 0
            || aggressiveOpponents.contains(opponent.getUUID())
            || dist < 5.0;

        if (dist <= 12.0 && !opponentEngaging && idleJumpCooldownTicks <= 0 && bot.onGround()) {
            idleJumpCooldownTicks = randomRange(18, 30);
            sendCommand(client, "player " + botName + " jump once");
        }
    }

    private void handleAnklesAndJukes(Minecraft client, Player bot, Player opponent, boolean botTookDamage) {
        if (botTookDamage) {
            stopAnklesBreaker(client);
            return;
        }

        if (anklesTicksRemaining > 0) {
            return;
        }

        if (anklesCooldownTicks > 0 || opponent == null || !opponent.isAlive()) {
            return;
        }

        double dist = bot.distanceTo(opponent);
        if (((dist >= 3.0 && dist <= 4.0) || (dist > 4.0 && dist <= 6.5 && RANDOM.nextInt(2) == 0)) && RANDOM.nextInt(2) == 0) {
            String[] dirs = {"move left", "move right"};
            anklesMoveDir = dirs[RANDOM.nextInt(dirs.length)];
            anklesTicksRemaining = randomRange(2, 5);
            anklesCooldownTicks = randomRange(6, 12);
            if (RANDOM.nextInt(3) == 0) {
                sendCommand(client, "player " + botName + " jump once");
            }
        }
    }

    private void handleRandomWasdMovement(Minecraft client, Player bot) {
        if (randomWasdTicksRemaining > 0) {
            return;
        }

        if (randomWasdCooldownTicks > 0) {
            randomWasdCooldownTicks--;
            return;
        }

        if (strafeTicksRemaining > 0 || aggroActiveTicks > 0) {
            return;
        }

        if (RANDOM.nextInt(3) == 0) {
            String[] dirs = {"move left", "move right"};
            randomWasdDir = dirs[RANDOM.nextInt(dirs.length)];
            randomWasdTicksRemaining = randomRange(2, 5);
            randomWasdCooldownTicks = randomRange(12, 26);
        }
    }

    private void trackAggressivePlayers(Minecraft client, Player bot) {
        if (client.level == null) return;
        // Keep aggression live rather than permanently pinning a bot to someone who sprinted once.
        aggressiveOpponents.clear();
        for (Player player : client.level.getEntitiesOfClass(
            Player.class,
            bot.getBoundingBox().inflate(14.0),
            candidate -> candidate != bot && !isBotEntity(candidate)
        )) {
            if (player.swinging || player.isSprinting()
                || (player.hurtTime > 0 && bot.hurtTime > 0)) {
                aggressiveOpponents.add(player.getUUID());
            }
        }
    }

    private void tickCobwebCounterWithoutWater(Minecraft client, Player bot, Player opponent, boolean botTouchingCobweb) {
        if (botTouchingCobweb && webBubblePhase == 0) {
            if (webCounterCooldownRemaining <= 0 && pendingCounterCobTicks < 0 && pendingWindChargeStep == 0
                && opponent != null && opponent.isAlive() && isInCobwebRange(bot, opponent)) {
                int wcSlot = findHotbarSlot(bot, stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE));
                boolean hasWindCharge = wcSlot != -1 || hasAnyInInventory(bot, stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE));
                boolean canCob = cobwebEnabled && getEffectiveCobwebCount(bot) > 0 && canUseCobwebByConservation(bot, CobwebType.HITWEB);

                if (canCob && (!hasWindCharge || RANDOM.nextBoolean())) {
                    webCounterCooldownRemaining = WEB_COUNTER_COOLDOWN_TICKS;
                    pendingCounterCobTicks = randomRange(10, 20);
                } else if (hasWindCharge) {
                    webCounterCooldownRemaining = WEB_COUNTER_COOLDOWN_TICKS;
                    pendingWindChargeSlot = wcSlot != -1 ? wcSlot : 2;
                    sendCommand(client, "execute as " + botName + " at " + botName + " run rotate @s ~ 90");
                    pendingWindChargeStep = 2;
                }
            }
        }
    }

    private void tickPendingCounterCob(Minecraft client, Player bot, Player opponent) {
        if (pendingCounterCobTicks > 0) {
            pendingCounterCobTicks--;
            if (pendingCounterCobTicks == 0) {
                pendingCounterCobTicks = -1;
                if (cobwebEnabled && getEffectiveCobwebCount(bot) > 0
                    && opponent != null && opponent.isAlive() && isInCobwebRange(bot, opponent)) {
                    BlockPos behindOpp = getBehindOpponentPos(opponent, RANDOM.nextBoolean());
                    executeCob(client, bot, opponent, behindOpp, CobwebType.HITWEB);
                }
            }
        }
    }

    private void tickPendingWindCharge(Minecraft client, Player bot, boolean botTouchingCobweb) {
        if (pendingWindChargeStep == 2) {
            int slot = pendingWindChargeSlot != -1
                ? pendingWindChargeSlot
                : findHotbarSlot(bot, stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE));
            if (slot != -1) {
                sendCommand(client, "player " + botName + " hotbar " + slot);
                if (!botTouchingCobweb) {
                    sendCommand(client, "player " + botName + " jump once");
                }
                pendingWindChargeStep = 3;
            } else {
                pendingWindChargeStep = 0;
                pendingWindChargeSlot = -1;
            }
        } else if (pendingWindChargeStep == 3) {
            sendCommand(client, "player " + botName + " use once");
            pendingWindChargeStep = 0;
            pendingWindChargeSlot = -1;
        }
    }

    private void handleDodgeWeb(Minecraft client, Player bot, boolean botTookDamage) {
        Level level = client.level;
        if (level == null) return;

        Vec3 look = bot.getLookAngle().normalize();
        Vec3 flatLook = new Vec3(look.x, 0, look.z);
        if (flatLook.lengthSqr() < 0.001) {
            flatLook = new Vec3(0, 0, 1);
        } else {
            flatLook = flatLook.normalize();
        }
        Vec3 flatRight = new Vec3(-flatLook.z, 0, flatLook.x);

        BlockPos base = bot.blockPosition();
        BlockPos leftPos = BlockPos.containing(bot.getX() - flatRight.x * 1.0, bot.getY(), bot.getZ() - flatRight.z * 1.0);
        BlockPos rightPos = BlockPos.containing(bot.getX() + flatRight.x * 1.0, bot.getY(), bot.getZ() + flatRight.z * 1.0);
        BlockPos frontPos = BlockPos.containing(bot.getX() + flatLook.x * 1.0, bot.getY(), bot.getZ() + flatLook.z * 1.0);
        BlockPos backPos = BlockPos.containing(bot.getX() - flatLook.x * 1.0, bot.getY(), bot.getZ() - flatLook.z * 1.0);

        boolean webLeft = isCobwebAt(level, leftPos) || isCobwebAt(level, leftPos.above());
        boolean webRight = isCobwebAt(level, rightPos) || isCobwebAt(level, rightPos.above());
        boolean webFront = isCobwebAt(level, frontPos) || isCobwebAt(level, frontPos.above());
        boolean webBehind = isCobwebAt(level, backPos) || isCobwebAt(level, backPos.above()) || isCobwebAt(level, base.below());

        if (dodgeMoveTicksRemaining > 0) {
            boolean stillWebbedOnSide = (dodgeMovingLeft && webRight) || (dodgeMovingRight && webLeft);
            if (!stillWebbedOnSide && (!webLeft && !webRight)) {
                dodgeMoveTicksRemaining = 0;
                dodgeMovingLeft = false;
                dodgeMovingRight = false;
            }
        }

        if (webLeft && !dodgeMovingRight && dodgeCooldownTicks <= 0) {
            dodgeCooldownTicks = 6;
            dodgeMovingRight = true;
            dodgeMovingLeft = false;
            dodgeMoveTicksRemaining = randomRange(2, 5);
            sendCommand(client, "player " + botName + " jump once");
        }

        if (webRight && !dodgeMovingLeft && dodgeCooldownTicks <= 0) {
            dodgeCooldownTicks = 6;
            dodgeMovingLeft = true;
            dodgeMovingRight = false;
            dodgeMoveTicksRemaining = randomRange(2, 5);
            sendCommand(client, "player " + botName + " jump once");
        }

        if (webFront && dodgeCooldownTicks <= 0) {
            dodgeCooldownTicks = 8;
            sendCommand(client, "player " + botName + " jump once");
        }

        if (webBehind && botTookDamage) {
            sendCommand(client, "player " + botName + " jump once");
        }
    }

    private boolean isEntityTouchingAnyCobweb(Level level, Player entity) {
        if (level == null || entity == null) return false;
        AABB box = entity.getBoundingBox().inflate(0.15);
        int minX = (int) Math.floor(box.minX);
        int maxX = (int) Math.floor(box.maxX);
        int minY = (int) Math.floor(box.minY);
        int maxY = (int) Math.floor(box.maxY);
        int minZ = (int) Math.floor(box.minZ);
        int maxZ = (int) Math.floor(box.maxZ);

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (level.getBlockState(new BlockPos(x, y, z)).is(Blocks.COBWEB)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void handleBotShieldingLogic(Minecraft client, Player bot, Player opponent, boolean botTookDamage) {
        if (opponent != null && opponent.isAlive()
            && (isEntityTouchingAnyCobweb(client.level, opponent)
                || isHoldingFood(opponent) || isOpponentRunningAway(opponent, bot))) {
            if (botForcedShieldActive || bot.isBlocking()) {
                stopBotForcedShield(client);
                sendCommand(client, "player " + botName + " stop");
            }
            return;
        }
        if (isHoldingFood(bot)) {
            if (botForcedShieldActive) {
                stopBotForcedShield(client);
            }
            return;
        }

        // If this bot has an axe equipped while its shield is raised, release the shield
        // with one use-tap so it can resume axe pressure instead of remaining defensive.
        if (isHoldingAxe(bot) && (botForcedShieldActive || bot.isBlocking())
            && axeShieldReleaseCooldownTicks <= 0) {
            axeShieldReleaseCooldownTicks = 10;
            botForcedShieldActive = false;
            botShieldHoldTicks = 0;
            pendingShieldReholdTicks = -1;
            sendCommand(client, "player " + botName + " use once");
            return;
        }

        boolean hasOffhandShield = bot.getOffhandItem().is(Items.SHIELD) || bot.getOffhandItem().getItem() instanceof ShieldItem;
        if (!hasOffhandShield) {
            if (botForcedShieldActive) {
                stopBotForcedShield(client);
            }
            return;
        }

        if (opponent != null && opponent.isAlive() && bot.distanceTo(opponent) <= 3.0 && isHoldingAxe(opponent)) {
            if (botForcedShieldActive) {
                botForcedShieldActive = false;
                botShieldHoldTicks = 0;
            }
            sendCommand(client, "player " + botName + " use");
            return;
        }

        boolean oppHoldingWeapon = opponent != null && opponent.isAlive() && isWeaponItem(opponent.getMainHandItem());
        boolean oppRunningAway = isOpponentRunningAway(opponent, bot);

        if (!oppHoldingWeapon || oppRunningAway) {
            if (botForcedShieldActive) {
                stopBotForcedShield(client);
            }
            return;
        }

        if (botForcedShieldActive) {
            botShieldHoldTicks--;
            if (pendingShieldReholdTicks <= 0) {
                sendCommand(client, "player " + botName + " use continuous");
            }

            // While actively shielding, occasionally release the shield for one use-tap
            // when the vanilla attack cooldown is fully charged and the locked opponent
            // is within four blocks. The 12-tick gate prevents per-tick rerolls.
            if (opponent != null && opponent.isAlive() && bot.distanceTo(opponent) <= 4.0
                && bot.getAttackStrengthScale(0.0F) >= 0.999F
                && shieldFullChargeTapCooldownTicks <= 0) {
                shieldFullChargeTapCooldownTicks = 12;
                if (RANDOM.nextFloat() < 0.85F) {
                    sendCommand(client, "player " + botName + " use once");
                    pendingShieldReholdTicks = 1;
                }
            }

            if ((clientTicks - lastShieldJumpTick) >= 12 && RANDOM.nextFloat() < 0.40F) {
                lastShieldJumpTick = clientTicks;
                sendCommand(client, "player " + botName + " jump once");
            }

            if (botShieldHoldTicks <= 0) {
                stopBotForcedShield(client);
            }
            return;
        }

        double dist = bot.distanceTo(opponent);
        if (botShieldCooldownTicks <= 0 && dist >= 2.8 && dist <= 3.4 && RANDOM.nextFloat() < 0.35F) {
            botShieldCooldownTicks = 24;
            startBotForcedShield(client, bot, 70);
        }
    }

    private void startBotForcedShield(Minecraft client, Player bot, int holdTicks) {
        if (isHoldingFood(bot)) return;
        equipPreferredShieldWeapon(client, bot);
        botForcedShieldActive = true;
        botShieldHoldTicks = Math.max(botShieldHoldTicks, holdTicks);
        sendCommand(client, "player " + botName + " use continuous");
    }

    private void stopBotForcedShield(Minecraft client) {
        if (botForcedShieldActive) {
            botForcedShieldActive = false;
            botShieldHoldTicks = 0;
            sendCommand(client, "player " + botName + " use");
        }
    }

    private void equipPreferredShieldWeapon(Minecraft client, Player bot) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(ItemTags.SWORDS)) {
                sendCommand(client, "player " + botName + " hotbar " + (i + 1));
                return;
            }
        }

        // No sword available: select an empty slot so the shield is used with a fist.
        for (int i = 0; i < 9; i++) {
            if (bot.getInventory().getItem(i).isEmpty()) {
                sendCommand(client, "player " + botName + " hotbar " + (i + 1));
                return;
            }
        }
    }

    private boolean isHoldingAxe(Player player) {
        if (player == null) return false;
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        return (!main.isEmpty() && (main.getItem() instanceof AxeItem || main.is(ItemTags.AXES)))
            || (!off.isEmpty() && (off.getItem() instanceof AxeItem || off.is(ItemTags.AXES)));
    }

    private boolean isWeaponItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.is(ItemTags.SWORDS)
            || stack.is(ItemTags.AXES)
            || stack.getItem() instanceof MaceItem
            || stack.getItem() instanceof TridentItem
            || isSpearItem(stack);
    }

    private boolean isCobwebAt(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.COBWEB);
    }

    private int getSelectedHotbarIndex(Player bot) {
        if (bot == null) return 0;
        Object inventory = bot.getInventory();
        for (Class<?> type = inventory.getClass(); type != null; type = type.getSuperclass()) {
            for (String fieldName : new String[] {"selected", "selectedSlot", "field_7545"}) {
                try {
                    Field field = type.getDeclaredField(fieldName);
                    field.setAccessible(true);
                    return Math.max(0, Math.min(8, field.getInt(inventory)));
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // Continue through the inventory class hierarchy.
                }
            }
        }
        return 0;
    }

    private int findEmptyHotbarIndex(Player bot) {
        for (int i = 0; i < 9; i++) {
            if (bot.getInventory().getItem(i).isEmpty()) return i;
        }
        return -1;
    }

    private int findEmptyMainInventorySlot(Player bot) {
        for (int i = 9; i < 36; i++) {
            if (bot.getInventory().getItem(i).isEmpty()) return i;
        }
        return -1;
    }

    private void restoreLowHealthGappleSlot(Minecraft client, Player bot) {
        if (lowHpGappleMovedInventorySlot >= 0 && lowHpGappleHotbarIndex >= 0) {
            sendCommand(client, "item replace entity " + botName + " container."
                + lowHpGappleMovedInventorySlot + " from entity " + botName + " container."
                + lowHpGappleHotbarIndex);
            if (lowHpGappleStorageSlot >= 0) {
                sendCommand(client, "item replace entity " + botName + " container."
                    + lowHpGappleHotbarIndex + " from entity " + botName + " container."
                    + lowHpGappleStorageSlot);
                sendCommand(client, "item replace entity " + botName + " container."
                    + lowHpGappleStorageSlot + " with air");
            } else {
                sendCommand(client, "item replace entity " + botName + " container."
                    + lowHpGappleHotbarIndex + " with air");
            }
        }

        if (lowHpGappleReturnHotbarIndex >= 0) {
            sendCommand(client, "player " + botName + " hotbar " + (lowHpGappleReturnHotbarIndex + 1));
        }

        lowHpGappleHoldActive = false;
        lowHpGappleHoldTicksRemaining = 0;
        lowHpGappleReturnHotbarIndex = -1;
        lowHpGappleMovedInventorySlot = -1;
        lowHpGappleStorageSlot = -1;
        lowHpGappleHotbarIndex = -1;
    }

    private void tickLowHealthGappleHold(Minecraft client, Player bot) {
        if (lowHpGappleCycleCooldownTicks > 0) {
            lowHpGappleCycleCooldownTicks--;
        }

        if (lowHpGappleHoldActive) {
            if (bot.getHealth() > 6.0F || --lowHpGappleHoldTicksRemaining <= 0) {
                restoreLowHealthGappleSlot(client, bot);
            }
            return;
        }

        if (bot.getHealth() > 6.0F || lowHpGappleCycleCooldownTicks > 0
            || windChargeTechStep != 0 || spearTechStep != 0 || webBubblePhase != 0
            || elytraRetreatStep != 0 || blockClimbStep != 0) {
            return;
        }

        int returnSlot = getSelectedHotbarIndex(bot);
        int gappleHotbarSlot = findHotbarSlot(bot, this::isGoldenApple);
        int sourceInventorySlot = -1;
        int storageSlot = -1;

        if (gappleHotbarSlot == -1) {
            sourceInventorySlot = findInventorySlot(bot, this::isGoldenApple);
            if (sourceInventorySlot < 9) {
                return;
            }

            int emptyHotbarIndex = findEmptyHotbarIndex(bot);
            if (emptyHotbarIndex >= 0) {
                gappleHotbarSlot = emptyHotbarIndex + 1;
            } else {
                storageSlot = findEmptyMainInventorySlot(bot);
                if (storageSlot < 0) {
                    return;
                }
                int replacementHotbarIndex = returnSlot == 8 ? 7 : 8;
                sendCommand(client, "item replace entity " + botName + " container." + storageSlot
                    + " from entity " + botName + " container." + replacementHotbarIndex);
                sendCommand(client, "item replace entity " + botName + " container."
                    + replacementHotbarIndex + " with air");
                gappleHotbarSlot = replacementHotbarIndex + 1;
            }

            int destinationIndex = gappleHotbarSlot - 1;
            sendCommand(client, "item replace entity " + botName + " container." + destinationIndex
                + " from entity " + botName + " container." + sourceInventorySlot);
            sendCommand(client, "item replace entity " + botName + " container."
                + sourceInventorySlot + " with air");
        }

        lowHpGappleReturnHotbarIndex = returnSlot;
        lowHpGappleMovedInventorySlot = sourceInventorySlot;
        lowHpGappleStorageSlot = storageSlot;
        lowHpGappleHotbarIndex = sourceInventorySlot >= 0 ? gappleHotbarSlot - 1 : -1;
        sendCommand(client, "player " + botName + " hotbar " + gappleHotbarSlot);
        lowHpGappleHoldActive = true;
        lowHpGappleHoldTicksRemaining = 12;
        lowHpGappleCycleCooldownTicks = 40;
    }

    private boolean isBotEatingOrHealing(Player bot) {
        if (bot == null) return false;
        boolean activelyEating = bot.isUsingItem() && bot.getUseItem().has(DataComponents.FOOD);
        return activelyEating || isHoldingGoldenApple(bot);
    }

    private void handleAutomaticFoodBuffs(Minecraft client, Player bot) {
        boolean holdingGapple = isHoldingGoldenApple(bot);
        boolean eatingOtherFood = !holdingGapple
            && bot.isUsingItem() && bot.getUseItem().has(DataComponents.FOOD);

        if (holdingGapple) {
            if (!wasHoldingGapples) {
                wasHoldingGapples = true;
                wasHoldingOtherFood = false;
                sendCommand(client, "effect give " + botName + " minecraft:resistance 2 1 true");
                sendCommand(client, "effect give " + botName + " minecraft:regeneration 1 3 true");
                sendCommand(client, "effect give " + botName + " minecraft:saturation 1 254 true");
            }
        } else {
            wasHoldingGapples = false;
        }

        if (eatingOtherFood) {
            if (!wasHoldingOtherFood) {
                wasHoldingOtherFood = true;
                sendCommand(client, "effect give " + botName + " minecraft:saturation 1 254 true");
            }
        } else {
            wasHoldingOtherFood = false;
        }
    }

    private void handleOpponentOnCobwebState(Minecraft client, Player bot, Player opponent) {
        Level level = client.level;
        if (level == null || opponent == null) return;

        BlockPos oppPos = opponent.blockPosition();
        boolean oppOnCobweb = isEntityTouchingAnyCobweb(level, opponent);
        if (!oppOnCobweb) {
            webJumpLeftActive = false;
            superSpacingMode = false;
            superSpacingBacking = false;
            webCombatSideDir = "move left";
            wasBothWebbed = false;
            return;
        }

        boolean botAlsoWebbed = isEntityTouchingAnyCobweb(level, bot);
        if (botAlsoWebbed && !wasBothWebbed) {
            webCombatSideDir = RANDOM.nextBoolean() ? "move left" : "move right";
        } else if (!botAlsoWebbed) {
            webCombatSideDir = "move left";
        }
        wasBothWebbed = botAlsoWebbed;
        webJumpLeftActive = true;
        superSpacingMode = false;
        superSpacingBacking = false;
    }

    private BlockPos getBehindOpponentLandingPos(Player opponent, boolean behindDown) {
        Vec3 look = opponent.getLookAngle();
        Vec3 back = new Vec3(-look.x, 0, -look.z);
        if (back.lengthSqr() < 0.001) back = new Vec3(0, 0, -1);
        else back = back.normalize();
        Vec3 velocity = opponent.getDeltaMovement();
        double predictedY = opponent.getY() + Math.min(0.0, velocity.y * 2.0) + (behindDown ? -1.0 : 0.0);
        return BlockPos.containing(opponent.getX() + velocity.x * 2.0 + back.x,
            predictedY, opponent.getZ() + velocity.z * 2.0 + back.z);
    }

    private BlockPos getBehindOpponentPos(Player opponent, boolean behindDown) {
        Vec3 look = opponent.getLookAngle().normalize();
        Vec3 back = new Vec3(-look.x, 0, -look.z);
        if (back.lengthSqr() < 0.001) {
            back = new Vec3(0, 0, -1);
        } else {
            back = back.normalize();
        }
        int yOffset = behindDown ? -1 : 0;
        return BlockPos.containing(
            opponent.getX() + back.x * 1.0,
            opponent.getY() + yOffset,
            opponent.getZ() + back.z * 1.0
        );
    }

    private boolean canUseCobwebByConservation(Player bot, CobwebType type) {
        int botWebs = getEffectiveCobwebCount(bot);
        if (botWebs <= 0) {
            return false;
        }

        if (botWebs <= 15) {
            return type == CobwebType.STUNWEB || type == CobwebType.HITWEB || type == CobwebType.HEALWEB || type == CobwebType.PUNISHWEB || type == CobwebType.HEADWEBBING || type == CobwebType.WEBBUBBLE;
        }

        if (botWebs <= 30) {
            return estimatedOpponentCobwebs <= botWebs + 4;
        }

        return true;
    }

    /**
     * Places one fake COB only on the currently locked opponent. Inventory is
     * checked first, and exactly one web is consumed for each issued placement.
     * Other players occupying the target block veto the placement.
     */
    private boolean placeOpponentCobweb(
        Minecraft client, Player bot, Player opponent, BlockPos pos, boolean requireSupport
    ) {
        return placeOpponentCobweb(client, bot, opponent, pos, requireSupport, false, false);
    }

    private boolean placeOpponentCobweb(
        Minecraft client,
        Player bot,
        Player opponent,
        BlockPos pos,
        boolean requireSupport,
        boolean bypassCooldown,
        boolean allowCloseRange
    ) {
        boolean inRange = isInCobwebRange(bot, opponent);
        if (client == null || client.level == null || bot == null || opponent == null
            || !opponent.isAlive() || pos == null || !inRange
            || !isSafeCobwebPos(bot, pos) || getEffectiveCobwebCount(bot) <= 0
            || (!bypassCooldown && cobwebCooldownTicks > 0)) return false;
        if (lockedOpponentUuid != null && !lockedOpponentUuid.equals(opponent.getUUID())) return false;

        Level level = client.level;
        pos = resolveGroundWebPos(level, pos);
        if (pos == null || !isGroundWebReplaceable(level.getBlockState(pos))
            || !isGroundWebReplaceable(level.getBlockState(pos.above()))) return false;
        if (requireSupport && !hasWallOrCeilingSupport(level, pos)) return false;

        // A ground web is intentionally below an airborne opponent, so validate the
        // horizontal landing column rather than requiring current body-box overlap.
        double targetDx = (pos.getX() + 0.5) - opponent.getX();
        double targetDz = (pos.getZ() + 0.5) - opponent.getZ();
        if ((targetDx * targetDx + targetDz * targetDz) > 4.0) return false;
        AABB placementBox = new AABB(pos);
        for (Player nearby : level.players()) {
            if (nearby == bot || nearby == opponent || !nearby.isAlive()) continue;
            if (placementBox.intersects(nearby.getBoundingBox())) return false;
        }

        // setblock bypasses vanilla item use, so explicitly consume one inventory item.
        if (consumeOneCobweb(bot) == -1) return false;
        cobwebCooldownTicks = 40;

        // Carpet's look argument order is pitch then yaw; positive pitch looks slightly down.
        float cobPitch = Math.max(8.0F, Math.min(20.0F, bot.getXRot() + 8.0F));
        sendCommand(client, "player " + botName + " look "
            + String.format(Locale.ROOT, "%.1f %.1f", cobPitch, bot.getYRot()));
        // "keep" only places into air; it cannot overwrite a block at the target.
        sendCommand(client, "setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ()
            + " minecraft:cobweb keep");
        sendCommand(client, "playsound minecraft:block.cobweb.place block @a "
            + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " 1.0 1.0");
        return true;
    }

    private void executeCob(Minecraft client, Player bot, Player opponent, BlockPos targetPos, CobwebType type) {
        boolean stunWeb = type == CobwebType.STUNWEB;
        if (!cobwebEnabled || (!stunWeb && cobwebCooldownTicks > 0)) {
            return;
        }
        if (getEffectiveCobwebCount(bot) <= 0 || opponent == null || !opponent.isAlive()) {
            return;
        }
        if (!isInCobwebRange(bot, opponent) || client.level == null || targetPos == null) {
            return;
        }
        if (!stunWeb && !canUseCobwebByConservation(bot, type)) {
            return;
        }

        BlockPos groundPos = resolveGroundWebPos(client.level, targetPos);
        if (groundPos == null || !isSafeCobwebPos(bot, groundPos)
            || !isGroundWebReplaceable(client.level.getBlockState(groundPos))
            || !isGroundWebReplaceable(client.level.getBlockState(groundPos.above()))
            || !hasWallOrCeilingSupport(client.level, groundPos)) {
            return;
        }

        // STUNWEB may bypass the ordinary 40-tick COB cooldown, but never range/support checks.
        placeOpponentCobweb(client, bot, opponent, groundPos, true, stunWeb, false);
    }

    private boolean isEntityShielding(Player p) {
        if (p == null || !p.isAlive()) return false;
        if (p.isBlocking()) return true;
        return p.isUsingItem() && p.getUseItem().getItem() instanceof ShieldItem;
    }

    private void executeCobwebAndGappleRetreat(Minecraft client, Player bot, Player opponent) {
        if (!isInCobwebRange(bot, opponent)) {
            return;
        }
        if (getEffectiveCobwebCount(bot) <= 0) {
            return;
        }

        if (opponent != null && opponent.isAlive() && isInCobwebRange(bot, opponent)
            && !isBotEntity(opponent) && isRealPlayer(opponent)) {
            BlockPos webPos = getBehindOpponentPos(opponent, RANDOM.nextBoolean());
            placeOpponentCobweb(client, bot, opponent, webPos, true);
        }

        int gappleSlot = findHotbarSlot(bot, this::isGoldenApple);
        if (gappleSlot != -1) {
            sendCommand(client, "player " + botName + " hotbar " + gappleSlot);
            spacingRetreatingWithGapple = true;
            gappleRetreatTicks = 36;
        }
    }

    private boolean isFreshOpponentHurtEvent(Player candidate) {
        if (candidate == null) return false;
        UUID candidateId = candidate.getUUID();
        float health = candidate.getHealth();
        int hurtTime = candidate.hurtTime;
        boolean sameTarget = candidateId.equals(lastTrackedHitTargetUuid);
        boolean fresh = hurtTime > 0 && (!sameTarget
            || hurtTime > lastTrackedHitTargetHurtTime
            || health < lastTrackedHitTargetHealth - 0.01F);

        lastTrackedHitTargetUuid = candidateId;
        lastTrackedHitTargetHealth = health;
        lastTrackedHitTargetHurtTime = hurtTime;
        return fresh;
    }

    private Player detectBotHitOpponent(Minecraft client, Player bot, Player lockedOpponent, boolean botTouchingCobweb) {
        if (botTouchingCobweb || client.level == null || (clientTicks - lastBotSwingTick) <= 1
            || lockedOpponent == null || !lockedOpponent.isAlive() || isBotEntity(lockedOpponent)) {
            return null;
        }

        // Track only the locked target so one opponent's hurtTime cannot be counted repeatedly
        // while the fallback scan switches between different nearby players.
        boolean freshHurt = isFreshOpponentHurtEvent(lockedOpponent);
        if (freshHurt && bot.distanceTo(lockedOpponent) <= 3.85) {
            lastBotSwingTick = clientTicks;
            return lockedOpponent;
        }
        return null;
    }

    /**
     * Reads Stepan's existing PvP Bot setting without linking this addon against its classes at compile time.
     * The setting is exposed by /pvpbot settings criticals true|false.
     */
    private static boolean isStepanCriticalsEnabled() {
        try {
            Class<?> settingsClass = Class.forName("org.stepan1411.pvp_bot.bot.BotSettings");
            Object settings = settingsClass.getMethod("get").invoke(null);
            Object enabled = settingsClass.getMethod("isCriticalsEnabled").invoke(settings);
            return Boolean.TRUE.equals(enabled);
        } catch (ReflectiveOperationException | LinkageError exception) {
            return false;
        }
    }

    private void tickQueuedCritJump(Minecraft client, Player bot) {
        if (!pendingCritJumpAfterLanding) {
            pendingCritJumpSawAirborne = false;
            return;
        }

        if (!isStepanCriticalsEnabled()) {
            pendingCritJumpAfterLanding = false;
            pendingCritJumpSawAirborne = false;
            return;
        }

        if (!bot.onGround()) {
            pendingCritJumpSawAirborne = true;
            return;
        }

        if (pendingCritJumpSawAirborne) {
            pendingCritJumpAfterLanding = false;
            pendingCritJumpSawAirborne = false;
            sendCommand(client, "player " + botName + " jump once");
        }
    }

    private void onBotHitOpponent(
        Minecraft client,
        Player bot,
        Player opponent,
        boolean botTouchingCobweb
    ) {
        if (botTouchingCobweb) {
            return;
        }

        // Queue the jump for this bot. It fires only after the bot next lands on the ground.
        boolean confirmedCritFall = !bot.onGround() && bot.getDeltaMovement().y < -0.01;
        if (isStepanCriticalsEnabled() && confirmedCritFall) {
            pendingCritJumpAfterLanding = true;
            pendingCritJumpSawAirborne = true;
        }

        boolean opponentWebbed = client.level != null && isEntityTouchingAnyCobweb(client.level, opponent);
        if (opponentWebbed) {
            // Keep forward pressure while the opponent is webbed.
            if (isEntityTouchingAnyCobweb(client.level, bot) && RANDOM.nextFloat() < 0.50F) {
                webCombatSideDir = RANDOM.nextBoolean() ? "move left" : "move right";
            } else if (RANDOM.nextFloat() < 0.35F) {
                webCombatSideDir = RANDOM.nextBoolean() ? "move left" : "move right";
            }
        } else if (shouldAggroOpponent(bot, opponent)) {
            // Close-range aggro is handled by the movement controller; the Stepan crit toggle owns hit jumps.
        }

        double dist = bot.distanceTo(opponent);

        if (!opponentWebbed && !isHoldingFood(opponent) && !isOpponentRunningAway(opponent, bot)) {
            if (dist <= 2.3 && RANDOM.nextFloat() < 0.70F) {
                startBotForcedShield(client, bot, 20);
            } else if (dist >= 2.5 && dist <= 3.0 && RANDOM.nextFloat() < 0.45F) {
                startBotForcedShield(client, bot, 8);
            }
        }

        botHitCounter++;
        if (cobwebEnabled && getEffectiveCobwebCount(bot) > 0
            && botHitCounter >= nextHitwebThreshold && pendingHitwebTicks < 0 && isInCobwebRange(bot, opponent)) {
            botHitCounter = 0;
            nextHitwebThreshold = randomRange(3, 10);
            if (canUseCobwebByConservation(bot, CobwebType.HITWEB)) {
                pendingHitwebTicks = randomRange(3, 8);
                pendingHitwebBehindDown = RANDOM.nextBoolean();
            }
        }

        startPostHitStopAndTapBack(client, bot);

        if (!strafeEnabled) {
            return;
        }

        if (strafeTicksRemaining <= 0) {
            triggerStrafe(opponent);
        }
    }

    private void scanBotInventoryCobwebs(Player bot) {
        trackedCobwebSlots.clear();
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(Items.COBWEB) && stack.getCount() > 0) {
                trackedCobwebSlots.put(i, stack.getCount());
            }
        }
    }

    private int getEffectiveCobwebCount(Player bot) {
        if (bot == null) return 0;
        int total = 0;
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(Items.COBWEB) && stack.getCount() > 0) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private int consumeOneCobweb(Player bot) {
        if (bot == null || getEffectiveCobwebCount(bot) <= 0) {
            return -1;
        }

        for (int i = 0; i < 9; i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(Items.COBWEB) && stack.getCount() > 0) {
                stack.shrink(1);
                scanBotInventoryCobwebs(bot);
                return i + 1;
            }
        }

        for (int i = 9; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(Items.COBWEB) && stack.getCount() > 0) {
                stack.shrink(1);
                scanBotInventoryCobwebs(bot);
                return 1;
            }
        }
        return -1;
    }

    private int findHotbarSlot(Player bot, java.util.function.Predicate<ItemStack> matcher) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && matcher.test(stack)) {
                return i + 1;
            }
        }
        return -1;
    }

    private boolean isGoldenApple(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE));
    }

    private boolean isHoldingGoldenApple(Player player) {
        return isGoldenApple(player.getMainHandItem()) || isGoldenApple(player.getOffhandItem());
    }

    private Player findLockedOpponent(Minecraft client, Player bot) {
        if (client.level == null) return null;

        // Prioritize a player who has attacked this bot or is actively sprinting/swinging nearby.
        Player aggressiveTarget = null;
        double aggressiveDistance = Double.MAX_VALUE;
        for (Player player : client.level.players()) {
            if (player == bot || !player.isAlive() || isBotEntity(player)
                || !aggressiveOpponents.contains(player.getUUID())) {
                continue;
            }
            double distance = bot.distanceToSqr(player);
            if (distance < aggressiveDistance) {
                aggressiveDistance = distance;
                aggressiveTarget = player;
            }
        }
        if (aggressiveTarget != null) {
            lockedOpponentUuid = aggressiveTarget.getUUID();
            return aggressiveTarget;
        }

        if (lockedOpponentUuid != null) {
            for (Player p : client.level.players()) {
                if (p.getUUID().equals(lockedOpponentUuid) && p != bot && !isBotEntity(p) && p.isAlive()) {
                    return p;
                }
            }
        }

        Player nearest = null;
        double bestDist = Double.MAX_VALUE;
        for (Player p : client.level.players()) {
            if (p == bot || isBotEntity(p)) {
                continue;
            }
            double d = bot.distanceToSqr(p);
            if (d < bestDist) {
                bestDist = d;
                nearest = p;
            }
        }
        if (nearest != null) {
            lockedOpponentUuid = nearest.getUUID();
        }
        return nearest;
    }

    private boolean isGenerallyFacing(Player viewer, Entity target) {
        Vec3 eyePos = viewer.getEyePosition(1.0F);
        Vec3 targetCenter = target.getBoundingBox().getCenter();
        Vec3 toTarget = targetCenter.subtract(eyePos).normalize();
        Vec3 lookVec = viewer.getLookAngle().normalize();
        return lookVec.dot(toTarget) > 0.35;
    }

    private boolean isHoldingFood(Player player) {
        if (player == null) return false;
        ItemStack mainHand = player.getMainHandItem();
        ItemStack offHand = player.getOffhandItem();
        return (!mainHand.isEmpty() && mainHand.has(DataComponents.FOOD))
            || (!offHand.isEmpty() && offHand.has(DataComponents.FOOD));
    }

    private Player findBotEntity(Minecraft client) {
        if (client.level == null) return null;
        for (Player p : client.level.players()) {
            if (isBotEntity(p)) {
                return p;
            }
        }
        return null;
    }

    private boolean isBotEntity(Player player) {
        if (player == null) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (player == client.player) {
            return false;
        }
        if (controlledBotUuids.contains(player.getUUID())) {
            return true;
        }
        // Carpet fake players have no real network player-info entry.
        return client.getConnection() != null
            && client.getConnection().getPlayerInfo(player.getUUID()) == null;
    }

    private boolean isRealPlayer(Entity entity) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        if (isBotEntity(player)) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player != null && player.getUUID().equals(client.player.getUUID())) {
            return true;
        }
        if (client.getConnection() == null) {
            return true;
        }
        return client.getConnection().getPlayerInfo(player.getUUID()) != null;
    }

    private void triggerStrafe(Player targetPlayer) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        if (postHitBackStep > 0) return;

        boolean oppShieldDisabled = targetPlayer != null && !isEntityShielding(targetPlayer);
        if (oppShieldDisabled && RANDOM.nextFloat() < 0.35F && RANDOM.nextBoolean()) {
            sendCommand(client, "player " + botName + " jump once");
            strafeSideDir = null;
            strafeTicksRemaining = 0;
            return;
        }

        strafeSideDir = RANDOM.nextBoolean() ? "move left" : "move right";
        strafeTicksRemaining = randomRange(8, 14);
        applyMoveCommand(client, strafeSideDir, false);
    }

    private static void stopAnklesBreaker(Minecraft client) {
        anklesTicksRemaining = 0;
        anklesMoveDir = null;
    }

    private static void stopRandomWasd(Minecraft client) {
        randomWasdTicksRemaining = 0;
        randomWasdDir = null;
    }

    private static void clearWebCombatStates(Minecraft client) {
        webJumpLeftActive = false;
        superSpacingMode = false;
        superSpacingBacking = false;
        pendingHitwebTicks = -1;
        pendingStunWeb = false;
        pendingCounterCobTicks = -1;
    }

    private static void cancelStrafe(Minecraft client) {
        strafeSideDir = null;
        strafeTicksRemaining = 0;
        stopBotMove(client);
    }


    // Four-step Carpet block-climb sequence: equip, place, look down, jump.
    private void tickBlockClimb(Minecraft client, Player bot, Player opponent) {
        if (blockClimbStep > 0) {
            if (blockClimbDelay > 0) {
                blockClimbDelay--;
                if (blockClimbDelay > 0) return;
            }
            if (blockClimbStep == 1) {
                sendCommand(client, "player " + botName + " use once");
                blockClimbStep = 2; blockClimbDelay = 1;
            } else if (blockClimbStep == 2) {
                sendCommand(client, "player " + botName + " look down");
                blockClimbStep = 3; blockClimbDelay = 1;
            } else {
                sendCommand(client, "player " + botName + " jump once");
                restoreBlockClimbInventory(client);
                blockClimbStep = 0;
                blockClimbDelay = -1;
                blockClimbSlot = -1;
                blockClimbCooldownTicks = 12;
            }
            return;
        }
        if (blockClimbCooldownTicks > 0 || opponent == null || !opponent.isAlive()
            || (!bot.onGround() && !client.level.getBlockState(bot.blockPosition().below()).isAir())
            || bot.distanceTo(opponent) > 12.0) return;
        Vec3 motion = bot.getDeltaMovement();
        if (Math.abs(motion.x) + Math.abs(motion.z) < 0.01) {
            Vec3 towardOpponent = opponent.position().subtract(bot.position());
            motion = new Vec3(towardOpponent.x, 0, towardOpponent.z).normalize();
        }
        int stepX = motion.x > 0.01 ? 1 : (motion.x < -0.01 ? -1 : 0);
        int stepZ = motion.z > 0.01 ? 1 : (motion.z < -0.01 ? -1 : 0);
        BlockPos feet = bot.blockPosition();
        boolean underneathAir = client.level.getBlockState(feet.below()).isAir();
        boolean aboutToBeAir = client.level.getBlockState(feet.offset(stepX, -1, stepZ)).isAir();
        boolean wallAhead = !client.level.getBlockState(feet.offset(stepX, 0, stepZ)).isAir()
            && !client.level.getBlockState(feet.offset(stepX, 1, stepZ)).isAir();
        boolean higherWall = wallAhead && opponent.getY() >= bot.getY() + 1.0;
        if (!underneathAir && !aboutToBeAir && !higherWall) return;
        int usableBlockSlot = prepareBlockForClimb(client, bot);
        if (usableBlockSlot != -1) {
            blockClimbSlot = usableBlockSlot;
            sendCommand(client, "player " + botName + " hotbar " + blockClimbSlot);
            blockClimbStep = 1;
            blockClimbDelay = 1;
        }
    }

    private int prepareBlockForClimb(Minecraft client, Player bot) {
        blockClimbReturnHotbarIndex = getSelectedHotbarIndex(bot);

        // Prefer a block already on the hotbar.
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = bot.getInventory().getItem(slot);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem) {
                return slot + 1;
            }
        }

        // Otherwise move a block stack from the main inventory into an available hotbar slot.
        for (int sourceSlot = 9; sourceSlot < 36; sourceSlot++) {
            ItemStack stack = bot.getInventory().getItem(sourceSlot);
            if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem)) continue;

            int destinationSlot = findEmptyHotbarIndex(bot);
            int storageSlot = -1;

            if (destinationSlot < 0) {
                // All hotbar slots are occupied: back up the selected item in an empty main slot.
                storageSlot = findEmptyMainInventorySlot(bot);
                if (storageSlot < 0) return -1;
                destinationSlot = blockClimbReturnHotbarIndex;
                sendCommand(client, "item replace entity " + botName + " container." + storageSlot
                    + " from entity " + botName + " container." + destinationSlot);
                sendCommand(client, "item replace entity " + botName + " container."
                    + destinationSlot + " with air");
            }

            sendCommand(client, "item replace entity " + botName + " container." + destinationSlot
                + " from entity " + botName + " container." + sourceSlot);
            sendCommand(client, "item replace entity " + botName + " container." + sourceSlot + " with air");

            blockClimbMovedInventorySlot = sourceSlot;
            blockClimbStorageSlot = storageSlot;
            blockClimbHotbarIndex = destinationSlot;
            return destinationSlot + 1;
        }

        blockClimbReturnHotbarIndex = -1;
        return -1;
    }

    private void restoreBlockClimbInventory(Minecraft client) {
        if (blockClimbMovedInventorySlot >= 0 && blockClimbHotbarIndex >= 0) {
            sendCommand(client, "item replace entity " + botName + " container."
                + blockClimbMovedInventorySlot + " from entity " + botName + " container."
                + blockClimbHotbarIndex);

            if (blockClimbStorageSlot >= 0) {
                sendCommand(client, "item replace entity " + botName + " container."
                    + blockClimbHotbarIndex + " from entity " + botName + " container."
                    + blockClimbStorageSlot);
                sendCommand(client, "item replace entity " + botName + " container."
                    + blockClimbStorageSlot + " with air");
            } else {
                sendCommand(client, "item replace entity " + botName + " container."
                    + blockClimbHotbarIndex + " with air");
            }
        }

        if (blockClimbReturnHotbarIndex >= 0) {
            sendCommand(client, "player " + botName + " hotbar " + (blockClimbReturnHotbarIndex + 1));
        }

        blockClimbReturnHotbarIndex = -1;
        blockClimbMovedInventorySlot = -1;
        blockClimbStorageSlot = -1;
        blockClimbHotbarIndex = -1;
    }

    private boolean botHasShield(Player bot) {
        return bot != null && (bot.getMainHandItem().is(Items.SHIELD)
            || bot.getOffhandItem().is(Items.SHIELD));
    }

    private void tickShieldPunish(Minecraft client, Player bot, Player opponent, boolean botTookDamage) {
        if (pendingShieldReholdTicks > 0) {
            pendingShieldReholdTicks--;
            if (pendingShieldReholdTicks == 0 && botHasShield(bot) && !isHoldingFood(bot)) {
                botForcedShieldActive = true;
                botShieldHoldTicks = Math.max(botShieldHoldTicks, 8);
                sendCommand(client, "player " + botName + " use continuous");
            }
        }

        if (opponent == null || !opponent.getUUID().equals(shieldObservedOpponentUuid)) {
            wasOpponentSwingingAtShield = false;
        }
        boolean blockingNow = botForcedShieldActive || isEntityShielding(bot);
        boolean shieldWasUp = wasBotBlocking || blockingNow;
        boolean opponentSwinging = opponent != null && opponent.isAlive() && opponent.swinging;
        boolean freshSwingAtShield = shieldWasUp && opponentSwinging && !wasOpponentSwingingAtShield
            && bot.distanceTo(opponent) <= 3.7 && isGenerallyFacing(opponent, bot);
        wasOpponentSwingingAtShield = shieldWasUp && opponentSwinging;

        boolean opponentCloseAndFacing = opponent != null && opponent.isAlive()
            && bot.distanceTo(opponent) <= 3.7 && isGenerallyFacing(opponent, bot);

        if (shieldWasUp && botHasShield(bot) && opponentCloseAndFacing
            && (botTookDamage || freshSwingAtShield) && shieldPunishCooldownTicks <= 0) {
            // One right-click releases the continuously raised shield for a tick.
            // Stepan's existing auto-hit gets that opening; the shield is then raised again.
            sendCommand(client, "player " + botName + " use once");
            pendingShieldReholdTicks = 1;
            shieldPunishCooldownTicks = 8;
        }

        wasBotBlocking = botForcedShieldActive || isEntityShielding(bot);
    }

    private boolean opponentHasShield(Player opponent) {
        return opponent != null && (opponent.getMainHandItem().is(Items.SHIELD)
            || opponent.getOffhandItem().is(Items.SHIELD));
    }

    private void tickShieldBreakStun(Minecraft client, Player bot, Player opponent) {
        if (opponent == null || !opponent.isAlive()) {
            wasOpponentShielding = false;
            shieldObservedOpponentUuid = null;
            shieldBreakAttackDelay = -1;
            stunWebPlaceDelay = -1;
            return;
        }

        if (!opponent.getUUID().equals(shieldObservedOpponentUuid)) {
            shieldObservedOpponentUuid = opponent.getUUID();
            wasOpponentShielding = false;
            shieldBreakAttackDelay = -1;
            stunWebPlaceDelay = -1;
        }

        boolean hasShield = opponentHasShield(opponent);
        boolean shieldingNow = hasShield && isEntityShielding(opponent);
        boolean shieldJustDisabled = wasOpponentShielding && hasShield && !shieldingNow
            && bot.distanceTo(opponent) <= 4.0;

        wasOpponentShielding = shieldingNow;

        if (shieldJustDisabled && shieldBreakAttackDelay < 0 && stunWebPlaceDelay < 0) {
            shieldBreakAttackDelay = randomRange(1, 3);
            stunWebAttackDelay = -1;
            return;
        }

        if (shieldBreakAttackDelay > 0) {
            shieldBreakAttackDelay--;
            if (shieldBreakAttackDelay == 0) {
                sendCommand(client, "player " + botName + " attack once");
                shieldBreakAttackDelay = -1;
                stunWebPlaceDelay = randomRange(2, 5);
            }
            return;
        }

        if (stunWebPlaceDelay > 0) {
            stunWebPlaceDelay--;
            if (stunWebPlaceDelay == 0) {
                stunWebPlaceDelay = -1;
                if (opponent.isAlive() && isInCobwebRange(bot, opponent)
                    && getEffectiveCobwebCount(bot) > 0) {
                    executeCob(client, bot, opponent, opponent.blockPosition(), CobwebType.STUNWEB);
                }
            }
        }
    }

    private void tickCritOpening(Minecraft client, Player bot, Player opponent) {
        if (!critEnabled || !isStepanCriticalsEnabled() || opponent == null || !opponent.isAlive()
            || !bot.onGround() || critJumpCooldownTicks > 0) return;
        double distance = bot.distanceTo(opponent);
        if (distance >= 5.0 && distance <= 6.0 && RANDOM.nextFloat() < 0.20F) {
            sendCommand(client, "player " + botName + " jump once");
            critJumpCooldownTicks = 16;
        }
    }

    private BlockPos getFrontOpponentFeet(Player opponent) {
        Vec3 look = opponent.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 0.001) flat = new Vec3(0, 0, 1);
        flat = flat.normalize();
        return BlockPos.containing(opponent.getX() + flat.x * 0.8, opponent.getY(),
            opponent.getZ() + flat.z * 0.8);
    }

    private void tickSpecialCobwebs(Minecraft client, Player bot, Player opponent, boolean botTouchingCobweb) {
        if (botTouchingCobweb && !wasBotTouchingCobweb && pendingPunishWebTicks < 0
            && opponent != null && opponent.isAlive() && isInCobwebRange(bot, opponent)
            && RANDOM.nextFloat() < 0.85F) {
            pendingPunishWebTicks = randomRange(10, 25);
        }
        wasBotTouchingCobweb = botTouchingCobweb;
        if (pendingPunishWebTicks > 0) {
            pendingPunishWebTicks--;
            if (pendingPunishWebTicks == 0) {
                pendingPunishWebTicks = -1;
                if (opponent != null && opponent.isAlive()
                    && isInCobwebRange(bot, opponent) && cobwebCooldownTicks <= 0) {
                    executeCob(client, bot, opponent, getFrontOpponentFeet(opponent), CobwebType.PUNISHWEB);
                }
            }
        }
    }

    private static void sendCommand(Minecraft client, String commandWithoutSlash) {
        if (client != null && client.getConnection() != null) {
            client.getConnection().sendCommand(commandWithoutSlash);
        }
    }

    private int randomRange(int min, int max) {
        return RANDOM.nextInt((max - min) + 1) + min;
    }

    private static class BotSettingsScreen extends Screen {

        protected BotSettingsScreen() {
            super(Component.literal("Bot Combat Settings"));
        }

        @Override
        protected void init() {
            Map<String, Boolean> snapshot = getSettingsSnapshot();
            int y = 34;
            for (Map.Entry<String, Boolean> entry : snapshot.entrySet()) {
                String key = entry.getKey();
                boolean state = entry.getValue();
                Component label = Component.literal(key + " : " + (state ? "§atrue" : "§cfalse"));
                this.addRenderableWidget(
                    Button.builder(label, btn -> {
                        boolean next = !getSettingsSnapshot().getOrDefault(key, false);
                        setSettingByName(key, next, Minecraft.getInstance());
                        btn.setMessage(Component.literal(key + " : " + (next ? "§atrue" : "§cfalse")));
                    })
                    .bounds(this.width / 2 - 100, y, 200, 18)
                    .build()
                );
                y += 20;
            }
        }

        @Override
        public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
            guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);
            guiGraphics.drawCenteredString(this.font, Component.literal("Target Bot: " + botName), this.width / 2, 22, 0xAAAAAA);
            super.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
