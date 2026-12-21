package com.jerinex.pvpbot.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class PvPBotLT4Client implements ClientModInitializer {
    private static final List<PvPBotLT4Client> CONTROLLERS = new ArrayList<>();
    private static PvPBotLT4Client selectedController;

    // 7.127 blocks/sec at 20 TPS -> 7.127 / 20.0 = 0.35635 base movement_speed
    private static final double FORWARD_SPEED_7127_BASE = 7.127 / 20.0;
    private static final double DEFAULT_MOVEMENT_SPEED_BASE = 0.10;

    private static boolean strafeEnabled = true;
    private boolean critEnabled = true;
    private static final List<String> PLAYSTYLES = List.of("default", "nn", "comboer");
    private String playstyle = "default";
    private static boolean spacingEnabled = false;
    private static boolean stunEnabled = false;
    private static boolean aggroEnabled = true;
    private static boolean cobwebEnabled = true;
    private static boolean jumpResetEnabled = true;
    private static boolean dodgeWebEnabled = true;
    private static boolean anklesEnabled = true;
    private static boolean jumpCopyEnabled = true;
    private static boolean headWebbingEnabled = true;
    private static boolean windChargesEnabled = true;
    private static boolean spearEnabled = true;
    private static boolean pearlAggroEnabled = true;
    private static boolean cobwebConservationEnabled = true;
    private static int cobwebExtraAllowance = 4;
    private static int actionDelayMinTicks = 1;
    private static int actionDelayMaxTicks = 1;

    private static final int MAX_CONTROLLED_BOTS = 3;
    // The command-selected name is stable; botName is only the bot whose tick is running.
    private String botName= "Bot";
    private int axeShieldReleaseCooldownTicks= 0;
    private UUID lockedOpponentUuid= null;
    private final Set<UUID> aggressiveOpponents= new HashSet<>();

    // Single movement command arbiter state per tick
    private String activeMoveCommand= null;
    private boolean movementOverrideTagActive = false;
    private boolean forwardSpeed7127Active= false;

    // Temporary cobweb timers (1.2s = 24 ticks)
    private final List<TimedCobweb> timedCobwebs= new ArrayList<>();

    private record TimedCobweb(BlockPos pos, int ticksRemaining) {
    }

    // PearlAggro state
    private int pearlAggroCooldownTicks= 0;
    private int pearlReactionTicks= -1;
    private UUID trackedOpponentPearlUuid= null;
    private Vec3 trackedPearlLandingPos= null;
    private int pearlSequenceStep= 0;
    private int pearlHotbarSlot= -1;
    private boolean botPearlInFlight= false;
    private int botPearlFlightTicks= 0;
    private boolean botPearlJumpedOnLanding= false;
    private int offensivePearlReactionTicks = -1;
    private int offensivePearlCooldownTicks = 0;
    private int opponentPearlScanTicks = 0;
    private UUID opponentPearlScanTargetUuid = null;

    // Hitselect state

    // Headwebbing & pressure plate trap
    private static final int HEADWEBBING_COOLDOWN_TICKS = 60;
    private int headWebbingCooldownRemaining= 0;
    private int pressurePlateTrapCooldown= 0;
    private boolean sneakingForHeadweb= false;
    private float prevOpponentHealth= -1.0F;


    // Eating sound illusion state
    private int foodEatSoundTicks = 0;
    private String foodEatSoundItem = "";

    // WindCharge & Spear tech state
    private static final int WINDCHARGE_TECH_COOLDOWN_TICKS = 80;
    private static final int SPEAR_TECH_COOLDOWN_TICKS = 80;
    private int windChargeTechCooldownRemaining= 0;
    private int spearTechCooldownRemaining= 0;
    private boolean spearAttackSpeedApplied= false;

    private int windChargeTechStep= 0;
    private int actionDelayTicksRemaining= 0;
    private int windChargeMode= 0;
    private int windChargeHotbarSlot= -1;
    private int offensiveWindChargeCooldownTicks= 0;
    private int emergencyWindChargeCooldownTicks= 0;
    private int helmetAxeCooldownTicks= 0;
    private int helmetAxeAttackDelayTicks= 0;
    private int helmetAxeAttackSlot= -1;
    private UUID windChargeTrackedOpponentUuid= null;
    private final Set<UUID> observedOpponentWindCharges= new HashSet<>();
    private int opponentWindChargeUses= 0;
    private int botOffensiveWindChargeUses= 0;
    private int windChargeStrafeTicks= 0;
    private String windChargeStrafeDir= null;
    private int pendingPostWindChargeSpearTicks= -1;
    private int pendingPostWindChargeSpearUses = 1;
    private boolean automaticWcrunFollowupPending = false;
    private boolean wasMainHandFoodEquipped = false;
    private int mainHandFoodHoldTicks = 0;
    private boolean freshFoodTriggerPending = false;
    private int freshFoodTriggerExpiryTicks = 0;
    private int freshFoodWindCooldownTicks = 0;
    private int freshFoodSpearCooldownTicks = 0;
    private int windChargeBumpHitCount = 0;
    private int lastOpponentHurtTimeForBump = 0;
    private UUID windChargeBumpTrackedOpponent = null;
    private int windChargeBumpHitThreshold = 3;
    private int windChargeBumpCooldownTicks = 380;
    private int windChargeBumpHitCooldownTicks = 0;
    private int windChargeBumpStep = 0;
    private int windChargeBumpDelayTicks = 0;
    private int windChargeBumpFoodSlot = -1;
    private int windChargeBumpFoodReturnTicks = 0;
    private int windChargeBumpEatingTicks = 0;
    private Vec3 windChargeBumpAimPoint = null;
    private int boredWindRunCooldownTicks = 0;
    private boolean lungeChaseActive = false;
    private int preGapActiveTicks = 0;
    private int preGapCooldownTicks = 0;
    private boolean baitRetreatActive = false;
    private int windHealDelayTicks = -1;
    private int windHealEatTicks = 0;
    private int windHealFoodSlot = -1;
    private int windHealReturnSlot = -1;
    private int windHealCooldownTicks = 0;
    // Dedicated BotRinex healing controller: 0=idle, 1=hit-web, 2=back-away, 3=look-back.
    private int customHealingMode = 0;
    private int customHealingTicks = 0;
    private int customHealingWebDelay = -1;
    private UUID customHealingTargetUuid = null;
    private boolean customHealingSawUse = false;
    private int webGappleRetreatTicks = 0;
    private int lowHealthEscapeStep = 0;
    private int lowHealthEscapeType = 0;
    private int lowHealthEscapeDelayTicks = 0;
    private int lowHealthEscapeCooldownTicks = 0;
    private int postHitMovementPauseTicks = 0;
    private int freshFoodActionCooldownTicks = 0;
    private int foodTechRepeatTicks = 0;
    private int maceMirrorTechCooldownTicks = 0;
    private int healthLeadChaseCooldownTicks = 0;
    private int lowHealthEscapeFoodSlot = -1;
    private int lowHealthEscapeWindSlot = -1;
    private int lowHealthEscapeSpearSlot = -1;
    private Vec3 lowHealthEscapeAimPoint = null;
    private boolean wasOpponentFoodChaseEligible = false;
    private boolean wasOpponentLunging = false;
    private int lungeChaseTriggerCooldownTicks = 0;
    private int pendingFoodChaseTicks = -1;
    private int pendingLungeChaseTicks = -1;
    private int spearUsesRemaining = 1;
    private Vec3 spearAimPoint = null;

    private int spearTechStep= 0;
    private int spearHoldTicksElapsed= 0;
    private UUID spearCounterOpponentUuid= null;
    private double previousOpponentHorizontalSpeed= 0.0;
    private int spearActiveSlot= -1;

    // Elytra + wind-charge retreat sequence (only against an Elytra opponent).
    private int elytraRetreatStep= 0;
    private int elytraRetreatTicks= 0;
    private int elytraRetreatSlot= -1;
    private int elytraRetreatTempSlot= -1;
    private int elytraRetreatWindSlot= -1;


    // Strafe & post-hit tap-back states
    private int strafeTicksRemaining= 0;
    private String strafeSideDir= null;
    private int postHitBackStep= 0;

    // Spin around opponent state (no jump continuous; uses move left)
    private int spinTicksRemaining= 0;
    private int spinCooldownTicks= 40;

    // Un-surround backward step state
    private int surroundEscapeTicks= 0;
    private int surroundEscapeCooldown= 0;
    private String surroundEscapeSideDir= null;

    // Aggro & spacing states
    private int aggroActiveTicks= 0;
    private int aggroCooldownTicks= 0;
    private int aggroJumpCooldownTicks= 0;
    private String aggroSideMoveDir= null;
    private String webCombatSideDir= "move left";
    private boolean wasBothWebbed= false;
    private boolean wasOpponentHeadWebbedForAim= false;
    private boolean headwebAimTagInitialized= false;
    private int idleJumpCooldownTicks= 0;
    private boolean webJumpLeftActive= false;
    private boolean superSpacingMode= false;
    private boolean superSpacingBacking= false;

    // Dodgeweb state
    private int dodgeMoveTicksRemaining= 0;
    private boolean dodgeMovingLeft= false;
    private boolean dodgeMovingRight= false;
    private int dodgeCooldownTicks= 0;

    // Counter-web / windcharge state (no water escape)
    private static final int WEB_COUNTER_COOLDOWN_TICKS = 100;
    private int webCounterCooldownRemaining= 0;
    private int pendingCounterCobTicks= -1;
    private int pendingWindChargeStep= 0;
    private int pendingWindChargeSlot= -1;

    // Ankles breaker & random WASD juke state
    private int anklesTicksRemaining= 0;
    private int anklesCooldownTicks= 0;
    private String anklesMoveDir= null;
    private int randomWasdTicksRemaining= 0;
    private int randomWasdCooldownTicks= 25;

    // Spacing / low-HP cobweb + gapple retreat state
    private static final int SPACING_COOLDOWN_TICKS = 400;
    private int spacingCooldownRemaining= 0;
    private int cobwebDelayTicks= -1;
    private boolean spacingRetreatingWithGapple= false;
    private int gappleRetreatTicks= 0;

    // Cobweb, hitweb & stunweb state
    private final Map<Integer, Integer> trackedCobwebSlots= new HashMap<>();
    private int estimatedOpponentCobwebs= 0;
    private UUID trackedCobwebOpponentUuid= null;
    private boolean opponentCobwebSnapshotInitialized= false;
    private int botCobwebsPlacedAgainstOpponent= 0;
    private final Set<BlockPos> observedOpponentCobwebBlocks= new HashSet<>();
    private final Set<BlockPos> botPlacedCobwebBlocks= new HashSet<>();
    private int cobwebCooldownTicks= 0;
    private int closeCobwebCooldownTicks= 0;
    private int botHitCounter= 0;
    private int nextHitwebThreshold= 3;
    private int pendingHitwebTicks= -1;
    private boolean pendingHitwebBehindDown= false;
    private int pendingCobwebPlacementTicks = -1;
    private BlockPos pendingCobwebPlacementPos = null;
    private UUID pendingCobwebOpponentUuid = null;
    private int pendingCobwebPlacementReturnSlot = -1;
    private boolean pendingCobwebPlacementIsHeadweb = false;
    private boolean pendingStunWeb= false;
    private boolean prevOpponentOnGround= true;

    // Bot shielding state
    private boolean botForcedShieldActive= false;
    private int botShieldHoldTicks= 0;
    private int botShieldCooldownTicks= 0;
    private int lastShieldJumpTick= -100;
    private boolean wasBotBlocking= false;
    private int pendingShieldReholdTicks= -1;
    private int shieldPunishCooldownTicks= 0;
    private int shieldFullChargeTapCooldownTicks= 0;
    private boolean wasOpponentShielding= false;
    private UUID shieldObservedOpponentUuid= null;
    private boolean wasOpponentSwingingAtShield= false;
    private int shieldBreakAttackDelay= -1;
    private int stunWebAttackDelay= -1;
    private int stunWebPlaceDelay= -1;
    private int shieldingFeetWebDelayTicks = -1;
    private int pendingPunishWebTicks= -1;
    private boolean wasBotTouchingCobweb= false;
    private boolean healWebAttemptedThisJump= false;
    private boolean predictWebAttemptedThisJump= false;
    private int critJumpCooldownTicks= 0;
    private boolean pendingCritJumpAfterLanding= false;
    private boolean pendingCritJumpSawAirborne= false;
    private boolean criticalModeActive= false;
    private UUID criticalModeTargetUuid= null;
    private boolean criticalModeWasWebTrigger= false;
    private int criticalWebStopHealth= 0;
    private int criticalLandingWindowTicks= 0;
    private int criticalSurpriseAggroCooldownTicks= 0;
    private boolean criticalModeHasCrit= false;
    private boolean criticalModeSprintStateKnown = false;
    private boolean criticalModeSprintRequested = true;
    private int criticalModeJumpRetryTicks= 0;
    private int criticalModeSideStepTicks = 0;
    private String criticalModeSideStepDir = null;
    private int blockClimbCooldownTicks= 0;
    private int blockClimbStep= 0;
    private int blockClimbDelay= -1;
    private int blockClimbSlot= -1;
    private int blockClimbReturnHotbarIndex= -1;
    private int blockClimbMovedInventorySlot= -1;
    private int blockClimbStorageSlot= -1;
    private int blockClimbHotbarIndex= -1;

    // Jumpreset state
    private int pendingJumpResetTicks= -1;

    // Food buff trigger tracking
    private boolean wasHoldingGapples= false;
    private boolean wasHoldingOtherFood= false;
    private int foodBuffCooldownTicks= 0;

    // Swing & hit tracking
    private int lastBotSwingTick= -100;
    private UUID lastTrackedHitTargetUuid= null;
    private float lastTrackedHitTargetHealth= -1.0F;
    private int lastTrackedHitTargetHurtTime= 0;
    private float prevBotHealth= -1.0F;
    private int clientTicks= 0;
    private static final Random RANDOM = new Random();

    // User-triggered sequences; one queued command is sent per bot tick.
    private final List<String> manualActionCommands = new ArrayList<>();
    private int manualActionIndex = 0;
    private static boolean inventoryFeedbackListenerRegistered = false;
    private static final Pattern INVENTORY_ITEM_PATTERN =
        Pattern.compile("Slot:\\s*(-?\\d+)b,\\s*id:\\s*\"(minecraft:[a-z0-9_]+)\"");
    private String pendingManualAction = null;
    private int manualInventoryLookupTicks = 0;
    private boolean actionPriorityTagActive = false;
    private int actionPriorityTicks = 0;
    private boolean foodRetreatActive = false;
    private boolean foodRetreatSawUse = false;
    private boolean foodRetreatFinishedWhileHeld = false;
    private boolean headWebEscapeActive = false;
    private boolean headWebEscapeFailed = false;
    private int headWebEscapeTicks = 0;
    private int headWebEscapeReturnSlot = -1;
    private boolean manualSpearHoldActive = false;
    private int manualSpearHoldTicks = 0;
    private float manualSpearTargetHealth = -1.0F;
    private UUID manualSpearTargetUuid = null;


    // DiaSMP-style realistic combat controller (independent from TestMode recordings).
    private UUID diaTargetUuid = null;
    private int diaReactionTicks = -1;
    private boolean diaHasLandedHit = false;
    private int diaUnansweredHits = 0;
    private int diaLastBotHurtTime = 0;
    private int diaMovementDecisionTicks = 0;
    private int diaFreestyleTicks = 0;
    private int diaFreestyleStep = 0;
    private int diaWaitTicks = 0;
    private int diaRetreatTicks = 0;
    private boolean diaJumpLocked = false;
    private boolean diaJumpSawAirborne = false;
    private boolean diaRequireSecondFall = false;
    private int diaFallCount = 0;
    private boolean diaWasFalling = false;
    private int diaStandoffTicks = 0;
    private int diaJumpCooldownTicks = 0;
    private boolean diaAxePhase = false;
    private int diaAxeHits = 0;
    private int diaAxeHitGoal = 2;
    private int diaShieldWaitTicks = 0;
    private int diaEatingTicks = 0;
    private boolean diaEatingActive = false;
    private int diaLastAttackTick = -100;

    private enum CobwebType {
        PREDICT_JUMP,
        HITWEB,
        STUNWEB,
        HEALWEB,
        PUNISHWEB,
        SPACING_LOW_HP,
        HEADWEBBING,
    }

    public PvPBotLT4Client() { }
    private PvPBotLT4Client(String name) { this.botName = name; }

    @Override
    public void onInitializeClient() {
        if (!CONTROLLERS.contains(this)) CONTROLLERS.add(this);
        if (selectedController == null) selectedController = this;
        registerCommands();
        registerActionCommands();
        registerManualInventoryFeedbackListener();
        registerDisconnectCleanup();
        registerHitListener();
        registerTickLoop();
    }

    private static PvPBotLT4Client findController(String name) {
        for (PvPBotLT4Client controller : CONTROLLERS) {
            if (controller.botName.equalsIgnoreCase(name)) return controller;
        }
        return null;
    }

    private static boolean isManagedBotName(String name) {
        for (PvPBotLT4Client controller : CONTROLLERS) {
            if (controller.botName.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private void registerDisconnectCleanup() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            for (PvPBotLT4Client controller : new ArrayList<>(CONTROLLERS)) controller.resetAllState(client);
            CONTROLLERS.clear();
            CONTROLLERS.add(this);
            this.botName = "Bot";
            selectedController = this;
        });
    }

    private void resetAllState(Minecraft client) {
        exitCriticalMode(client);
        cancelStrafe(client);
        stopSpinAround(client);
        stopSurroundEscape(client);
        clearWebCombatStates(client);
        stopBotForcedShield(client);
        stopAnklesBreaker(client);
        stopRandomWasd(client);
        stopBotMove(client);
        clearSpearAttackSpeed(client);
        if (manualSpearHoldActive && client != null && client.player != null) {
            sendCommand(client, "player " + botName + " stop");
            sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 4");
        }
        if (actionPriorityTagActive && client != null) {
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
        }
        actionPriorityTagActive = false;
        actionPriorityTicks = 0;
        foodRetreatActive = false;
        foodRetreatSawUse = false;
        foodRetreatFinishedWhileHeld = false;
        headWebEscapeActive = false;
        headWebEscapeFailed = false;
        headWebEscapeTicks = 0;
        headWebEscapeReturnSlot = -1;
        pendingCobwebPlacementTicks = -1;
        pendingCobwebPlacementPos = null;
        pendingCobwebOpponentUuid = null;
        pendingCobwebPlacementReturnSlot = -1;
        pendingCobwebPlacementIsHeadweb = false;
        manualActionCommands.clear();
        manualActionIndex = 0;
        pendingManualAction = null;
        manualInventoryLookupTicks = 0;
        manualSpearHoldActive = false;
        manualSpearHoldTicks = 0;
        manualSpearTargetHealth = -1.0F;
        manualSpearTargetUuid = null;
        timedCobwebs.clear();
        pearlAggroCooldownTicks = 0;
        offensivePearlReactionTicks = -1;
        offensivePearlCooldownTicks = 0;
        opponentPearlScanTicks = 0;
        opponentPearlScanTargetUuid = null;
        pearlReactionTicks = -1;
        trackedOpponentPearlUuid = null;
        trackedPearlLandingPos = null;
        pearlSequenceStep = 0;
        pearlHotbarSlot = -1;
        botPearlInFlight = false;
        botPearlFlightTicks = 0;
        botPearlJumpedOnLanding = false;
        postHitBackStep = 0;
        closeCobwebCooldownTicks = 0;
        if (sneakingForHeadweb && client != null && client.player != null) {
            sendCommand(client, "player " + botName + " unsneak");
        }
        sneakingForHeadweb = false;
        foodEatSoundTicks = 0;
        foodEatSoundItem = "";
        windChargeTechCooldownRemaining = 0;
        spearTechCooldownRemaining = 0;
        windChargeTechStep = 0;
        windChargeMode = 0;
        windChargeHotbarSlot = -1;
        offensiveWindChargeCooldownTicks = 0;
        emergencyWindChargeCooldownTicks = 0;
        helmetAxeCooldownTicks = 0;
        helmetAxeAttackDelayTicks = 0;
        helmetAxeAttackSlot = -1;
        windChargeTrackedOpponentUuid = null;
        observedOpponentWindCharges.clear();
        opponentWindChargeUses = 0;
        botOffensiveWindChargeUses = 0;
        windChargeStrafeTicks = 0;
        windChargeStrafeDir = null;
        pendingPostWindChargeSpearTicks = -1;
        pendingPostWindChargeSpearUses = 1;
        wasMainHandFoodEquipped = false;
        freshFoodTriggerPending = false;
        freshFoodTriggerExpiryTicks = 0;
        freshFoodWindCooldownTicks = 0;
        freshFoodSpearCooldownTicks = 0;
        windChargeBumpHitCount = 0;
        windChargeBumpHitThreshold = randomRange(2, 4);
        windChargeBumpCooldownTicks = 0;
        windChargeBumpStep = 0;
        windChargeBumpDelayTicks = 0;
        windChargeBumpFoodSlot = -1;
        windChargeBumpFoodReturnTicks = 0;
        windChargeBumpAimPoint = null;
        boredWindRunCooldownTicks = randomRange(200, 1200);
        windChargeBumpCooldownTicks = randomRange(300, 460);
        windChargeBumpHitCooldownTicks = 0;
        lungeChaseActive = false;
        preGapActiveTicks = 0;
        preGapCooldownTicks = 0;
        baitRetreatActive = false;
        windHealDelayTicks = -1;
        windHealEatTicks = 0;
        windHealFoodSlot = -1;
        windHealReturnSlot = -1;
        windHealCooldownTicks = 0;
        criticalModeSideStepTicks = 0;
        criticalModeSideStepDir = null;
        webGappleRetreatTicks = 0;
        lowHealthEscapeStep = 0;
        lowHealthEscapeType = 0;
        lowHealthEscapeDelayTicks = 0;
        lowHealthEscapeCooldownTicks = 0;
        postHitMovementPauseTicks = 0;
        freshFoodActionCooldownTicks = 0;
        foodTechRepeatTicks = 0;
        maceMirrorTechCooldownTicks = 0;
        healthLeadChaseCooldownTicks = 0;
        lowHealthEscapeFoodSlot = -1;
        lowHealthEscapeWindSlot = -1;
        lowHealthEscapeSpearSlot = -1;
        lowHealthEscapeAimPoint = null;
        wasOpponentFoodChaseEligible = false;
        wasOpponentLunging = false;
        pendingFoodChaseTicks = -1;
        pendingLungeChaseTicks = -1;
        spearUsesRemaining = 1;
        spearAimPoint = null;
        spearTechStep = 0;
        spearHoldTicksElapsed = 0;
        spearCounterOpponentUuid = null;
        previousOpponentHorizontalSpeed = 0.0;
        spearActiveSlot = -1;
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
        wasOpponentHeadWebbedForAim = false;
        headwebAimTagInitialized = false;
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
        estimatedOpponentCobwebs = 0;
        trackedCobwebOpponentUuid = null;
        opponentCobwebSnapshotInitialized = false;
        botCobwebsPlacedAgainstOpponent = 0;
        observedOpponentCobwebBlocks.clear();
        botPlacedCobwebBlocks.clear();
        actionDelayTicksRemaining = 0;
        botHitCounter = 0;
        nextHitwebThreshold = playstyle.equals("nn") ? randomRange(1, 2) : randomRange(2, 3);
        prevOpponentOnGround = true;
        prevBotHealth = -1.0F;
        clientTicks = 0;
        lastBotSwingTick = -100;
        lastTrackedHitTargetUuid = null;
        lastTrackedHitTargetHealth = -1.0F;
        lastTrackedHitTargetHurtTime = 0;
        lastShieldJumpTick = -100;
    }

    private Map<String, Boolean> getSettingsSnapshot() {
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
        map.put("windcharges", windChargesEnabled);
        map.put("spear", spearEnabled);
        map.put("pearlaggro", pearlAggroEnabled);
        map.put("webconservation", cobwebConservationEnabled);
        return map;
    }

    private void setSettingByName(String key, boolean val, Minecraft client) {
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
            case "windcharges" -> {
                windChargesEnabled = val;
                if (!val) {
                    windChargeTechStep = 0;
                    windChargeHotbarSlot = -1;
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
            case "webconservation" -> cobwebConservationEnabled = val;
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
                ClientCommandManager.literal("bot")
                    .then(ClientCommandManager.literal("playstyle")
                        .then(ClientCommandManager.argument("botname", StringArgumentType.word())
                            .suggests((ctx, builder) -> {
                                java.util.Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                                for (PvPBotLT4Client controller : CONTROLLERS) names.add(controller.botName);
                                Minecraft mc = Minecraft.getInstance();
                                if (mc.level != null) {
                                    for (Player player : mc.level.players()) names.add(player.getName().getString());
                                }
                                for (String name : names) builder.suggest(name);
                                return builder.buildFuture();
                            })
                            .then(ClientCommandManager.argument("playstylename", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    for (String name : PLAYSTYLES) builder.suggest(name);
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> {
                                    String name = StringArgumentType.getString(ctx, "botname");
                                    String style = StringArgumentType.getString(ctx, "playstylename").toLowerCase(Locale.ROOT);
                                    if (!PLAYSTYLES.contains(style)) {
                                        ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cUnknown playstyle. Use default, nn, or comboer."));
                                        return 0;
                                    }
                                    PvPBotLT4Client target = findController(name);
                                    if (target == null) {
                                        if (CONTROLLERS.size() >= MAX_CONTROLLED_BOTS) {
                                            ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cMaximum of 3 managed bots."));
                                            return 0;
                                        }
                                        target = new PvPBotLT4Client(name);
                                        CONTROLLERS.add(target);
                                        target.registerTickLoop();
                                    }
                                    target.playstyle = style;
                                    if (style.equals("default")) target.exitCriticalMode(Minecraft.getInstance());
                                    ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §a" + name + " playstyle: §f" + style));
                                    return 1;
                                })
                            )
                        )
                    )
            );
            dispatcher.register(
                ClientCommandManager.literal("botrinex")
                    .then(ClientCommandManager.literal("gui")
                        .executes(ctx -> {
                            Minecraft mc = Minecraft.getInstance();
                            mc.execute(() -> mc.setScreen(new BotSettingsScreen()));
                            return 1;
                        })
                    )
                    .then(ClientCommandManager.literal("actiondelay")
                        .then(ClientCommandManager.argument("ticks", StringArgumentType.word())
                            .executes(ctx -> {
                                String value = StringArgumentType.getString(ctx, "ticks");
                                if (!configureActionDelay(value)) {
                                    ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cUse a fixed delay (2) or a range (1-4). Values must be 1-20."));
                                    return 0;
                                }
                                ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §aAction delay: §f" + getActionDelayLabel()));
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("cobwebconservation")
                        .then(ClientCommandManager.literal("true").executes(ctx -> {
                            setSettingByName("webconservation", true, Minecraft.getInstance());
                            ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §aCobweb conservation enabled."));
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("false").executes(ctx -> {
                            setSettingByName("webconservation", false, Minecraft.getInstance());
                            ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cCobweb conservation disabled."));
                            return 1;
                        }))
                    )
                    .then(ClientCommandManager.literal("cobwebextra")
                        .then(ClientCommandManager.argument("amount", StringArgumentType.word())
                            .executes(ctx -> {
                                try {
                                    int amount = Integer.parseInt(StringArgumentType.getString(ctx, "amount"));
                                    if (amount < 0 || amount > 20) throw new NumberFormatException();
                                    cobwebExtraAllowance = amount;
                                    ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §aOpponent web allowance: §f+" + amount));
                                    return 1;
                                } catch (NumberFormatException exception) {
                                    ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cUse a number from 0 to 20."));
                                    return 0;
                                }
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
                        .then(toggleBranch("windcharges", val -> setSettingByName("windcharges", val, Minecraft.getInstance())))
                        .then(toggleBranch("spear", val -> setSettingByName("spear", val, Minecraft.getInstance())))
                        .then(toggleBranch("pearlaggro", val -> setSettingByName("pearlaggro", val, Minecraft.getInstance())))
                    )
                    .then(ClientCommandManager.literal("list")
                        .executes(ctx -> {
                            ctx.getSource().sendFeedback(Component.literal(
                                "§8[§bBot§8] §7Settings for §f" + (selectedController == null ? botName : selectedController.botName) + "§7:"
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
                            .suggests((ctx, builder) -> {
                                java.util.Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                                Minecraft mc = Minecraft.getInstance();
                                if (mc.level != null) {
                                    for (Player player : mc.level.players()) names.add(player.getName().getString());
                                }
                                for (PvPBotLT4Client controller : CONTROLLERS) names.add(controller.botName);
                                for (String name : names) builder.suggest(name);
                                return builder.buildFuture();
                            })
                            .executes(ctx -> {
                                String requested = StringArgumentType.getString(ctx, "botname");
                                PvPBotLT4Client target = findController(requested);
                                Minecraft mc = Minecraft.getInstance();
                                if (target == null && CONTROLLERS.size() == 1
                                    && this.botName.equalsIgnoreCase("Bot") && this.findBotEntity(mc) == null) {
                                    this.botName = requested;
                                    target = this;
                                }
                                if (target == null) {
                                    if (CONTROLLERS.size() >= MAX_CONTROLLED_BOTS) {
                                        ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cMaximum of 3 bots."));
                                        return 0;
                                    }
                                    target = new PvPBotLT4Client(requested);
                                    CONTROLLERS.add(target);
                                    target.registerTickLoop();
                                }
                                selectedController = target;
                                ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §aSelected §f" + target.botName
                                    + " §8(" + CONTROLLERS.size() + "/3)"));
                                return 1;
                            })
                        )
                    )
                    .then(ClientCommandManager.literal("bots")
                        .executes(ctx -> {
                            ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §7Managed bots:"));
                            for (PvPBotLT4Client controller : CONTROLLERS) {
                                ctx.getSource().sendFeedback(Component.literal((controller == selectedController ? "§a» " : "§7- ") + "§f" + controller.botName));
                            }
                            return 1;
                        })
                    )
            );
            dispatcher.register(
                ClientCommandManager.literal("criticals")
                    .then(ClientCommandManager.literal("player")
                        .then(ClientCommandManager.argument("botname", StringArgumentType.word())
                            .suggests((ctx, builder) -> {
                                java.util.Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                                for (PvPBotLT4Client controller : CONTROLLERS) names.add(controller.botName);
                                Minecraft mc = Minecraft.getInstance();
                                if (mc.level != null) {
                                    for (Player player : mc.level.players()) names.add(player.getName().getString());
                                }
                                for (String name : names) builder.suggest(name);
                                return builder.buildFuture();
                            })
                            .then(ClientCommandManager.literal("true").executes(ctx -> {
                                String name = StringArgumentType.getString(ctx, "botname");
                                PvPBotLT4Client target = findController(name);
                                if (target == null) {
                                    if (CONTROLLERS.size() >= MAX_CONTROLLED_BOTS) {
                                        ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cMaximum of 3 managed bots."));
                                        return 0;
                                    }
                                    target = new PvPBotLT4Client(name);
                                    CONTROLLERS.add(target);
                                    target.registerTickLoop();
                                }
                                target.critEnabled = true;
                                ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §aCritical Mode enabled for §f" + name));
                                return 1;
                            }))
                            .then(ClientCommandManager.literal("false").executes(ctx -> {
                                String name = StringArgumentType.getString(ctx, "botname");
                                PvPBotLT4Client target = findController(name);
                                if (target == null) {
                                    ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cThat bot is not managed. Use /botrinex name " + name + " first."));
                                    return 0;
                                }
                                target.critEnabled = false;
                                target.exitCriticalMode(Minecraft.getInstance());
                                ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cCritical Mode disabled for §f" + name));
                                return 1;
                            }))
                        )
                    )
            );
        });
    }


    private void registerActionCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
            ClientCommandManager.literal("action")
                .then(ClientCommandManager.literal("player")
                    .then(ClientCommandManager.argument("botname", StringArgumentType.word())
                        .suggests((ctx, builder) -> {
                            java.util.Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                            Minecraft mc = Minecraft.getInstance();
                            if (mc.level != null) {
                                for (Player player : mc.level.players()) names.add(player.getName().getString());
                            }
                            for (PvPBotLT4Client controller : CONTROLLERS) names.add(controller.botName);
                            for (String name : names) builder.suggest(name);
                            return builder.buildFuture();
                        })
                        .then(ClientCommandManager.argument("action", StringArgumentType.word())
                            .suggests((ctx, builder) -> {
                                for (String action : List.of("wcbump", "wcrun", "slunge", "shold", "paway", "pearl")) {
                                    builder.suggest(action);
                                }
                                return builder.buildFuture();
                            })
                            .executes(ctx -> {
                                String requestedName = StringArgumentType.getString(ctx, "botname");
                                String action = StringArgumentType.getString(ctx, "action").toLowerCase(Locale.ROOT);
                                Minecraft mc = Minecraft.getInstance();
                                PvPBotLT4Client target = findController(requestedName);
                                if (target == null) {
                                    if (CONTROLLERS.size() >= MAX_CONTROLLED_BOTS) {
                                        ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cMaximum of 3 managed bots."));
                                        return 0;
                                    }
                                    target = new PvPBotLT4Client(requestedName);
                                    CONTROLLERS.add(target);
                                    target.registerTickLoop();
                                }
                                if (!target.startManualAction(mc, action)) {
                                    ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cUnknown action, bot unavailable, or required item is not in the hotbar (slots 1-9)."));
                                    return 0;
                                }
                                ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §aQueued §f" + action + " §afor §f" + requestedName));
                                return 1;
                            })
                        )
                    )
                )
        ));
    }

    private void registerManualInventoryFeedbackListener() {
        if (inventoryFeedbackListenerRegistered) return;
        inventoryFeedbackListenerRegistered = true;
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            String output = message.getString();
            if (output == null || !output.toLowerCase(Locale.ROOT).contains("following entity data")) return;
            for (PvPBotLT4Client controller : new ArrayList<>(CONTROLLERS)) {
                if (controller.pendingManualAction == null
                    || !output.toLowerCase(Locale.ROOT).contains(controller.botName.toLowerCase(Locale.ROOT))) continue;
                controller.handleManualInventoryResponse(Minecraft.getInstance(), output);
            }
        });
    }

    private void handleManualInventoryResponse(Minecraft client, String output) {
        String action = pendingManualAction;
        pendingManualAction = null;
        manualInventoryLookupTicks = 0;
        String wantedItem = switch (action) {
            case "wcbump", "wcrun" -> "minecraft:wind_charge";
            case "slunge", "shold" -> "spear";
            case "paway", "pearl" -> "minecraft:ender_pearl";
            default -> null;
        };
        int hotbarSlot = -1;
        Matcher matcher = INVENTORY_ITEM_PATTERN.matcher(output);
        while (matcher.find()) {
            int inventorySlot;
            try {
                inventorySlot = Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (inventorySlot < 0 || inventorySlot > 8) continue;
            String itemId = matcher.group(2);
            boolean matches = wantedItem != null
                && (wantedItem.equals("spear") ? itemId.contains("spear") : wantedItem.equals(itemId));
            if (matches) {
                hotbarSlot = inventorySlot + 1;
                break;
            }
        }

        Player bot = findBotEntity(client);
        if (hotbarSlot < 1 || bot == null || !bot.isAlive()) {
            if (client.player != null) client.player.displayClientMessage(Component.literal(
                "§8[§bBotRinex§8] §cCouldn't find " + (wantedItem == null ? "the required item" : wantedItem)
                    + " in " + botName + "'s hotbar (slots 1-9)."), false);
            return;
        }

        Player opponent = findLockedOpponent(client, bot);
        if (!queueManualAction(client, bot, opponent, action, hotbarSlot)) {
            if (client.player != null) client.player.displayClientMessage(Component.literal(
                "§8[§bBotRinex§8] §cAction cancelled: required target is unavailable."), false);
            return;
        }
        if (client.player != null) client.player.displayClientMessage(Component.literal(
            "§8[§bBotRinex§8] §aFound item in hotbar slot " + hotbarSlot + "."), false);
    }

    private boolean startManualAction(Minecraft client, String action) {
        Player bot = findBotEntity(client);
        if (bot == null || !bot.isAlive()) return false;
        if (pendingManualAction != null || manualActionIndex < manualActionCommands.size() || manualSpearHoldActive) return false;
        if (!List.of("wcbump", "wcrun", "slunge", "shold", "paway", "pearl").contains(action)) return false;
        if ((action.equals("wcrun") || action.equals("slunge")) && client.level != null
            && isEntityTouchingAnyCobweb(client.level, bot)) return false;
        if (action.equals("wcbump")) {
            Player opponent = findLockedOpponent(client, bot);
            if (opponent == null || !canStartWindChargeBump(bot, opponent)) return false;
        }

        manualActionCommands.clear();
        manualActionIndex = 0;
        requestActionPriority(client);
        pendingManualAction = action;
        manualInventoryLookupTicks = 40;
        sendCommand(client, "data get entity " + botName + " Inventory");
        return true;
    }

    private boolean queueManualAction(Minecraft client, Player bot, Player opponent, String action, int slot) {
        if ((action.equals("wcrun") || action.equals("slunge")) && client.level != null
            && isEntityTouchingAnyCobweb(client.level, bot)) return false;
        manualActionCommands.clear();
        manualActionIndex = 0;
        switch (action) {
            case "wcbump" -> {
                if (opponent == null || !canStartWindChargeBump(bot, opponent)) return false;
                manualActionCommands.add("player " + botName + " stop");
                manualActionCommands.add("player " + botName + " hotbar " + slot);
                Vec3 aimPoint = RANDOM.nextBoolean()
                    ? new Vec3(opponent.getX(), opponent.getY() + 0.05, opponent.getZ())
                    : opponent.getEyePosition(1.0F);
                manualActionCommands.add(buildPlayerLookCommand(bot, aimPoint));
                manualActionCommands.add("player " + botName + " use once");
            }
            case "wcrun" -> {
                // Release any shield/use state before starting the wind-charge run.
                manualActionCommands.add("player " + botName + " stop");
                manualActionCommands.add("player " + botName + " look down");
                manualActionCommands.add("player " + botName + " hotbar " + slot);
                manualActionCommands.add("player " + botName + " use once");
                manualActionCommands.add("player " + botName + " jump once");
            }
            case "slunge" -> {
                Vec3 opening = client.level == null ? null : findClearLungeAimPoint(client.level, bot, opponent);
                if (opening == null && opponent != null && opponent.isAlive()) opening = opponent.getEyePosition(0.65F);
                if (opening == null) opening = bot.position().add(bot.getLookAngle().scale(4.0));
                manualActionCommands.add("player " + botName + " stop");
                manualActionCommands.add("player " + botName + " jump once");
                manualActionCommands.add("player " + botName + " hotbar " + slot);
                manualActionCommands.add(buildPlayerLookCommand(bot, opening));
                manualActionCommands.add("attribute " + botName + " minecraft:attack_speed base set 1024");
                manualActionCommands.add("player " + botName + " attack once");
                manualActionCommands.add("attribute " + botName + " minecraft:attack_speed base set 4");
            }
            case "shold" -> {
                manualActionCommands.add("player " + botName + " hotbar " + slot);
                manualActionCommands.add("attribute " + botName + " minecraft:attack_speed base set 1024");
                manualActionCommands.add("player " + botName + " use continuous");
                manualSpearHoldActive = true;
                manualSpearHoldTicks = 100;
                manualSpearTargetUuid = opponent == null ? null : opponent.getUUID();
                manualSpearTargetHealth = opponent == null ? -1.0F : opponent.getHealth();
            }
            case "paway" -> {
                float[] yawOffsets = {0.0F, -20.0F, 20.0F, 180.0F};
                float lookYaw = bot.getYRot() + yawOffsets[RANDOM.nextInt(yawOffsets.length)];
                manualActionCommands.add("player " + botName + " hotbar " + slot);
                manualActionCommands.add(buildPlayerLookCommand(bot, -10.0F, lookYaw));
                manualActionCommands.add("player " + botName + " use once");
            }
            case "pearl" -> {
                manualActionCommands.add("player " + botName + " stop");
                manualActionCommands.add("player " + botName + " hotbar " + slot);
                if (opponent != null && opponent.isAlive()) {
                    double distance = bot.distanceTo(opponent);
                    Vec3 lead = opponent.position().add(opponent.getDeltaMovement().scale(Math.min(8.0, distance * 0.35)));
                    Vec3 aimPoint = new Vec3(lead.x, opponent.getEyeY() + 0.20 + Math.min(0.80, distance * 0.025), lead.z);
                    manualActionCommands.add(buildPlayerLookCommand(bot, aimPoint));
                }
                manualActionCommands.add("player " + botName + " use once");
            }
            default -> { return false; }
        }
        return true;
    }

        private String buildPlayerLookCommand(Player bot, Vec3 target) {
        Vec3 delta = target.subtract(bot.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
        return buildPlayerLookCommand(bot, pitch, yaw);
    }

    private String buildPlayerLookCommand(Player bot, float pitch, float yaw) {
        return "player " + botName + " look "
            + String.format(Locale.ROOT, "%.2f %.2f", pitch, yaw);
    }

    private boolean tickManualAction(Minecraft client, Player bot, Player opponent) {
        if (lungeChaseActive && (opponent == null || !opponent.isAlive() || bot.distanceTo(opponent) <= 6.0)) {
            lungeChaseActive = false;
            manualActionCommands.clear();
            manualActionIndex = 0;
            sendCommand(client, "player " + botName + " stop");
            sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 4");
        }
        if (pendingManualAction != null) {
            if (--manualInventoryLookupTicks <= 0) {
                String failedAction = pendingManualAction;
                pendingManualAction = null;
                if (client.player != null) client.player.displayClientMessage(Component.literal(
                    "§8[§bBotRinex§8] §cInventory lookup timed out for " + botName
                        + ". Make sure you have permission to use /data get entity."), false);
            }
            return true;
        }
        if (manualActionIndex < manualActionCommands.size()) {
            String command = manualActionCommands.get(manualActionIndex++);
            sendCommand(client, command);
            // wcrun's use and jump are one combined tick, after look-down and equip.
            if (command.equals("player " + botName + " use once")
                && manualActionIndex < manualActionCommands.size()
                && manualActionCommands.get(manualActionIndex).equals("player " + botName + " jump once")) {
                sendCommand(client, manualActionCommands.get(manualActionIndex++));
            } else if (command.equals("player " + botName + " use once")
                && manualActionIndex >= manualActionCommands.size()) {
                // A standalone WCBUMP ends with use once; take a short lateral exit.
                windChargeStrafeTicks = randomRange(2, 4);
                windChargeStrafeDir = RANDOM.nextBoolean() ? "move left" : "move right";
            }
            return true;
        }
        if (manualSpearHoldActive) {
            boolean targetDamaged = opponent != null && opponent.isAlive()
                && (manualSpearTargetUuid == null || opponent.getUUID().equals(manualSpearTargetUuid))
                && manualSpearTargetHealth >= 0.0F
                && opponent.getHealth() < manualSpearTargetHealth - 0.01F;
            manualSpearHoldTicks--;
            if (targetDamaged || manualSpearHoldTicks <= 0 || !bot.isAlive()) {
                sendCommand(client, "player " + botName + " stop");
                sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 4");
                manualSpearHoldActive = false;
                manualSpearHoldTicks = 0;
                manualSpearTargetHealth = -1.0F;
                manualSpearTargetUuid = null;
                manualActionCommands.clear();
                manualActionIndex = 0;
            }
            return true;
        }
        if (!manualActionCommands.isEmpty()) {
            manualActionCommands.clear();
            manualActionIndex = 0;
        }
        if (automaticWcrunFollowupPending) {
            automaticWcrunFollowupPending = false;
            pendingPostWindChargeSpearTicks = 8;
            pendingPostWindChargeSpearUses = Math.max(1, pendingPostWindChargeSpearUses);
        }
        return false;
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
            if (!level.isClientSide() || !(target instanceof Player targetPlayer)
                || isBotEntity(targetPlayer) || !isRealPlayer(targetPlayer)) return InteractionResult.PASS;
            for (PvPBotLT4Client controller : CONTROLLERS) {
                controller.lockedOpponentUuid = targetPlayer.getUUID();
                if (strafeEnabled && !controller.criticalModeActive && controller.strafeTicksRemaining <= 0) {
                    Player bot = controller.findBotEntity(Minecraft.getInstance());
                    if (bot != null && bot.distanceTo(targetPlayer) <= 12.0) controller.triggerStrafe(targetPlayer);
                }
            }
            return InteractionResult.PASS;
        });
    }

    private void registerTickLoop() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) return;
            Player bot = findBotEntity(client);
            if (bot == null || !bot.isAlive()) return;
            try {
                processBotTick(client, bot);
            } catch (RuntimeException exception) {
                System.err.println("[JerinexPvPAI] BotRinex tick failed for " + botName + ": " + exception.getMessage());
            }
        });
    }





    private void processBotTick(Minecraft client, Player bot) {
            clientTicks++;

            if (spacingCooldownRemaining > 0) spacingCooldownRemaining--;
            if (cobwebCooldownTicks > 0) cobwebCooldownTicks--;
            if (closeCobwebCooldownTicks > 0) closeCobwebCooldownTicks--;
            if (webCounterCooldownRemaining > 0) webCounterCooldownRemaining--;
            if (headWebbingCooldownRemaining > 0) headWebbingCooldownRemaining--;
            if (pressurePlateTrapCooldown > 0) pressurePlateTrapCooldown--;
            if (windChargeTechCooldownRemaining > 0) windChargeTechCooldownRemaining--;
            if (spearTechCooldownRemaining > 0) spearTechCooldownRemaining--;
            if (freshFoodWindCooldownTicks > 0) freshFoodWindCooldownTicks--;
            if (freshFoodSpearCooldownTicks > 0) freshFoodSpearCooldownTicks--;
            if (windChargeBumpCooldownTicks > 0) windChargeBumpCooldownTicks--;
            if (lungeChaseTriggerCooldownTicks > 0) lungeChaseTriggerCooldownTicks--;
            if (windChargeBumpHitCooldownTicks > 0) windChargeBumpHitCooldownTicks--;
            if (boredWindRunCooldownTicks > 0) boredWindRunCooldownTicks--;
            if (preGapCooldownTicks > 0) preGapCooldownTicks--;
            if (windHealCooldownTicks > 0) windHealCooldownTicks--;
            if (lowHealthEscapeCooldownTicks > 0) lowHealthEscapeCooldownTicks--;
            if (postHitMovementPauseTicks > 0) postHitMovementPauseTicks--;
            if (freshFoodActionCooldownTicks > 0) freshFoodActionCooldownTicks--;
            if (foodTechRepeatTicks > 0) foodTechRepeatTicks--;
            if (maceMirrorTechCooldownTicks > 0) maceMirrorTechCooldownTicks--;
            if (healthLeadChaseCooldownTicks > 0) healthLeadChaseCooldownTicks--;
            if (pearlAggroCooldownTicks > 0) pearlAggroCooldownTicks--;
            if (offensivePearlCooldownTicks > 0) offensivePearlCooldownTicks--;
            if (opponentPearlScanTicks > 0) opponentPearlScanTicks--;
            if (offensiveWindChargeCooldownTicks > 0) offensiveWindChargeCooldownTicks--;
            if (emergencyWindChargeCooldownTicks > 0) emergencyWindChargeCooldownTicks--;
            if (helmetAxeCooldownTicks > 0) helmetAxeCooldownTicks--;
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
            if (criticalSurpriseAggroCooldownTicks > 0) criticalSurpriseAggroCooldownTicks--;
            if (criticalModeJumpRetryTicks > 0) criticalModeJumpRetryTicks--;
            if (blockClimbCooldownTicks > 0) blockClimbCooldownTicks--;

            tickTimedCobwebs(client);
            tickPendingCobwebPlacement(client, bot);

            if (bot == null || !bot.isAlive()) {
                return;
            }
            if (!bot.getTags().contains("botrinex_managed")) {
                sendCommand(client, "tag " + botName + " add botrinex_managed");
            }
            if (!actionPriorityTagActive && !isSpecialActionLocked()
                && bot.getTags().contains("botrinex_action_priority")) {
                sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
            }

            boolean botTouchingCobweb = isEntityTouchingAnyCobweb(client.level, bot);
            Player opponent = findLockedOpponent(client, bot);
            if (botTouchingCobweb) exitCriticalMode(client);
            if (tickBotHeadWebEscape(client, bot)) return;
            if (!isSpecialActionLocked()) tickQueuedCritJump(client, bot);

            // Healing must arbitrate before Critical Mode: otherwise the critical-mode
            // early return can keep the bot attacking instead of ever selecting food.
            if (!actionPriorityTagActive && !isSpecialActionLocked()) {
                if (tickCustomHealing(client, bot, opponent, botTouchingCobweb)) {
                    if (criticalModeActive) exitCriticalMode(client);
                    tickActionPriorityWatchdog(client);
                    return;
                }
                if (tryStartWindChargeHealing(client, bot, opponent, botTouchingCobweb)) return;
            }

            // Run the close-range food retreat in the normal combat path too.
            // Previously it only ran while another special-action lock was active.
            if (!actionPriorityTagActive && tickFoodRetreatMovement(client, bot, opponent)) {
                tickActionPriorityWatchdog(client);
                return;
            }

            tickCritOpening(client, bot, opponent);
            boolean mainHandFoodNow = isMainHandFood(bot);
            if (mainHandFoodNow) {
                mainHandFoodHoldTicks = Math.min(2, mainHandFoodHoldTicks + 1);
            } else {
                mainHandFoodHoldTicks = 0;
                freshFoodTriggerPending = false;
                freshFoodTriggerExpiryTicks = 0;
            }
            // Trigger from a stable two-tick food hold, even if the bot was already holding food
            // when its controller started tracking it.
            if (mainHandFoodHoldTicks >= 2 && freshFoodActionCooldownTicks <= 0
                && !freshFoodTriggerPending) {
                freshFoodTriggerPending = true;
                freshFoodTriggerExpiryTicks = 2;
            }
            wasMainHandFoodEquipped = mainHandFoodNow;
            if (freshFoodTriggerExpiryTicks > 0) freshFoodTriggerExpiryTicks--;
            updateOpponentChaseTriggers(bot, opponent, botTouchingCobweb);
            boolean botTookDamage = bot.hurtTime > 0 || (prevBotHealth >= 0 && bot.getHealth() < prevBotHealth - 0.01F);
            prevBotHealth = bot.getHealth();
            boolean manualActionRunning = tickManualAction(client, bot, opponent);
            syncActionPriorityTag(client);
            if (manualActionRunning) {
                tickActionPriorityWatchdog(client);
                return;
            }

            // A running special sequence owns the bot for this entire tick. Only advance
            // that sequence; do not run any automatic combat utility/equipment behavior.
            if (actionPriorityTagActive || isSpecialActionLocked()) {
                exitCriticalMode(client);
                tickLowHealthEscape(client, bot);
                tickWindChargeBump(client, bot);
                tickPreGap(client, bot);
                tickWindChargeHealFollowup(client, bot);
                tickWindChargeAndSpearTechs(client, bot, botTouchingCobweb);
                tickPostWindChargeSpear(client, bot, botTouchingCobweb);
                if (pearlAggroEnabled) handlePearlAggro(client, bot, opponent);
                tickFoodRetreatMovement(client, bot, opponent);
                syncActionPriorityTag(client);
                tickActionPriorityWatchdog(client);
                return;
            }

            if (tickFoodTechRepeat(client, bot, botTouchingCobweb)) return;
            if (tickMaceMirrorAndHealthLeadChase(client, bot, opponent, botTouchingCobweb)) return;

            if (shouldUseStraightPursuit(bot, opponent) || isSpecialActionLocked()) {
                if (blockClimbStep > 0) {
                    restoreBlockClimbInventory(client);
                    blockClimbStep = 0;
                    blockClimbDelay = -1;
                    blockClimbSlot = -1;
                    blockClimbCooldownTicks = 0;
                }
            } else {
                tickBlockClimb(client, bot, opponent);
            }
            if (!isSpecialActionLocked()) {
                tickShieldPunish(client, bot, opponent, botTookDamage);
                tickShieldBreakStun(client, bot, opponent);
            }

            // Never spam sword while touching cobweb
            if (botTouchingCobweb) {
                // Deliberately avoid Carpet's toggled attack command; it can leave the fake player unable to attack.
            }

            // Fast spear attack speed while holding a spear; reset when not holding a spear
            syncSpearAttackSpeedAttribute(client, bot);

            // Eating illusion sound cycle whenever bot holds food
            tickFoodEatingSoundIllusion(client, bot);

            tickWindChargeAndSpearTechs(client, bot, botTouchingCobweb);
            tickLowHealthEscape(client, bot);
            tickWindChargeBump(client, bot);
            tickPreGap(client, bot);
            tickNewCombatTriggers(client, bot, opponent, botTouchingCobweb);
            if (actionPriorityTagActive) return;

            if (windChargeTechStep == 0 && spearTechStep == 0
                && true && elytraRetreatStep == 0) {
                handleHoldingGappleTechs(client, bot);
                if (actionPriorityTagActive) return;
            }
            tickQueuedSpearChases(client, bot, opponent, botTouchingCobweb);
            if (actionPriorityTagActive) return;
            tickPostWindChargeSpear(client, bot, botTouchingCobweb);
            if (actionPriorityTagActive) return;

            handleAutomaticFoodBuffs(client, bot);
            scanBotInventoryCobwebs(bot);
            trackAggressivePlayers(client, bot);
            trackOpponentWindCharges(client, bot, opponent);
            if (actionPriorityTagActive) return;
            trackOpponentCobwebPlacements(client, opponent);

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
            if (!headwebAimTagInitialized || oppHeadWebbed != wasOpponentHeadWebbedForAim) {
                sendCommand(client, "tag " + botName + " " + (oppHeadWebbed ? "add" : "remove")
                    + " botrinex_target_headwebbed");
                wasOpponentHeadWebbedForAim = oppHeadWebbed;
                headwebAimTagInitialized = true;
            }
            tickSpecialCobwebs(client, bot, opponent, botTouchingCobweb);

            // Counter-web / windcharge in cobweb (no water-bucket head-water escape)
            tickCobwebCounterWithoutWater(client, bot, opponent, botTouchingCobweb);
            if (actionPriorityTagActive) return;
            tickPendingCounterCob(client, bot, opponent);
            if (actionPriorityTagActive) return;
            tickPendingWindCharge(client, bot, botTouchingCobweb);
            if (actionPriorityTagActive) return;

            // PearlAggro tick & thrown pearl tracking
            if (pearlAggroEnabled) {
                handlePearlAggro(client, bot, opponent);
                if (actionPriorityTagActive) return;
            } else {
                botPearlInFlight = false;
                botPearlFlightTicks = 0;
                botPearlJumpedOnLanding = false;
            }

            tickOffensiveWindCharges(client, bot, opponent, oppTouchingCobweb);
            if (actionPriorityTagActive) return;
            tickHelmetBrokenCombat(client, bot, opponent);
            if (actionPriorityTagActive) return;

            // Delayed hitweb (3-6 ticks after hit)
            if (pendingHitwebTicks > 0) {
                pendingHitwebTicks--;
                if (pendingHitwebTicks == 0) {
                    pendingHitwebTicks = -1;
                    if (true && cobwebEnabled && getEffectiveCobwebCount(bot) > 0
                        && opponent != null && opponent.isAlive() && isInCobwebRange(bot, opponent)) {
                        BlockPos targetPos = getBehindOpponentLandingPos(opponent, pendingHitwebBehindDown);
                        executeCob(client, bot, opponent, targetPos, CobwebType.HITWEB);
                    }
                }
            }

            // Spacing cobweb delay: 3 ticks after bot gets hit under heavy low-HP trade
            if (cobwebDelayTicks > 0) {
                cobwebDelayTicks--;
                if (cobwebDelayTicks == 0) {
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


            if (headWebbingEnabled && oppTookDamage
                && headWebbingCooldownRemaining <= 0
                && opponent != null && opponent.isAlive() && bot.distanceTo(opponent) <= 4.0
                && !isHoldingFood(bot) && getEffectiveCobwebCount(bot) > 0
                && RANDOM.nextFloat() < 0.50F) {
                tryHeadWebbing(client, bot, opponent);
            }

            if (opponent != null && opponent.isAlive()
                && closeCobwebCooldownTicks <= 0 && getEffectiveCobwebCount(bot) > 0) {
                double dist = bot.distanceTo(opponent);
                if (opponent.getHealth() <= 10.0F && dist >= 1.5 && dist <= 4.5) {
                    closeCobwebCooldownTicks = 20;
                    if (RANDOM.nextFloat() < 0.50F) tryPlaceLowHpInsideCobweb(client, bot, opponent);
                }
            }

            // Close-range (2-4 blocks) opponent on cobweb -> 30% chance to cobweb opp without overwriting existing cobweb
            if (opponent != null && opponent.isAlive() && oppTouchingCobweb && closeCobwebCooldownTicks <= 0 && getEffectiveCobwebCount(bot) > 0) {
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
            {
                handleSpinAroundOpponent(client, bot, opponent);
            }

            // Step backward if surrounded by cobwebs until not surrounded
            {
                handleSurroundBackwardStep(client, bot);
            }

            // Upgraded aggro
            {
                if (aggroEnabled) {
                    handleUpgradedAggro(client, bot, opponent, oppTouchingCobweb);
                } else if (aggroActiveTicks > 0) {
                    stopAggroMovement(client);
                }
            }

            // Dodgeweb setting
            if (dodgeWebEnabled) {
                handleDodgeWeb(client, bot, botTookDamage);
            }

            // Ankles / jukes + random WASD movement
            if (anklesEnabled) {
                handleAnklesAndJukes(client, bot, opponent, botTookDamage);
            }
            {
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
                    sendCommand(client, "player " + botName + " use");
                }
            } else {
                handleBotShieldingLogic(client, bot, opponent, botTookDamage);
            }

            // Detect opponent jumping toward bot for predicted jump cobweb
            if (cobwebEnabled && getEffectiveCobwebCount(bot) > 0 && opponent != null && opponent.isAlive()) {
                if (opponent.onGround()) {
                    predictWebAttemptedThisJump = false;
                    healWebAttemptedThisJump = false;
                }
                prevOpponentOnGround = opponent.onGround();
                double predictDistance = bot.distanceTo(opponent);
                if (!predictWebAttemptedThisJump && !opponent.onGround() && opponent.getDeltaMovement().y < -0.12
                    && predictDistance >= 2.4 && predictDistance <= 4.0 && cobwebCooldownTicks <= 0) {
                    predictWebAttemptedThisJump = true;
                    if (RANDOM.nextFloat() < 0.50F) {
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
                if (actionPriorityTagActive) return;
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
            arbitrateMovementForTick(client, bot, opponent, oppTouchingCobweb);

            tickDiaSmpCombat(client, bot, opponent, botTookDamage, oppTouchingCobweb);
            tickActionPriorityWatchdog(client);
    }


    /**
     * The original LT4 controller uses static fields. Snapshotting its mutable controller fields around
     * each bot's tick gives every fake player an isolated state while keeping the existing combat routines.
     * Global feature toggles and exception/configuration data remain shared.
     */


    private void arbitrateMovementForTick(
        Minecraft client,
        Player bot,
        Player opponent,
        boolean oppTouchingCobweb
    ) {

        if (customHealingMode != 0) return;

        if (criticalModeActive) {
            strafeTicksRemaining = 0;
            strafeSideDir = null;
            postHitBackStep = 0;
            windChargeStrafeTicks = 0;
            windChargeStrafeDir = null;
            if (criticalModeSideStepTicks > 0) {
                criticalModeSideStepTicks--;
                String side = criticalModeSideStepDir;
                if (criticalModeSideStepTicks == 0) criticalModeSideStepDir = null;
                applyMoveCommand(client, side, false);
            } else {
                stopBotMove(client);
            }
            return;
        }

        if (postHitMovementPauseTicks > 0) {
            stopBotMove(client);
            sendCommand(client, "player " + botName + " move");
            return;
        }

        if (webGappleRetreatTicks > 0) {
            // Tap backward briefly, then release, producing a deliberately slow retreat.
            if (webGappleRetreatTicks % 3 == 0) applyMoveCommand(client, "move backward", false);
            else stopBotMove(client);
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
            if (botAlsoWebbed) {
                applyMoveCommand(client, webCombatSideDir, false);
            } else if (bot.distanceTo(opponent) <= 5.0 && bot.hasLineOfSight(opponent)) {
                // Keep a small safety gap from a webbed opponent instead of walking into their web.
                if (bot.distanceTo(opponent) < 1.5) applyMoveCommand(client, "move backward", false);
                else applyMoveCommand(client, webCombatSideDir, false);
            } else {
                stopBotMove(client);
            }
            return;
        } else {
            webCombatSideDir = "move left";
        }

        if (shouldUseStraightPursuit(bot, opponent) && strafeTicksRemaining <= 0 && windChargeStrafeTicks <= 0
            && criticalModeSideStepTicks <= 0) {
            clearLateralMovementForPursuit();
            applyMoveCommand(client, null, false);
            return;
        }

        if (spacingRetreatingWithGapple) {
            applyMoveCommand(client, "move left", false);
            return;
        }

        // Aggro mode is opponent-only and suppresses all lateral movement.
        if (opponent != null && opponent.isAlive() && shouldAggroOpponent(bot, opponent)
            && strafeTicksRemaining <= 0 && windChargeStrafeTicks <= 0
            && criticalModeSideStepTicks <= 0) {
            double aggroDistance = bot.distanceTo(opponent);
            strafeTicksRemaining = 0; strafeSideDir = null;
            windChargeStrafeTicks = 0; windChargeStrafeDir = null;
            surroundEscapeTicks = 0; surroundEscapeSideDir = null;
            dodgeMoveTicksRemaining = 0; dodgeMovingLeft = false; dodgeMovingRight = false;
            spinTicksRemaining = 0; anklesTicksRemaining = 0; anklesMoveDir = null;
            randomWasdTicksRemaining = 0; randomWasdDir = null;
            aggroActiveTicks = Math.max(aggroActiveTicks, 2);
            if (aggroDistance > 5.0) {
                applyMoveCommand(client, null, false);
                if (bot.onGround() && aggroJumpCooldownTicks <= 0) {
                    sendCommand(client, "player " + botName + " jump once");
                    aggroJumpCooldownTicks = 6;
                }
            } else {
                applyMoveCommand(client, null, false);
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

    private String randomWasdDir= null;

    private void applyMoveCommand(Minecraft client, String moveDirOrNull, boolean forwardSpeedCap7127) {
        if (client == null || client.player == null) {
            return;
        }
        // Forward input is reserved for slow food retreat. In direct combat, release
        // Carpet movement so PvPBot's normal pursuit controller handles the chase.
        if ("move forward".equals(moveDirOrNull) && !foodRetreatActive) {
            moveDirOrNull = null;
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
            if (movementOverrideTagActive) {
                movementOverrideTagActive = false;
                sendCommand(client, "tag " + botName + " remove botrinex_movement_override");
            }
            return;
        }

        if (!movementOverrideTagActive) {
            movementOverrideTagActive = true;
            sendCommand(client, "tag " + botName + " add botrinex_movement_override");
        }
        if (!moveDirOrNull.equals(activeMoveCommand)) {
            activeMoveCommand = moveDirOrNull;
            sendCommand(client, "player " + botName + " " + moveDirOrNull);
        }
    }

    private void stopBotMove(Minecraft client) {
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
        if (movementOverrideTagActive) {
            movementOverrideTagActive = false;
            if (client != null && client.player != null) {
                sendCommand(client, "tag " + botName + " remove botrinex_movement_override");
            }
        }
    }

    private boolean isEatingFood(Player bot) {
        return bot != null && bot.isUsingItem() && bot.getUseItem().has(DataComponents.FOOD);
    }

    private boolean tickFoodRetreatMovement(Minecraft client, Player bot, Player opponent) {
        boolean holdingFood = isHoldingFood(bot);
        boolean eatingFood = bot != null && bot.isUsingItem() && bot.getUseItem().has(DataComponents.FOOD);

        if (!holdingFood || opponent == null || !opponent.isAlive()) {
            if (foodRetreatActive) {
                foodRetreatActive = false;
                foodRetreatSawUse = false;
                stopBotMove(client);
            }
            if (!holdingFood) foodRetreatFinishedWhileHeld = false;
            return false;
        }

        if (foodRetreatFinishedWhileHeld && !eatingFood) return false;
        if (foodRetreatActive && foodRetreatSawUse && !eatingFood) {
            foodRetreatActive = false;
            foodRetreatSawUse = false;
            foodRetreatFinishedWhileHeld = true;
            sendCommand(client, "player " + botName + " stop");
            stopBotMove(client);
            return false;
        }

        double distance = bot.distanceTo(opponent);
        // Start the food-only movement lock when food is held inside four blocks.
        // Use the literal backward movement command: do not turn around and run forward.
        if (!foodRetreatActive && distance > 4.0 && !eatingFood) return false;

        if (!foodRetreatActive) {
            foodRetreatActive = true;
            foodRetreatSawUse = false;
            sendCommand(client, "player " + botName + " stop");
            if (!eatingFood) sendCommand(client, "player " + botName + " use continuous");
        }

        if (eatingFood) foodRetreatSawUse = true;

        // Retreat backward until there is a 6.5-block gap. Once safe, stop moving
        // but keep this tick locked so combat cannot interrupt the eating action.
        if (distance < 6.5) {
            applyMoveCommand(client, "move backward", false);
        } else {
            stopBotMove(client);
        }
        return true;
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

    private void stopSpinAround(Minecraft client) {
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

    private void stopSurroundEscape(Minecraft client) {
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

        if (placeOpponentCobweb(client, bot, opponent, targetPos, false)) {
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

            if (placeOpponentCobweb(client, bot, opponent, cand, false)) return;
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

        // Only the bot's own pearl can complete its landing-jump sequence.
        if (botPearlInFlight) {
            botPearlFlightTicks++;
            Entity ownPearl = findOwnedProjectile(level, bot, EntityType.ENDER_PEARL, bot.position(), 40.0);
            boolean nearGround = false;
            if (ownPearl != null) {
                Vec3 velocity = ownPearl.getDeltaMovement();
                BlockPos below = BlockPos.containing(ownPearl.getX() + velocity.x,
                    ownPearl.getY() + velocity.y - 0.35, ownPearl.getZ() + velocity.z);
                nearGround = velocity.y < -0.08 && (!level.getBlockState(below).isAir() || ownPearl.onGround());
            } else if (botPearlFlightTicks >= 30) {
                nearGround = true;
            }
            if (nearGround && !botPearlJumpedOnLanding) {
                botPearlJumpedOnLanding = true;
                sendCommand(client, "player " + botName + " jump once");
                botPearlInFlight = false;
                botPearlFlightTicks = 0;
            } else if (botPearlFlightTicks >= 45) {
                botPearlInFlight = false;
                botPearlFlightTicks = 0;
            }
        }

        if (windChargeTechStep > 0 || spearTechStep > 0 || pendingWindChargeStep > 0 || elytraRetreatStep > 0) return;
        if (opponent == null || !opponent.isAlive()) {
            pearlReactionTicks = -1;
            trackedOpponentPearlUuid = null;
            trackedPearlLandingPos = null;
            pearlSequenceStep = 0;
            return;
        }

        Entity tracked = findProjectileByUuid(level, trackedOpponentPearlUuid, opponent.position(), 64.0);
        if (tracked != null) {
            Entity owner = getProjectileOwner(tracked);
            if (owner != null && owner.getUUID().equals(opponent.getUUID())) {
                trackedPearlLandingPos = predictPearlTrajectoryTarget(level, opponent, tracked);
            }
        }

        // Randomized 4-14 tick reaction, then equip -> refresh trajectory -> aim -> throw.
        if (pearlReactionTicks > 0) {
            pearlReactionTicks--;
            if (pearlReactionTicks == 0) {
                int slot = findOrMoveHotbarSlot(bot,
                    stack -> !stack.isEmpty() && stack.is(Items.ENDER_PEARL), 5);
                if (slot > 0 && trackedPearlLandingPos != null) {
                    requestActionPriority(client);
                    sendCommand(client, "player " + botName + " stop");
                    pearlHotbarSlot = slot;
                    sendCommand(client, "player " + botName + " hotbar " + slot);
                    pearlSequenceStep = 1;
                } else {
                    pearlReactionTicks = -1;
                    trackedOpponentPearlUuid = null;
                    trackedPearlLandingPos = null;
                }
            }
            return;
        }

        if (pearlSequenceStep == 1) {
            if (tracked != null) trackedPearlLandingPos = predictPearlTrajectoryTarget(level, opponent, tracked);
            if (trackedPearlLandingPos == null) {
                pearlSequenceStep = 0;
                pearlReactionTicks = -1;
                trackedOpponentPearlUuid = null;
                trackedPearlLandingPos = null;
                pearlHotbarSlot = -1;
                return;
            }
            float[] rotation = computeLookYawPitch(bot.getEyePosition(1.0F), trackedPearlLandingPos);
            sendCommand(client, "execute as " + botName + " at " + botName + " run rotate @s "
                + String.format(Locale.ROOT, "%.1f %.1f", rotation[0], rotation[1]));
            pearlSequenceStep = 2;
            return;
        }

        if (pearlSequenceStep == 2) {
            sendCommand(client, "player " + botName + " use once");
            pearlAggroCooldownTicks = 80;
            botPearlInFlight = true;
            botPearlFlightTicks = 0;
            botPearlJumpedOnLanding = false;
            pearlSequenceStep = 0;
            pearlReactionTicks = -1;
            trackedOpponentPearlUuid = null;
            trackedPearlLandingPos = null;
            pearlHotbarSlot = -1;
            return;
        }

        if (pearlAggroCooldownTicks > 0 || botPearlInFlight || isSpecialActionLocked()) return;

        Entity opponentPearl = findOpponentThrownPearl(level, opponent);
        if (opponentPearl == null) return;
        // If the target commits to a pearl, always evaluate the chase. The bot's
        // health should not randomly cancel the only reaction to that reposition.

        int pearlSlot = findOrMoveHotbarSlot(bot,
            stack -> !stack.isEmpty() && stack.is(Items.ENDER_PEARL), 5);
        if (pearlSlot < 1) return;
        trackedOpponentPearlUuid = opponentPearl.getUUID();
        trackedPearlLandingPos = predictPearlTrajectoryTarget(level, opponent, opponentPearl);
        if (trackedPearlLandingPos != null) {
            pearlReactionTicks = randomRange(4, 14);
        } else {
            trackedOpponentPearlUuid = null;
        }
    }

    private Entity findOpponentThrownPearl(Level level, Player opponent) {
        if (level == null || opponent == null) return null;
        AABB search = opponent.getBoundingBox().inflate(64.0);
        List<Entity> pearls = level.getEntitiesOfClass(Entity.class, search,
            entity -> entity.isAlive() && entity.getType() == EntityType.ENDER_PEARL);
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Entity pearl : pearls) {
            Entity owner = getProjectileOwner(pearl);
            boolean ownedByTarget = owner != null && owner.getUUID().equals(opponent.getUUID());
            if (!ownedByTarget && owner != null) continue;

            // Some projectile implementations do not expose getOwner on the client.
            // For owner-less pearls, only infer ownership during the launch window:
            // close to the target and travelling in roughly the direction they are looking.
            if (!ownedByTarget) {
                if (pearl.position().distanceToSqr(opponent.position()) > 20.25) continue;
                Vec3 velocity = pearl.getDeltaMovement();
                Vec3 look = opponent.getLookAngle();
                if (velocity.lengthSqr() < 0.01 || velocity.normalize().dot(look.normalize()) < 0.35) continue;
            }

            double distance = pearl.position().distanceToSqr(opponent.position());
            if (distance < bestDistance) {
                bestDistance = distance;
                best = pearl;
            }
        }
        return best;
    }

    private Entity findOwnedProjectile(Level level, Player owner, EntityType<?> type, Vec3 near, double radius) {
        if (level == null || owner == null || near == null) return null;
        AABB search = new AABB(near.x - radius, near.y - radius, near.z - radius,
            near.x + radius, near.y + radius, near.z + radius);
        List<Entity> entities = level.getEntitiesOfClass(Entity.class, search,
            entity -> entity.isAlive() && entity.getType() == type);
        for (Entity entity : entities) {
            Entity projectileOwner = getProjectileOwner(entity);
            if (projectileOwner != null && projectileOwner.getUUID().equals(owner.getUUID())) return entity;
        }
        return null;
    }

    private Entity findProjectileByUuid(Level level, UUID uuid, Vec3 near, double radius) {
        if (level == null || uuid == null || near == null) return null;
        AABB search = new AABB(near.x - radius, near.y - radius, near.z - radius,
            near.x + radius, near.y + radius, near.z + radius);
        for (Entity entity : level.getEntitiesOfClass(Entity.class, search, e -> e.isAlive())) {
            if (uuid.equals(entity.getUUID())) return entity;
        }
        return null;
    }

    private Entity getProjectileOwner(Entity projectile) {
        if (projectile == null) return null;
        try {
            Method getter = projectile.getClass().getMethod("getOwner");
            Object owner = getter.invoke(projectile);
            return owner instanceof Entity entity ? entity : null;
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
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
            for (int t = 0; t < 40; t++) {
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
        double arcLift = Math.min(0.18, horiz * 0.012);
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
            || pearlReactionTicks >= 0 || pearlSequenceStep > 0
            || opponent.swinging
            || aggressiveOpponents.contains(opponent.getUUID())
            || (bot.hurtTime > 0 && bot.distanceTo(opponent) <= 8.0);
    }

    private void handleUpgradedAggro(
        Minecraft client, Player bot, Player opponent, boolean oppTouchingCobweb
    ) {
        if (opponent == null || !opponent.isAlive()) { stopAggroMovement(client); return; }
        if (shouldUseStraightPursuit(bot, opponent) && !oppTouchingCobweb) {
            aggroActiveTicks = 0; aggroSideMoveDir = null; return;
        }
        if (oppTouchingCobweb) { stopAggroMovement(client); return; }
        if (shouldAggroOpponent(bot, opponent) && bot.distanceTo(opponent) >= 4.0) {
            aggroActiveTicks = Math.max(aggroActiveTicks, 2);
            aggroSideMoveDir = null;
            if (bot.distanceTo(opponent) > 5.0 && bot.onGround() && aggroJumpCooldownTicks <= 0) {
                sendCommand(client, "player " + botName + " jump once");
                aggroJumpCooldownTicks = 6;
            }
        } else stopAggroMovement(client);
    }

    private void stopAggroMovement(Minecraft client) {
        aggroActiveTicks = 0;
        aggroSideMoveDir = null;
        aggroJumpCooldownTicks = 0;
    }

    private boolean isSpecialActionLocked() {
        return windChargeTechStep > 0 || spearTechStep > 0 || pendingWindChargeStep > 0
            || elytraRetreatStep > 0 || pearlReactionTicks >= 0 || pearlSequenceStep > 0
            || botPearlInFlight || helmetAxeAttackDelayTicks > 0 || pendingPostWindChargeSpearTicks >= 0
            || lowHealthEscapeStep > 0 || windChargeBumpStep > 0
            || windChargeBumpFoodReturnTicks > 0 || preGapActiveTicks > 0
            || windHealDelayTicks >= 0 || windHealEatTicks > 0;
    }

    private boolean shouldUseStraightPursuit(Player bot, Player opponent) {
        return bot != null && opponent != null && opponent.isAlive()
            && (isHoldingFood(opponent) || isOpponentRunningAway(opponent, bot)
                || pearlReactionTicks >= 0 || pearlSequenceStep > 0 || botPearlInFlight);
    }

    private void clearLateralMovementForPursuit() {
        strafeTicksRemaining = 0; strafeSideDir = null;
        windChargeStrafeTicks = 0; windChargeStrafeDir = null;
        surroundEscapeTicks = 0; surroundEscapeSideDir = null;
        dodgeMoveTicksRemaining = 0; dodgeMovingLeft = false; dodgeMovingRight = false;
        spinTicksRemaining = 0; anklesTicksRemaining = 0; anklesMoveDir = null;
        randomWasdTicksRemaining = 0; randomWasdDir = null;
        aggroActiveTicks = 0; aggroSideMoveDir = null;
    }

    private boolean isWindChargeProjectile(Entity entity) {
        if (entity == null) return false;
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return id != null && (id.getPath().equals("wind_charge") || id.getPath().equals("breeze_wind_charge"));
    }

    private void trackOpponentWindCharges(Minecraft client, Player bot, Player opponent) {
        if (client.level == null || opponent == null || !opponent.isAlive()) {
            windChargeTrackedOpponentUuid = null;
            observedOpponentWindCharges.clear();
            opponentWindChargeUses = 0;
            return;
        }
        if (!opponent.getUUID().equals(windChargeTrackedOpponentUuid)) {
            windChargeTrackedOpponentUuid = opponent.getUUID();
            observedOpponentWindCharges.clear();
            opponentWindChargeUses = 0;
        }
        double radius = 36.0;
        AABB search = new AABB(Math.min(bot.getX(), opponent.getX()) - radius,
            Math.min(bot.getY(), opponent.getY()) - radius, Math.min(bot.getZ(), opponent.getZ()) - radius,
            Math.max(bot.getX(), opponent.getX()) + radius, Math.max(bot.getY(), opponent.getY()) + radius,
            Math.max(bot.getZ(), opponent.getZ()) + radius);
        for (Entity charge : client.level.getEntitiesOfClass(Entity.class, search, this::isWindChargeProjectile)) {
            Entity owner = getProjectileOwner(charge);
            boolean ownedByTarget = owner != null && owner.getUUID().equals(opponent.getUUID());
            if (!ownedByTarget && owner != null) continue;
            if (!ownedByTarget) {
                // Fallback for client-side projectile types whose owner is not exposed.
                // Only accept a newly launched charge close to the locked target and
                // travelling in the direction the target is facing.
                if (charge.position().distanceToSqr(opponent.position()) > 20.25) continue;
                Vec3 velocity = charge.getDeltaMovement();
                if (velocity.lengthSqr() < 0.01
                    || velocity.normalize().dot(opponent.getLookAngle().normalize()) < 0.30) continue;
            }
            if (observedOpponentWindCharges.add(charge.getUUID())) {
                opponentWindChargeUses++;
                if (windChargesEnabled && windChargeTechStep == 0 && spearTechStep == 0
                    && pendingWindChargeStep == 0 && pearlSequenceStep == 0 && pearlReactionTicks < 0
                    && !botPearlInFlight && helmetAxeAttackDelayTicks == 0 && elytraRetreatStep == 0
                    && emergencyWindChargeCooldownTicks <= 0) {
                    int slot = findOrMoveHotbarSlot(bot,
                        stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
                    if (slot > 0) {
                        startWindChargeSequence(client, bot, slot, 3);
                        emergencyWindChargeCooldownTicks = randomRange(30, 50);
                    }
                }
            }
        }
        if (observedOpponentWindCharges.size() > 256) observedOpponentWindCharges.clear();
    }

    private void tickOffensiveWindCharges(Minecraft client, Player bot, Player opponent, boolean opponentWebbed) {
        if (!windChargesEnabled || opponent == null || !opponent.isAlive()
            || windChargeTechStep != 0 || spearTechStep != 0 || pendingWindChargeStep != 0
            || pearlSequenceStep > 0 || pearlReactionTicks >= 0 || botPearlInFlight
            || helmetAxeAttackDelayTicks > 0 || false) return;
        double distance = bot.distanceTo(opponent);

        // Keep the close-range emergency counter, but don't use this branch as the
        // ordinary random bump against an opponent already trapped in a cobweb.
        boolean closeEmergency = distance <= 2.0 && !opponentWebbed;
        boolean helmetEmergency = isBotMissingHelmetWithOtherArmor(bot)
            && bot.getHealth() <= 8.0F && distance <= 2.0;
        if ((closeEmergency || helmetEmergency) && emergencyWindChargeCooldownTicks <= 0) {
            int slot = findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
            if (slot > 0 && !bot.isInWater()) {
                startWindChargeSequence(client, bot, slot, 2);
                emergencyWindChargeCooldownTicks = randomRange(24, 40);
                return;
            }
        }

        if (offensiveWindChargeCooldownTicks > 0 || opponentWebbed
            || distance < 2.8 || distance > 4.0 || bot.isInWater()) return;

        int count = countItem(bot, Items.WIND_CHARGE);
        if (count <= 0) return;

        boolean opponentHelmetBroken = opponent.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
        float chance = opponentHelmetBroken ? 0.30F : 0.25F;
        if (RANDOM.nextFloat() >= chance) {
            offensiveWindChargeCooldownTicks = randomRange(10, 20);
            return;
        }

        int slot = findOrMoveHotbarSlot(bot,
            stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
        if (slot > 0) {
            startWindChargeSequence(client, bot, slot, 2);
            int cooldown = randomRange(100, 300);
            offensiveWindChargeCooldownTicks = opponentHelmetBroken
                ? Math.max(60, (int) (cooldown * 0.80F)) : cooldown;
        }
    }

    private int countItem(Player player, net.minecraft.world.item.Item item) {
        if (player == null) return 0;
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    private boolean isBotMissingHelmetWithOtherArmor(Player bot) {
        if (bot == null || !bot.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) return false;
        return !bot.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
            || !bot.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
            || !bot.getItemBySlot(EquipmentSlot.FEET).isEmpty();
    }

    private void tickHelmetBrokenCombat(Minecraft client, Player bot, Player opponent) {
        if (helmetAxeAttackDelayTicks > 0) {
            helmetAxeAttackDelayTicks--;
            if (helmetAxeAttackDelayTicks == 0) {
                sendCommand(client, "player " + botName + " attack once");
                if (opponent != null && opponent.isAlive()) triggerStrafe(opponent);
                helmetAxeCooldownTicks = randomRange(5, 9);
                helmetAxeAttackSlot = -1;
            }
            return;
        }
        if (!isBotMissingHelmetWithOtherArmor(bot) || opponent == null || !opponent.isAlive()
            || windChargeTechStep > 0 || spearTechStep > 0 || pendingWindChargeStep > 0
            || pearlSequenceStep > 0 || pearlReactionTicks >= 0 || botPearlInFlight) return;

        double distance = bot.distanceTo(opponent);
        if (distance <= 4.5 && helmetAxeCooldownTicks <= 0) {
            int axeSlot = findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.getItem() instanceof AxeItem, 0);
            if (axeSlot > 0) {
                sendCommand(client, "player " + botName + " hotbar " + axeSlot);
                helmetAxeAttackDelayTicks = 1;
                if (bot.onGround() && RANDOM.nextFloat() < 0.35F) {
                    sendCommand(client, "player " + botName + " jump once");
                    helmetAxeAttackDelayTicks = 2;
                }
                helmetAxeAttackSlot = axeSlot;
                return;
            }
        }

        if ((bot.getHealth() <= 8.0F || distance <= 2.0)
            && emergencyWindChargeCooldownTicks <= 0 && windChargesEnabled
            && RANDOM.nextFloat() < 0.45F) {
            int slot = findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
            if (slot > 0) {
                startWindChargeSequence(client, bot, slot, bot.getHealth() <= 8.0F ? 1 : 2);
                emergencyWindChargeCooldownTicks = randomRange(12, 22);
            }
        }
    }

    private void tickFoodEatingSoundIllusion(Minecraft client, Player bot) {
        if (!isHoldingFood(bot)) {
            foodEatSoundTicks = 0;
            foodEatSoundItem = "";
            return;
        }

        ItemStack heldFood = bot.getMainHandItem().has(DataComponents.FOOD)
            ? bot.getMainHandItem() : bot.getOffhandItem();
        String itemId = BuiltInRegistries.ITEM.getKey(heldFood.getItem()).getPath();
        if (!itemId.equals(foodEatSoundItem)) {
            foodEatSoundItem = itemId;
            foodEatSoundTicks = 0;
        }

        // Dried kelp is the 16-tick fast food; ordinary food and golden apples use 32.
        int consumeDuration = itemId.equals("dried_kelp") ? 16 : 32;
        foodEatSoundTicks++;

        // Vanilla starts chewing at elapsed tick 8, then every 4 ticks.
        // The final consume tick gets both the last chew and the burp.
        if (foodEatSoundTicks >= 8 && foodEatSoundTicks % 4 == 0) {
            float volume = RANDOM.nextBoolean() ? 1.0F : 0.5F;
            float pitch = (RANDOM.nextFloat() - RANDOM.nextFloat()) * 0.2F + 1.0F;
            sendCommand(client, "execute as " + botName + " at " + botName
                + " run playsound minecraft:entity.generic.eat master @a ~ ~ ~ "
                + String.format(Locale.ROOT, "%.2f %.3f", volume, pitch));
        }

        if (foodEatSoundTicks >= consumeDuration) {
            float burpPitch = RANDOM.nextFloat() * 0.1F + 0.9F;
            sendCommand(client, "execute as " + botName + " at " + botName
                + " run playsound minecraft:entity.player.burp master @a ~ ~ ~ "
                + String.format(Locale.ROOT, "0.5 %.3f", burpPitch));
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

    private void clearSpearAttackSpeed(Minecraft client) {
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
        if (client.level == null) return;
        if (windChargeTechStep != 0 || spearTechStep != 0 || pendingWindChargeStep != 0
            || elytraRetreatStep != 0 || pearlSequenceStep != 0 || pearlReactionTicks >= 0
            || botPearlInFlight || helmetAxeAttackDelayTicks > 0 || isEntityTouchingAnyCobweb(client.level, bot)) return;

        // Preserve the existing Elytra-vs-Elytra counter.
        int elytraSlot = findInventorySlot(bot, stack -> !stack.isEmpty() && stack.is(Items.ELYTRA));
        boolean wearingElytra = bot.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
        int windSlot = findOrMoveHotbarSlot(bot, st -> !st.isEmpty() && st.is(Items.WIND_CHARGE), 1);
        boolean opponentElytra = opponent != null && opponent.isAlive()
            && opponent.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
        if (opponentElytra && (wearingElytra || elytraSlot >= 0) && windSlot > 0
            && elytraRetreatStep == 0
            && startElytraWindChargeRetreat(client, bot, elytraSlot, windSlot)) return;

        // Continuous one-second food tech is handled independently of the old edge-trigger path.
        if (opponent == null || !opponent.isAlive()) {
            if (!freshFoodTriggerPending) return;
        }
        if (!freshFoodTriggerPending || freshFoodActionCooldownTicks > 0) return;
        if (freshFoodTriggerExpiryTicks > 1) return;
        if (freshFoodTriggerExpiryTicks <= 0) {
            freshFoodTriggerPending = false;
            return;
        }

        boolean canWind = windChargesEnabled && windSlot > 0
            && freshFoodWindCooldownTicks <= 0 && windChargeTechCooldownRemaining <= 0 && !bot.isInWater();
        int spearSlot = findOrMoveHotbarSlot(bot, this::isSpearWithLunge, 2);
        boolean canSpear = spearEnabled && spearSlot > 0 && freshFoodSpearCooldownTicks <= 0
            && spearTechCooldownRemaining <= 0;

        freshFoodTriggerPending = false;
        freshFoodTriggerExpiryTicks = 0;
        if (!canWind && !canSpear) return;

        if (canWind && canSpear) {
            if (RANDOM.nextBoolean()) {
                if (queueManualAction(client, bot, opponent, "wcrun", windSlot)) requestActionPriority(client);
            } else {
                if (queueManualAction(client, bot, opponent, "slunge", spearSlot)) requestActionPriority(client);
            }
        } else if (canWind) {
            if (queueManualAction(client, bot, opponent, "wcrun", windSlot)) requestActionPriority(client);
        } else if (canSpear) {
            if (queueManualAction(client, bot, opponent, "slunge", spearSlot)) requestActionPriority(client);
        }
    }

    private void tickPostWindChargeSpear(Minecraft client, Player bot, boolean botTouchingCobweb) {
        if (pendingPostWindChargeSpearTicks < 0) return;
        if (botTouchingCobweb || bot.isInWater()) {
            pendingPostWindChargeSpearTicks = -1;
            return;
        }
        if (windChargeTechStep != 0 || spearTechStep != 0 || pearlSequenceStep != 0
            || pearlReactionTicks >= 0 || botPearlInFlight || elytraRetreatStep != 0) return;
        if (pendingPostWindChargeSpearTicks > 0) {
            pendingPostWindChargeSpearTicks--;
            return;
        }
        Player opponent = findLockedOpponent(client, bot);
        if (lungeChaseActive && (opponent == null || !opponent.isAlive() || bot.distanceTo(opponent) <= 6.0)) {
            lungeChaseActive = false;
            pendingPostWindChargeSpearTicks = -1;
            return;
        }
        int spearSlot = findOrMoveHotbarSlot(bot, this::isSpearWithLunge, 2);
        int uses = pendingPostWindChargeSpearUses;
        pendingPostWindChargeSpearTicks = -1;
        pendingPostWindChargeSpearUses = 1;
        if (spearSlot > 0 && queueManualAction(client, bot, opponent, "slunge", spearSlot)) {
            requestActionPriority(client);
            List<String> oneLunge = new ArrayList<>(manualActionCommands);
            for (int use = 1; use < uses; use++) manualActionCommands.addAll(oneLunge);
        } else if (lungeChaseActive) {
            lungeChaseActive = false;
        }
    }

    private boolean tickFoodTechRepeat(Minecraft client, Player bot, boolean botTouchingCobweb) {
        if (!isMainHandFood(bot)) return false;
        if (foodTechRepeatTicks > 0 || botTouchingCobweb || bot.isInWater()
            || isSpecialActionLocked() || actionPriorityTagActive
            || windChargeTechStep != 0 || spearTechStep != 0 || pendingManualAction != null
            || manualActionIndex < manualActionCommands.size()) return false;

        int windSlot = windChargesEnabled ? findOrMoveHotbarSlot(bot,
            stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1) : -1;
        int spearSlot = spearEnabled ? findOrMoveHotbarSlot(bot, this::isSpearWithLunge, 2) : -1;
        boolean hasWind = windSlot > 0;
        boolean hasSpear = spearSlot > 0;
        if (!hasWind && !hasSpear) {
            foodTechRepeatTicks = 20;
            return false;
        }

        // One attempt per second while food remains in the main hand.
        foodTechRepeatTicks = 20;
        boolean chooseWind = hasWind && (!hasSpear || RANDOM.nextFloat() < 0.85F);
        if (chooseWind) {
            if (queueManualAction(client, bot, null, "wcrun", windSlot)) {
                int foodSlot = getSelectedHotbarIndex(bot) + 1;
                windHealFoodSlot = foodSlot;
                windHealReturnSlot = foodSlot;
                windHealDelayTicks = 1;
                windHealEatTicks = 0;
                requestActionPriority(client);
            }
        } else if (queueManualAction(client, bot, null, "slunge", spearSlot)) {
            requestActionPriority(client);
        }
        return actionPriorityTagActive;
    }

    private double horizontalDistance(Player first, Player second) {
        double dx = first.getX() - second.getX();
        double dz = first.getZ() - second.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private boolean tickMaceMirrorAndHealthLeadChase(Minecraft client, Player bot, Player opponent,
                                                       boolean botTouchingCobweb) {
        if (opponent == null || !opponent.isAlive() || client.level == null || botTouchingCobweb
            || bot.isInWater() || isSpecialActionLocked() || actionPriorityTagActive
            || manualActionIndex < manualActionCommands.size() || pendingManualAction != null
            || windChargeTechStep != 0 || spearTechStep != 0) return false;

        double horizontal = horizontalDistance(bot, opponent);
        int spearSlot = spearEnabled ? findOrMoveHotbarSlot(bot, this::isSpearWithLunge, 2) : -1;
        int windSlot = windChargesEnabled ? findOrMoveHotbarSlot(bot,
            stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1) : -1;

        boolean botHasMace = findInventorySlot(bot, stack -> !stack.isEmpty() && stack.is(Items.MACE)) >= 0;
        boolean opponentHasMace = opponent.getMainHandItem().is(Items.MACE)
            || opponent.getOffhandItem().is(Items.MACE);
        boolean bothMaces = botHasMace && opponentHasMace;
        if (bothMaces && bot.onGround() && horizontal >= 6.0 && horizontal <= 15.0
            && maceMirrorTechCooldownTicks <= 0 && (spearSlot > 0 || windSlot > 0)) {
            maceMirrorTechCooldownTicks = 30;
            if (windSlot > 0 && spearSlot > 0
                && queueManualAction(client, bot, opponent, "wcrun", windSlot)) {
                requestActionPriority(client);
                automaticWcrunFollowupPending = true;
                pendingPostWindChargeSpearUses = 1;
            } else if (spearSlot > 0
                && queueManualAction(client, bot, opponent, "slunge", spearSlot)) {
                requestActionPriority(client);
            } else if (windSlot > 0
                && queueManualAction(client, bot, opponent, "wcrun", windSlot)) {
                requestActionPriority(client);
            }
            return actionPriorityTagActive;
        }

        // When the bot has a health lead, start a WCRUN + repeated SLUNGE chase at 7-15 blocks.
        if (bot.getHealth() > opponent.getHealth() && horizontal >= 7.0 && horizontal <= 15.0
            && healthLeadChaseCooldownTicks <= 0 && spearSlot > 0) {
            healthLeadChaseCooldownTicks = 40;
            lungeChaseActive = true;
            if (windSlot > 0 && !bot.isInWater()
                && queueManualAction(client, bot, opponent, "wcrun", windSlot)) {
                requestActionPriority(client);
                automaticWcrunFollowupPending = true;
                pendingPostWindChargeSpearUses = 1;
                return true;
            }
            if (queueManualAction(client, bot, opponent, "slunge", spearSlot)) {
                requestActionPriority(client);
                return true;
            }
            lungeChaseActive = false;
        }
        return false;
    }

    private void updateOpponentChaseTriggers(Player bot, Player opponent, boolean botTouchingCobweb) {
        boolean opponentEating = opponent != null && opponent.isAlive()
            && opponent.isUsingItem() && isHoldingFood(opponent);
        boolean foodChaseEligible = opponentEating && !botTouchingCobweb
            && !isHoldingFood(bot) && bot.distanceTo(opponent) <= 15.0;
        if (foodChaseEligible && !wasOpponentFoodChaseEligible) {
            pendingFoodChaseTicks = randomRange(6, 11);
        }
        wasOpponentFoodChaseEligible = foodChaseEligible;

        boolean opponentLunging = false;
        if (opponent != null && opponent.isAlive() && bot.distanceTo(opponent) <= 10.0) {
            boolean spearUse = opponent.isUsingItem() && isSpearItem(opponent.getUseItem());
            Vec3 towardBot = bot.position().subtract(opponent.position());
            Vec3 motion = new Vec3(opponent.getDeltaMovement().x, 0.0, opponent.getDeltaMovement().z);
            boolean movingTowardBot = motion.length() > 0.18 && towardBot.lengthSqr() > 0.01
                && motion.normalize().dot(new Vec3(towardBot.x, 0.0, towardBot.z).normalize()) > 0.35;
            opponentLunging = spearUse || (opponent.isSprinting() && movingTowardBot);
        }
        // Rising-edge-only detection misses lunges already in progress when tracking begins.
        if (opponentLunging && !botTouchingCobweb && pendingLungeChaseTicks < 0
            && !lungeChaseActive && lungeChaseTriggerCooldownTicks <= 0) {
            pendingLungeChaseTicks = randomRange(1, 3);
            lungeChaseTriggerCooldownTicks = 40;
        }
        wasOpponentLunging = opponentLunging;
    }

    private void tickQueuedSpearChases(Minecraft client, Player bot, Player opponent, boolean botTouchingCobweb) {
        // Continue a WCRUN/SLUNGE chase in fresh manual-action bursts until the target is close.
        if (lungeChaseActive && !botTouchingCobweb && opponent != null && opponent.isAlive()) {
            if (bot.distanceTo(opponent) <= 6.0) {
                lungeChaseActive = false;
                return;
            }
            if (manualActionIndex >= manualActionCommands.size() && pendingManualAction == null
                && windChargeTechStep == 0 && spearTechStep == 0 && pendingPostWindChargeSpearTicks < 0) {
                int chaseSpearSlot = findOrMoveHotbarSlot(bot, this::isSpearWithLunge, 2);
                if (chaseSpearSlot > 0 && queueManualAction(client, bot, opponent, "slunge", chaseSpearSlot)) {
                    requestActionPriority(client);
                    return;
                }
            }
            return;
        }
        if (lungeChaseActive && (opponent == null || !opponent.isAlive() || botTouchingCobweb)) {
            lungeChaseActive = false;
        }
        // Keep a triggered chase queued until the bot can safely start its lunge sequence.
        if (pendingFoodChaseTicks > 0) pendingFoodChaseTicks--;
        if (pendingLungeChaseTicks > 0) pendingLungeChaseTicks--;
        if (botTouchingCobweb || opponent == null || !opponent.isAlive()
            || windChargeTechStep != 0 || spearTechStep != 0 || pearlSequenceStep != 0
            || pearlReactionTicks >= 0 || botPearlInFlight || elytraRetreatStep != 0) return;

        int uses = 0;
        boolean lungeChase = false;
        if (pendingFoodChaseTicks == 0) {
            uses = 2;
            pendingFoodChaseTicks = -1;
        } else if (pendingLungeChaseTicks == 0) {
            uses = 3;
            lungeChase = true;
            pendingLungeChaseTicks = -1;
        }
        if (uses == 0) return;
        int spearSlot = findOrMoveHotbarSlot(bot, this::isSpearWithLunge, 2);
        if (lungeChase && bot.distanceTo(opponent) > 6.0 && windChargesEnabled) {
            int windSlot = findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
            if (windSlot > 0 && !bot.isInWater()
                && queueManualAction(client, bot, opponent, "wcrun", windSlot)) {
                requestActionPriority(client);
                lungeChaseActive = true;
                automaticWcrunFollowupPending = spearSlot > 0;
                pendingPostWindChargeSpearUses = uses;
                return;
            }
        }
        if (spearSlot > 0) {
            lungeChaseActive = lungeChase;
            if (!queueManualAction(client, bot, opponent, "slunge", spearSlot)) {
                lungeChaseActive = false;
                return;
            }
            requestActionPriority(client);
            // Repeat the proven manual SLUNGE command sequence for the requested number of uses.
            List<String> oneLunge = new ArrayList<>(manualActionCommands);
            for (int use = 1; use < uses; use++) manualActionCommands.addAll(oneLunge);
        }
    }

    private Vec3 findClearLungeAimPoint(Level level, Player bot, Player opponent) {
        if (level == null || bot == null) return null;
        Vec3 toward = opponent == null ? bot.getLookAngle() : opponent.position().subtract(bot.position());
        Vec3 flatToward = new Vec3(toward.x, 0.0, toward.z);
        if (flatToward.lengthSqr() < 0.001) flatToward = new Vec3(0.0, 0.0, 1.0);
        flatToward = flatToward.normalize();

        List<Vec3> candidates = new ArrayList<>();
        candidates.add(flatToward);
        Vec3 look = new Vec3(bot.getLookAngle().x, 0.0, bot.getLookAngle().z);
        if (look.lengthSqr() > 0.001) candidates.add(look.normalize());
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * 2.0 * i / 8.0;
            candidates.add(new Vec3(Math.cos(angle), 0.0, Math.sin(angle)));
        }

        Vec3 best = null;
        double bestScore = -Double.MAX_VALUE;
        for (Vec3 direction : candidates) {
            boolean clear = true;
            for (int step = 1; step <= 3; step++) {
                BlockPos feet = BlockPos.containing(bot.getX() + direction.x * step,
                    bot.getY(), bot.getZ() + direction.z * step);
                BlockPos head = feet.above();
                if (!isLungePassable(level, feet) || !isLungePassable(level, head)) {
                    clear = false;
                    break;
                }
            }
            if (!clear) continue;
            double score = direction.dot(flatToward);
            if (score > bestScore) {
                bestScore = score;
                best = direction;
            }
        }
        // A blocked three-block probe must not silently disable every spear action.
        if (best == null) {
            return opponent != null && opponent.isAlive()
                ? opponent.getEyePosition(0.65F)
                : bot.position().add(bot.getLookAngle().scale(4.0));
        }
        return new Vec3(bot.getX() + best.x * 4.0, bot.getY() + 1.0, bot.getZ() + best.z * 4.0);
    }

    private boolean isLungePassable(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.is(Blocks.WATER) || state.is(Blocks.COBWEB);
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
        requestActionPriority(client);
        elytraRetreatSlot = alreadyWearingElytra ? -1 : elytraSlot;
        elytraRetreatTempSlot = tempSlot;
        elytraRetreatWindSlot = windSlot;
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

    private void startWindChargeSequence(Minecraft client, Player bot, int wcSlot, int mode) {
        // One priority action at a time: do not start over a spear, pearl, Elytra,
        // pending wind-charge, or delayed axe sequence.
        if (wcSlot < 1 || windChargeTechStep != 0 || isSpecialActionLocked()) return;
        if ((mode == 1 || mode == 3) && client.level != null
            && isEntityTouchingAnyCobweb(client.level, bot)) return;
        if (mode == 1 && bot.isInWater()) return;
        requestActionPriority(client);
        sendCommand(client, "player " + botName + " stop");
        windChargeMode = mode;
        windChargeHotbarSlot = wcSlot;
        windChargeTechCooldownRemaining = mode == 1 ? 40 : 30;
        sendCommand(client, "player " + botName + " hotbar " + wcSlot);
        if (mode == 1 || mode == 3) {
            // Match wcrun: look down, then use and jump together on the following tick.
            windChargeTechStep = 6;
        } else {
            // Offensive push: equip, then aim/use after the configured delay.
            windChargeTechStep = 5;
        }
        actionDelayTicksRemaining = nextActionDelayTicks();
    }

    private void startSpearSequence(Minecraft client, Player bot, int spearHotbar) {
        startSpearSequence(client, bot, spearHotbar, 1);
    }

    private void startSpearSequence(Minecraft client, Player bot, int spearHotbar, int uses) {
        if (spearHotbar < 1 || spearTechStep != 0 || isSpecialActionLocked()) return;
        if (client.level == null || isEntityTouchingAnyCobweb(client.level, bot)) return;
        Player opponent = findLockedOpponent(client, bot);
        Vec3 aimPoint = findClearLungeAimPoint(client.level, bot, opponent);
        if (aimPoint == null) return;
        requestActionPriority(client);
        sendCommand(client, "player " + botName + " stop");
        spearTechCooldownRemaining = 20;
        spearActiveSlot = spearHotbar;
        spearAimPoint = aimPoint;
        spearUsesRemaining = Math.max(1, Math.min(3, uses));
        sendCommand(client, "player " + botName + " hotbar " + spearHotbar);
        sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 1024");
        spearAttackSpeedApplied = true;
        spearTechStep = 1;
        actionDelayTicksRemaining = nextActionDelayTicks();
    }

    private void tickWindChargeAndSpearTechs(Minecraft client, Player bot, boolean botTouchingCobweb) {
        if (elytraRetreatStep > 0) {
            tickElytraWindChargeRetreat(client, bot);
            return;
        }
        if (pendingWindChargeStep > 0) return;

        if (windChargeTechStep >= 6 && windChargeTechStep <= 8) {
            if (waitForActionDelay()) return;
            if (windChargeTechStep == 6) {
                sendCommand(client, "player " + botName + " look down");
                windChargeTechStep = 7;
                actionDelayTicksRemaining = nextActionDelayTicks();
            } else if (windChargeTechStep == 7) {
                // Carpet receives both inputs in the same tick, matching manual wcrun.
                sendCommand(client, "player " + botName + " use once");
                sendCommand(client, "player " + botName + " jump once");
                windChargeTechStep = 8;
                actionDelayTicksRemaining = nextActionDelayTicks();
            } else {
                windChargeTechStep = 0; windChargeMode = 0; windChargeHotbarSlot = -1;
                actionDelayTicksRemaining = 0;
            }
            return;
        }
        if (windChargeTechStep == 4) {
            windChargeTechStep = 0; windChargeMode = 0; windChargeHotbarSlot = -1;
            return;
        }
        if (windChargeTechStep == 5) {
            if (waitForActionDelay()) return;
            Player opponent = findLockedOpponent(client, bot);
            if (opponent != null && opponent.isAlive()) {
                float[] rot = computeLookYawPitch(bot.getEyePosition(1.0F), opponent.getEyePosition(0.65F));
                sendCommand(client, "execute as " + botName + " at " + botName + " run rotate @s "
                    + String.format(Locale.ROOT, "%.1f %.1f", rot[0], rot[1]));
                sendCommand(client, "player " + botName + " use once");
                windChargeStrafeTicks = randomRange(2, 4);
                windChargeStrafeDir = RANDOM.nextBoolean() ? "move left" : "move right";
                botOffensiveWindChargeUses++;
            }
            windChargeTechStep = 0; windChargeMode = 0; windChargeHotbarSlot = -1;
            actionDelayTicksRemaining = 0;
            return;
        }

        if (spearTechStep == 1) {
            if (lungeChaseActive) {
                Player chaseTarget = findLockedOpponent(client, bot);
                if (chaseTarget == null || !chaseTarget.isAlive() || bot.distanceTo(chaseTarget) <= 6.0) {
                    spearTechStep = 0; spearActiveSlot = -1; spearAimPoint = null;
                    spearUsesRemaining = 1; lungeChaseActive = false;
                    clearSpearAttackSpeed(client);
                    return;
                }
                spearAimPoint = findClearLungeAimPoint(client.level, bot, chaseTarget);
            }
            if (waitForActionDelay()) return;
            sendCommand(client, "player " + botName + " jump once");
            if (spearAimPoint != null) {
                float[] rotation = computeLookYawPitch(bot.getEyePosition(1.0F), spearAimPoint);
                sendCommand(client, "execute as " + botName + " at " + botName + " run rotate @s "
                    + String.format(Locale.ROOT, "%.1f %.1f", rotation[0], rotation[1]));
            }
            spearTechStep = 2;
            actionDelayTicksRemaining = nextActionDelayTicks();
            return;
        }
        if (spearTechStep == 2) {
            if (lungeChaseActive) {
                Player chaseTarget = findLockedOpponent(client, bot);
                if (chaseTarget == null || !chaseTarget.isAlive() || bot.distanceTo(chaseTarget) <= 6.0) {
                    spearTechStep = 0; spearActiveSlot = -1; spearAimPoint = null;
                    spearUsesRemaining = 1; lungeChaseActive = false;
                    clearSpearAttackSpeed(client);
                    return;
                }
                spearAimPoint = findClearLungeAimPoint(client.level, bot, chaseTarget);
            }
            if (waitForActionDelay()) return;
            if (spearAimPoint != null) {
                float[] rotation = computeLookYawPitch(bot.getEyePosition(1.0F), spearAimPoint);
                sendCommand(client, "execute as " + botName + " at " + botName + " run rotate @s "
                    + String.format(Locale.ROOT, "%.1f %.1f", rotation[0], rotation[1]));
            }
            sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 1024");
            sendCommand(client, "player " + botName + " attack once");
            spearUsesRemaining--;
            if (spearUsesRemaining > 0) {
                spearTechStep = 1;
                actionDelayTicksRemaining = 2;
                return;
            }
            spearTechStep = 0;
            spearActiveSlot = -1;
            spearAimPoint = null;
            lungeChaseActive = false;
            actionDelayTicksRemaining = 0;
            clearSpearAttackSpeed(client);
        }
    }

    private int nextActionDelayTicks() {
        return actionDelayMinTicks == actionDelayMaxTicks
            ? actionDelayMinTicks
            : randomRange(actionDelayMinTicks, actionDelayMaxTicks);
    }

    private boolean waitForActionDelay() {
        if (actionDelayTicksRemaining <= 0) return false;
        actionDelayTicksRemaining--;
        return actionDelayTicksRemaining > 0;
    }

    private boolean configureActionDelay(String value) {
        try {
            String[] parts = value.split("-", 2);
            int min = Integer.parseInt(parts[0]);
            int max = parts.length == 1 ? min : Integer.parseInt(parts[1]);
            if (min < 1 || max > 20 || min > max) return false;
            actionDelayMinTicks = min;
            actionDelayMaxTicks = max;
            return true;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private String getActionDelayLabel() {
        return actionDelayMinTicks == actionDelayMaxTicks
            ? actionDelayMinTicks + " tick(s)"
            : actionDelayMinTicks + "-" + actionDelayMaxTicks + " ticks (random)";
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
        if (bot == null || matcher == null) return -1;
        for (int i = 0; i < 9; i++) {
            if (matcher.test(bot.getInventory().getItem(i))) return i + 1;
        }

        int source = -1;
        for (int i = 9; i < bot.getInventory().getContainerSize(); i++) {
            if (matcher.test(bot.getInventory().getItem(i))) { source = i; break; }
        }
        if (source < 0) return -1;

        int destination = -1;
        if (preferredHotbarIndex >= 0 && preferredHotbarIndex < 9
            && bot.getInventory().getItem(preferredHotbarIndex).isEmpty()) {
            destination = preferredHotbarIndex;
        } else {
            for (int i = 0; i < 9; i++) {
                if (bot.getInventory().getItem(i).isEmpty()) { destination = i; break; }
            }
        }

        Minecraft client = Minecraft.getInstance();
        ItemStack moving = bot.getInventory().getItem(source).copy();
        if (destination >= 0) {
            sendCommand(client, "item replace entity " + botName + " container." + destination
                + " from entity " + botName + " container." + source);
            sendCommand(client, "item replace entity " + botName + " container." + source + " with air");
            bot.getInventory().setItem(destination, moving);
            bot.getInventory().setItem(source, ItemStack.EMPTY);
            return destination + 1;
        }

        // Full hotbar: use an empty main-inventory slot as a temporary buffer so the
        // displaced item is preserved instead of being overwritten.
        int temp = -1;
        for (int i = 9; i < 36; i++) {
            if (bot.getInventory().getItem(i).isEmpty()) { temp = i; break; }
        }
        if (temp >= 0 && preferredHotbarIndex >= 0 && preferredHotbarIndex < 9) {
            ItemStack displaced = bot.getInventory().getItem(preferredHotbarIndex).copy();
            sendCommand(client, "item replace entity " + botName + " container." + temp
                + " from entity " + botName + " container." + preferredHotbarIndex);
            sendCommand(client, "item replace entity " + botName + " container." + preferredHotbarIndex
                + " from entity " + botName + " container." + source);
            sendCommand(client, "item replace entity " + botName + " container." + source
                + " from entity " + botName + " container." + temp);
            sendCommand(client, "item replace entity " + botName + " container." + temp + " with air");
            bot.getInventory().setItem(preferredHotbarIndex, moving);
            bot.getInventory().setItem(source, displaced);
            return preferredHotbarIndex + 1;
        }

        // Last safe fallback: use an empty offhand as a temporary buffer.
        if (bot.getOffhandItem().isEmpty() && preferredHotbarIndex >= 0 && preferredHotbarIndex < 9) {
            ItemStack displaced = bot.getInventory().getItem(preferredHotbarIndex).copy();
            sendCommand(client, "item replace entity " + botName + " weapon.offhand from entity "
                + botName + " container." + preferredHotbarIndex);
            sendCommand(client, "item replace entity " + botName + " container." + preferredHotbarIndex
                + " from entity " + botName + " container." + source);
            sendCommand(client, "item replace entity " + botName + " container." + source
                + " from entity " + botName + " weapon.offhand");
            sendCommand(client, "item replace entity " + botName + " weapon.offhand with air");
            bot.getInventory().setItem(preferredHotbarIndex, moving);
            bot.getInventory().setItem(source, displaced);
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

    private boolean isOpponentMissingHelmetWithOtherArmor(Player opponent) {
        if (opponent == null) return false;
        boolean noHelmet = opponent.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
        boolean hasOtherArmor = !opponent.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
            || !opponent.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
            || !opponent.getItemBySlot(EquipmentSlot.FEET).isEmpty();
        return noHelmet && hasOtherArmor;
    }

    private boolean isOpponentHeadWebbed(Level level, Player opponent) {
        if (level == null || opponent == null) return false;
        BlockPos headPos = opponent.blockPosition().above();
        return level.getBlockState(headPos).is(Blocks.COBWEB)
            || level.getBlockState(BlockPos.containing(opponent.getX(), opponent.getEyeY(), opponent.getZ())).is(Blocks.COBWEB);
    }

    private void tryHeadwebPressurePlateTrap(Minecraft client, Player bot, Player opponent) {
        Level level = client.level;
        if (level == null || opponent == null || !opponent.isAlive()
            || pressurePlateTrapCooldown > 0 || bot.distanceTo(opponent) > 4.0) return;

        BlockPos feet = opponent.blockPosition();
        BlockPos target = null;
        if (level.getBlockState(feet.below()).isSolidRender()) target = feet;
        else if (level.getBlockState(feet).isAir() && level.getBlockState(feet.below(2)).isSolidRender()) target = feet.below();
        if (target == null || !level.getBlockState(target.below()).isSolidRender()) return;

        BlockState existing = level.getBlockState(target);
        if (existing.getBlock().getDescriptionId().contains("pressure_plate") || !existing.is(Blocks.COBWEB)) return;

        pressurePlateTrapCooldown = 80;
        String x = Integer.toString(target.getX()), y = Integer.toString(target.getY()), z = Integer.toString(target.getZ());
        // Only break the feet web if the bot actually owns a pressure plate.
        // Each command is conditional, so an absent plate never leaves a hole.
        for (net.minecraft.world.item.Item item : BuiltInRegistries.ITEM) {
            Identifier key = BuiltInRegistries.ITEM.getKey(item);
            if (key == null || !key.getPath().endsWith("_pressure_plate")) continue;
            String id = key.toString();
            sendCommand(client, "execute if block " + x + " " + y + " " + z
                + " minecraft:cobweb if items entity " + botName + " container.* " + id
                + " run setblock " + x + " " + y + " " + z + " minecraft:air replace");
            sendCommand(client, "execute if block " + x + " " + y + " " + z + " minecraft:air"
                + " run playsound minecraft:block.cobweb.break block @a " + x + " " + y + " " + z + " 1.0 1.0");
            sendCommand(client, "execute if block " + x + " " + y + " " + z
                + " minecraft:air if items entity " + botName + " container.* " + id
                + " run setblock " + x + " " + y + " " + z + " " + id + " replace");
            sendCommand(client, "execute if block " + x + " " + y + " " + z + " " + id
                + " run clear " + botName + " " + id + " 1");
            sendCommand(client, "execute if block " + x + " " + y + " " + z + " " + id
                + " run playsound minecraft:block.wood.place block @a " + x + " " + y + " " + z + " 1.0 1.0");
        }
        if (!isSpecialActionLocked()) equipPreferredShieldWeapon(client, bot);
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
            if (direction == Direction.DOWN) continue;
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
        return solidSides >= 2;
    }

    private void tryHeadWebbing(Minecraft client, Player bot, Player opponent) {
        Level level = client.level;
        if (level == null || opponent == null || !opponent.isAlive()) return;
        if (!isInCobwebRange(bot, opponent) || isHoldingFood(bot)) return;
        if (!isOpponentCollidingWallOrCorner(level, opponent)) return;

        BlockPos headPos = opponent.blockPosition().above();
        if (!level.getBlockState(headPos).isAir()) return;
        if (!hasWallOrCeilingSupport(level, headPos)) return;
        if (!isSafeCobwebPos(bot, headPos)) return;

        // Headwebs keep their own cooldown and do not wait for the ordinary ground-web cooldown.
        if (placeOpponentCobweb(client, bot, opponent, headPos, true, true, false)) {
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
        // A web must be supported by a solid floor, side wall, or roof. If the requested
        // cell floats, try exactly one block lower and validate support again.
        for (int drop = 0; drop <= 1; drop++) {
            BlockPos candidate = requested.below(drop);
            if (candidate.getY() < level.getMinY() || candidate.getY() >= level.getMaxY() - 1) continue;
            if (!isGroundWebReplaceable(level.getBlockState(candidate))
                || !isGroundWebReplaceable(level.getBlockState(candidate.above()))) continue;
            boolean floorSupport = level.getBlockState(candidate.below()).isSolidRender();
            boolean wallOrRoofSupport = hasWallOrCeilingSupport(level, candidate);
            if (floorSupport || wallOrRoofSupport) return candidate;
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
        if (botTouchingCobweb) {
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
                : findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
            if (slot > 0) {
                sendCommand(client, "player " + botName + " hotbar " + slot);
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

    private boolean tickBotHeadWebEscape(Minecraft client, Player bot) {
        if (client == null || client.level == null || bot == null) return false;
        boolean headWebbed = isBotHeadWebbed(client.level, bot);
        if (!headWebbed) {
            if (headWebEscapeActive) {
                sendCommand(client, "player " + botName + " stop");
                if (headWebEscapeReturnSlot > 0) {
                    sendCommand(client, "player " + botName + " hotbar " + headWebEscapeReturnSlot);
                }
                headWebEscapeActive = false;
                headWebEscapeFailed = false;
                headWebEscapeTicks = 0;
                headWebEscapeReturnSlot = -1;
            } else {
                headWebEscapeFailed = false;
            }
            return false;
        }
        if (headWebEscapeFailed) return false;

        if (!headWebEscapeActive) {
            headWebEscapeActive = true;
            headWebEscapeTicks = 0;
            headWebEscapeReturnSlot = Math.max(1, getSelectedHotbarIndex(bot) + 1);

            // A head-web must take precedence over a queued combat action; otherwise
            // the bot can remain locked on a wind-charge or golden-apple sequence.
            sendCommand(client, "player " + botName + " stop");
            sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 4");
            sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set 0.10");
            sendCommand(client, "effect clear " + botName + " minecraft:slowness");
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
            sendCommand(client, "tag " + botName + " remove botrinex_movement_override");
            actionPriorityTagActive = false;
            actionPriorityTicks = 0;
            movementOverrideTagActive = false;
            activeMoveCommand = null;
            foodRetreatActive = false;
            foodRetreatSawUse = false;
            foodRetreatFinishedWhileHeld = false;
            manualActionCommands.clear();
            manualActionIndex = 0;
            pendingManualAction = null;
            manualInventoryLookupTicks = 0;
            manualSpearHoldActive = false;
            manualSpearHoldTicks = 0;
            windChargeTechStep = 0;
            spearTechStep = 0;
            pendingWindChargeStep = 0;
            elytraRetreatStep = 0;
            pearlReactionTicks = -1;
            pearlSequenceStep = 0;
            botPearlInFlight = false;
            helmetAxeAttackDelayTicks = 0;
            pendingPostWindChargeSpearTicks = -1;
            automaticWcrunFollowupPending = false;
            lungeChaseActive = false;
            criticalModeActive = false;
            criticalModeTargetUuid = null;
            pendingCritJumpAfterLanding = false;
            pendingCritJumpSawAirborne = false;
            spearAttackSpeedApplied = false;
            clearLowHealthEscape();
            clearWindChargeBumpState();
            windHealDelayTicks = -1;
            windHealEatTicks = 0;
            windHealFoodSlot = -1;
            windHealReturnSlot = -1;
            preGapActiveTicks = 0;
            webGappleRetreatTicks = 0;
            baitRetreatActive = false;
            sendCommand(client, "tag " + botName + " remove botrinex_critical_mode");

            int swordSlot = findOrMoveHotbarSlot(bot, stack -> {
                if (stack.isEmpty()) return false;
                Identifier itemKey = BuiltInRegistries.ITEM.getKey(stack.getItem());
                return itemKey != null && itemKey.getPath().endsWith("_sword");
            }, 0);
            if (swordSlot > 0) sendCommand(client, "player " + botName + " hotbar " + swordSlot);
            sendCommand(client, "player " + botName + " look up");
            sendCommand(client, "player " + botName + " attack continuous");
        }

        headWebEscapeTicks++;
        if (headWebEscapeTicks >= 40) {
            sendCommand(client, "player " + botName + " stop");
            if (headWebEscapeReturnSlot > 0) {
                sendCommand(client, "player " + botName + " hotbar " + headWebEscapeReturnSlot);
            }
            headWebEscapeActive = false;
            headWebEscapeFailed = true;
            headWebEscapeTicks = 0;
            headWebEscapeReturnSlot = -1;
            return false;
        }
        return true;
    }

    private boolean isBotHeadWebbed(Level level, Player bot) {
        if (level == null || bot == null) return false;
        AABB box = bot.getBoundingBox();
        // Check the upper part of the player's hitbox, not the feet/body. This
        // distinguishes a true head-web from merely touching a floor web.
        double headY = Math.max(box.minY, box.maxY - 0.20);
        int minX = (int) Math.floor(box.minX + 0.02);
        int maxX = (int) Math.floor(box.maxX - 0.02);
        int minZ = (int) Math.floor(box.minZ + 0.02);
        int maxZ = (int) Math.floor(box.maxZ - 0.02);
        int y = (int) Math.floor(headY);
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (level.getBlockState(new BlockPos(x, y, z)).is(Blocks.COBWEB)) return true;
            }
        }
        return false;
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
        if (opponent == null || !opponent.isAlive() || bot.distanceTo(opponent) > 4.0) {
            if (botForcedShieldActive || bot.isBlocking()) {
                stopBotForcedShield(client);
                sendCommand(client, "player " + botName + " use");
            }
            return;
        }
        if (opponent != null && opponent.isAlive()
            && (isEntityTouchingAnyCobweb(client.level, opponent)
                || isHoldingFood(opponent) || isOpponentRunningAway(opponent, bot))) {
            if (botForcedShieldActive || bot.isBlocking()) {
                stopBotForcedShield(client);
                sendCommand(client, "player " + botName + " use");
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
            sendCommand(client, "player " + botName + " use");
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
                && (bot.onGround() || bot.getDeltaMovement().y >= -0.03)
                && bot.getAttackStrengthScale(0.0F) >= 0.999F
                && shieldFullChargeTapCooldownTicks <= 0) {
                shieldFullChargeTapCooldownTicks = 12;
                if (RANDOM.nextFloat() < 0.85F) {
                    sendCommand(client, "player " + botName + " use");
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
        float shieldChance = playstyle.equals("comboer") ? 0.08F : 0.35F;
        if (botShieldCooldownTicks <= 0 && dist >= 2.8 && dist <= 3.4 && RANDOM.nextFloat() < shieldChance) {
            botShieldCooldownTicks = 24;
            startBotForcedShield(client, bot, 70);
        }
    }

    private void startBotForcedShield(Minecraft client, Player bot, int holdTicks) {
        if (isHoldingFood(bot)) return;
        equipPreferredShieldWeapon(client, bot);
        botForcedShieldActive = true;
        botShieldHoldTicks = Math.max(botShieldHoldTicks, holdTicks);
        sendCommand(client, "effect give " + botName + " minecraft:slowness 999999 6 true");
        sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set 0.02");
        sendCommand(client, "player " + botName + " use continuous");
    }

    private void stopBotForcedShield(Minecraft client) {
        if (botForcedShieldActive) {
            botForcedShieldActive = false;
            botShieldHoldTicks = 0;
            sendCommand(client, "player " + botName + " use");
            sendCommand(client, "effect clear " + botName + " minecraft:slowness");
            sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set "
                + String.format(Locale.ROOT, "%.2f", DEFAULT_MOVEMENT_SPEED_BASE));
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
        if (botWebs <= 0) return false;
        if (!cobwebConservationEnabled) return true;
        if (botCobwebsPlacedAgainstOpponent >= estimatedOpponentCobwebs + cobwebExtraAllowance) return false;

        if (botWebs <= 15) {
            return type == CobwebType.STUNWEB || type == CobwebType.HITWEB || type == CobwebType.HEALWEB
                || type == CobwebType.PUNISHWEB || type == CobwebType.HEADWEBBING;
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
        Minecraft client, Player bot, Player opponent, BlockPos pos,
        boolean requireSupport, boolean bypassCooldown, boolean allowCloseRange
    ) {
        boolean inRange = isInCobwebRange(bot, opponent);
        if (client == null || client.level == null || bot == null || opponent == null
            || !opponent.isAlive() || pos == null || !inRange || !isSafeCobwebPos(bot, pos)
            || isHoldingFood(bot) || isBotHeadWebbed(client.level, bot)
            || !bot.hasLineOfSight(opponent)
            || getEffectiveCobwebCount(bot) <= 0 || (!bypassCooldown && cobwebCooldownTicks > 0)) return false;
        if (lockedOpponentUuid != null && !lockedOpponentUuid.equals(opponent.getUUID())) return false;

        Level level = client.level;
        boolean requestedHeadweb = pos.equals(opponent.blockPosition().above());
        pos = resolveGroundWebPos(level, pos);
        if (pos == null || !isGroundWebReplaceable(level.getBlockState(pos))
            || !isGroundWebReplaceable(level.getBlockState(pos.above()))) return false;
        if (requireSupport && !hasWallOrCeilingSupport(level, pos)) return false;

        double dx = (pos.getX() + 0.5) - opponent.getX();
        double dz = (pos.getZ() + 0.5) - opponent.getZ();
        if (dx * dx + dz * dz > 4.0) return false;
        AABB placementBox = new AABB(pos);
        for (Player nearby : level.players()) {
            if (nearby == bot || nearby == opponent || !nearby.isAlive()) continue;
            if (placementBox.intersects(nearby.getBoundingBox())) return false;
        }

        if (pendingCobwebPlacementTicks >= 0) return false;
        int cobwebSlot = findOrMoveHotbarSlot(bot,
            stack -> !stack.isEmpty() && stack.is(Items.COBWEB), 7);
        if (cobwebSlot <= 0) return false;

        // Equip the web now, aim for one tick, then issue the server-side placement next tick.
        pendingCobwebPlacementReturnSlot = Math.max(1, getSelectedHotbarIndex(bot) + 1);
        pendingCobwebPlacementPos = pos.immutable();
        pendingCobwebOpponentUuid = opponent.getUUID();
        pendingCobwebPlacementIsHeadweb = requestedHeadweb;
        sendCommand(client, "player " + botName + " hotbar " + cobwebSlot);
        if (!pendingCobwebPlacementIsHeadweb) {
            Vec3 aimPoint = new Vec3(pos.getX() + 0.5, pos.getY() + 0.15, pos.getZ() + 0.5);
            sendCommand(client, buildPlayerLookCommand(bot, aimPoint));
        }
        pendingCobwebPlacementTicks = 1;
        cobwebCooldownTicks = 40;
        return true;
    }

    private void tickPendingCobwebPlacement(Minecraft client, Player bot) {
        if (pendingCobwebPlacementTicks < 0) return;
        if (pendingCobwebPlacementTicks > 0) pendingCobwebPlacementTicks--;
        if (pendingCobwebPlacementTicks > 0) return;

        BlockPos pos = pendingCobwebPlacementPos;
        Player opponent = null;
        if (client.level != null && pendingCobwebOpponentUuid != null) {
            for (Player candidate : client.level.players()) {
                if (candidate.getUUID().equals(pendingCobwebOpponentUuid) && candidate.isAlive()) {
                    opponent = candidate;
                    break;
                }
            }
        }

        boolean valid = client.level != null && bot != null && bot.isAlive()
            && opponent != null && pos != null
            && !isHoldingFood(bot) && !isBotHeadWebbed(client.level, bot)
            && (lockedOpponentUuid == null || lockedOpponentUuid.equals(opponent.getUUID()))
            && isSafeCobwebPos(bot, pos)
            && isGroundWebReplaceable(client.level.getBlockState(pos))
            && isGroundWebReplaceable(client.level.getBlockState(pos.above()))
            && bot.hasLineOfSight(opponent);
        if (valid) {
            AABB placementBox = new AABB(pos);
            for (Player nearby : client.level.players()) {
                if (nearby != bot && nearby != opponent && nearby.isAlive()
                    && placementBox.intersects(nearby.getBoundingBox())) {
                    valid = false;
                    break;
                }
            }
        }
        if (valid) {
            String x = Integer.toString(pos.getX()), y = Integer.toString(pos.getY()), z = Integer.toString(pos.getZ());
            sendCommand(client, "execute if items entity " + botName
                + " container.* minecraft:cobweb run setblock " + x + " " + y + " " + z
                + " minecraft:cobweb keep");
            sendCommand(client, "execute if block " + x + " " + y + " " + z
                + " minecraft:cobweb run clear " + botName + " minecraft:cobweb 1");
            sendCommand(client, "execute if block " + x + " " + y + " " + z
                + " minecraft:cobweb run playsound minecraft:block.cobweb.place block @a "
                + x + " " + y + " " + z + " 1.0 1.0");
            botPlacedCobwebBlocks.add(pos.immutable());
            botCobwebsPlacedAgainstOpponent++;
        } else {
            cobwebCooldownTicks = 0;
            if (pendingCobwebPlacementIsHeadweb) headWebbingCooldownRemaining = 0;
        }

        if (pendingCobwebPlacementReturnSlot > 0) {
            sendCommand(client, "player " + botName + " hotbar " + pendingCobwebPlacementReturnSlot);
        }
        pendingCobwebPlacementTicks = -1;
        pendingCobwebPlacementPos = null;
        pendingCobwebOpponentUuid = null;
        pendingCobwebPlacementReturnSlot = -1;
        pendingCobwebPlacementIsHeadweb = false;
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
            || !isGroundWebReplaceable(client.level.getBlockState(groundPos.above()))) {
            return;
        }

        // STUNWEB may bypass the ordinary 40-tick COB cooldown, but never range/support checks.
        placeOpponentCobweb(client, bot, opponent, groundPos, false, stunWeb, false);
    }

    private void trackOpponentCobwebPlacements(Minecraft client, Player opponent) {
        if (client.level == null || opponent == null || !opponent.isAlive()) {
            trackedCobwebOpponentUuid = null;
            observedOpponentCobwebBlocks.clear();
            estimatedOpponentCobwebs = 0;
            return;
        }
        if (!opponent.getUUID().equals(trackedCobwebOpponentUuid)) {
            trackedCobwebOpponentUuid = opponent.getUUID();
            observedOpponentCobwebBlocks.clear();
            estimatedOpponentCobwebs = 0;
            botCobwebsPlacedAgainstOpponent = 0;
            opponentCobwebSnapshotInitialized = false;
        }
        botPlacedCobwebBlocks.removeIf(pos -> !client.level.getBlockState(pos).is(Blocks.COBWEB));
        Set<BlockPos> currentlyVisibleOpponentWebs = new HashSet<>();
        BlockPos center = opponent.blockPosition();
        for (int x = -4; x <= 4; x++) {
            for (int y = -2; y <= 3; y++) {
                for (int z = -4; z <= 4; z++) {
                    BlockPos pos = center.offset(x, y, z);
                    if (!client.level.getBlockState(pos).is(Blocks.COBWEB) || botPlacedCobwebBlocks.contains(pos)) continue;
                    BlockPos immutablePos = pos.immutable();
                    currentlyVisibleOpponentWebs.add(immutablePos);
                    if (opponentCobwebSnapshotInitialized && observedOpponentCobwebBlocks.add(immutablePos)) {
                        estimatedOpponentCobwebs++;
                    } else if (!opponentCobwebSnapshotInitialized) {
                        observedOpponentCobwebBlocks.add(immutablePos);
                    }
                }
            }
        }
        observedOpponentCobwebBlocks.retainAll(currentlyVisibleOpponentWebs);
        opponentCobwebSnapshotInitialized = true;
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

        // Do not swap the bot onto food here. If it already has a golden apple
        // selected, let the normal auto-eat system handle it during the retreat.
        if (isHoldingGoldenApple(bot)) {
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
     * DiaSMP-style combat layer. Runs after the legacy movement arbiter so its chosen
     * movement is the final movement input for this tick. Special/manual sequences retain priority.
     */
    private void tickDiaSmpCombat(Minecraft client, Player bot, Player opponent,
                                  boolean botTookDamage, boolean opponentTouchingCobweb) {
        if (client == null || bot == null || !bot.isAlive() || opponent == null || !opponent.isAlive()
            || client.level == null || isSpecialActionLocked() || actionPriorityTagActive
            || headWebEscapeActive) {
            return;
        }

        if (diaJumpCooldownTicks > 0) diaJumpCooldownTicks--;
        double distance = bot.distanceTo(opponent);
        if (!opponent.getUUID().equals(diaTargetUuid)) {
            diaTargetUuid = opponent.getUUID();
            diaReactionTicks = criticalModeActive ? 0 : (distance > 3.0 ? randomRange(2, 6) : 0); // Crit mode reacts immediately
            diaHasLandedHit = false;
            diaUnansweredHits = 0;
            diaAxePhase = false;
            diaAxeHits = 0;
            diaShieldWaitTicks = 0;
            diaJumpLocked = false;
            diaJumpSawAirborne = false;
            diaRequireSecondFall = false;
            diaFallCount = 0;
            diaWasFalling = false;
            diaStandoffTicks = 0;
            diaAxeHitGoal = randomRange(1, 3);
            diaMovementDecisionTicks = 0;
            diaFreestyleTicks = 0;
            diaEatingActive = false;
            diaEatingTicks = 0;
        } else if (criticalModeActive) {
            diaReactionTicks = 0;
        } else if (diaReactionTicks > 0) {
            diaReactionTicks--;
        }

        // Count unanswered opponent hits. The defensive juke is rolled on the hit
        // after two unanswered hits, not on the second hit itself.
        if (bot.hurtTime > 0 && diaLastBotHurtTime <= 0) {
            if (diaUnansweredHits >= 2) {
                diaUnansweredHits = 0;
                if (RANDOM.nextFloat() < 0.50F) {
                    diaRetreatTicks = randomRange(5, 10);
                    sendCommand(client, "player " + botName + " jump once");
                    diaJumpLocked = true;
                    diaJumpCooldownTicks = 10;
                }
            } else {
                diaUnansweredHits++;
            }
        }
        diaLastBotHurtTime = bot.hurtTime;

        // A webbed opponent cancels every freestyle/back-away sequence immediately.
        if (opponentTouchingCobweb) {
            diaRetreatTicks = 0;
            diaFreestyleTicks = 0;
            diaFreestyleStep = 0;
        }

        boolean botFalling = !bot.onGround() && bot.getDeltaMovement().y < -0.03;
        if (!bot.onGround() && bot.getDeltaMovement().y > 0.02) { diaJumpLocked = true; diaJumpSawAirborne = true; }
        if (botFalling && !diaWasFalling && bot.getHealth() <= 14.0F && opponent.getHealth() <= 14.0F
            && distance <= 2.4 && RANDOM.nextFloat() < 0.25F) {
            diaRequireSecondFall = true;
            diaFallCount = 0;
        }
        if (botFalling && !diaWasFalling && diaRequireSecondFall) diaFallCount++;
        diaWasFalling = botFalling;
        if (bot.onGround() && diaJumpSawAirborne) { diaJumpLocked = false; diaJumpSawAirborne = false; }
        if (diaRetreatTicks > 0) {
            diaRetreatTicks--;
            applyMoveCommand(client, "move backward", false);
            if (distance >= 5.0 || diaRetreatTicks <= 0) {
                diaRetreatTicks = 0;
                diaFreestyleTicks = randomRange(5, 8);
                diaFreestyleStep = 0;
            }
            return;
        }

        // Finish a started eating cycle even if the opponent closes the gap.
        if (diaEatingActive) {
            diaEatingTicks--;
            applyMoveCommand(client, "move forward", false);
            if (diaEatingTicks <= 0) {
                diaEatingActive = false;
                sendCommand(client, "player " + botName + " stop");
                applyMoveCommand(client, null, false);
            }
            return;
        }

        // Disengage when at least two hearts behind and the encounter has opened up.
        if (distance > 3.5 && opponent.getHealth() >= bot.getHealth() + 4.0F
            && bot.getFoodData().getSaturationLevel() < 19.0F) {
            int foodSlot = findOrMoveHotbarSlot(bot, this::isAnyFoodStack, 3);
            if (foodSlot > 0) {
                sendCommand(client, "player " + botName + " look back");
                sendCommand(client, "player " + botName + " hotbar " + foodSlot);
                sendCommand(client, "player " + botName + " jump once");
                sendCommand(client, "player " + botName + " use continuous");
                diaEatingActive = true;
                diaEatingTicks = 33;
                applyMoveCommand(client, "move forward", false);
                return;
            }
        }

        // Weapon choice: axe is the long-range alternative from five blocks onward.
        if (distance >= 5.0 && !diaHasLandedHit) {
            int axeSlot = findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.getItem() instanceof AxeItem, 2);
            if (axeSlot > 0) {
                diaAxePhase = true;
                if (!isHoldingAxe(bot)) sendCommand(client, "player " + botName + " hotbar " + axeSlot);
            }
        } else if (!diaAxePhase && distance < 5.0) {
            int swordSlot = findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.is(ItemTags.SWORDS), 1);
            if (swordSlot > 0 && !bot.getMainHandItem().is(ItemTags.SWORDS)) {
                sendCommand(client, "player " + botName + " hotbar " + swordSlot);
            }
        }

        // Jumps are occasional and happen around six blocks, not constantly in melee.
        if (!opponentTouchingCobweb && distance >= 5.5 && distance <= 6.5 && bot.onGround()
            && diaJumpCooldownTicks <= 0 && RANDOM.nextFloat() < 0.08F) {
            sendCommand(client, "player " + botName + " jump once");
            diaJumpLocked = true;
            diaJumpSawAirborne = false;
            diaJumpCooldownTicks = randomRange(35, 60);
        }

        if (opponentTouchingCobweb) {
            diaFreestyleTicks = 0;
            diaFreestyleStep = 0;
        }
        // Freestyle sequence after a defensive retreat: left, back, right, with varied lengths.
        if (!opponentTouchingCobweb && diaFreestyleTicks > 0 && distance <= 3.4) { diaFreestyleTicks = 0; diaFreestyleStep = 0; }
        if (!opponentTouchingCobweb && diaFreestyleTicks > 0) {
            diaFreestyleTicks--;
            String direction = switch (diaFreestyleStep % 3) {
                case 0 -> "move left";
                case 1 -> "move backward";
                default -> "move right";
            };
            applyMoveCommand(client, direction, false);
            if (diaFreestyleTicks <= 0) {
                diaFreestyleStep++;
                diaFreestyleTicks = diaFreestyleStep < 3 ? randomRange(5, 8) : 0;
                if (diaFreestyleStep >= 3) diaFreestyleStep = 0;
            }
        } else if (!opponentTouchingCobweb) {
            if (diaMovementDecisionTicks > 0) diaMovementDecisionTicks--;
            if (diaMovementDecisionTicks <= 0) {
                diaMovementDecisionTicks = randomRange(10, 22);
                float roll = RANDOM.nextFloat();
                if (distance > 5.0) {
                    if (roll < 0.38F) sendCommand(client, "player " + botName + " move forward");
                    else if (roll < 0.58F) applyMoveCommand(client, null, false);
                    else if (roll < 0.76F) applyMoveCommand(client, "move backward", false);
                    else applyMoveCommand(client, RANDOM.nextBoolean() ? "move left" : "move right", false);
                } else if (distance >= 4.0) {
                    if (diaStandoffTicks >= 100) { sendCommand(client, "player " + botName + " move forward"); diaStandoffTicks = 0; }
                    else if (roll < 0.34F) { applyMoveCommand(client, null, false); diaStandoffTicks += diaMovementDecisionTicks; }
                    else if (roll < 0.64F) { diaStandoffTicks = 0; applyMoveCommand(client, RANDOM.nextBoolean() ? "move left" : "move right", false); }
                    else if (roll < 0.82F) { diaStandoffTicks = 0; applyMoveCommand(client, "move backward", false); }
                    else { diaStandoffTicks = 0; sendCommand(client, "player " + botName + " move forward"); }
                } else if (distance <= 2.0) {
                    sendCommand(client, "player " + botName + " move forward");
                } else {
                    applyMoveCommand(client, RANDOM.nextFloat() < 0.35F
                        ? "move backward" : (RANDOM.nextBoolean() ? "move left" : "move right"), false);
                }
            }
        }

        // Opponent shield: wait up to one second for it to drop, then reassess.
        boolean opponentShielding = isEntityShielding(opponent);
        if (opponentShielding) {
            diaShieldWaitTicks = Math.min(20, diaShieldWaitTicks + 1);
        } else {
            diaShieldWaitTicks = 0;
        }

        if (distance > 3.25 || (!criticalModeActive && diaReactionTicks > 0)
            || (diaShieldWaitTicks > 0 && diaShieldWaitTicks < 20)
            || bot.getAttackStrengthScale(0.0F) < 0.92F) return;

        // A jump locks attacks until descent. Axe attacks are always falling-only.
        if (diaJumpLocked && !botFalling) return;
        if (diaRequireSecondFall && diaFallCount < 2) return;
        if (diaRequireSecondFall && diaFallCount >= 2) { diaRequireSecondFall = false; diaFallCount = 0; }
        if (diaAxePhase && !botFalling) return;

        if (bot.isBlocking() || botForcedShieldActive) {
            if (botFalling) {
                // Required same-tick shield + attack attempt.
                if (clientTicks - diaLastAttackTick >= 5) {
                    sendCommand(client, "player " + botName + " use once");
                    sendCommand(client, "player " + botName + " attack once");
                    diaLastAttackTick = clientTicks;
                }
            }
            return;
        }

        if (clientTicks - diaLastAttackTick >= 5) {
            sendCommand(client, "player " + botName + " attack once");
            diaLastAttackTick = clientTicks;
        }
    }

    private void tickQueuedCritJump(Minecraft client, Player bot) {
        if (!pendingCritJumpAfterLanding || !criticalModeActive || !critEnabled) {
            pendingCritJumpAfterLanding = false;
            pendingCritJumpSawAirborne = false;
            criticalLandingWindowTicks = 0;
            return;
        }

        if (!bot.onGround()) {
            pendingCritJumpSawAirborne = true;
            if (criticalLandingWindowTicks > 0) criticalLandingWindowTicks--;
            if (criticalLandingWindowTicks <= 0) {
                pendingCritJumpAfterLanding = false;
                pendingCritJumpSawAirborne = false;
            }
            return;
        }

        if (pendingCritJumpSawAirborne && criticalLandingWindowTicks > 0) {
            pendingCritJumpAfterLanding = false;
            pendingCritJumpSawAirborne = false;
            criticalLandingWindowTicks = 0;
            sendCommand(client, "player " + botName + " jump once");
        }
    }

    private boolean isComboStrafeModeActive() {
        // Combo strafe consists of the active lateral hit-strafe and its post-hit tap-back phase.
        return strafeTicksRemaining > 0 || postHitBackStep > 0;
    }

    private void tickCriticalSprintTiming(Minecraft client, Player bot, Player opponent) {
        if (opponent == null || !opponent.isAlive()) return;

        boolean falling = !bot.onGround() && bot.getDeltaMovement().y < -0.01;
        double distance = bot.distanceTo(opponent);
        float attackCharge = bot.getAttackStrengthScale(0.0F);

        // Keep sprint enabled except for the close-range, fully-timed falling hit.
        boolean shouldSprint = !(falling && distance <= 3.0 && attackCharge >= 0.85F);
        if (!criticalModeSprintStateKnown || criticalModeSprintRequested != shouldSprint) {
            sendCommand(client, "player " + botName + (shouldSprint ? " sprint" : " unsprint"));
            criticalModeSprintRequested = shouldSprint;
            criticalModeSprintStateKnown = true;
        }
    }

    private void exitCriticalMode(Minecraft client) {
        if (criticalModeActive && client != null) {
            sendCommand(client, "tag " + botName + " remove botrinex_critical_mode");
        }
        criticalModeActive = false;
        criticalModeTargetUuid = null;
        criticalModeWasWebTrigger = false;
        criticalWebStopHealth = 0;
        pendingCritJumpAfterLanding = false;
        pendingCritJumpSawAirborne = false;
        criticalLandingWindowTicks = 0;
        criticalModeHasCrit = false;
        criticalModeJumpRetryTicks = 0;
        if (criticalModeSprintStateKnown && !criticalModeSprintRequested && client != null) {
            sendCommand(client, "player " + botName + " sprint");
        }
        criticalModeSprintStateKnown = false;
        criticalModeSprintRequested = true;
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

        if (opponent != null && opponent.isAlive() && bot.getHealth() <= 10.0F
            && opponent.getHealth() > bot.getHealth() && getEffectiveCobwebCount(bot) > 0
            && !isEntityTouchingAnyCobweb(client.level, opponent)
            && findHealingFoodSlot(bot) > 0 && customHealingMode == 0) {
            customHealingMode = 1;
            customHealingTargetUuid = opponent.getUUID();
            customHealingWebDelay = randomRange(4, 8);
        }

        // DiaSMP combat confirms this hit, ending first-encounter reaction delay.
        diaHasLandedHit = true;
        diaUnansweredHits = 0;
        if (diaAxePhase && isHoldingAxe(bot)) {
            diaAxeHits++;
            if (diaAxeHits >= diaAxeHitGoal) {
                diaAxePhase = false;
                diaAxeHits = 0;
                diaAxeHitGoal = randomRange(1, 3);
                int swordSlot = findOrMoveHotbarSlot(bot,
                    stack -> !stack.isEmpty() && stack.is(ItemTags.SWORDS), 1);
                if (swordSlot > 0) sendCommand(client, "player " + botName + " hotbar " + swordSlot);
            }
        }

        // Briefly break strafing rhythm after a grounded hit against a healthy opponent
        // who is eating or trying to disengage. This is rolled independently per hit.
        if (!criticalModeActive && bot.onGround() && opponent != null && opponent.isAlive()
            && opponent.getHealth() >= 14.0F
            && (isHoldingFood(opponent) || isOpponentRunningAway(opponent, bot))
            && RANDOM.nextFloat() < 0.85F) {
            postHitMovementPauseTicks = randomRange(3, 5);
            stopBotMove(client);
            sendCommand(client, "player " + botName + " move");
        }

        // Only a successful falling hit during this bot's own Critical Mode starts the chain.
        boolean confirmedCritFall = criticalModeActive && !bot.onGround()
            && bot.getDeltaMovement().y < -0.01;
        if (confirmedCritFall) {
            criticalModeHasCrit = true;
            pendingCritJumpAfterLanding = true;
            pendingCritJumpSawAirborne = true;
            criticalLandingWindowTicks = 5;
        }
        if (criticalModeActive) {
            if (strafeEnabled && bot.onGround()) {
                criticalModeSideStepDir = RANDOM.nextBoolean() ? "move left" : "move right";
                criticalModeSideStepTicks = randomRange(1, 2);
            }
            return;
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
            if (dist <= 3.4 && RANDOM.nextFloat() < 0.82F) {
                startBotForcedShield(client, bot, 20);
            }
        }

        boolean hitThresholdReached = windChargeBumpHitCount >= windChargeBumpHitThreshold;
        boolean lowHealthBumpRoll = bot.getHealth() <= 10.0F && RANDOM.nextFloat() < 0.25F;
        boolean comboBumpReady = hitThresholdReached && windChargeBumpHitCooldownTicks <= 0;
        boolean lowHealthBumpReady = lowHealthBumpRoll && windChargeBumpHitCooldownTicks <= 0;
        if (windChargesEnabled && (comboBumpReady || lowHealthBumpReady)
            && !opponentWebbed && !bot.isInWater()
            && manualActionCommands.isEmpty() && pendingManualAction == null) {
            int windSlot = findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
            if (windSlot > 0) startWindChargeBump(client, bot, opponent, windSlot);
        }

        botHitCounter++;
        if (cobwebEnabled && getEffectiveCobwebCount(bot) > 0
            && botHitCounter >= nextHitwebThreshold && pendingHitwebTicks < 0 && isInCobwebRange(bot, opponent)) {
            botHitCounter = 0;
            nextHitwebThreshold = playstyle.equals("nn") ? randomRange(1, 2) : randomRange(2, 3);
            if (canUseCobwebByConservation(bot, CobwebType.HITWEB)) {
                pendingHitwebTicks = randomRange(2, 4);
                pendingHitwebBehindDown = RANDOM.nextBoolean();
            }
        }

        if (!criticalModeActive) startPostHitStopAndTapBack(client, bot);

        if (criticalModeActive || !strafeEnabled) {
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
            if (!stack.isEmpty() && stack.is(Items.COBWEB) && stack.getCount() > 0) total += stack.getCount();
        }
        // Remote Carpet players may not expose every inventory slot to the client.
        // The server-side items check on the placement command is authoritative.
        return total > 0 ? total : 1;
    }

    private int consumeOneCobweb(Player bot) {
        if (bot == null) return -1;
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(Items.COBWEB) && stack.getCount() > 0) {
                stack.shrink(1);
                scanBotInventoryCobwebs(bot);
                return i < 9 ? i + 1 : 1;
            }
        }
        return 1;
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

        // Critical Mode keeps its original opponent locked for the full per-bot sequence.
        if (criticalModeActive && criticalModeTargetUuid != null) {
            for (Player player : client.level.players()) {
                if (player.getUUID().equals(criticalModeTargetUuid) && player != bot
                    && !isBotEntity(player) && player.isAlive()) {
                    return player;
                }
            }
            return null;
        }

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

    private boolean isMainHandFood(Player player) {
        if (player == null) return false;
        ItemStack mainHand = player.getMainHandItem();
        return !mainHand.isEmpty() && mainHand.has(DataComponents.FOOD);
    }

    private boolean isHoldingFood(Player player) {
        if (player == null) return false;
        ItemStack mainHand = player.getMainHandItem();
        ItemStack offHand = player.getOffhandItem();
        return (!mainHand.isEmpty() && mainHand.has(DataComponents.FOOD))
            || (!offHand.isEmpty() && offHand.has(DataComponents.FOOD));
    }

    private Player findBotEntity(Minecraft client) {
        if (client == null || client.level == null) return null;
        for (Player player : client.level.players()) {
            if (player != client.player && player.getName().getString().equalsIgnoreCase(botName)) return player;
        }
        return null;
    }

    private boolean isBotEntity(Player player) {
        if (player == null) return false;
        Minecraft client = Minecraft.getInstance();
        if (player == client.player) return false;
        if (isManagedBotName(player.getName().getString())) return true;
        return client.getConnection() != null && client.getConnection().getPlayerInfo(player.getUUID()) == null;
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
        if (client.player == null || criticalModeActive) return;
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

    private void stopAnklesBreaker(Minecraft client) {
        anklesTicksRemaining = 0;
        anklesMoveDir = null;
    }

    private void stopRandomWasd(Minecraft client) {
        randomWasdTicksRemaining = 0;
        randomWasdDir = null;
    }

    private void clearWebCombatStates(Minecraft client) {
        webJumpLeftActive = false;
        superSpacingMode = false;
        superSpacingBacking = false;
        pendingHitwebTicks = -1;
        pendingStunWeb = false;
        pendingCounterCobTicks = -1;
    }

    private void cancelStrafe(Minecraft client) {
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
            sendCommand(client, "player " + botName + " use");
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
            shieldingFeetWebDelayTicks = -1;
            return;
        }

        if (!opponent.getUUID().equals(shieldObservedOpponentUuid)) {
            shieldObservedOpponentUuid = opponent.getUUID();
            wasOpponentShielding = false;
            shieldBreakAttackDelay = -1;
            stunWebPlaceDelay = -1;
            shieldingFeetWebDelayTicks = -1;
        }

        boolean hasShield = opponentHasShield(opponent);
        boolean shieldingNow = hasShield && isEntityShielding(opponent);
        boolean shieldJustDisabled = wasOpponentShielding && !shieldingNow
            && bot.distanceTo(opponent) <= 4.0;

        wasOpponentShielding = shieldingNow;

        // Independent 25% delayed ground-web attempt while the opponent is actively shielding.
        if (!shieldingNow) {
            shieldingFeetWebDelayTicks = -1;
        } else if (shieldingFeetWebDelayTicks == -1 && RANDOM.nextFloat() < 0.25F) {
            shieldingFeetWebDelayTicks = randomRange(7, 20);
        }
        if (shieldingFeetWebDelayTicks > 0) {
            shieldingFeetWebDelayTicks--;
            if (shieldingFeetWebDelayTicks == 0) {
                shieldingFeetWebDelayTicks = -2; // one roll per continuous shield hold
                if (shieldingNow && opponent.isAlive() && isInCobwebRange(bot, opponent)
                    && getEffectiveCobwebCount(bot) > 0) {
                    executeCob(client, bot, opponent, opponent.blockPosition(), CobwebType.STUNWEB);
                }
            }
        }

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
                    && getEffectiveCobwebCount(bot) > 0 && RANDOM.nextFloat() < 0.75F) {
                    executeCob(client, bot, opponent, opponent.blockPosition(), CobwebType.STUNWEB);
                }
            }
        }
    }

    private void tickCritOpening(Minecraft client, Player bot, Player opponent) {
        if (!critEnabled) {
            exitCriticalMode(client);
            return;
        }

        boolean botWebbed = client.level != null && isEntityTouchingAnyCobweb(client.level, bot);
        if (botWebbed) {
            exitCriticalMode(client);
            return;
        }

        if (criticalModeActive) {
            if (isSpecialActionLocked() || opponent == null || !opponent.isAlive()
                || (criticalModeTargetUuid != null && !criticalModeTargetUuid.equals(opponent.getUUID()))) {
                exitCriticalMode(client);
                return;
            }
            tickCriticalSprintTiming(client, bot, opponent);
            boolean opponentWebbed = client.level != null && isEntityTouchingAnyCobweb(client.level, opponent);
            if (opponentWebbed && !criticalModeWasWebTrigger) {
                criticalModeWasWebTrigger = true;
                criticalWebStopHealth = randomRange(4, 10);
            }
            if (criticalModeWasWebTrigger && opponent.getHealth() <= criticalWebStopHealth) {
                exitCriticalMode(client);
                return;
            }

            // A crit chain starts with one jump only. Never re-jump every tick when
            // the first attempt misses; a confirmed crit may queue its own landing jump.
            return;
        }

        if (opponent == null || !opponent.isAlive() || isSpecialActionLocked()) return;

        double distance = bot.distanceTo(opponent);
        boolean opponentWebbed = client.level != null && isEntityTouchingAnyCobweb(client.level, opponent);
        boolean opponentEating = opponent.isUsingItem() || isHoldingFood(opponent);
        boolean opponentLow = opponent.getHealth() <= 14.0F;
        boolean foodTrigger = distance <= 7.0 && opponentEating;

        // Comboer deliberately plays a tight sword range and uses frequent lateral
        // movement instead of opening a crit chain on every encounter.
        if (playstyle.equals("comboer") && !opponentLow && !opponentEating && distance > 2.0) {
            exitCriticalMode(client);
            if (distance > 2.8) applyMoveCommand(client, "move forward", false);
            else if (distance < 2.6) applyMoveCommand(client, "move backward", false);
            else {
                if (strafeTicksRemaining <= 0) {
                    strafeSideDir = RANDOM.nextBoolean() ? "move left" : "move right";
                    strafeTicksRemaining = randomRange(3, 6);
                }
                strafeTicksRemaining--;
                applyMoveCommand(client, strafeSideDir, false);
            }
            return;
        }

        boolean opponentFallingAtBot = !opponent.onGround()
            && opponent.getDeltaMovement().y < -0.04
            && distance <= 3.2
            && opponent.getDeltaMovement().dot(bot.position().subtract(opponent.position())) > 0.0;
        boolean safeHealth = bot.getHealth() > 6.0F || bot.getHealth() >= opponent.getHealth();
        boolean readyToJump = bot.onGround() && bot.getAttackStrengthScale(0.5F) >= 0.5F;
        boolean opponentVulnerable = opponent.hurtTime > 0 || opponentWebbed;
        boolean validWindow = (distance >= 2.2 && distance <= 3.5
            && (opponentVulnerable || distance <= 2.9))
            || (distance >= 2.8 && distance <= 3.6 && bot.getDeltaMovement().horizontalDistanceSqr() > 0.0025
                && !opponent.isSprinting())
            || (distance <= 2.9 && (opponent.hurtTime > 0 || bot.hurtTime > 0))
            || (opponentWebbed && distance <= 3.5);
        boolean closeBackstab = distance <= 2.0 && safeHealth && !opponentFallingAtBot
            && !opponent.isBlocking() && RANDOM.nextFloat() < (playstyle.equals("nn") ? 0.90F : 0.78F);
        boolean lowOrEatingOpening = (opponentLow || opponentEating) && distance <= 3.5;
        boolean comboerTrigger = playstyle.equals("comboer") && lowOrEatingOpening;
        boolean nnTrigger = playstyle.equals("nn") && distance <= 3.5
            && (opponentVulnerable || distance <= 2.9 || closeBackstab);
        boolean shouldStartCrit = safeHealth && readyToJump && !opponent.isBlocking()
            && !opponentFallingAtBot
            && (validWindow || lowOrEatingOpening || closeBackstab || comboerTrigger || nnTrigger);
        if (!shouldStartCrit) return;

        if (closeBackstab && distance <= 2.0) {
            Vec3 behindOpponent = opponent.position().subtract(opponent.getLookAngle().multiply(0.9, 0.0, 0.9));
            sendCommand(client, buildPlayerLookCommand(bot, behindOpponent.add(0.0, 0.8, 0.0)));
        }
        strafeTicksRemaining = 0;
        strafeSideDir = null;
        postHitBackStep = 0;
        if (foodTrigger) stopBotMove(client);
        boolean webTrigger = opponentWebbed && !botWebbed;

        criticalModeActive = true;
        criticalModeTargetUuid = opponent.getUUID();
        lockedOpponentUuid = opponent.getUUID();
        criticalModeWasWebTrigger = webTrigger;
        criticalWebStopHealth = webTrigger ? randomRange(4, 10) : 0;
        criticalModeHasCrit = false;
        criticalModeJumpRetryTicks = 3;
        criticalModeSideStepTicks = 0;
        criticalModeSideStepDir = null;
        pendingCritJumpAfterLanding = false;
        pendingCritJumpSawAirborne = false;
        criticalLandingWindowTicks = 0;

        // Critical Mode owns this bot's movement; no combo strafe can overlap it.
        strafeTicksRemaining = 0;
        strafeSideDir = null;
        postHitBackStep = 0;
        stopBotMove(client);
        sendCommand(client, "tag " + botName + " add botrinex_critical_mode");
        sendCommand(client, "player " + botName + " jump once");
        if (closeBackstab && distance <= 2.0) applyMoveCommand(client, "move forward", false);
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



    private void startLowHealthEscape(
        Minecraft client, Player bot, Player opponent, int windSlot, int spearSlot, int foodSlot
    ) {
        if (opponent == null || !opponent.isAlive()) return;
        requestActionPriority(client);
        sendCommand(client, "player " + botName + " stop");
        lowHealthEscapeFoodSlot = foodSlot;
        lowHealthEscapeCooldownTicks = 100;
        lowHealthEscapeDelayTicks = 1;
        if (windSlot > 0) {
            lowHealthEscapeType = 1;
            lowHealthEscapeWindSlot = windSlot;
            Vec3 away = bot.position().subtract(opponent.position());
            Vec3 flatAway = new Vec3(away.x, 0.0, away.z);
            if (flatAway.lengthSqr() < 0.001) flatAway = new Vec3(0.0, 0.0, 1.0);
            flatAway = flatAway.normalize();
            lowHealthEscapeAimPoint = new Vec3(bot.getX() + flatAway.x * 4.0,
                bot.getY() + 1.0, bot.getZ() + flatAway.z * 4.0);
            lowHealthEscapeStep = 1;
            sendCommand(client, "player " + botName + " hotbar " + windSlot);
        } else if (spearSlot > 0) {
            lowHealthEscapeType = 2;
            lowHealthEscapeSpearSlot = spearSlot;
            Vec3 away = bot.position().subtract(opponent.position());
            Vec3 flatAway = new Vec3(away.x, 0.0, away.z);
            if (flatAway.lengthSqr() < 0.001) flatAway = new Vec3(0.0, 0.0, 1.0);
            flatAway = flatAway.normalize();
            lowHealthEscapeAimPoint = new Vec3(bot.getX() + flatAway.x * 4.0,
                bot.getY() + 1.0, bot.getZ() + flatAway.z * 4.0);
            lowHealthEscapeStep = 1;
            sendCommand(client, "player " + botName + " jump once");
        }
    }

    private void tickLowHealthEscape(Minecraft client, Player bot) {
        if (lowHealthEscapeStep <= 0) return;
        if (lowHealthEscapeDelayTicks > 0) {
            lowHealthEscapeDelayTicks--;
            if (lowHealthEscapeDelayTicks > 0) return;
        }
        if (lowHealthEscapeType == 1) {
            if (lowHealthEscapeStep == 1) {
                if (!bot.getMainHandItem().is(Items.WIND_CHARGE)) {
                    lowHealthEscapeDelayTicks = 1;
                    return;
                }
                if (lowHealthEscapeAimPoint != null) {
                    sendCommand(client, buildPlayerLookCommand(bot, lowHealthEscapeAimPoint));
                }
                lowHealthEscapeStep = 2;
                lowHealthEscapeDelayTicks = 1;
            } else if (lowHealthEscapeStep == 2) {
                if (!bot.getMainHandItem().is(Items.WIND_CHARGE)) {
                    lowHealthEscapeDelayTicks = 1;
                    return;
                }
                sendCommand(client, "player " + botName + " use once");
                sendCommand(client, "player " + botName + " jump once");
                lowHealthEscapeStep = 3;
                lowHealthEscapeDelayTicks = 8;
            } else {
                if (lowHealthEscapeFoodSlot > 0) {
                    sendCommand(client, "player " + botName + " hotbar " + lowHealthEscapeFoodSlot);
                }
                clearLowHealthEscape();
            }
            return;
        }
        if (lowHealthEscapeType == 2) {
            if (lowHealthEscapeStep == 1) {
                sendCommand(client, "player " + botName + " look straight");
                lowHealthEscapeStep = 2;
                lowHealthEscapeDelayTicks = 1;
            } else if (lowHealthEscapeStep == 2) {
                sendCommand(client, "player " + botName + " hotbar " + lowHealthEscapeSpearSlot);
                lowHealthEscapeStep = 3;
                lowHealthEscapeDelayTicks = 1;
            } else {
                if (lowHealthEscapeAimPoint != null) {
                    sendCommand(client, buildPlayerLookCommand(bot, lowHealthEscapeAimPoint));
                }
                sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 1024");
                sendCommand(client, "player " + botName + " attack once");
                sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 4");
                clearLowHealthEscape();
            }
        }
    }

    private void tickWindChargeHealFollowup(Minecraft client, Player bot) {
        if (windHealDelayTicks >= 0) {
            if (windHealDelayTicks > 0) {
                windHealDelayTicks--;
                return;
            }
            if (windHealFoodSlot > 0) {
                sendCommand(client, "player " + botName + " hotbar " + windHealFoodSlot);
                sendCommand(client, "player " + botName + " use continuous");
                windHealEatTicks = 32;
            } else {
                windHealDelayTicks = -1;
            }
            windHealDelayTicks = -1;
            return;
        }

        if (windHealEatTicks > 0) {
            windHealEatTicks--;
            if (windHealEatTicks == 0) {
                sendCommand(client, "player " + botName + " stop");
                if (windHealReturnSlot > 0) {
                    sendCommand(client, "player " + botName + " hotbar " + windHealReturnSlot);
                }
                windHealFoodSlot = -1;
                windHealReturnSlot = -1;
            }
        }
    }

    private void clearLowHealthEscape() {
        lowHealthEscapeStep = 0;
        lowHealthEscapeType = 0;
        lowHealthEscapeDelayTicks = 0;
        lowHealthEscapeWindSlot = -1;
        lowHealthEscapeSpearSlot = -1;
        lowHealthEscapeFoodSlot = -1;
        lowHealthEscapeAimPoint = null;
    }

    private boolean canStartWindChargeBump(Player bot, Player opponent) {
        if (bot == null || opponent == null || !opponent.isAlive()) return false;
        double distance = bot.distanceTo(opponent);
        boolean opponentAboveSevenHearts = opponent.getHealth() > 14.0F;
        boolean botBehindAndNeedsFood = bot.getHealth() < opponent.getHealth() && hasHealingNeed(bot);
        return distance >= 3.1 && distance <= 5.0
            && (opponentAboveSevenHearts || botBehindAndNeedsFood);
    }

    private void startWindChargeBump(Minecraft client, Player bot, Player opponent, int windSlot) {
        if (windSlot < 1 || opponent == null || !opponent.isAlive()
            || !canStartWindChargeBump(bot, opponent) || isSpecialActionLocked()) return;
        requestActionPriority(client);
        sendCommand(client, "player " + botName + " stop");
        windChargeBumpStep = 1;
        windChargeBumpDelayTicks = 1;
        windChargeBumpFoodSlot = findOrMoveHotbarSlot(bot, this::isAnyFoodStack, 3);
        int actualWindSlot = findOrMoveHotbarSlot(bot,
            stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
        if (actualWindSlot < 1) { clearWindChargeBumpState(); return; }
        windChargeBumpFoodReturnTicks = 0;
        windChargeBumpEatingTicks = 0;
        windChargeBumpAimPoint = RANDOM.nextBoolean()
            ? new Vec3(opponent.getX(), opponent.getY() + 0.05, opponent.getZ())
            : opponent.getEyePosition(1.0F);
        sendCommand(client, "player " + botName + " hotbar " + actualWindSlot);
        windChargeBumpCooldownTicks = 380;
        windChargeBumpHitCooldownTicks = 100;
        windChargeBumpHitCount = 0;
        windChargeBumpHitThreshold = randomRange(2, 4);
    }

    private boolean isAnyFoodStack(ItemStack stack) {
        return !stack.isEmpty() && stack.has(DataComponents.FOOD);
    }

    private void clearWindChargeBumpState() {
        windChargeBumpStep = 0;
        windChargeBumpDelayTicks = 0;
        windChargeBumpFoodSlot = -1;
        windChargeBumpFoodReturnTicks = 0;
        windChargeBumpEatingTicks = 0;
        windChargeBumpAimPoint = null;
    }

    private void tickWindChargeBump(Minecraft client, Player bot) {
        if (windChargeBumpStep == 0) {
            if (windChargeBumpFoodReturnTicks > 0) {
                windChargeBumpFoodReturnTicks--;
                if (windChargeBumpFoodReturnTicks == 0 && windChargeBumpFoodSlot > 0) {
                    // The old follow-up selected food but never started eating.
                    sendCommand(client, "player " + botName + " hotbar " + windChargeBumpFoodSlot);
                    sendCommand(client, "player " + botName + " use continuous");
                    windChargeBumpFoodSlot = -1;
                    windChargeBumpEatingTicks = 32;
                    windChargeBumpAimPoint = null;
                }
            }
            if (windChargeBumpEatingTicks > 0) {
                windChargeBumpEatingTicks--;
                if (windChargeBumpEatingTicks == 0) {
                    sendCommand(client, "player " + botName + " stop");
                    sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
                    actionPriorityTagActive = false;
                    actionPriorityTicks = 0;
                }
            }
            // While the bump sequence owns the bot, run the post-throw side-step here.
            if (actionPriorityTagActive && windChargeStrafeTicks > 0) {
                windChargeStrafeTicks--;
                String side = windChargeStrafeDir;
                if (windChargeStrafeTicks == 0) windChargeStrafeDir = null;
                applyMoveCommand(client, side, false);
            }
            return;
        }
        if (windChargeBumpDelayTicks > 0) {
            windChargeBumpDelayTicks--;
            if (windChargeBumpDelayTicks > 0) return;
        }
        if (windChargeBumpStep == 1) {
            if (!bot.getMainHandItem().is(Items.WIND_CHARGE)) {
                windChargeBumpDelayTicks = 1;
                return;
            }
            if (windChargeBumpAimPoint == null) {
                windChargeBumpStep = 0;
                windChargeBumpFoodReturnTicks = 0;
                return;
            }
            sendCommand(client, buildPlayerLookCommand(bot, windChargeBumpAimPoint));
            windChargeBumpStep = 2;
            windChargeBumpDelayTicks = 1;
            return;
        }
        if (windChargeBumpStep == 2) {
            if (!bot.getMainHandItem().is(Items.WIND_CHARGE)) {
                windChargeBumpStep = 1;
                windChargeBumpDelayTicks = 1;
                return;
            }
            sendCommand(client, "player " + botName + " use once");
            windChargeBumpStep = 0;
            windChargeStrafeTicks = randomRange(2, 4);
            windChargeStrafeDir = RANDOM.nextBoolean() ? "move left" : "move right";
            windChargeBumpFoodReturnTicks = 32;
            windChargeBumpDelayTicks = 0;
        }
    }

    private void tickPreGap(Minecraft client, Player bot) {
        if (preGapActiveTicks <= 0) return;
        preGapActiveTicks--;
        if (webGappleRetreatTicks > 0) {
            webGappleRetreatTicks--;
            applyMoveCommand(client, "move backward", false);
        }
        if (preGapActiveTicks == 0) {
            webGappleRetreatTicks = 0;
            sendCommand(client, "player " + botName + " stop");
            stopBotMove(client);
            sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set 0.10");
            if (baitRetreatActive) {
                sendCommand(client, "effect clear " + botName + " minecraft:slowness");
                baitRetreatActive = false;
            }
        }
    }


    private boolean hasHealingNeed(Player bot) {
        return bot != null && (bot.getHealth() < bot.getMaxHealth() - 0.5F
            || bot.getFoodData().getFoodLevel() < 20
            || bot.getFoodData().getSaturationLevel() < 18.0F);
    }

    private int findHealingFoodSlot(Player bot) {
        return findOrMoveHotbarSlot(bot, this::isAnyFoodStack, 3);
    }

    private void stopCustomHealing(Minecraft client, Player bot) {
        sendCommand(client, "player " + botName + " stop");
        stopBotMove(client);
        customHealingMode = 0;
        customHealingTicks = 0;
        customHealingWebDelay = -1;
        customHealingTargetUuid = null;
        customHealingSawUse = false;
        sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set 0.10");
    }

    private boolean tickCustomHealing(
        Minecraft client, Player bot, Player opponent, boolean botTouchingCobweb
    ) {
        if (opponent == null || !opponent.isAlive()) {
            if (customHealingMode != 0) stopCustomHealing(client, bot);
            return false;
        }

        if (customHealingMode == 0 && !botTouchingCobweb
            && bot.distanceTo(opponent) >= 8.0
            && bot.getHealth() <= opponent.getHealth() - 4.0F
            && hasHealingNeed(bot)) {
            int foodSlot = findHealingFoodSlot(bot);
            if (foodSlot > 0) {
                customHealingMode = 2;
                customHealingTargetUuid = opponent.getUUID();
                customHealingTicks = 32;
                sendCommand(client, "player " + botName + " hotbar " + foodSlot);
                sendCommand(client, "player " + botName + " use continuous");
                applyMoveCommand(client, "move backward", false);
                return true;
            }
        }

        if (customHealingMode == 1) {
            if (!opponent.getUUID().equals(customHealingTargetUuid) || botTouchingCobweb) {
                stopCustomHealing(client, bot);
                return false;
            }
            if (customHealingWebDelay > 0) {
                customHealingWebDelay--;
                return true;
            }
            if (customHealingWebDelay == 0) {
                customHealingWebDelay = -1;
                if (getEffectiveCobwebCount(bot) > 0 && isInCobwebRange(bot, opponent)) {
                    executeCob(client, bot, opponent, opponent.blockPosition(), CobwebType.HEALWEB);
                }
                int foodSlot = findHealingFoodSlot(bot);
                if (foodSlot < 1) {
                    stopCustomHealing(client, bot);
                    return false;
                }
                sendCommand(client, "player " + botName + " hotbar " + foodSlot);
                sendCommand(client, "player " + botName + " use continuous");
                sendCommand(client, "player " + botName + " jump continuous");
                applyMoveCommand(client, "move backward", false);
                customHealingTicks = 32;
                customHealingSawUse = true;
                return true;
            }
            if (customHealingTicks > 0) {
                customHealingTicks--;
                if (customHealingTicks == 0 || !hasHealingNeed(bot)) {
                    stopCustomHealing(client, bot);
                    return false;
                }
                return true;
            }
            return true;
        }

        if (customHealingMode == 2 || customHealingMode == 3 || customHealingMode == 4) {
            double distance = bot.distanceTo(opponent);
            if ((customHealingMode == 3 || customHealingMode == 4)
                && (botTouchingCobweb || distance <= 3.0)) {
                stopCustomHealing(client, bot);
                return false;
            }
            if (customHealingMode == 2 && distance < 6.0) {
                stopCustomHealing(client, bot);
                return false;
            }
            if (customHealingMode == 3) {
                if (distance < 5.0) {
                    Vec3 away = bot.position().subtract(opponent.position());
                    Vec3 flatAway = new Vec3(away.x, 0.0, away.z);
                    if (flatAway.lengthSqr() < 0.001) flatAway = new Vec3(0.0, 0.0, 1.0);
                    flatAway = flatAway.normalize();
                    // Keep facing the opponent and use the actual backward command
                    // rather than turning around and issuing forward movement.
                    applyMoveCommand(client, "move backward", false);
                    return true;
                }
                int foodSlot = findHealingFoodSlot(bot);
                if (foodSlot < 1) {
                    stopCustomHealing(client, bot);
                    return false;
                }
                customHealingMode = 4;
                customHealingTicks = 32;
                sendCommand(client, "player " + botName + " stop");
                sendCommand(client, "player " + botName + " hotbar " + foodSlot);
                sendCommand(client, "player " + botName + " use continuous");
                return true;
            }
            if (!hasHealingNeed(bot) || customHealingTicks <= 0) {
                stopCustomHealing(client, bot);
                return false;
            }
            customHealingTicks--;
            if (customHealingMode == 2 || (customHealingMode == 4 && distance <= 4.0)) {
                applyMoveCommand(client, "move backward", false);
            }
            return true;
        }

        // Start low-health hit-web healing only after a confirmed successful hit.
        if (botTouchingCobweb || !hasHealingNeed(bot)
            || bot.getHealth() > 10.0F || opponent.getHealth() <= bot.getHealth()) return false;

        double distance = bot.distanceTo(opponent);
        if (distance >= 6.0) {
            int foodSlot = findHealingFoodSlot(bot);
            if (foodSlot > 0) {
                customHealingMode = 2;
                customHealingTargetUuid = opponent.getUUID();
                customHealingTicks = 32;
                sendCommand(client, "player " + botName + " hotbar " + foodSlot);
                sendCommand(client, "player " + botName + " use continuous");
                applyMoveCommand(client, "move backward", false);
                return true;
            }
        }

        if (distance < 5.0 && customHealingMode == 0) {
            int foodSlot = findHealingFoodSlot(bot);
            if (foodSlot > 0) {
                customHealingMode = 3;
                customHealingTargetUuid = opponent.getUUID();
                customHealingTicks = 0;
                sendCommand(client, "player " + botName + " stop");
                return true;
            }
        }
        return false;
    }

    private boolean tryStartWindChargeHealing(
        Minecraft client, Player bot, Player opponent, boolean botTouchingCobweb
    ) {
        if (!windChargesEnabled || windHealCooldownTicks > 0
            || bot.getHealth() > bot.getMaxHealth() * 0.35F
            || botTouchingCobweb || bot.isInWater() || isSpecialActionLocked()
            || actionPriorityTagActive) return false;

        int healWindSlot = findOrMoveHotbarSlot(bot,
            stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
        int healFoodSlot = findOrMoveHotbarSlot(bot, this::isAnyFoodStack, 3);
        if (healWindSlot <= 0 || healFoodSlot <= 0
            || !queueManualAction(client, bot, opponent, "wcrun", healWindSlot)) return false;

        windHealFoodSlot = healFoodSlot;
        windHealReturnSlot = getSelectedHotbarIndex(bot) + 1;
        windHealDelayTicks = randomRange(8, 10);
        windHealEatTicks = 0;
        windHealCooldownTicks = randomRange(300, 500);
        requestActionPriority(client);
        return true;
    }

    private boolean tickOffensivePearlAggro(Minecraft client, Player bot, Player opponent) {
        if (opponent == null || !opponent.isAlive()) {
            offensivePearlReactionTicks = -1;
            if (opponentPearlScanTargetUuid != null || bot.getTags().contains("botrinex_target_has_pearl")) {
                sendCommand(client, "tag " + botName + " remove botrinex_target_has_pearl");
            }
            opponentPearlScanTargetUuid = null;
            opponentPearlScanTicks = 0;
            return false;
        }

        if (!opponent.getUUID().equals(opponentPearlScanTargetUuid)) {
            opponentPearlScanTargetUuid = opponent.getUUID();
            opponentPearlScanTicks = 0;
            sendCommand(client, "tag " + botName + " remove botrinex_target_has_pearl");
        }
        // Other players' private inventory slots are not reliably mirrored client-side.
        // Ask the server to maintain a short-lived tag from the actual inventory contents.
        if (opponentPearlScanTicks <= 0) {
            String targetName = opponent.getName().getString();
            sendCommand(client, "execute if items entity " + targetName
                + " container.* minecraft:ender_pearl run tag " + botName + " add botrinex_target_has_pearl");
            sendCommand(client, "execute unless items entity " + targetName
                + " container.* minecraft:ender_pearl run tag " + botName + " remove botrinex_target_has_pearl");
            opponentPearlScanTicks = 10;
        }
        boolean opponentEatingGapple = opponent.isUsingItem() && isHoldingGoldenApple(opponent);
        boolean opponentHasPearl = bot.getTags().contains("botrinex_target_has_pearl")
            || hasAnyInInventory(opponent, stack -> !stack.isEmpty() && stack.is(Items.ENDER_PEARL));
        boolean eligible = bot.distanceTo(opponent) >= 6.0
            && opponentEatingGapple && opponentHasPearl;

        if (!eligible) {
            offensivePearlReactionTicks = -1;
            return false;
        }
        if (offensivePearlCooldownTicks > 0) return false;
        if (offensivePearlReactionTicks < 0) {
            offensivePearlReactionTicks = randomRange(5, 10);
            return false;
        }

        if (offensivePearlReactionTicks > 0) offensivePearlReactionTicks--;
        if (offensivePearlReactionTicks > 0) return false;

        int pearlSlot = findOrMoveHotbarSlot(bot,
            stack -> !stack.isEmpty() && stack.is(Items.ENDER_PEARL), 4);
        offensivePearlReactionTicks = -1;
        if (pearlSlot > 0 && queueManualAction(client, bot, opponent, "pearl", pearlSlot)) {
            requestActionPriority(client);
            offensivePearlCooldownTicks = 200;
            return true;
        }
        offensivePearlCooldownTicks = 40;
        return false;
    }

    private void tickNewCombatTriggers(Minecraft client, Player bot, Player opponent, boolean botTouchingCobweb) {
        if (tickOffensivePearlAggro(client, bot, opponent)) return;
        // A bored bot occasionally tests a WCRUN, with a long randomized interval.
        if (boredWindRunCooldownTicks <= 0 && windChargesEnabled && !botTouchingCobweb
            && !bot.isInWater() && !isSpecialActionLocked()) {
            int windSlot = findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
            int spearSlot = findOrMoveHotbarSlot(bot, this::isSpearWithLunge, 2);
            boredWindRunCooldownTicks = randomRange(200, 1200);
            if (windSlot > 0 && queueManualAction(client, bot, opponent, "wcrun", windSlot)) {
                requestActionPriority(client);
                automaticWcrunFollowupPending = spearSlot > 0;
                pendingPostWindChargeSpearUses = 1;
            }
        }
        if (actionPriorityTagActive) return;
        if (opponent == null || !opponent.isAlive() || client.level == null) return;
        if (!opponent.getUUID().equals(windChargeBumpTrackedOpponent)) {
            windChargeBumpTrackedOpponent = opponent.getUUID();
            lastOpponentHurtTimeForBump = 0;
            windChargeBumpHitCount = 0;
            windChargeBumpHitThreshold = randomRange(2, 4);
        }
        // Detect actual bot-vs-opponent damage from the opponent's hurt-time edge.
        // AttackEntityCallback only observes the local player's attacks, not Carpet bot hits.
        if (opponent.hurtTime > 0 && lastOpponentHurtTimeForBump <= 0) {
            windChargeBumpHitCount++;
            if (windChargeBumpHitCount >= windChargeBumpHitThreshold
                && windChargeBumpHitCooldownTicks <= 0 && windChargesEnabled
                && !botTouchingCobweb && !isEntityTouchingAnyCobweb(client.level, opponent) && !bot.isInWater()) {
                int comboWindSlot = findOrMoveHotbarSlot(bot,
                    stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
                if (comboWindSlot > 0) {
                    startWindChargeBump(client, bot, opponent, comboWindSlot);
                    return;
                }
            }
        }
        lastOpponentHurtTimeForBump = opponent.hurtTime;
        double distance = bot.distanceTo(opponent);
        boolean opponentWebbed = isEntityTouchingAnyCobweb(client.level, opponent);

        // Legacy low-health escape and pre-gap bait were replaced by tickCustomHealing.
        // A periodic WCBUMP: roughly every 15-23 seconds, independently of combo triggers.
        if (windChargeBumpCooldownTicks <= 0 && windChargesEnabled && canStartWindChargeBump(bot, opponent)
            && !botTouchingCobweb && !opponentWebbed && !bot.isInWater() && !isSpecialActionLocked()) {
            int windSlot = findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
            if (windSlot > 0) {
                startWindChargeBump(client, bot, opponent, windSlot);
                return;
            }
            windChargeBumpCooldownTicks = 100;
        }

    }

    private void requestActionPriority(Minecraft client) {
        if (!actionPriorityTagActive) {
            sendCommand(client, "tag " + botName + " add botrinex_action_priority");
            actionPriorityTagActive = true;
            actionPriorityTicks = 0;
        }
    }

    private void tickActionPriorityWatchdog(Minecraft client) {
        if (!actionPriorityTagActive && !isSpecialActionLocked()) {
            actionPriorityTicks = 0;
            return;
        }
        actionPriorityTicks++;
        if (actionPriorityTicks > 240) {
            System.err.println("[BotRinex] Clearing a stuck special-action lock for " + botName);
            sendCommand(client, "player " + botName + " stop");
            sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 4");
            sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set 0.10");
            sendCommand(client, "effect clear " + botName + " minecraft:slowness");
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
            sendCommand(client, "tag " + botName + " remove botrinex_movement_override");
            sendCommand(client, "tag " + botName + " remove botrinex_critical_mode");

            actionPriorityTagActive = false;
            actionPriorityTicks = 0;
            foodRetreatActive = false;
            foodRetreatSawUse = false;
            foodRetreatFinishedWhileHeld = false;
            activeMoveCommand = null;
            movementOverrideTagActive = false;
            forwardSpeed7127Active = false;
            manualActionCommands.clear();
            manualActionIndex = 0;
            pendingManualAction = null;
            manualInventoryLookupTicks = 0;
            manualSpearHoldActive = false;
            manualSpearHoldTicks = 0;
            manualSpearTargetHealth = -1.0F;
            manualSpearTargetUuid = null;
            lungeChaseActive = false;
            windChargeTechStep = 0;
            spearTechStep = 0;
            pendingWindChargeStep = 0;
            pendingWindChargeSlot = -1;
            elytraRetreatStep = 0;
            pearlReactionTicks = -1;
            pearlSequenceStep = 0;
            botPearlInFlight = false;
            botPearlFlightTicks = 0;
            botPearlJumpedOnLanding = false;
            helmetAxeAttackDelayTicks = 0;
            helmetAxeAttackSlot = -1;
            pendingPostWindChargeSpearTicks = -1;
            automaticWcrunFollowupPending = false;
            clearLowHealthEscape();
            clearWindChargeBumpState();
            windHealDelayTicks = -1;
            windHealEatTicks = 0;
            windHealFoodSlot = -1;
            windHealReturnSlot = -1;
            preGapActiveTicks = 0;
            webGappleRetreatTicks = 0;
            baitRetreatActive = false;
            criticalModeActive = false;
            criticalModeTargetUuid = null;
            stopBotMove(client);
        }
    }

    private void syncActionPriorityTag(Minecraft client) {
        if (!actionPriorityTagActive) return;
        boolean actionStillRunning = pendingManualAction != null
            || manualActionIndex < manualActionCommands.size()
            || manualSpearHoldActive
            || isSpecialActionLocked();
        if (!actionStillRunning) {
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
            actionPriorityTagActive = false;
            actionPriorityTicks = 0;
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

    private class BotSettingsScreen extends Screen {
        private static final int SLOT_SIZE = 18;
        private int panelLeft;
        private int panelTop;
        private final String[] settingKeys = {
            "strafe", "crit", "spacing", "stun", "aggro", "cobweb", "headwebbing", "dodgeweb",
            "jumpreset", "ankles", "jumpcopy", "windcharges", "spear", "pearlaggro"
        };
        private final ItemStack[] icons = {
            new ItemStack(Items.IRON_SWORD), new ItemStack(Items.DIAMOND_AXE), new ItemStack(Items.SHIELD),
            new ItemStack(Items.COBWEB), new ItemStack(Items.ENDER_PEARL), new ItemStack(Items.COBWEB),
            new ItemStack(Items.STRING), new ItemStack(Items.COBWEB), new ItemStack(Items.SLIME_BALL),
            new ItemStack(Items.FEATHER), new ItemStack(Items.IRON_BOOTS), new ItemStack(Items.RABBIT_FOOT),
            new ItemStack(Items.WIND_CHARGE), new ItemStack(Items.TRIDENT), new ItemStack(Items.ENDER_EYE)
        };

        protected BotSettingsScreen() {
            super(Component.literal("BotRinex Settings"));
        }

        @Override
        protected void init() {
            panelLeft = (this.width - 9 * SLOT_SIZE - 20) / 2;
            panelTop = (this.height - 6 * SLOT_SIZE - 54) / 2;
        }

        private String labelForSlot(int slot) {
            if (slot >= 0 && slot < settingKeys.length) {
                String key = settingKeys[slot];
                return key + ": " + (getSettingsSnapshot().getOrDefault(key, false) ? "ON" : "OFF");
            }
            return switch (slot) {
                case 15 -> "Action delay -1";
                case 16 -> "Action delay +1";
                case 17 -> "Toggle random delay";
                case 24 -> "Cobweb conservation: " + (cobwebConservationEnabled ? "ON" : "OFF");
                case 25 -> "Opponent web allowance -1";
                case 26 -> "Opponent web allowance +1";
                default -> "";
            };
        }

        private ItemStack iconForSlot(int slot) {
            if (slot >= 0 && slot < icons.length) return icons[slot];
            return switch (slot) {
                case 15 -> new ItemStack(Items.REDSTONE);
                case 16 -> new ItemStack(Items.GLOWSTONE_DUST);
                case 17 -> new ItemStack(Items.CLOCK);
                case 24 -> new ItemStack(Items.COBWEB);
                case 25 -> new ItemStack(Items.RED_DYE);
                case 26 -> new ItemStack(Items.LIME_DYE);
                default -> ItemStack.EMPTY;
            };
        }

        @Override
        public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
            int panelWidth = 9 * SLOT_SIZE + 20;
            int panelHeight = 6 * SLOT_SIZE + 48;
            guiGraphics.fill(panelLeft, panelTop, panelLeft + panelWidth, panelTop + panelHeight, 0xFF29201A);
            guiGraphics.fill(panelLeft + 3, panelTop + 3, panelLeft + panelWidth - 3, panelTop + panelHeight - 3, 0xFF8B8B8B);
            guiGraphics.drawCenteredString(this.font, "BotRinex Settings", this.width / 2, panelTop + 8, 0xFFFFFF);
            guiGraphics.drawCenteredString(this.font, "Action delay: " + getActionDelayLabel(), this.width / 2, panelTop + 21, 0xFFF0B0);
            guiGraphics.drawCenteredString(this.font, "Cobweb extra allowance: +" + cobwebExtraAllowance, this.width / 2, panelTop + 32, 0xFFFFFF);

            int gridLeft = panelLeft + 10;
            int gridTop = panelTop + 44;
            for (int slot = 0; slot < 36; slot++) {
                int col = slot % 9;
                int row = slot / 9;
                int x = gridLeft + col * SLOT_SIZE;
                int y = gridTop + row * SLOT_SIZE;
                guiGraphics.fill(x, y, x + 17, y + 17, 0xFF373737);
                guiGraphics.fill(x + 1, y + 1, x + 16, y + 16, 0xFF8B8B8B);
                ItemStack icon = iconForSlot(slot);
                if (!icon.isEmpty()) {
                    guiGraphics.renderItem(icon, x + 1, y + 1);
                    if (slot < settingKeys.length && !getSettingsSnapshot().getOrDefault(settingKeys[slot], false)) {
                        guiGraphics.fill(x + 1, y + 1, x + 16, y + 16, 0x77000000);
                    }
                    if (slot == 24 && !cobwebConservationEnabled) guiGraphics.fill(x + 1, y + 1, x + 16, y + 16, 0x77000000);
                }
                if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18) {
                    guiGraphics.drawCenteredString(this.font, labelForSlot(slot), this.width / 2,
                        gridTop + 4 * SLOT_SIZE + 16, 0xFFFF55);
                }
            }
            guiGraphics.drawCenteredString(this.font, "Click an item to toggle or adjust a setting", this.width / 2,
                gridTop + 4 * SLOT_SIZE + 5, 0xFFFFFF);
            super.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            double mouseX = event.x();
            double mouseY = event.y();
            if (event.button() != 0) return super.mouseClicked(event, doubleClick);
            int gridLeft = panelLeft + 10;
            int gridTop = panelTop + 44;
            if (mouseX < gridLeft || mouseX >= gridLeft + 9 * SLOT_SIZE
                || mouseY < gridTop || mouseY >= gridTop + 4 * SLOT_SIZE) {
                return super.mouseClicked(event, doubleClick);
            }
            int col = (int) ((mouseX - gridLeft) / SLOT_SIZE);
            int row = (int) ((mouseY - gridTop) / SLOT_SIZE);
            if (col < 0 || col >= 9 || row < 0 || row >= 4) return super.mouseClicked(event, doubleClick);
            int slot = row * 9 + col;
            Minecraft mc = Minecraft.getInstance();
            if (slot >= 0 && slot < settingKeys.length) {
                String key = settingKeys[slot];
                setSettingByName(key, !getSettingsSnapshot().getOrDefault(key, false), mc);
                return true;
            }
            if (slot == 15 && actionDelayMinTicks > 1) {
                actionDelayMinTicks--;
                actionDelayMaxTicks = Math.max(actionDelayMinTicks, actionDelayMaxTicks - 1);
            } else if (slot == 16 && actionDelayMaxTicks < 20) {
                actionDelayMaxTicks++;
                if (actionDelayMinTicks == actionDelayMaxTicks - 1 && actionDelayMinTicks > 1) actionDelayMinTicks++;
            } else if (slot == 17) {
                if (actionDelayMinTicks == actionDelayMaxTicks) {
                    actionDelayMinTicks = 1;
                    actionDelayMaxTicks = 4;
                } else {
                    actionDelayMaxTicks = actionDelayMinTicks;
                }
            } else if (slot == 24) {
                cobwebConservationEnabled = !cobwebConservationEnabled;
            } else if (slot == 25) {
                cobwebExtraAllowance = Math.max(0, cobwebExtraAllowance - 1);
            } else if (slot == 26) {
                cobwebExtraAllowance = Math.min(20, cobwebExtraAllowance + 1);
            } else {
                return super.mouseClicked(event, doubleClick);
            }
            return true;
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
