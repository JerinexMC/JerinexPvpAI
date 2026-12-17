package com.jerinex.pvpbot.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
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
import net.minecraft.util.Mth;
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
    private static boolean movementFixEnabled = false;
    private static boolean spacingEnabled = false;
    private static boolean stunEnabled = false;
    private boolean criticalsEnabled = false;
    private boolean criticalHasteApplied = false;
    private boolean criticalModeActive = false;
    private boolean criticalModeAwaitingHit = false;
    private boolean criticalModeJumpAfterLanding = false;
    private float criticalModeOpponentHealthBeforeAttack = -1.0F;
    private int criticalModeOpponentHurtTimeBeforeAttack = 0;
    private int criticalModeJumpCooldownTicks = 0;
    private int criticalModeAggroCooldownTicks = 0;
    private int criticalModeAttackTimeoutTicks = 0;
    private int criticalModeWebStopHealth = 6;
    private UUID criticalModeOpponentUuid = null;
    private UUID criticalModeEncounterUuid = null;
    private boolean criticalModeEncounterRollMade = false;
    private boolean criticalModeRandomEncounterSelected = false;
    private static boolean cobwebEnabled = true;
    private static boolean jumpResetEnabled = true;
    private static boolean dodgeWebEnabled = true;
    private static boolean anklesEnabled = true;
    private static boolean jumpCopyEnabled = true;
    private static boolean headWebbingEnabled = true;
    private static boolean windChargesEnabled = true;
    private static boolean spearEnabled = true;
    private static boolean pearlAggroEnabled = true;
    private static boolean maceModeEnabled = true;
    private static int maceModeRoofClearanceBlocks = 7;
    private static boolean cobwebConservationEnabled = true;
    private static int cobwebExtraAllowance = 4;
    private static int actionDelayMinTicks = 1;
    private static int actionDelayMaxTicks = 1;
    // Recorded-input test mode temporarily owns this bot's entire tick.
    private boolean testModeActive = false;
    private int testModeProfile = 0;
    private int testModeTick = 0;
    private int testModePreviousMask = -1;
    private int testModePreviousSprint = -1;
    private int testModeLookRefreshTicks = 0;
    private boolean testModePendingCritAttack = false;
    private int testModeAttackRetryTicks = 0;

    private boolean moleModeEnabled = false;
    private int moleEnvironmentCheckTicks = 0;

    private static final int MAX_CONTROLLED_BOTS = 3;
    // The command-selected name is stable; botName is only the bot whose tick is running.
    private String botName= "Bot";
    private int axeShieldReleaseCooldownTicks= 0;
    private UUID lockedOpponentUuid= null;
    private final Set<UUID> aggressiveOpponents= new HashSet<>();

    // Single movement command arbiter state per tick
    private String activeMoveCommand= null;
    private boolean forwardSpeed7127Active= false;
    private int movementDirectionSwitchCooldownTicks = 0;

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
    private boolean pearlJumpEnabled = true;
    private String pearlTestMode = "";
    private boolean pearlTestSawTargetPearl = false;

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
    private int lowDurabilityWindBumpCooldownTicks = 0;
    private int windChargeBumpStep = 0;
    private int windChargeBumpDelayTicks = 0;
    private int windChargeBumpFoodSlot = -1;
    private int windChargeBumpFoodReturnTicks = 0;
    private Vec3 windChargeBumpAimPoint = null;
    private int boredWindRunCooldownTicks = 0;
    private boolean lungeChaseActive = false;
    private enum CustomHealMode { NONE, NORMAL, BAIT, SHIELD_BAIT, SHIELD_WAIT, WEB_BAIT, GAMBLE, KNOCKBACK, FORCED_GAPPLE }
    private CustomHealMode customHealMode = CustomHealMode.NONE;
    private int customHealTicks = 0;
    private int customHealCooldownTicks = 0;
    private int opponentFoodHoldTicks = 0;
    private int knockbackWebDelayTicks = -1;
    private int pendingWindHealTicks = -1;
    private boolean windBumpIsHeal = false;
    private int windHealCooldownTicks = 0;
    private UUID customHealOpponentUuid = null;
    private boolean customHealStartedUse = false;
    private boolean customHealSecondEatAllowed = false;
    private boolean customHealSecondEatUsed = false;

    private int maceModeTicksRemaining = 0;
    private int maceModeEntryCooldownTicks = 400;
    private int maceModeEmergencyCooldownTicks = 0;
    private int maceModeAttackCooldownTicks = 0;
    private boolean maceModeAttackedThisFall = false;
    private int maceModeLastOpponentHurtTime = 0;
    private boolean maceModeActive = false;
    private boolean maceModeWcrunPending = false;
    private boolean maceModeWasOnGround = false;
    private boolean maceModeAwaitingHit = false;
    private UUID maceModeOpponentUuid = null;

    private int preGapActiveTicks = 0;
    private int preGapCooldownTicks = 0;
    private int webGappleRetreatTicks = 0;
    private int lowHealthEscapeStep = 0;
    private int lowHealthEscapeType = 0;
    private int lowHealthEscapeDelayTicks = 0;
    private int lowHealthEscapeCooldownTicks = 0;
    private int postHitMovementPauseTicks = 0;
    // Mining chase owns movement only when no walkable route to the opponent exists.
    private BlockPos miningChaseTargetBlock = null;
    private UUID miningChaseOpponentUuid = null;
    private int miningChaseRepathTicks = 0;
    private boolean miningChaseActive = false;
    // Experimental W/S tap sequence: release or tap backward for one tick, then resume forward movement.
    private int movementTapStep = 0;
    private int movementTapTicksRemaining = 0;
    private boolean movementTapIsSTap = false;
    private int movementTapCooldownTicks = 0;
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
    private int aggressiveAirComboHits = 0;
    private int lastAggressiveHurtTime = 0;
    private int aggressiveJumpStopTicks = 0;
    private String aggroSideMoveDir= null;
    private String webCombatSideDir= "move left";
    private boolean wasBothWebbed= false;
    private int webOpponentJumpCooldownTicks = 0;
    private int webCombatSideChangeCooldownTicks = 0;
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
    private int nextHitwebThreshold= 6;
    private int pendingHitwebTicks= -1;
    private boolean pendingHitwebBehindDown= false;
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
    private int pendingPunishWebTicks= -1;
    private boolean wasBotTouchingCobweb= false;
    private boolean healWebAttemptedThisJump= false;
    private boolean predictWebAttemptedThisJump= false;
    private boolean pendingCritJumpAfterLanding= false;
    private int pendingCritJumpDelayTicks = -1;
    private boolean pendingCriticalAttack = false;
    private int pendingCriticalAttackTicks = -1;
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
    private int webBaitCooldownTicks = 0;

    // Swing & hit tracking
    private int lastBotSwingTick= -100;
    private boolean wasBotSwinging = false;
    private final Map<UUID, Float> trackedHitHealth = new HashMap<>();
    private final Map<UUID, Integer> trackedHitHurtTime = new HashMap<>();
    private final Map<UUID, Integer> recentAttackerTicks = new HashMap<>();
    private int secondaryThreatHitCooldownTicks = 0;
    private float prevBotHealth= -1.0F;
    private int clientTicks= 0;
    private static final Random RANDOM = new Random();
    private static final List<String> RECENT_ACTION_DIAGNOSTICS = new ArrayList<>();
    private static final Set<String> BOTRINEX_ADMINS = new HashSet<>(Set.of("Jerinex", "CasualUser"));
    private boolean botActionTestRequested = false; // retained for compatibility with the existing heal trigger

    // User-triggered sequences; one queued command is sent per bot tick.
    private final List<String> moleActionCommands = new ArrayList<>();
    private int moleActionIndex = 0;
    private String activeMoleAction = null;
    private boolean moleTagApplied = false;
    private String pendingMoleInventoryAction = null;
    private int moleInventoryLookupTicks = 0;
    private String activeMoleMiningAction = null;
    private BlockPos moleMiningTarget = null;
    private int moleMiningAttemptTicks = 0;
    private int moleMiningRetryTicks = 0;
    private int moleMiningBreakTicks = 0;
    private int moleAutoDecisionCooldownTicks = 0;
    private int moleAutoAimRefreshTicks = 0;

    private final List<String> manualActionCommands = new ArrayList<>();
    private int manualActionIndex = 0;
    private static boolean inventoryFeedbackListenerRegistered = false;
    private static final Pattern INVENTORY_ITEM_PATTERN =
        Pattern.compile("Slot:\\s*(-?\\d+)b,\\s*id:\\s*\"([a-z0-9_.-]+:[a-z0-9_./-]+)\"");
    private String pendingManualAction = null;
    private int manualInventoryLookupTicks = 0;
    private boolean actionPriorityTagActive = false;
    private boolean manualSpearHoldActive = false;
    private int manualSpearHoldTicks = 0;
    private float manualSpearTargetHealth = -1.0F;
    private UUID manualSpearTargetUuid = null;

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
        CombatRecorder.register();
        registerTestModeCommands();
        registerCommands();
        registerAdvancedCommands();
        registerPearlTestCommands();
        registerActionCommands();
        registerManualInventoryFeedbackListener();
        registerDisconnectCleanup();
        registerTickLoop();
    }

    private static boolean isBotRinexAdmin(String name) {
        return name != null && BOTRINEX_ADMINS.stream().anyMatch(admin -> admin.equalsIgnoreCase(name));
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
            for (PvPBotLT4Client controller : new ArrayList<>(CONTROLLERS)) {
                controller.testModeActive = false;
                controller.moleModeEnabled = false;
                controller.moleEnvironmentCheckTicks = 0;
                controller.moleTagApplied = false;
                controller.moleActionCommands.clear();
                controller.moleActionIndex = 0;
                controller.moleBodySpaceBlockedLastTick.clear();
                controller.moleAutoLeverTarget = null;
                controller.moleAutoLeverQueue.clear();
                controller.moleWebEscapeTarget = null;
                controller.moleWebEscapeTicks = 0;
                controller.moleWebEscapeEatTicks = 0;
                controller.activeMoleAction = null;
                controller.resetAllState(client);
            }
            CONTROLLERS.clear();
            CONTROLLERS.add(this);
            this.botName = "Bot";
            selectedController = this;
        });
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
        if (miningChaseActive) sendCommand(client, "player " + botName + " stop");
        miningChaseActive = false;
        miningChaseTargetBlock = null;
        miningChaseOpponentUuid = null;
        miningChaseRepathTicks = 0;
        clearSpearAttackSpeed(client);
        if (manualSpearHoldActive && client != null && client.player != null) {
            sendCommand(client, "player " + botName + " stop");
            sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 4");
        }
        if (actionPriorityTagActive && client != null) {
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
        }
        actionPriorityTagActive = false;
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
        pearlReactionTicks = -1;
        trackedOpponentPearlUuid = null;
        trackedPearlLandingPos = null;
        pearlSequenceStep = 0;
        pearlHotbarSlot = -1;
        botPearlInFlight = false;
        botPearlFlightTicks = 0;
        botPearlJumpedOnLanding = false;
        pearlTestMode = "";
        pearlTestSawTargetPearl = false;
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
        lowDurabilityWindBumpCooldownTicks = 0;
        lungeChaseActive = false;
        preGapActiveTicks = 0;
        preGapCooldownTicks = 0;
        webGappleRetreatTicks = 0;
        lowHealthEscapeStep = 0;
        lowHealthEscapeType = 0;
        lowHealthEscapeDelayTicks = 0;
        lowHealthEscapeCooldownTicks = 0;
        postHitMovementPauseTicks = 0;
        movementTapStep = 0;
        movementTapIsSTap = false;
        movementTapCooldownTicks = 0;
        freshFoodActionCooldownTicks = 0;
        foodTechRepeatTicks = 0;
        customHealMode = CustomHealMode.NONE;
        customHealTicks = 0;
        customHealOpponentUuid = null;
        customHealStartedUse = false;
        knockbackWebDelayTicks = -1;
        pendingWindHealTicks = -1;
        windBumpIsHeal = false;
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
        pendingCritJumpAfterLanding = false;
        pendingCritJumpDelayTicks = -1;
        pendingCriticalAttack = false;
        pendingCriticalAttackTicks = -1;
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
        nextHitwebThreshold = randomRange(3, 10);
        prevOpponentOnGround = true;
        prevBotHealth = -1.0F;
        clientTicks = 0;
        lastBotSwingTick = -100;
        wasBotSwinging = false;
        trackedHitHealth.clear();
        trackedHitHurtTime.clear();
        recentAttackerTicks.clear();
        lastShieldJumpTick = -100;
    }

    private static Map<String, Boolean> getSettingsSnapshot() {
        Map<String, Boolean> map = new LinkedHashMap<>();
        map.put("strafe", strafeEnabled);
        map.put("movementfix", movementFixEnabled);
        map.put("spacing", spacingEnabled);
        map.put("stun", stunEnabled);
        if (selectedController != null) map.put("criticals", selectedController.criticalsEnabled);
        map.put("cobweb", cobwebEnabled);
        map.put("jumpreset", jumpResetEnabled);
        map.put("dodgeweb", dodgeWebEnabled);
        map.put("ankles", anklesEnabled);
        map.put("jumpcopy", jumpCopyEnabled);
        map.put("headwebbing", headWebbingEnabled);
        map.put("windcharges", windChargesEnabled);
        map.put("spear", spearEnabled);
        map.put("pearlaggro", pearlAggroEnabled);
        map.put("macemode", maceModeEnabled);
        map.put("webconservation", cobwebConservationEnabled);
        return map;
    }

    private void setSettingByName(String key, boolean val, Minecraft client) {
        switch (key) {
            case "movementfix" -> {
                movementFixEnabled = val;
                movementDirectionSwitchCooldownTicks = 0;
                if (val && forwardSpeed7127Active) {
                    forwardSpeed7127Active = false;
                    sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set " + String.format(Locale.ROOT, "%.2f", DEFAULT_MOVEMENT_SPEED_BASE));
                }
            }
            case "strafe" -> {
                strafeEnabled = val;
                if (!val) {
                    cancelStrafe(client);
                }
            }
            case "spacing" -> {
                spacingEnabled = val;
                if (!val && spacingRetreatingWithGapple) {
                    spacingRetreatingWithGapple = false;
                    stopBotMove(client);
                }
            }
            case "stun" -> stunEnabled = val;
            case "criticals" -> {
                criticalsEnabled = val;
                if (!val) stopCriticalMode(client);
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
            case "macemode" -> {
                maceModeEnabled = val;
                if (!val && maceModeActive) stopCobwebMaceMode(client);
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
                ClientCommandManager.literal("testbot")
                    .executes(ctx -> {
                        Minecraft mc = Minecraft.getInstance();
                        String sender = mc.player == null ? "" : mc.player.getName().getString();
                        if (!isBotRinexAdmin(sender)) {
                            ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cAdmin only."));
                            return 0;
                        }
                        Player bot = findBotEntity(mc);
                        if (bot == null) {
                            ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cBot entity is not loaded. Check the bot name/controller and make sure it is spawned."));
                            return 0;
                        }
                        Player opponent = findLockedOpponent(mc, bot);
                        int wind = 0, food = 0, webs = 0, spear = 0;
                        ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §e===== BOT DIAGNOSTIC ====="));
                        ctx.getSource().sendFeedback(Component.literal("§7Bot: §f" + bot.getName().getString()
                            + " §7| alive: §f" + bot.isAlive() + " §7| health: §f"
                            + String.format(Locale.ROOT, "%.1f/%.1f", bot.getHealth(), bot.getMaxHealth())
                            + " §7| armor durability left: §f" + getRemainingArmorDurability(bot)));
                        ctx.getSource().sendFeedback(Component.literal("§7Opponent: §f"
                            + (opponent == null ? "NOT DETECTED" : opponent.getName().getString()
                                + " (" + String.format(Locale.ROOT, "%.2f", bot.distanceTo(opponent)) + " blocks)")));
                        ctx.getSource().sendFeedback(Component.literal("§7Main hand: §f"
                            + (bot.getMainHandItem().isEmpty() ? "empty" : bot.getMainHandItem().getHoverName().getString())
                            + " §7| offhand: §f" + (bot.getOffhandItem().isEmpty() ? "empty"
                                : bot.getOffhandItem().getHoverName().getString())));
                        for (int slot = 0; slot < bot.getInventory().getContainerSize(); slot++) {
                            ItemStack stack = bot.getInventory().getItem(slot);
                            if (stack.isEmpty()) continue;
                            if (stack.is(Items.WIND_CHARGE)) wind += stack.getCount();
                            if (stack.has(DataComponents.FOOD)) food += stack.getCount();
                            if (stack.is(Items.COBWEB)) webs += stack.getCount();
                            if (isSpearWithLunge(stack)) spear += stack.getCount();
                            ctx.getSource().sendFeedback(Component.literal("§8Slot " + slot + ": §f"
                                + stack.getHoverName().getString() + " §7x" + stack.getCount()));
                        }
                        ctx.getSource().sendFeedback(Component.literal("§7Inventory mirror totals: §fWind Charges " + wind
                            + " §7| food " + food + " §7| cobwebs " + webs + " §7| lunge spears " + spear));
                        ctx.getSource().sendFeedback(Component.literal("§7Selected slot: §f"
                            + bot.getInventory().getSelectedSlot() + " §7| action priority: §f" + actionPriorityTagActive
                            + " §7| WCRUN step: §f" + windChargeTechStep + " §7| WCBUMP step: §f" + windChargeBumpStep
                            + " §7| pending heal: §f" + pendingWindHealTicks + " §7| heal mode: §f" + customHealMode));
                        ctx.getSource().sendFeedback(Component.literal("§7Recent action commands sent (latest first):"));
                        int traceStart = Math.max(0, RECENT_ACTION_DIAGNOSTICS.size() - 8);
                        if (traceStart == RECENT_ACTION_DIAGNOSTICS.size()) {
                            ctx.getSource().sendFeedback(Component.literal("§8No action commands recorded yet."));
                        } else {
                            for (int i = RECENT_ACTION_DIAGNOSTICS.size() - 1; i >= traceStart; i--) {
                                ctx.getSource().sendFeedback(Component.literal("§8" + RECENT_ACTION_DIAGNOSTICS.get(i)));
                            }
                        }
                        ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §7Read-only scan. Command trace confirms what was sent, not whether HeroBot accepted or completed it."));
                        return 1;
                    })
            );
            dispatcher.register(
                ClientCommandManager.literal("admin")
                    .then(ClientCommandManager.literal("add")
                        .then(ClientCommandManager.argument("playername", StringArgumentType.word())
                            .executes(ctx -> {
                                Minecraft mc = Minecraft.getInstance();
                                String sender = mc.player == null ? "" : mc.player.getName().getString();
                                if (!isBotRinexAdmin(sender)) {
                                    ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cAdmin only."));
                                    return 0;
                                }
                                String added = StringArgumentType.getString(ctx, "playername");
                                BOTRINEX_ADMINS.add(added);
                                ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §aAdded admin: §f" + added));
                                return 1;
                            })
                        )
                    )
            );
            dispatcher.register(
                ClientCommandManager.literal("criticals")
                    .then(ClientCommandManager.literal("player")
                        .then(ClientCommandManager.argument("botname", StringArgumentType.word())
                            .then(ClientCommandManager.literal("true").executes(ctx -> {
                                String name = StringArgumentType.getString(ctx, "botname");
                                PvPBotLT4Client target = findController(name);
                                if (target == null) {
                                    ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cNo managed bot named " + name));
                                    return 0;
                                }
                                target.setSettingByName("criticals", true, Minecraft.getInstance());
                                ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §aCriticals enabled for " + name));
                                return 1;
                            }))
                            .then(ClientCommandManager.literal("false").executes(ctx -> {
                                String name = StringArgumentType.getString(ctx, "botname");
                                PvPBotLT4Client target = findController(name);
                                if (target == null) {
                                    ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cNo managed bot named " + name));
                                    return 0;
                                }
                                target.setSettingByName("criticals", false, Minecraft.getInstance());
                                ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cCriticals disabled for " + name));
                                return 1;
                            }))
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
                    .then(ClientCommandManager.literal("settings")
                        .then(toggleBranch("movementfix", val -> setSettingByName("movementfix", val, Minecraft.getInstance())))
                        .then(toggleBranch("strafe", val -> setSettingByName("strafe", val, Minecraft.getInstance())))
                        .then(toggleBranch("spacing", val -> setSettingByName("spacing", val, Minecraft.getInstance())))
                        .then(toggleBranch("stun", val -> setSettingByName("stun", val, Minecraft.getInstance())))
                        .then(toggleBranch("criticals", val -> {
                            PvPBotLT4Client target = selectedController == null ? this : selectedController;
                            target.setSettingByName("criticals", val, Minecraft.getInstance());
                        }))
                        .then(toggleBranch("cobweb", val -> setSettingByName("cobweb", val, Minecraft.getInstance())))
                        .then(toggleBranch("jumpreset", val -> setSettingByName("jumpreset", val, Minecraft.getInstance())))
                        .then(toggleBranch("dodgeweb", val -> setSettingByName("dodgeweb", val, Minecraft.getInstance())))
                        .then(toggleBranch("ankles", val -> setSettingByName("ankles", val, Minecraft.getInstance())))
                        .then(toggleBranch("jumpcopy", val -> setSettingByName("jumpcopy", val, Minecraft.getInstance())))
                        .then(toggleBranch("headwebbing", val -> setSettingByName("headwebbing", val, Minecraft.getInstance())))
                        .then(toggleBranch("windcharges", val -> setSettingByName("windcharges", val, Minecraft.getInstance())))
                        .then(toggleBranch("spear", val -> setSettingByName("spear", val, Minecraft.getInstance())))
                        .then(toggleBranch("pearlaggro", val -> setSettingByName("pearlaggro", val, Minecraft.getInstance())))
                        .then(toggleBranch("macemode", val -> setSettingByName("macemode", val, Minecraft.getInstance())))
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
        });
    }


    private void registerTestModeCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("testmode")
                .then(ClientCommandManager.literal("bot")
                    .then(ClientCommandManager.argument("botname", StringArgumentType.word())
                        .executes(ctx -> {
                            Minecraft mc = Minecraft.getInstance();
                            String requestedName = StringArgumentType.getString(ctx, "botname");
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
                            Player bot = target.findBotEntity(mc);
                            if (bot == null || !bot.isAlive()) {
                                ctx.getSource().sendFeedback(Component.literal("§8[§bTestMode§8] §cBot " + requestedName + " is not loaded."));
                                return 0;
                            }
                            target.startRecordedTestMode(mc);
                            selectedController = target;
                            ctx.getSource().sendFeedback(Component.literal("§8[§bTestMode§8] §aRecording playback started for §f"
                                + target.botName + "§7. Profile " + (target.testModeProfile + 1) + ". Use /testmode stop "
                                + target.botName + " to return to normal BotRinex."));
                            return 1;
                        })
                    )
                )
                .then(ClientCommandManager.literal("stop")
                    .then(ClientCommandManager.argument("botname", StringArgumentType.word())
                        .executes(ctx -> {
                            String requestedName = StringArgumentType.getString(ctx, "botname");
                            PvPBotLT4Client target = findController(requestedName);
                            if (target == null || !target.testModeActive) {
                                ctx.getSource().sendFeedback(Component.literal("§8[§bTestMode§8] §cNo active test mode for " + requestedName + "."));
                                return 0;
                            }
                            target.stopRecordedTestMode(Minecraft.getInstance());
                            ctx.getSource().sendFeedback(Component.literal("§8[§bTestMode§8] §aStopped for §f" + target.botName
                                + "§7. Normal BotRinex control resumed."));
                            return 1;
                        })
                    )
                )
                .then(ClientCommandManager.literal("status")
                    .then(ClientCommandManager.argument("botname", StringArgumentType.word())
                        .executes(ctx -> {
                            String requestedName = StringArgumentType.getString(ctx, "botname");
                            PvPBotLT4Client target = findController(requestedName);
                            if (target == null || !target.testModeActive) {
                                ctx.getSource().sendFeedback(Component.literal("§8[§bTestMode§8] §7" + requestedName + ": OFF"));
                                return 1;
                            }
                            ctx.getSource().sendFeedback(Component.literal("§8[§bTestMode§8] §a" + target.botName
                                + "§7: ON | recording " + (target.testModeProfile + 1) + " | tick "
                                + (target.testModeTick + 1) + "/" + TestModeProfiles.length(target.testModeProfile)));
                            return 1;
                        })
                    )
                )
            )
        );
    }

    private void startRecordedTestMode(Minecraft client) {
        resetAllState(client);
        sendCommand(client, "player " + botName + " stop");
        testModeActive = true;
        testModeProfile = RANDOM.nextInt(TestModeProfiles.profileCount());
        testModeTick = 0;
        testModePreviousMask = -1;
        testModePreviousSprint = -1;
        testModeLookRefreshTicks = 0;
        testModePendingCritAttack = false;
        testModeAttackRetryTicks = 0;
        activeMoveCommand = null;
    }

    private void stopRecordedTestMode(Minecraft client) {
        testModeActive = false;
        testModeTick = 0;
        testModePreviousMask = -1;
        testModePreviousSprint = -1;
        testModeLookRefreshTicks = 0;
        testModePendingCritAttack = false;
        testModeAttackRetryTicks = 0;
        stopBotMove(client);
        sendCommand(client, "player " + botName + " stop");
        sendCommand(client, "player " + botName + " unsprint");
        resetAllState(client);
    }

    private void tickRecordedTestMode(Minecraft client, Player bot) {
        if (client == null || client.level == null || bot == null || !bot.isAlive()) {
            stopRecordedTestMode(client);
            return;
        }

        if (testModeTick >= TestModeProfiles.length(testModeProfile)) {
            testModeProfile = (testModeProfile + 1) % TestModeProfiles.profileCount();
            testModeTick = 0;
            testModePreviousMask = -1;
            testModePreviousSprint = -1;
        }

        int mask = TestModeProfiles.maskAt(testModeProfile, testModeTick++);
        boolean forward = (mask & 1) != 0;
        boolean back = (mask & 2) != 0;
        boolean left = (mask & 4) != 0;
        boolean right = (mask & 8) != 0;
        boolean jump = (mask & 16) != 0;
        boolean sprintKey = (mask & 32) != 0;
        boolean attack = (mask & 64) != 0;
        boolean actualSprint = (mask & 128) != 0;

        // Keep the recording's camera-relative movement oriented around the current opponent.
        if (testModeLookRefreshTicks-- <= 0) {
            Player target = findTestModeTarget(client, bot);
            if (target != null) sendCommand(client, buildPlayerLookCommand(bot, target.getEyePosition()));
            testModeLookRefreshTicks = 2;
        }

        // HeroBot exposes one directional move command at a time. Preserve lateral strafes
        // whenever a side key is present; otherwise replay forward/backward movement.
        String move = null;
        if (left != right && (left || right)) {
            move = left ? "move left" : "move right";
        } else if (forward != back) {
            move = forward ? "move forward" : "move backward";
        }
        applyMoveCommand(client, move, false);

        if (testModePreviousSprint != (actualSprint ? 1 : 0)) {
            sendCommand(client, "player " + botName + (actualSprint ? " sprint" : " unsprint"));
            testModePreviousSprint = actualSprint ? 1 : 0;
        }

        boolean wasJumping = testModePreviousMask >= 0 && (testModePreviousMask & 16) != 0;
        if (jump && !wasJumping) sendCommand(client, "player " + botName + " jump once");

        boolean wasAttacking = testModePreviousMask >= 0 && (testModePreviousMask & 64) != 0;
        if (attack && !wasAttacking) testModePendingCritAttack = true;

        // The recording's attack press is a request, not permission to swing during ascent
        // or while grounded. Wait for the bot's real descending state before sending it.
        if (testModeAttackRetryTicks > 0) testModeAttackRetryTicks--;
        boolean actuallyFalling = !bot.onGround() && bot.getDeltaMovement().y < -0.01D
            && bot.fallDistance > 0.0F;
        if (testModePendingCritAttack && actuallyFalling && testModeAttackRetryTicks <= 0) {
            Player target = findTestModeTarget(client, bot);
            if (target != null && bot.distanceTo(target) <= 4.25D) {
                sendCommand(client, "player " + botName + " attack once");
                testModePendingCritAttack = false;
                testModeAttackRetryTicks = 2;
            }
        }

        // sprintKey is retained in the source profile as part of the recorded input data;
        // actualSprint is used for the command so the bot follows the observed sprint state.
        if (sprintKey && !actualSprint && bot.onGround()) {
            // A key hold alone does not force sprint if the recording shows sprint was not active.
        }

        testModePreviousMask = mask;
    }

    private Player findTestModeTarget(Minecraft client, Player bot) {
        if (client == null || client.level == null) return null;
        Player local = client.player;
        if (local != null && local != bot && local.isAlive() && !local.isSpectator()) return local;
        Player nearest = null;
        double nearestDistance = 16.0;
        for (Player candidate : client.level.players()) {
            if (candidate == bot || !candidate.isAlive() || candidate.isSpectator()) continue;
            double distance = bot.distanceTo(candidate);
            if (distance < nearestDistance) {
                nearest = candidate;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    private void registerAdvancedCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("botrinex")
                .then(ClientCommandManager.literal("pearljump")
                    .then(ClientCommandManager.literal("true").executes(ctx -> {
                        pearlJumpEnabled = true;
                        ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §aPearl landing jump enabled."));
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("false").executes(ctx -> {
                        pearlJumpEnabled = false;
                        ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §cPearl landing jump disabled."));
                        return 1;
                    }))
                )
            );
        });
    }

    private void registerPearlTestCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("pearltest")
                .then(ClientCommandManager.literal("chasepearl").executes(ctx -> armPearlTest(ctx, "chasepearl")))
                .then(ClientCommandManager.literal("chaseland").executes(ctx -> armPearlTest(ctx, "chaseland")))
                .then(ClientCommandManager.literal("chasedirectionpearl").executes(ctx -> armPearlTest(ctx, "chasedirectionpearl")))
                .then(ClientCommandManager.literal("off").executes(ctx -> {
                    pearlTestMode = "";
                    pearlTestSawTargetPearl = false;
                    pearlReactionTicks = -1;
                    trackedOpponentPearlUuid = null;
                    trackedPearlLandingPos = null;
                    pearlSequenceStep = 0;
                    ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §7Pearl test mode disabled."));
                    return 1;
                }))
            )
        );
    }

    private int armPearlTest(com.mojang.brigadier.context.CommandContext<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> ctx, String mode) {
        pearlTestMode = mode;
        pearlTestSawTargetPearl = false;
        pearlReactionTicks = -1;
        trackedOpponentPearlUuid = null;
        trackedPearlLandingPos = null;
        pearlSequenceStep = 0;
        ctx.getSource().sendFeedback(Component.literal("§8[§bBotRinex§8] §aPearl test armed: §f" + mode
            + "§7. It waits for the required health and target-pearl conditions."));
        return 1;
    }


    private void registerMoleCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
            ClientCommandManager.literal("mole")
                .then(ClientCommandManager.literal("player")
                    .then(ClientCommandManager.argument("botname", StringArgumentType.word())
                        .then(ClientCommandManager.literal("action")
                            .then(ClientCommandManager.argument("action", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    for (String action : List.of("water", "leverplace", "headweb", "placeblock",
                                        "leverleft", "leverright", "leverfeet", "oppleverleft",
                                        "oppleverright", "oppleverfeet", "oppleverback",
                                        "breakblock", "breakweb")) {
                                        builder.suggest(action);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> runMoleAction(ctx.getSource(),
                                    StringArgumentType.getString(ctx, "botname"),
                                    StringArgumentType.getString(ctx, "action")))))))
        ));
    }

    private static int runMoleAction(net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource source,
                                     String requestedBotName, String action) {
        Minecraft client = Minecraft.getInstance();
        PvPBotLT4Client controller = findController(requestedBotName);
        if (controller == null || !controller.botName.equalsIgnoreCase(requestedBotName)) {
            source.sendFeedback(Component.literal("§8[§6Mole§8] §cNo managed bot named " + requestedBotName + "."));
            return 0;
        }
        Player bot = controller.findBotEntity(client);
        if (bot == null || !bot.isAlive()) {
            source.sendFeedback(Component.literal("§8[§6Mole§8] §cBot entity is not loaded."));
            return 0;
        }
        if (!controller.moleModeEnabled) {
            source.sendFeedback(Component.literal("§8[§6Mole§8] §c" + requestedBotName
                + " is not in a tight cave space; Mole actions are unavailable."));
            return 0;
        }
        if (!controller.startMoleAction(client, action)) {
            source.sendFeedback(Component.literal("§8[§6Mole§8] §cCould not queue " + action
                + ". Check the target, required item, and whether another Mole action is running."));
            return 0;
        }
        selectedController = controller;
        source.sendFeedback(Component.literal("§8[§6Mole§8] §aQueued action: §f" + action
            + " §7(bot: " + controller.botName + ")"));
        return 1;
    }

    private boolean isMoleSolid(Minecraft client, BlockPos pos) {
        BlockState state = client.level.getBlockState(pos);
        return !state.isAir() && !state.getCollisionShape(client.level, pos).isEmpty();
    }

    private boolean isMoleCaveBlock(BlockState state) {
        if (state.isAir()) return false;
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (id.equals("dirt") || id.equals("coarse_dirt") || id.equals("rooted_dirt")
            || id.equals("gravel") || id.equals("grass_block") || id.equals("podzol")
            || id.equals("mycelium") || id.equals("sand") || id.equals("red_sand")) return false;
        return isMoleBlockState(state) || id.contains("stone") || id.contains("deepslate") || id.contains("andesite")
            || id.contains("diorite") || id.contains("granite") || id.contains("tuff")
            || id.contains("calcite") || id.contains("ore") || id.contains("copper")
            || id.contains("amethyst") || id.contains("dripstone") || id.contains("basalt")
            || id.contains("blackstone") || id.contains("netherrack") || id.contains("end_stone");
    }

    private boolean isInMoleEnvironment(Minecraft client, Player bot) {
        BlockPos feet = bot.blockPosition();
        BlockPos head = feet.above();
        boolean wallBesideBot = false;
        boolean caveContact = false;
        Direction[] horizontal = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        for (Direction direction : horizontal) {
            BlockPos side = feet.relative(direction);
            if (isMoleSolid(client, side) || isMoleSolid(client, side.above())) wallBesideBot = true;
            if (isMoleCaveBlock(client.level.getBlockState(side))
                || isMoleCaveBlock(client.level.getBlockState(side.above()))) caveContact = true;
        }
        boolean roofAboveBot = isMoleSolid(client, head.above());
        if (isMoleCaveBlock(client.level.getBlockState(head.above()))) caveContact = true;
        if (isMoleCaveBlock(client.level.getBlockState(feet.below()))) caveContact = true;
        // User rule: cave-block contact AND at least one enclosing surface (a side wall OR roof).
        return caveContact && (wallBesideBot || roofAboveBot);
    }

    private void updateMoleEnvironment(Minecraft client, Player bot) {
        if (++moleEnvironmentCheckTicks < 5) return;
        moleEnvironmentCheckTicks = 0;
        Player opponent = findMoleOpponent(client, bot);
        boolean shouldEnable = opponent != null && isInMoleEnvironment(client, opponent);
        if (shouldEnable == moleModeEnabled) return;
        moleModeEnabled = shouldEnable;
        if (client.player != null) {
            client.player.displayClientMessage(Component.literal(
                shouldEnable
                    ? "§8[§6Mole§8] §aMole environment detected."
                    : "§8[§6Mole§8] §7Mole environment no longer detected."), false);
        }
    }

    private boolean startMoleAction(Minecraft client, String action) {
        Player bot = findBotEntity(client);
        if (bot == null || !bot.isAlive() || !moleModeEnabled) return false;
        if (activeMoleAction != null || pendingMoleInventoryAction != null || pendingManualAction != null
            || moleActionIndex < moleActionCommands.size()) return false;

        Player opponent = findMoleOpponent(client, bot);
        boolean needsInventory = List.of("water", "leverplace", "placeblock",
            "leverleft", "leverright", "leverfeet", "headweb",
            "oppleverleft", "oppleverright", "oppleverfeet", "oppleverback").contains(action);
        if (action.equals("breakblock") || action.equals("breakweb")) {
            return beginMoleMining(client, bot, action);
        }
        sendCommand(client, "tag " + botName + " add botrinex_action_priority");
        if (needsInventory) {
            pendingMoleInventoryAction = action;
            moleInventoryLookupTicks = 60;
            sendCommand(client, "data get entity " + botName + " Inventory");
            return true;
        }
        boolean queued = queueMoleAction(action, opponent, -1, new ArrayList<>());
        if (!queued) sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
        return queued;
    }

    private boolean queueMoleAction(String action, Player opponent, int hotbarSlot, List<String> moveCommands) {
        Minecraft client = Minecraft.getInstance();
        Player bot = findBotEntity(client);
        if (bot == null || !bot.isAlive()) return false;
        moleActionCommands.clear();
        moleActionIndex = 0;
        if (moveCommands != null) moleActionCommands.addAll(moveCommands);

        switch (action) {
            case "water" -> {
                if (hotbarSlot < 1) return false;
                BlockPos feet = bot.blockPosition();
                Direction[] directions = {horizontalDirection(bot.getLookAngle()), Direction.UP,
                    moleSideDirection(bot, true), moleSideDirection(bot, false), Direction.DOWN};
                BlockPos target = null;
                for (Direction direction : directions) {
                    BlockPos candidate = feet.relative(direction);
                    if (client.level.getBlockState(candidate).isAir()) {
                        target = candidate;
                        break;
                    }
                }
                if (target == null) return false;
                moleActionCommands.add("player " + botName + " hotbar " + hotbarSlot);
                moleActionCommands.add(buildPlayerLookCommand(bot,
                    new Vec3(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5)));
                moleActionCommands.add("setblock " + target.getX() + " " + target.getY() + " "
                    + target.getZ() + " minecraft:water replace");
                // A null queue entry is one full bot tick of delay.
                moleActionCommands.add(null);
                moleActionCommands.add("setblock " + target.getX() + " " + target.getY() + " "
                    + target.getZ() + " minecraft:air replace");
                moleActionCommands.add("playsound minecraft:item.bucket.empty master @a "
                    + target.getX() + " " + target.getY() + " " + target.getZ() + " 0.8 1.0");
            }
            case "leverplace" -> {
                if (hotbarSlot < 1) return false;
                BlockPos target = bot.blockPosition().relative(horizontalDirection(bot.getLookAngle()));
                if (!client.level.getBlockState(target).isAir()) return false;
                String state = "minecraft:lever[face=floor,facing="
                    + horizontalDirection(bot.getLookAngle()).getName() + ",powered=false]";
                addMoleSetblockSequence(bot, target, state, hotbarSlot,
                    "minecraft:block.wood.place", true, true);
            }
            case "headweb" -> {
                if (hotbarSlot < 1 || opponent == null || !opponent.isAlive()
                    || bot.distanceTo(opponent) > 8.0 || !bot.hasLineOfSight(opponent)) return false;
                BlockPos headPos = opponent.blockPosition().above();
                if (!client.level.getBlockState(headPos).isAir()) return false;
                addMoleSetblockSequence(bot, headPos, "minecraft:cobweb", hotbarSlot,
                    "minecraft:block.wool.place", true, true);
            }
            case "placeblock" -> {
                if (hotbarSlot < 1) return false;
                BlockPos target = bot.blockPosition().relative(horizontalDirection(bot.getLookAngle()));
                if (!client.level.getBlockState(target).isAir()) return false;
                ItemStack stack = bot.getInventory().getItem(hotbarSlot - 1);
                String blockId = stack.isEmpty() ? "minecraft:obsidian"
                    : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                addMoleSetblockSequence(bot, target, blockId, hotbarSlot,
                    "minecraft:block.stone.place", true, true);
            }
            case "leverleft", "leverright", "leverfeet" -> {
                if (hotbarSlot < 1) return false;
                BlockPos target = switch (action) {
                    case "leverleft" -> bot.blockPosition().relative(moleSideDirection(bot, true));
                    case "leverright" -> bot.blockPosition().relative(moleSideDirection(bot, false));
                    default -> bot.blockPosition();
                };
                if (!client.level.getBlockState(target).isAir()) return false;
                Direction facing = horizontalDirection(bot.getLookAngle());
                String state = "minecraft:lever[face=floor,facing=" + facing.getName()
                    + ",powered=false]";
                addMoleSetblockSequence(bot, target, state, hotbarSlot,
                    "minecraft:block.wood.place", true, true);
            }
            case "oppleverleft", "oppleverright", "oppleverfeet", "oppleverback" -> {
                if (hotbarSlot < 1 || opponent == null || !opponent.isAlive()
                    || !bot.hasLineOfSight(opponent)) return false;
                // All directional variants use the opponent's occupied block-space.
                // Their facing distinguishes left, right, and back.
                BlockPos leverPos = opponent.blockPosition();
                Direction facing = switch (action) {
                    case "oppleverleft" -> moleSideDirection(opponent, true);
                    case "oppleverright" -> moleSideDirection(opponent, false);
                    case "oppleverback" -> horizontalDirection(opponent.getLookAngle()).getOpposite();
                    default -> horizontalDirection(opponent.getLookAngle());
                };
                String blockState = "minecraft:lever[face=floor,facing=" + facing.getName()
                    + ",powered=false]";
                if (!client.level.getBlockState(leverPos).isAir()
                    && !client.level.getBlockState(leverPos).canBeReplaced()) return false;
                addMoleSetblockSequence(bot, leverPos, blockState, hotbarSlot,
                    "minecraft:block.wood.place", true, true);
            }
            default -> { return false; }
        }
        activeMoleAction = action;
        return true;
    }

    private Direction moleSideDirection(Player player, boolean left) {
        Vec3 look = player.getLookAngle();
        Vec3 side = new Vec3(look.z, 0.0, -look.x).normalize();
        if (!left) side = side.scale(-1.0);
        return horizontalDirection(side);
    }

    private void addMoleSetblockSequence(Player bot, BlockPos target, String blockStateOrId,
                                         int hotbarSlot, String sound, boolean consumeItem,
                                         boolean attackAfterPlacement) {
        Vec3 aim = new Vec3(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
        moleActionCommands.add("player " + botName + " hotbar " + hotbarSlot);
        moleActionCommands.add(buildPlayerLookCommand(bot, aim));
        moleActionCommands.add("setblock " + target.getX() + " " + target.getY() + " "
            + target.getZ() + " " + blockStateOrId + " replace");
        if (consumeItem) {
            String itemId = blockStateOrId.startsWith("minecraft:lever")
                ? "minecraft:lever" : blockStateOrId;
            moleActionCommands.add("clear " + botName + " " + itemId + " 1");
        }
        moleActionCommands.add("playsound " + sound + " master @a "
            + target.getX() + " " + target.getY() + " " + target.getZ() + " 0.8 1.0");
        if (attackAfterPlacement) moleActionCommands.add("player " + botName + " attack once");
    }

    private Direction horizontalDirection(Vec3 vector) {
        if (Math.abs(vector.x) >= Math.abs(vector.z)) {
            return vector.x >= 0.0 ? Direction.EAST : Direction.WEST;
        }
        return vector.z >= 0.0 ? Direction.SOUTH : Direction.NORTH;
    }

    private void tickMoleAction(Minecraft client, Player bot) {
        if ("breakblock".equals(activeMoleAction) || "breakweb".equals(activeMoleAction)) {
            tickMoleMining(client, bot);
            return;
        }
        if (pendingMoleInventoryAction != null) {
            if (--moleInventoryLookupTicks <= 0) {
                String failed = pendingMoleInventoryAction;
                pendingMoleInventoryAction = null;
                sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
                if (client.player != null) client.player.displayClientMessage(Component.literal(
                    "§8[§6Mole§8] §cInventory lookup timed out for " + botName
                        + ". Check permission for /data get entity."), false);
            }
            return;
        }
        if (bot == null || !bot.isAlive()) {
            moleActionCommands.clear();
            moleActionIndex = 0;
            activeMoleAction = null;
            return;
        }
        if (moleActionIndex < moleActionCommands.size()) {
            String command = moleActionCommands.get(moleActionIndex++);
            if (command != null) sendCommand(client, command);
            return;
        }
        if (activeMoleAction != null) {
            if (client.player != null) {
                client.player.displayClientMessage(Component.literal(
                    "§8[§6Mole§8] §aFinished sending action: §f" + activeMoleAction
                    + " §7(check whether the server accepted it)"), false);
            }
            activeMoleAction = null;
            moleActionCommands.clear();
            moleActionIndex = 0;
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
        }
        if (activeMoleAction == null && pendingMoleInventoryAction == null
            && moleActionIndex >= moleActionCommands.size()) {
            tickMoleCombatAI(client, bot);
        }
    }

    private void tickMoleCombatAI(Minecraft client, Player bot) {
        if (bot == null || !bot.isAlive() || client.level == null) return;
        if (moleAutoDecisionCooldownTicks > 0) {
            moleAutoDecisionCooldownTicks--;
            return;
        }
        Player opponent = findMoleOpponent(client, bot);
        if (opponent == null || !opponent.isAlive()) return;
        // Do not run a generic eye-level aim here. tickMoleMechanics owns aiming
        // and must keep its exact feet/head/block target; a generic aim sent from
        // this fallback was overwriting those target directions on following ticks.
        // Automatic Mole behavior is handled by tickMoleMechanics.
        moleAutoDecisionCooldownTicks = 2;
    }


    // Integrated Mole counter/pressure-plate controller.
    private int moleWebEscapeTicks = 0;
    private int moleWebEscapeEatTicks = 0;
    private BlockPos moleWebEscapeTarget = null;
    private BlockPos moleWaterPulseTarget = null;
    private int moleWaterPulseTicks = 0;
    private int moleAutoLeverDelayTicks = 0;
    private BlockPos moleAutoLeverTarget = null;
    private final List<BlockPos> moleAutoLeverQueue = new ArrayList<>();
    private int molePressureSetupDelayTicks = 0;
    private boolean molePressureSetupPending = false;
    private boolean molePressureMoleBlockStage = false;
    private int molePressureHeadwebDelayTicks = 0;
    private int molePressureJumpDelayTicks = 0;
    private boolean molePressureSneakActive = false;
    private UUID molePressureOpponentUuid = null;
    // Nemo low-ground setup and counter state. Mining is completed only when the
    // client world observes the server changing the target block to air.
    private BlockPos moleNemoMineTarget = null;
    private UUID moleNemoOpponentUuid = null;
    private int moleNemoMineTicks = 0;
    private int moleNemoStage = 0; // 1=mine down, 2=place/verify wool, 3=place/verify plate, 4=counter-mine roof
    private int moleNemoDelayTicks = 0;
    private boolean molePressureCritStarted = false;
    private final Map<BlockPos, Boolean> moleBodySpaceBlockedLastTick = new HashMap<>();

    private boolean tickMoleMechanics(Minecraft client, Player bot) {
        if (client.level == null || bot == null || !bot.isAlive()) return false;
        Player opponent = findMoleOpponent(client, bot);
        if (customHealCooldownTicks > 0) customHealCooldownTicks--;

        // Continue a real Nemo mining action until the world confirms the target
        // block is air. Never replace the target with /setblock air.
        if (moleNemoStage != 0) {
            if (opponent == null || !opponent.isAlive()
                || (moleNemoOpponentUuid != null && !moleNemoOpponentUuid.equals(opponent.getUUID()))) {
                sendCommand(client, "player " + botName + " stop");
                resetMoleNemoState();
                return true;
            }
            if (moleNemoStage == 1 || moleNemoStage == 4) {
                if (moleNemoMineTarget == null) {
                    resetMoleNemoState();
                    return true;
                }
                if (client.level.getBlockState(moleNemoMineTarget).isAir()) {
                    sendCommand(client, "player " + botName + " stop");
                    if (moleNemoStage == 1) {
                        moleNemoStage = 2;
                        moleNemoDelayTicks = randomRange(2, 3);
                    } else {
                        resetMoleNemoState();
                    }
                    return true;
                }
                if (--moleNemoMineTicks <= 0) {
                    sendCommand(client, "player " + botName + " stop");
                    resetMoleNemoState();
                    return true;
                }
                // Refresh the mining input/aim occasionally in case HeroBot drops it.
                if (moleNemoMineTicks % 12 == 0) {
                    sendCommand(client, buildPlayerLookCommand(bot, Vec3.atCenterOf(moleNemoMineTarget)));
                    sendCommand(client, "player " + botName + " attack continuous");
                }
                return true;
            }
            if (moleNemoDelayTicks > 0) {
                moleNemoDelayTicks--;
                return true;
            }
            if (moleNemoStage == 2) {
                // Wait until the bot has actually fallen to the lower Y level.
                if (bot.blockPosition().getY() >= opponent.blockPosition().getY()) {
                    if (moleNemoMineTarget != null && client.level.getBlockState(moleNemoMineTarget).isAir()) {
                        // The hole is open but the bot has not settled yet.
                        moleNemoDelayTicks = 1;
                        return true;
                    }
                    resetMoleNemoState();
                    return true;
                }
                BlockPos woolPos = bot.blockPosition().above();
                if (!client.level.getBlockState(woolPos).is(Blocks.WHITE_WOOL)) {
                    int woolSlot = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
                        && stack.is(Items.WHITE_WOOL), 0);
                    if (woolSlot <= 0) {
                        resetMoleNemoState();
                        return true;
                    }
                    sendCommand(client, "player " + botName + " look up");
                    sendCommand(client, "player " + botName + " hotbar " + woolSlot);
                    sendCommand(client, "setblock " + woolPos.getX() + " " + woolPos.getY() + " "
                        + woolPos.getZ() + " minecraft:white_wool replace");
                    moleNemoStage = 2;
                    moleNemoDelayTicks = 1;
                    return true;
                }
                moleNemoStage = 3;
                moleNemoDelayTicks = 1;
                return true;
            }
            if (moleNemoStage == 3) {
                BlockPos woolPos = bot.blockPosition().above();
                if (!client.level.getBlockState(woolPos).is(Blocks.WHITE_WOOL)) {
                    moleNemoStage = 2;
                    moleNemoDelayTicks = 1;
                    return true;
                }
                BlockPos platePos = opponent.blockPosition();
                if (!isPressurePlateBlock(client.level.getBlockState(platePos))) {
                    int plateSlot = findPressurePlateInventorySlot(bot);
                    if (plateSlot < 0) {
                        resetMoleNemoState();
                        return true;
                    }
                    ItemStack plateStack = bot.getInventory().getItem(plateSlot);
                    String plateId = BuiltInRegistries.ITEM.getKey(plateStack.getItem()).toString();
                    sendCommand(client, buildPlayerLookCommand(bot, Vec3.atCenterOf(platePos)));
                    sendCommand(client, "setblock " + platePos.getX() + " " + platePos.getY() + " "
                        + platePos.getZ() + " " + plateId + " replace");
                    moleNemoDelayTicks = 1;
                    return true;
                }
                resetMoleNemoState();
                return true;
            }
        }

        // A web escape owns the bot until the web is gone or the escape is safely paused.
        // The eating pause is deliberately local to this state: normal combat/utility
        // systems cannot steal the held slot while the bot is eating.
        if (moleWebEscapeEatTicks > 0) {
            moleWebEscapeEatTicks--;
            if (moleWebEscapeEatTicks == 0 && moleWebEscapeTarget != null
                && client.level.getBlockState(moleWebEscapeTarget).is(Blocks.COBWEB)) {
                int sword = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
                    && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_sword"), 0);
                if (sword > 0) {
                    sendCommand(client, "player " + botName + " hotbar " + sword);
                    sendCommand(client, buildPlayerLookCommand(bot, Vec3.atCenterOf(moleWebEscapeTarget)));
                    sendCommand(client, "player " + botName + " attack continuous");
                    moleWebEscapeTicks = 44;
                } else {
                    moleWebEscapeTicks = 0;
                    moleWebEscapeTarget = null;
                }
            }
            return true;
        }

        boolean falling = !bot.onGround() && bot.getDeltaMovement().y < -0.04;
        BlockPos feetCell = BlockPos.containing(bot.getX(), bot.getBoundingBox().minY + 0.08, bot.getZ());
        BlockPos torsoCell = BlockPos.containing(bot.getX(), bot.getBoundingBox().minY + 0.95, bot.getZ());
        BlockPos headCell = BlockPos.containing(bot.getX(), bot.getEyeY() - 0.12, bot.getZ());
        BlockPos feetWeb = feetCell;
        BlockPos headWeb = client.level.getBlockState(headCell).is(Blocks.COBWEB)
            ? headCell : bot.blockPosition().above();
        boolean feetCaught = client.level.getBlockState(feetWeb).is(Blocks.COBWEB);
        boolean headCaught = client.level.getBlockState(headWeb).is(Blocks.COBWEB);

        // Track newly opened body cells. Do not treat every solid block as a web;
        // only an actual transition from occupied to air can trigger a lever.
        BlockPos[] bodyCells = {feetCell, torsoCell, headCell};
        for (BlockPos cell : bodyCells) {
            boolean blockedNow = !client.level.getBlockState(cell).isAir();
            Boolean blockedBefore = moleBodySpaceBlockedLastTick.put(cell.immutable(), blockedNow);
            if (blockedBefore != null && blockedBefore && !blockedNow
                && !moleAutoLeverQueue.contains(cell) && !cell.equals(moleAutoLeverTarget)) {
                moleAutoLeverQueue.add(cell.immutable());
            }
        }

        // Counter a falling head/feet web only when exactly one cobweb intersects
        // the bot's body and every adjacent escape cell is blocked.
        if (falling && (feetCaught || headCaught)) {
            BlockPos web = headCaught ? headWeb : feetWeb;
            AABB body = bot.getBoundingBox().inflate(-0.03, -0.03, -0.03);
            int webCount = 0;
            for (int x = Mth.floor(body.minX); x <= Mth.floor(body.maxX); x++) {
                for (int y = Mth.floor(body.minY); y <= Mth.floor(body.maxY); y++) {
                    for (int z = Mth.floor(body.minZ); z <= Mth.floor(body.maxZ); z++) {
                        if (client.level.getBlockState(new BlockPos(x, y, z)).is(Blocks.COBWEB)) webCount++;
                    }
                }
            }
            boolean noAdjacentAir = true;
            for (Direction direction : Direction.values()) {
                if (client.level.getBlockState(web.relative(direction)).isAir()) {
                    noAdjacentAir = false;
                    break;
                }
            }
            if (webCount == 1 && noAdjacentAir) {
                if (bot.getHealth() <= 6.0F) {
                    sendCommand(client, "player " + botName + " stop");
                    moleWebEscapeTicks = 0;
                    int food = findOrMoveHotbarSlot(bot, this::isMainHandFoodStack, 2);
                    if (food > 0) {
                        sendCommand(client, "player " + botName + " hotbar " + food);
                        sendCommand(client, "player " + botName + " use continuous");
                        moleWebEscapeTarget = web.immutable();
                        moleWebEscapeEatTicks = 32;
                    }
                    return true;
                }
                if (moleWebEscapeTicks <= 0) {
                    moleWebEscapeTarget = web.immutable();
                    int sword = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
                        && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_sword"), 0);
                    if (sword > 0) {
                        sendCommand(client, "player " + botName + " hotbar " + sword);
                        sendCommand(client, buildPlayerLookCommand(bot, Vec3.atCenterOf(web)));
                        sendCommand(client, "player " + botName + " attack continuous");
                        moleWebEscapeTicks = 44;
                    }
                }
                if (moleWebEscapeTicks > 0) {
                    moleWebEscapeTicks--;
                    if (moleWebEscapeTicks <= 0) {
                        sendCommand(client, "player " + botName + " stop");
                        if (client.level.getBlockState(moleWebEscapeTarget).isAir()
                            && !moleAutoLeverQueue.contains(moleWebEscapeTarget)) {
                            moleAutoLeverQueue.add(moleWebEscapeTarget.immutable());
                        }
                        // If the server still reports a cobweb, the next falling tick
                        // starts another full mining window instead of assuming success.
                        moleWebEscapeTarget = null;
                    }
                    return true;
                }
            }
        } else if (moleWebEscapeTicks > 0) {
            sendCommand(client, "player " + botName + " stop");
            moleWebEscapeTicks = 0;
            moleWebEscapeTarget = null;
        }

        // Auto-lever reacts to every newly opened body cell after 2-6 ticks.
        if (moleAutoLeverTarget == null && !moleAutoLeverQueue.isEmpty()) {
            moleAutoLeverTarget = moleAutoLeverQueue.remove(0).immutable();
            moleAutoLeverDelayTicks = randomRange(2, 6);
        }
        if (moleAutoLeverTarget != null) {
            if (moleAutoLeverDelayTicks > 0) {
                moleAutoLeverDelayTicks--;
                return true;
            }
            BlockPos target = moleAutoLeverTarget;
            moleAutoLeverTarget = null;
            if (client.level.getBlockState(target).isAir()) {
                int leverSlot = findOrMoveHotbarSlot(bot, this::isMoleLeverItem, 0);
                String state = getMoleAutoLeverState(client, bot, target);
                if (leverSlot > 0 && state != null) {
                    sendCommand(client, "player " + botName + " hotbar " + leverSlot);
                    sendCommand(client, buildPlayerLookCommand(bot, Vec3.atCenterOf(target)));
                    sendCommand(client, "setblock " + target.getX() + " " + target.getY() + " "
                        + target.getZ() + " " + state + " replace");
                    sendCommand(client, "clear " + botName + " minecraft:lever 1");
                    sendCommand(client, "playsound minecraft:block.wood.place master @a "
                        + target.getX() + " " + target.getY() + " " + target.getZ() + " 0.8 1.0");
                    return true;
                }
            }
        }

        if (opponent == null || !opponent.isAlive()) {
            if (molePressureSneakActive) {
                sendCommand(client, "player " + botName + " unsneak");
                molePressureSneakActive = false;
            }
            return false;
        }

        boolean opponentHeadWebbed = isOpponentHeadWebbed(client.level, opponent);
        BlockPos opponentFeet = opponent.blockPosition();
        boolean opponentOnPlate = isPressurePlateBlock(client.level.getBlockState(opponentFeet));
        boolean opponentUnderPlate = isPressurePlateBlock(client.level.getBlockState(opponentFeet.below()))
            || isPressurePlateBlock(client.level.getBlockState(opponentFeet.above()))
            || isPressurePlateBlock(client.level.getBlockState(opponentFeet.above(2)));
        boolean opponentPressured = opponentOnPlate || opponentUnderPlate;

        // Universal lower-Y rule: sneak only when the opponent is on/under a plate
        // and the bot is strictly below the opponent.
        if (opponentPressured && bot.blockPosition().getY() < opponent.blockPosition().getY()) {
            if (!molePressureSneakActive) {
                sendCommand(client, "player " + botName + " sneak");
                molePressureSneakActive = true;
            }
        } else if (molePressureSneakActive) {
            sendCommand(client, "player " + botName + " unsneak");
            molePressureSneakActive = false;
        }
        if (opponentHeadWebbed || opponentPressured) sendCommand(client, "player " + botName + " unsprint");

        // Nemo offense: headweb first, then real-mine one block down. Once
        // the world confirms the drop, seal the lower pocket with white wool,
        // verify it, and only then place a plate in the opponent's feet cell.
        boolean solidFloorAndCeiling = isMoleSolid(client, opponentFeet.below())
            && isMoleSolid(client, opponentFeet.above(2));
        if (opponentHeadWebbed && solidFloorAndCeiling && !opponentPressured
            && moleNemoStage == 0 && !molePressureSetupPending) {
            moleNemoOpponentUuid = opponent.getUUID();
            if (bot.blockPosition().getY() == opponentFeet.getY()) {
                BlockPos belowBot = bot.blockPosition().below();
                if (!isMoleSolid(client, belowBot)) {
                    resetMoleNemoState();
                    return true;
                }
                int pickaxe = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
                    && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_pickaxe"), 0);
                if (pickaxe <= 0) {
                    resetMoleNemoState();
                    return true;
                }
                moleNemoMineTarget = belowBot.immutable();
                moleNemoMineTicks = 100;
                moleNemoStage = 1;
                sendCommand(client, "player " + botName + " look down");
                sendCommand(client, "player " + botName + " hotbar " + pickaxe);
                sendCommand(client, buildPlayerLookCommand(bot, Vec3.atCenterOf(belowBot)));
                sendCommand(client, "player " + botName + " attack continuous");
                return true;
            }
            if (bot.blockPosition().getY() < opponentFeet.getY()) {
                moleNemoStage = 2;
                moleNemoDelayTicks = 0;
                return true;
            }
        }

        // Counter an opponent's Nemo roof: when the opponent is one block lower
        // and has wool directly above their head, real-mine that wool with a
        // pickaxe. The server world must report air before the counter ends.
        if (moleNemoStage == 0 && bot.blockPosition().getY() > opponentFeet.getY()) {
            BlockPos opponentRoof = opponentFeet.above();
            if (client.level.getBlockState(opponentRoof).is(Blocks.WHITE_WOOL)
                && (opponentHeadWebbed || opponentPressured || bot.distanceTo(opponent) <= 3.5)) {
                int pickaxe = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
                    && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_pickaxe"), 0);
                if (pickaxe > 0) {
                    moleNemoOpponentUuid = opponent.getUUID();
                    moleNemoMineTarget = opponentRoof.immutable();
                    moleNemoMineTicks = 100;
                    moleNemoStage = 4;
                    sendCommand(client, "player " + botName + " hotbar " + pickaxe);
                    sendCommand(client, buildPlayerLookCommand(bot, Vec3.atCenterOf(opponentRoof)));
                    sendCommand(client, "player " + botName + " attack continuous");
                    return true;
                }
            }
        }

        // Auto-pressure-plate loop: keep cobweb in offhand, re-headweb on a 1-4
        // tick interval, then jump once and maintain the attack.
        if (opponentPressured) {
            boolean offhandCobwebAvailable = bot.getOffhandItem().is(Items.COBWEB);
            int cobwebSlot = offhandCobwebAvailable ? -1 : findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.is(Items.COBWEB), 0);
            if (!offhandCobwebAvailable && cobwebSlot > 0) {
                sendCommand(client, "item replace entity " + botName + " weapon.offhand with minecraft:cobweb");
                sendCommand(client, "clear " + botName + " minecraft:cobweb 1");
                offhandCobwebAvailable = true;
            }
            if (molePressureHeadwebDelayTicks > 0) molePressureHeadwebDelayTicks--;
            else {
                BlockPos head = BlockPos.containing(opponent.getX(),
                    Math.max(opponent.getBoundingBox().minY, opponent.getBoundingBox().maxY - 0.20),
                    opponent.getZ());
                if (client.level.getBlockState(head).isAir() && offhandCobwebAvailable) {
                    sendCommand(client, buildPlayerLookCommand(bot, Vec3.atCenterOf(head)));
                    sendCommand(client, "setblock " + head.getX() + " " + head.getY() + " "
                        + head.getZ() + " minecraft:cobweb replace");
                    sendCommand(client, "playsound minecraft:block.wool.place master @a "
                        + head.getX() + " " + head.getY() + " " + head.getZ() + " 0.8 1.0");
                }
                molePressureHeadwebDelayTicks = randomRange(1, 4);
            }
            sendCommand(client, "player " + botName + " unsprint");
            sendCommand(client, buildPlayerLookCommand(bot,
                new Vec3(opponent.getX(), opponent.getBoundingBox().minY + 0.08, opponent.getZ())));
            if (!molePressureCritStarted) {
                sendCommand(client, "player " + botName + " jump once");
                molePressureCritStarted = true;
                molePressureJumpDelayTicks = randomRange(1, 2);
                return true;
            }
            if (molePressureJumpDelayTicks > 0) {
                molePressureJumpDelayTicks--;
                if (molePressureJumpDelayTicks == 0) {
                    sendCommand(client, "player " + botName + " attack continuous");
                }
            }
            return true;
        }
        molePressureCritStarted = false;
        molePressureJumpDelayTicks = 0;

        return false;
    }

    private String getMoleAutoLeverState(Minecraft client, Player bot, BlockPos target) {
        Direction left = moleSideDirection(bot, true);
        Direction right = moleSideDirection(bot, false);
        // Feet-level openings use a floor-mounted lever whenever the floor supports it.
        if (isMoleSolid(client, target.below())) {
            return "minecraft:lever[face=floor,facing="
                + horizontalDirection(bot.getLookAngle()).getName() + ",powered=false]";
        }
        if (isMoleSolid(client, target.relative(left))) {
            return "minecraft:lever[face=wall,facing=" + left.getOpposite().getName() + ",powered=false]";
        }
        if (isMoleSolid(client, target.relative(right))) {
            return "minecraft:lever[face=wall,facing=" + right.getOpposite().getName() + ",powered=false]";
        }
        return null;
    }

    private void resetMoleNemoState() {
        moleNemoMineTarget = null;
        moleNemoOpponentUuid = null;
        moleNemoMineTicks = 0;
        moleNemoStage = 0;
        moleNemoDelayTicks = 0;
    }

    private boolean isMoleBlockState(BlockState state) {
        if (state == null || state.isAir()) return false;
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return path.endsWith("_wool") || path.equals("obsidian") || path.equals("nether_wart_block");
    }

    private boolean isMainHandFoodStack(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.has(DataComponents.FOOD);
    }

    private net.minecraft.world.phys.BlockHitResult getMoleLookedBlock(Minecraft client, Player bot) {
        Vec3 start = bot.getEyePosition();
        Vec3 end = start.add(bot.getLookAngle().scale(6.0));
        net.minecraft.world.phys.HitResult hit = client.level.clip(new net.minecraft.world.level.ClipContext(
            start, end, net.minecraft.world.level.ClipContext.Block.OUTLINE,
            net.minecraft.world.level.ClipContext.Fluid.NONE, bot));
        return hit instanceof net.minecraft.world.phys.BlockHitResult blockHit
            && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK ? blockHit : null;
    }

    private boolean beginMoleMining(Minecraft client, Player bot, String action) {
        if (bot == null || !bot.isAlive()) return false;
        if ("breakblock".equals(action) && isEntityTouchingAnyCobweb(client.level, bot)) return false;
        net.minecraft.world.phys.BlockHitResult hit = getMoleLookedBlock(client, bot);
        if (hit == null) return false;
        BlockPos target = hit.getBlockPos();
        BlockState state = client.level.getBlockState(target);
        if (state.isAir() || ("breakweb".equals(action) && !state.is(Blocks.COBWEB))) return false;
        String wantedSuffix = "breakweb".equals(action) ? "_sword" : "_pickaxe";
        int toolSlot = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
            && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith(wantedSuffix), 0);
        if (toolSlot < 1) return false;
        moleMiningTarget = target.immutable();
        moleMiningAttemptTicks = 0;
        moleMiningRetryTicks = 0;
        // Simulate mining time instead of deleting instantly: harder blocks take longer.
        float hardness = state.getDestroySpeed(client.level, target);
        moleMiningBreakTicks = "breakweb".equals(action) ? 12
            : Math.max(8, Math.min(60, Math.round(Math.max(0.1F, hardness) * 12.0F)));
        activeMoleMiningAction = action;
        activeMoleAction = action;
        sendCommand(client, "tag " + botName + " add botrinex_action_priority");
        sendCommand(client, "player " + botName + " hotbar " + toolSlot);
        sendCommand(client, buildPlayerLookCommand(bot,
            new Vec3(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5)));
        sendCommand(client, "player " + botName + " attack continuous");
        return true;
    }

    private void tickMoleMining(Minecraft client, Player bot) {
        if (bot == null || !bot.isAlive() || moleMiningTarget == null) {
            stopMoleMining(client, true);
            return;
        }
        if ("breakblock".equals(activeMoleMiningAction)
            && isEntityTouchingAnyCobweb(client.level, bot)) {
            stopMoleMining(client, true);
            return;
        }

        BlockState targetState = client.level.getBlockState(moleMiningTarget);
        if (targetState.isAir()
            || ("breakweb".equals(activeMoleMiningAction) && !targetState.is(Blocks.COBWEB))) {
            finishMoleMining(client);
            return;
        }

        // Keep the correct tool selected and attack continuously for the full
        // simulated mining duration, then replace the block with air.
        if (moleMiningRetryTicks > 0) {
            moleMiningRetryTicks--;
            return;
        }
        if (--moleMiningBreakTicks <= 0) {
            finishMoleMining(client);
        }
    }

    private void finishMoleMining(Minecraft client) {
        if (moleMiningTarget == null) return;
        sendCommand(client, "player " + botName + " stop");
        sendCommand(client, "setblock " + moleMiningTarget.getX() + " " + moleMiningTarget.getY()
            + " " + moleMiningTarget.getZ() + " minecraft:air replace");
        sendCommand(client, "playsound " + ("breakweb".equals(activeMoleMiningAction)
            ? "minecraft:block.cobweb.break" : "minecraft:block.stone.break")
            + " master @a " + moleMiningTarget.getX() + " " + moleMiningTarget.getY()
            + " " + moleMiningTarget.getZ() + " 0.8 1.0");
        sendCommand(client, "player " + botName + " attack once");
        stopMoleMining(client, true);
    }

    private void stopMoleMining(Minecraft client, boolean clearAction) {
        sendCommand(client, "player " + botName + " stop");
        moleMiningTarget = null;
        moleMiningAttemptTicks = 0;
        moleMiningRetryTicks = 0;
        moleMiningBreakTicks = 0;
        activeMoleMiningAction = null;
        if (clearAction) {
            activeMoleAction = null;
            moleActionCommands.clear();
            moleActionIndex = 0;
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
        }
    }

    private Player findMoleOpponent(Minecraft client, Player bot) {
        Player locked = findLockedOpponent(client, bot);
        if (locked != null && locked.isAlive()) return locked;
        Player nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (Player candidate : client.level.players()) {
            if (!isEligibleCombatOpponent(candidate, bot)) continue;
            double distance = bot.distanceTo(candidate);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    private boolean isMoleLeverItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals("lever");
    }

    private boolean isMoleLeverOrButton(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.equals("lever") || path.endsWith("_button");
    }

    private int findMoleBlockSlot(Player bot) {
        // Mole blocks are specifically white wool; prefer it over every fallback block.
        int slot = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
            && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals("white_wool"), 0);
        if (slot > 0) return slot;
        slot = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
            && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals("obsidian"), 0);
        if (slot > 0) return slot;
        slot = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
            && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_wool"), 0);
        if (slot > 0) return slot;
        return findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
            && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals("nether_wart_block"), 0);
    }

    private Vec3 moleSideAim(Player player, boolean left, double distance) {
        Vec3 look = player.getLookAngle();
        Vec3 side = new Vec3(look.z, 0.0, -look.x).normalize();
        if (!left) side = side.scale(-1.0);
        return player.position().add(side.scale(distance)).add(0.0, 0.65, 0.0);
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
                                selectedController = target;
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
                if ((controller.pendingManualAction == null && controller.pendingMoleInventoryAction == null)
                    || !output.toLowerCase(Locale.ROOT).contains(controller.botName.toLowerCase(Locale.ROOT))) continue;
                if (controller.pendingManualAction != null) {
                    controller.handleManualInventoryResponse(Minecraft.getInstance(), output);
                } else {
                    controller.handleMoleInventoryResponse(Minecraft.getInstance(), output);
                }
            }
        });
    }

    private void handleManualInventoryResponse(Minecraft client, String output) {
        String action = pendingManualAction;
        pendingManualAction = null;
        manualInventoryLookupTicks = 0;
        String wantedPath = switch (action) {
            case "wcbump", "wcrun" -> "wind_charge";
            case "slunge" -> "spear";
            case "shold" -> "trident";
            case "paway", "pearl" -> "ender_pearl";
            default -> null;
        };
        Map<Integer, String> inventory = parseServerInventory(output);
        int sourceSlot = findServerInventorySlot(inventory,
            itemId -> wantedPath != null && itemId.substring(itemId.indexOf(':') + 1).contains(wantedPath));
        List<String> moveCommands = new ArrayList<>();
        int preferred = switch (action) {
            case "wcbump", "wcrun" -> 1;
            case "slunge", "shold" -> 2;
            case "paway", "pearl" -> 5;
            default -> 0;
        };
        int hotbarSlot = moveServerInventoryItemToHotbar(sourceSlot, inventory, preferred, moveCommands);
        Player bot = findBotEntity(client);
        if (hotbarSlot < 1 || bot == null || !bot.isAlive()) {
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
            actionPriorityTagActive = false;
            if (client.player != null) client.player.displayClientMessage(Component.literal(
                "§8[§bBotRinex§8] §cCouldn't find " + (wantedPath == null ? "the required item" : wantedPath)
                    + " in " + botName + "'s server inventory (slots 0-35), or there is no safe hotbar space."), false);
            return;
        }

        Player opponent = findLockedOpponent(client, bot);
        if (!queueManualAction(client, bot, opponent, action, hotbarSlot)) {
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
            actionPriorityTagActive = false;
            if (client.player != null) client.player.displayClientMessage(Component.literal(
                "§8[§bBotRinex§8] §cAction cancelled: required target is unavailable."), false);
            return;
        }
        if (!moveCommands.isEmpty()) manualActionCommands.addAll(0, moveCommands);
        if (client.player != null) client.player.displayClientMessage(Component.literal(
            "§8[§bBotRinex§8] §aFound " + wantedPath + " in inventory slot " + sourceSlot
                + "; preparing hotbar slot " + hotbarSlot + "."), false);
    }

    private Map<Integer, String> parseServerInventory(String output) {
        Map<Integer, String> inventory = new LinkedHashMap<>();
        Matcher matcher = INVENTORY_ITEM_PATTERN.matcher(output);
        while (matcher.find()) {
            try {
                int slot = Integer.parseInt(matcher.group(1));
                if (slot >= 0 && slot <= 35) inventory.put(slot, matcher.group(2));
            } catch (NumberFormatException ignored) {
            }
        }
        return inventory;
    }

    private int findServerInventorySlot(Map<Integer, String> inventory,
            java.util.function.Predicate<String> matcher) {
        if (inventory == null || matcher == null) return -1;
        for (Map.Entry<Integer, String> entry : inventory.entrySet()) {
            if (matcher.test(entry.getValue())) return entry.getKey();
        }
        return -1;
    }

    private int moveServerInventoryItemToHotbar(int sourceSlot, Map<Integer, String> inventory,
            int preferredHotbarIndex, List<String> commands) {
        if (sourceSlot < 0 || sourceSlot > 35 || inventory == null || commands == null) return -1;
        if (sourceSlot < 9) return sourceSlot + 1;

        int destination = -1;
        if (preferredHotbarIndex >= 0 && preferredHotbarIndex < 9
            && !inventory.containsKey(preferredHotbarIndex)) {
            destination = preferredHotbarIndex;
        } else {
            for (int i = 0; i < 9; i++) {
                if (!inventory.containsKey(i)) {
                    destination = i;
                    break;
                }
            }
        }

        if (destination >= 0) {
            commands.add("item replace entity " + botName + " container." + destination
                + " from entity " + botName + " container." + sourceSlot);
            commands.add("item replace entity " + botName + " container." + sourceSlot + " with air");
            return destination + 1;
        }

        // If every hotbar slot is occupied, swap through a genuinely empty storage slot.
        int temporary = -1;
        for (int i = 9; i < 36; i++) {
            if (!inventory.containsKey(i)) {
                temporary = i;
                break;
            }
        }
        if (temporary < 0) return -1;
        int target = preferredHotbarIndex >= 0 && preferredHotbarIndex < 9 ? preferredHotbarIndex : 0;
        commands.add("item replace entity " + botName + " container." + temporary
            + " from entity " + botName + " container." + target);
        commands.add("item replace entity " + botName + " container." + target
            + " from entity " + botName + " container." + sourceSlot);
        commands.add("item replace entity " + botName + " container." + sourceSlot
            + " from entity " + botName + " container." + temporary);
        commands.add("item replace entity " + botName + " container." + temporary + " with air");
        return target + 1;
    }

    private void handleMoleInventoryResponse(Minecraft client, String output) {
        String action = pendingMoleInventoryAction;
        pendingMoleInventoryAction = null;
        moleInventoryLookupTicks = 0;
        Map<Integer, String> inventory = parseServerInventory(output);
        int sourceSlot = -1;
        if ("placeblock".equals(action)) {
            sourceSlot = findServerInventorySlot(inventory, id -> id.endsWith(":obsidian"));
            if (sourceSlot < 0) sourceSlot = findServerInventorySlot(inventory, id -> id.endsWith("_wool"));
            if (sourceSlot < 0) sourceSlot = findServerInventorySlot(inventory, id -> id.endsWith(":nether_wart_block"));
        } else {
            java.util.function.Predicate<String> matcher = switch (action) {
                case "water" -> id -> id.endsWith(":water_bucket");
                case "headweb" -> id -> id.endsWith(":cobweb");
                case "leverplace", "leverleft", "leverright", "leverfeet",
                     "oppleverleft", "oppleverright", "oppleverfeet", "oppleverback"
                    -> id -> id.endsWith(":lever") || id.endsWith("_button");
                default -> id -> false;
            };
            sourceSlot = findServerInventorySlot(inventory, matcher);
        }
        List<String> moveCommands = new ArrayList<>();
        int preferred = "placeblock".equals(action) ? 0 : 0;
        int hotbarSlot = moveServerInventoryItemToHotbar(sourceSlot, inventory, preferred, moveCommands);
        Player bot = findBotEntity(client);
        if (hotbarSlot < 1 || bot == null || !bot.isAlive()) {
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
            if (client.player != null) client.player.displayClientMessage(Component.literal(
                "§8[§6Mole§8] §cCouldn't find the required item in " + botName
                    + "'s server inventory (slots 0-35), or there is no safe hotbar space."), false);
            return;
        }
        Player opponent = findMoleOpponent(client, bot);
        if (!queueMoleAction(action, opponent, hotbarSlot, moveCommands)) {
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
            if (client.player != null) client.player.displayClientMessage(Component.literal(
                "§8[§6Mole§8] §cAction cancelled: target or placement position is unavailable."), false);
        }
    }

    private boolean startManualAction(Minecraft client, String action) {
        Player bot = findBotEntity(client);
        if (bot == null || !bot.isAlive()) return false;
        if (pendingManualAction != null || pendingMoleInventoryAction != null
            || manualActionIndex < manualActionCommands.size() || manualSpearHoldActive) return false;
        if (!List.of("wcbump", "wcrun", "slunge", "shold", "paway", "pearl").contains(action)) return false;
        if (action.equals("wcbump")) {
            Player opponent = findLockedOpponent(client, bot);
            if (opponent == null || !opponent.isAlive()) return false;
        }
        pendingManualAction = action;
        manualInventoryLookupTicks = 60;
        requestActionPriority(client);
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
                if (opponent == null || !opponent.isAlive()) return false;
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
        // Carpet's numeric look syntax is yaw first, pitch second.
        return "player " + botName + " look "
            + String.format(Locale.ROOT, "%.2f %.2f", yaw, pitch);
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
                sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
                actionPriorityTagActive = false;
                if (client.player != null) client.player.displayClientMessage(Component.literal(
                    "§8[§bBotRinex§8] §cInventory lookup timed out for " + botName
                        + ". Check permission for /data get entity."), false);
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
            if (testModeActive) {
                tickRecordedTestMode(client, bot);
                return;
            }
            updateMoleEnvironment(client, bot);
            clientTicks++;
            if (movementDirectionSwitchCooldownTicks > 0) movementDirectionSwitchCooldownTicks--;
            if (movementTapCooldownTicks > 0) movementTapCooldownTicks--;
            if (bot.swinging && !wasBotSwinging) lastBotSwingTick = clientTicks;
            wasBotSwinging = bot.swinging;
            trackIncomingAttackers(client, bot);

            if (spacingCooldownRemaining > 0) spacingCooldownRemaining--;
            if (cobwebCooldownTicks > 0) cobwebCooldownTicks--;
            if (closeCobwebCooldownTicks > 0) closeCobwebCooldownTicks--;
            if (webCounterCooldownRemaining > 0) webCounterCooldownRemaining--;
            if (headWebbingCooldownRemaining > 0) headWebbingCooldownRemaining--;
            if (pressurePlateTrapCooldown > 0) pressurePlateTrapCooldown--;
            if (maceModeEntryCooldownTicks > 0) maceModeEntryCooldownTicks--;
            if (maceModeEmergencyCooldownTicks > 0) maceModeEmergencyCooldownTicks--;
            if (maceModeAttackCooldownTicks > 0) maceModeAttackCooldownTicks--;
            if (webOpponentJumpCooldownTicks > 0) webOpponentJumpCooldownTicks--;
            if (webCombatSideChangeCooldownTicks > 0) webCombatSideChangeCooldownTicks--;
            if (windChargeTechCooldownRemaining > 0) windChargeTechCooldownRemaining--;
            if (spearTechCooldownRemaining > 0) spearTechCooldownRemaining--;
            if (freshFoodWindCooldownTicks > 0) freshFoodWindCooldownTicks--;
            if (freshFoodSpearCooldownTicks > 0) freshFoodSpearCooldownTicks--;
            if (windChargeBumpCooldownTicks > 0) windChargeBumpCooldownTicks--;
            if (lungeChaseTriggerCooldownTicks > 0) lungeChaseTriggerCooldownTicks--;
            if (windChargeBumpHitCooldownTicks > 0) windChargeBumpHitCooldownTicks--;
            if (lowDurabilityWindBumpCooldownTicks > 0) lowDurabilityWindBumpCooldownTicks--;
            if (boredWindRunCooldownTicks > 0) boredWindRunCooldownTicks--;
            if (preGapCooldownTicks > 0) preGapCooldownTicks--;
            if (lowHealthEscapeCooldownTicks > 0) lowHealthEscapeCooldownTicks--;
            if (postHitMovementPauseTicks > 0) postHitMovementPauseTicks--;
            if (freshFoodActionCooldownTicks > 0) freshFoodActionCooldownTicks--;
            if (foodTechRepeatTicks > 0) foodTechRepeatTicks--;
            if (maceMirrorTechCooldownTicks > 0) maceMirrorTechCooldownTicks--;
            if (healthLeadChaseCooldownTicks > 0) healthLeadChaseCooldownTicks--;
            if (pearlAggroCooldownTicks > 0) pearlAggroCooldownTicks--;
            if (offensiveWindChargeCooldownTicks > 0) offensiveWindChargeCooldownTicks--;
            if (emergencyWindChargeCooldownTicks > 0) emergencyWindChargeCooldownTicks--;
            if (helmetAxeCooldownTicks > 0) helmetAxeCooldownTicks--;
            if (aggroCooldownTicks > 0) aggroCooldownTicks--;
            if (aggroJumpCooldownTicks > 0) aggroJumpCooldownTicks--;
            if (criticalModeJumpCooldownTicks > 0) criticalModeJumpCooldownTicks--;
            if (criticalModeAttackTimeoutTicks > 0) {
                criticalModeAttackTimeoutTicks--;
                if (criticalModeAttackTimeoutTicks == 0) criticalModeAwaitingHit = false;
            }
            if (criticalModeAggroCooldownTicks > 0) criticalModeAggroCooldownTicks--;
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
            if (webBaitCooldownTicks > 0) webBaitCooldownTicks--;
            if (blockClimbCooldownTicks > 0) blockClimbCooldownTicks--;
            if (secondaryThreatHitCooldownTicks > 0) secondaryThreatHitCooldownTicks--;

            tickTimedCobwebs(client);

            if (bot == null || !bot.isAlive()) {
                if (criticalHasteApplied) {
                    sendCommand(client, "effect clear " + botName + " minecraft:haste");
                    criticalHasteApplied = false;
                }
                return;
            }

            // Haste X is applied only during the actual falling phase and removed as soon
            // as the bot lands, starts rising, or enters water. It is not a permanent buff.
            boolean fallingForCritical = !bot.onGround() && bot.getDeltaMovement().y < -0.01
                && bot.fallDistance > 0.0F && !bot.isInWater() && !bot.isPassenger();
            if (fallingForCritical && !criticalHasteApplied) {
                sendCommand(client, "effect give " + botName + " minecraft:haste 30 9 true");
                criticalHasteApplied = true;
            } else if (!fallingForCritical && criticalHasteApplied) {
                sendCommand(client, "effect clear " + botName + " minecraft:haste");
                criticalHasteApplied = false;
            }

            // Enforce sprint state from the bot's actual movement phase: grounded = sprint,
            // descending = unsprint so every falling attack can qualify as a critical.
            if (bot.onGround()) {
                sendCommand(client, "player " + botName + " sprint");
            } else if (bot.getDeltaMovement().y < -0.01) {
                sendCommand(client, "player " + botName + " unsprint");
            }

            // A queued crit jump cannot interrupt a special item/escape sequence.
            if (!isSpecialActionLocked()) tickCriticalMode(client, bot, findLockedOpponent(client, bot));

            boolean botTouchingCobweb = isEntityTouchingAnyCobweb(client.level, bot);
            Player opponent = findLockedOpponent(client, bot);
            if (getRecentAttackers(client, bot).size() >= 2) {
                // In a 2v1, keep pressure on the weakest-armored attacker instead of strafing around.
                strafeTicksRemaining = 0; strafeSideDir = null;
                windChargeStrafeTicks = 0; windChargeStrafeDir = null;
                randomWasdTicksRemaining = 0; randomWasdDir = null;
                anklesTicksRemaining = 0; anklesMoveDir = null;
            }

            // The server may start a normal heal using authoritative hunger before this client tick.
            // Detect the server-selected food so BotRinex also suppresses weapon swaps and backs away.
            boolean serverStartedNormalHeal = opponent != null && opponent.isAlive()
                && bot.getHealth() <= bot.getMaxHealth() * 0.25F
                && opponent.getHealth() > bot.getHealth();
            boolean serverStartedUniversalHeal = opponent != null && opponent.isAlive()
                && bot.getHealth() <= 9.0F && opponent.getHealth() > bot.getHealth()
                && bot.distanceTo(opponent) >= 5.0 && bot.distanceTo(opponent) <= 15.0
                && !(bot.distanceTo(opponent) <= 8.0
                    && isEntityTouchingAnyCobweb(client.level, opponent));
            if (customHealMode == CustomHealMode.NONE && isMainHandFood(bot)
                && (serverStartedNormalHeal || serverStartedUniversalHeal)) {
                customHealMode = CustomHealMode.NORMAL;
                customHealOpponentUuid = opponent.getUUID();
                customHealTicks = 32;
                customHealStartedUse = true;
                customHealSecondEatAllowed = serverStartedNormalHeal && bot.distanceTo(opponent) >= 5.0;
                customHealSecondEatUsed = false;
                requestActionPriority(client);
                if (serverStartedNormalHeal) sendCommand(client, "player " + botName + " move backward");
            }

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

            // Give a newly eligible heal priority over queued combat actions. The old order
            // returned from tickManualAction first, starving healing whenever an action queue
            // was active; it also made food selection/equip never happen in those moments.
            if (customHealCooldownTicks > 0) customHealCooldownTicks--;
            if (windHealCooldownTicks > 0) windHealCooldownTicks--;
            if (opponent != null && opponent.isAlive() && isHoldingFood(opponent)) {
                opponentFoodHoldTicks = Math.min(200, opponentFoodHoldTicks + 1);
            } else {
                opponentFoodHoldTicks = 0;
            }
            boolean healingSequenceAlreadyActive = customHealMode != CustomHealMode.NONE
                || pendingWindHealTicks >= 0 || knockbackWebDelayTicks > 0;
            if (!healingSequenceAlreadyActive
                && tickCustomHealing(client, bot, opponent, botTouchingCobweb)) return;

            boolean manualActionRunning = tickManualAction(client, bot, opponent);
            syncActionPriorityTag(client);
            if (manualActionRunning) return;

            if (healingSequenceAlreadyActive
                && tickCustomHealing(client, bot, opponent, botTouchingCobweb)) return;

            if (tickCobwebMaceMode(client, bot, opponent)) return;

            // A running special sequence owns the bot for this entire tick. Only advance
            // that sequence; do not run any automatic combat utility/equipment behavior.
            if (actionPriorityTagActive || isSpecialActionLocked()) {
                tickLowHealthEscape(client, bot);
                tickWindChargeBump(client, bot);
                tickPreGap(client, bot);
                tickWindChargeAndSpearTechs(client, bot, botTouchingCobweb);
                tickPostWindChargeSpear(client, bot, botTouchingCobweb);
                if (pearlAggroEnabled) handlePearlAggro(client, bot, opponent);
                syncActionPriorityTag(client);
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
                if (!criticalModeActive) {
                    tickShieldPunish(client, bot, opponent, botTookDamage);
                    tickShieldBreakStun(client, bot, opponent);
                }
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
            if (opponent != null && opponent.isAlive()) {
                tryHeadwebPressurePlateTrap(client, bot, opponent);
                tickPressurePlateAimAndSneak(client, bot, opponent);
            }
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
                && headWebbingCooldownRemaining <= 0 && cobwebCooldownTicks <= 0
                && opponent != null && opponent.isAlive() && bot.distanceTo(opponent) <= 4.0
                && !isHoldingFood(bot) && getEffectiveCobwebCount(bot) > 0
                && RANDOM.nextFloat() < 0.35F) {
                tryHeadWebbing(client, bot, opponent);
            }

            if (opponent != null && opponent.isAlive()
                && closeCobwebCooldownTicks <= 0 && getEffectiveCobwebCount(bot) > 0) {
                double dist = bot.distanceTo(opponent);
                if (opponent.getHealth() <= 10.0F && dist >= 1.5 && dist <= 4.5) {
                    closeCobwebCooldownTicks = 20;
                    if (RANDOM.nextFloat() < 0.85F) tryPlaceLowHpInsideCobweb(client, bot, opponent);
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

            // The old Aggressive mode is removed; Criticals owns its own timed aggro bursts.
            if (aggroActiveTicks > 0 || aggroSideMoveDir != null) stopAggroMovement(client);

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
                    sendCommand(client, "player " + botName + " stop");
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

            // In a 2v1, occasionally tag the other attacker for knockback while keeping
            // the weakest-armored attacker as the main target.
            tickSecondaryThreatKnockback(client, bot, opponent);

            // Single movement arbiter for this tick (no overlapping move / stop fights)
            arbitrateMovementForTick(client, bot, opponent, oppTouchingCobweb);
    }


    /**
     * The original LT4 controller uses static fields. Snapshotting its mutable controller fields around
     * each bot's tick gives every fake player an isolated state while keeping the existing combat routines.
     * Global feature toggles and exception/configuration data remain shared.
     */


    private void tickSecondaryThreatKnockback(Minecraft client, Player bot, Player mainTarget) {
        if (secondaryThreatHitCooldownTicks > 0 || mainTarget == null || !mainTarget.isAlive()
            || actionPriorityTagActive || isSpecialActionLocked() || pendingManualAction != null
            || manualActionIndex < manualActionCommands.size() || isHoldingFood(bot)) return;
        List<Player> attackers = getRecentAttackers(client, bot);
        if (attackers.size() < 2) return;
        Player secondary = null;
        double nearest = Double.MAX_VALUE;
        for (Player attacker : attackers) {
            if (attacker.getUUID().equals(mainTarget.getUUID()) || !bot.hasLineOfSight(attacker)) continue;
            double distance = bot.distanceToSqr(attacker);
            if (distance <= 3.6 * 3.6 && distance < nearest) { secondary = attacker; nearest = distance; }
        }
        if (secondary == null) return;
        float[] rotation = computeLookYawPitch(bot.getEyePosition(1.0F), secondary.getEyePosition(0.65F));
        sendCommand(client, "execute as " + botName + " at " + botName + " run rotate @s "
            + String.format(Locale.ROOT, "%.1f %.1f", rotation[0], rotation[1]));
        sendCommand(client, "player " + botName + " attack once");
        secondaryThreatHitCooldownTicks = 10;
    }
    private boolean tickMiningChase(Minecraft client, Player bot, Player opponent) {
        if (client.level == null || bot == null || !bot.isAlive() || opponent == null
            || !opponent.isAlive() || bot.distanceTo(opponent) <= 3.6
            || isEntityTouchingAnyCobweb(client.level, bot)
            || isEntityTouchingAnyCobweb(client.level, opponent)) {
            if (miningChaseActive) {
                sendCommand(client, "player " + botName + " stop");
                miningChaseActive = false;
                miningChaseTargetBlock = null;
                miningChaseOpponentUuid = null;
            }
            return false;
        }

        if (opponent.getUUID() != null && !opponent.getUUID().equals(miningChaseOpponentUuid)) {
            if (miningChaseActive) sendCommand(client, "player " + botName + " stop");
            miningChaseActive = false;
            miningChaseTargetBlock = null;
            miningChaseOpponentUuid = opponent.getUUID();
            miningChaseRepathTicks = 0;
        }

        // If the opponent is directly visible, ordinary BotRinex pursuit should own
        // movement. Do not rotate toward arbitrary path nodes on open ground.
        if (bot.hasLineOfSight(opponent)) {
            if (miningChaseActive) sendCommand(client, "player " + botName + " stop");
            miningChaseActive = false;
            miningChaseTargetBlock = null;
            miningChaseRepathTicks = 0;
            return false;
        }

        if (miningChaseTargetBlock != null) {
            // Recheck for a newly opened entrance before continuing to break this block.
            List<BlockPos> newlyOpenRoute = MiningChasePathfinder.findRoute(
                client.level, bot.blockPosition(), opponent.blockPosition(), false, 12, 5);
            if (newlyOpenRoute != null && newlyOpenRoute.size() > 1) {
                sendCommand(client, "player " + botName + " stop");
                miningChaseTargetBlock = null;
                miningChaseActive = false;
                miningChaseRepathTicks = 0;
            } else if (client.level.getBlockState(miningChaseTargetBlock).isAir()) {
                sendCommand(client, "player " + botName + " stop");
                miningChaseTargetBlock = null;
                miningChaseRepathTicks = 0;
            } else {
                if (--miningChaseRepathTicks <= 0) {
                    sendCommand(client, "player " + botName + " stop");
                    sendCommand(client, buildPlayerLookCommand(bot, Vec3.atCenterOf(miningChaseTargetBlock)));
                    sendCommand(client, "player " + botName + " attack continuous");
                    miningChaseRepathTicks = 8;
                }
                miningChaseActive = true;
                return true;
            }
        }

        BlockPos start = bot.blockPosition();
        BlockPos goal = opponent.blockPosition();
        List<BlockPos> walkingRoute = MiningChasePathfinder.findRoute(client.level, start, goal, false, 12, 5);
        if (walkingRoute != null && walkingRoute.size() > 1) {
            BlockPos next = walkingRoute.get(1);
            Vec3 aim = new Vec3(next.getX() + 0.5, next.getY() + 0.1, next.getZ() + 0.5);
            float[] rotation = computeLookYawPitch(bot.getEyePosition(1.0F), aim);
            sendCommand(client, "execute as " + botName + " at " + botName + " run rotate @s "
                + String.format(Locale.ROOT, "%.1f %.1f", rotation[0], rotation[1]));
            if (next.getY() > start.getY() && bot.onGround()) sendCommand(client, "player " + botName + " jump once");
            applyMoveCommand(client, "move forward", false);
            miningChaseActive = true;
            return true;
        }

        // No walkable entrance exists in the local search area. Plan a route that may
        // pass through breakable blocks, then mine only the first obstruction.
        List<BlockPos> miningRoute = MiningChasePathfinder.findRoute(client.level, start, goal, true, 12, 5);
        if (miningRoute == null || miningRoute.size() < 2) {
            if (miningChaseActive) sendCommand(client, "player " + botName + " stop");
            miningChaseActive = false;
            return false;
        }

        BlockPos mine = null;
        for (int i = 1; i < miningRoute.size(); i++) {
            BlockPos feet = miningRoute.get(i);
            BlockPos[] body = {feet, feet.above()};
            for (BlockPos cell : body) {
                BlockState state = client.level.getBlockState(cell);
                if (!state.isAir() && !state.getCollisionShape(client.level, cell).isEmpty()) {
                    String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
                    if (id.equals("bedrock") || id.equals("barrier") || id.equals("end_portal")
                        || id.equals("end_portal_frame") || id.equals("reinforced_deepslate")) continue;
                    mine = cell.immutable();
                    break;
                }
            }
            if (mine != null) break;
        }
        if (mine == null) {
            miningChaseActive = false;
            return false;
        }

        BlockState mineState = client.level.getBlockState(mine);
        int toolSlot = findOrMoveHotbarSlot(bot,
            stack -> !stack.isEmpty() && stack.getDestroySpeed(mineState) > 1.0F, 0);
        if (toolSlot > 0) sendCommand(client, "player " + botName + " hotbar " + toolSlot);
        // Mining is stationary: explicitly release movement/jump inputs before breaking.
        sendCommand(client, "player " + botName + " stop");
        sendCommand(client, buildPlayerLookCommand(bot, Vec3.atCenterOf(mine)));
        sendCommand(client, "player " + botName + " attack continuous");
        miningChaseTargetBlock = mine;
        miningChaseRepathTicks = 8;
        miningChaseActive = true;
        return true;
    }

    private void arbitrateMovementForTick(
        Minecraft client,
        Player bot,
        Player opponent,
        boolean oppTouchingCobweb
    ) {

        if (movementTapStep == 1) {
            if (movementTapTicksRemaining > 0) {
                sendCommand(client, "player " + botName + (movementTapIsSTap ? " move backward" : " stop"));
                movementTapTicksRemaining--;
                return;
            }
            movementTapStep = 0;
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

        // A webbed opponent is a spacing target, not a chase target.
        // Clear every competing movement routine, then hold a 2.8-3.4 block buffer.
        if (oppTouchingCobweb && opponent != null && opponent.isAlive()) {
            boolean botAlsoWebbed = client.level != null && isEntityTouchingAnyCobweb(client.level, bot);
            strafeTicksRemaining = 0; strafeSideDir = null;
            windChargeStrafeTicks = 0; windChargeStrafeDir = null;
            surroundEscapeTicks = 0; surroundEscapeSideDir = null;
            dodgeMoveTicksRemaining = 0; dodgeMovingLeft = false; dodgeMovingRight = false;
            spinTicksRemaining = 0; anklesTicksRemaining = 0; anklesMoveDir = null;
            randomWasdTicksRemaining = 0; randomWasdDir = null;
            aggroActiveTicks = 0; aggroSideMoveDir = null;
            webCombatSideDir = null;
            webOpponentJumpCooldownTicks = 0;

            double distance = bot.distanceTo(opponent);
            if (distance < 2.8) {
                applyMoveCommand(client, "move backward", false);
            } else if (distance > 3.4) {
                applyMoveCommand(client, "move forward", false);
            } else if (botAlsoWebbed) {
                String safeSide = chooseSafeWebCombatSide(client.level, bot);
                applyMoveCommand(client, safeSide, false);
            } else {
                applyMoveCommand(client, null, false);
            }
            return;
        } else {
            webCombatSideDir = "move left";
            webOpponentJumpCooldownTicks = 0;
            webCombatSideChangeCooldownTicks = 0;
        }

        if (tickMiningChase(client, bot, opponent)) return;

        if (shouldUseStraightPursuit(bot, opponent)) {
            clearLateralMovementForPursuit();
            applyMoveCommand(client, "move forward", false);
            return;
        }

        if (spacingRetreatingWithGapple) {
            applyMoveCommand(client, "move left", false);
            return;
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

    private String randomWasdDir= null;

    private String chooseSafeWebCombatSide(Level level, Player bot) {
        if (level == null || bot == null) return null;
        boolean leftSafe = isWebCombatSideClear(level, bot, true);
        boolean rightSafe = isWebCombatSideClear(level, bot, false);
        if (leftSafe && rightSafe) return "move left".equals(webCombatSideDir) ? "move right" : "move left";
        if (leftSafe) return "move left";
        if (rightSafe) return "move right";
        return null;
    }

    private boolean isWebCombatSideClear(Level level, Player bot, boolean left) {
        Vec3 look = bot.getLookAngle();
        Vec3 horizontal = new Vec3(look.x, 0.0, look.z);
        if (horizontal.lengthSqr() < 1.0E-6) return false;
        horizontal = horizontal.normalize();
        double sideX = left ? -horizontal.z : horizontal.z;
        double sideZ = left ? horizontal.x : -horizontal.x;
        BlockPos nextFeet = BlockPos.containing(bot.getX() + sideX * 0.9, bot.getY(), bot.getZ() + sideZ * 0.9);
        return !level.getBlockState(nextFeet).is(Blocks.COBWEB)
            && !level.getBlockState(nextFeet.above()).is(Blocks.COBWEB)
            && !level.getBlockState(nextFeet.above(2)).is(Blocks.COBWEB);
    }

    private boolean isWcrunWaterSafe(Player bot) {
        if (bot == null || !bot.isInWater()) return true;
        Level level = bot.level();
        if (level == null) return false;
        BlockPos feet = bot.blockPosition();
        boolean waterTwoBelow = level.getBlockState(feet.below(2)).getFluidState().is(net.minecraft.world.level.material.Fluids.WATER);
        boolean waterThreeBelow = level.getBlockState(feet.below(3)).getFluidState().is(net.minecraft.world.level.material.Fluids.WATER);
        return !waterTwoBelow && !waterThreeBelow;
    }

    private void applyMoveCommand(Minecraft client, String moveDirOrNull, boolean forwardSpeedCap7127) {
        if (client == null || client.player == null) {
            return;
        }

        boolean wantsForward = "move forward".equals(moveDirOrNull) && forwardSpeedCap7127;
        if (movementFixEnabled) {
            // The old "7.127 b/s" cap was incorrectly applied as a movement_speed
            // attribute base value (0.35635), multiplying vanilla movement speed.
            // Keep vanilla attributes and let sprint/jump physics provide the speed.
            if (forwardSpeed7127Active) {
                forwardSpeed7127Active = false;
                sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set " + String.format(Locale.ROOT, "%.2f", DEFAULT_MOVEMENT_SPEED_BASE));
            }
            if (moveDirOrNull != null && (moveDirOrNull.equals("move left") || moveDirOrNull.equals("move right"))) {
                boolean reversing = activeMoveCommand != null
                    && ((activeMoveCommand.equals("move left") && moveDirOrNull.equals("move right"))
                    || (activeMoveCommand.equals("move right") && moveDirOrNull.equals("move left")));
                if (reversing && movementDirectionSwitchCooldownTicks > 0) return;
                if (reversing) movementDirectionSwitchCooldownTicks = 3;
            }
        } else {
            if (wantsForward && !forwardSpeed7127Active) {
                forwardSpeed7127Active = true;
                sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set " + String.format(Locale.ROOT, "%.5f", FORWARD_SPEED_7127_BASE));
            } else if (!wantsForward && forwardSpeed7127Active) {
                forwardSpeed7127Active = false;
                sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set " + String.format(Locale.ROOT, "%.2f", DEFAULT_MOVEMENT_SPEED_BASE));
            }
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
                if (pearlJumpEnabled) sendCommand(client, "player " + botName + " jump once");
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
        if (tracked != null && !pearlTestMode.equals("chasepearl")) {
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

        // Explicit pearl test modes are isolated from normal automatic pearl aggro.
        if (!pearlTestMode.isEmpty()) {
            boolean healthEligible = switch (pearlTestMode) {
                case "chasepearl" -> opponent.getHealth() <= 12.0F && bot.getHealth() >= 12.0F;
                case "chaseland", "chasedirectionpearl" -> opponent.getHealth() <= 10.0F && bot.getHealth() <= 10.0F;
                default -> false;
            };
            if (!healthEligible) return;
            if (pearlTestMode.equals("chaseland")) {
                Entity targetPearl = findOpponentThrownPearl(level, opponent, bot);
                if (targetPearl != null) {
                    pearlTestSawTargetPearl = true;
                    trackedOpponentPearlUuid = targetPearl.getUUID();
                    trackedPearlLandingPos = predictPearlTrajectoryTarget(level, opponent, targetPearl);
                    return;
                }
                if (!pearlTestSawTargetPearl || !opponent.onGround()) return;
                int landSlot = findOrMoveHotbarSlot(bot,
                    stack -> !stack.isEmpty() && stack.is(Items.ENDER_PEARL), 5);
                if (landSlot < 1) return;
                trackedPearlLandingPos = opponent.getEyePosition(0.8F).add(opponent.getLookAngle().scale(0.35));
                trackedOpponentPearlUuid = null;
                pearlReactionTicks = 1;
                pearlTestSawTargetPearl = false;
                return;
            }

            Entity testPearl = findOpponentThrownPearl(level, opponent, bot);
            if (testPearl == null) return;
            int testSlot = findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.is(Items.ENDER_PEARL), 5);
            if (testSlot < 1) return;
            trackedOpponentPearlUuid = testPearl.getUUID();
            if (pearlTestMode.equals("chasepearl")) {
                BlockPos groundProbe = BlockPos.containing(testPearl.getX(), testPearl.getY() - 1.0, testPearl.getZ());
                boolean nearGround = !level.getBlockState(groundProbe).isAir()
                    && testPearl.getY() - groundProbe.getY() <= 1.65;
                if (!nearGround) return;
                trackedPearlLandingPos = testPearl.position().add(0.0, 0.25, 0.0);
                pearlReactionTicks = 1;
            } else {
                // Direction mode aims at the predicted impact point, not the target's
                // current position, so the chase follows the escape trajectory.
                trackedPearlLandingPos = predictPearlTrajectoryTarget(level, opponent, testPearl);
                if (trackedPearlLandingPos != null) pearlReactionTicks = 1;
            }
            return;
        }

        Entity opponentPearl = findOpponentThrownPearl(level, opponent, bot);
        if (opponentPearl == null) return;
        int pearlSlot = findOrMoveHotbarSlot(bot,
            stack -> !stack.isEmpty() && stack.is(Items.ENDER_PEARL), 5);
        if (pearlSlot < 1) return;
        trackedOpponentPearlUuid = opponentPearl.getUUID();
        trackedPearlLandingPos = predictPearlTrajectoryTarget(level, opponent, opponentPearl);
        if (trackedPearlLandingPos != null) pearlReactionTicks = randomRange(4, 14);
        else trackedOpponentPearlUuid = null;
    }

    private Entity findOpponentThrownPearl(Level level, Player opponent, Player bot) {
        if (level == null || opponent == null || bot == null) return null;
        AABB search = opponent.getBoundingBox().inflate(64.0);
        List<Entity> pearls = level.getEntitiesOfClass(Entity.class, search,
            entity -> entity.isAlive() && entity.getType() == EntityType.ENDER_PEARL);
        Entity best = null;
        double bestDistance = Double.MAX_VALUE;
        Vec3 towardBot = bot.position().subtract(opponent.position());
        towardBot = new Vec3(towardBot.x, 0.0, towardBot.z);
        if (towardBot.lengthSqr() > 0.001) towardBot = towardBot.normalize();
        for (Entity pearl : pearls) {
            Entity owner = getProjectileOwner(pearl);
            boolean ownedByTarget = owner != null && owner.getUUID().equals(opponent.getUUID());
            if (!ownedByTarget && owner != null) continue;

            // Only chase an escape pearl. A pearl aimed toward the bot (or at its
            // feet) is a defensive/aggro throw, not evidence that the target fled.
            Vec3 velocity = pearl.getDeltaMovement();
            Vec3 flatVelocity = new Vec3(velocity.x, 0.0, velocity.z);
            if (flatVelocity.lengthSqr() < 0.0025 || towardBot.lengthSqr() < 0.001) continue;
            if (flatVelocity.normalize().dot(towardBot) > 0.15) continue;

            // Owner-less client projectiles are accepted only in the immediate
            // launch bubble around the locked target. Do not claim distant pearls
            // merely because many players are throwing at once.
            if (!ownedByTarget && pearl.position().distanceToSqr(opponent.position()) > 12.25) continue;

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
            aggroSideMoveDir = "move forward";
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
            || windChargeBumpFoodReturnTicks > 0 || preGapActiveTicks > 0;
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
        // Do not swap a chestplate out for an inventory Elytra during combat: that
        // makes the bot's armor visibly disappear and reappear when it is hit.
        // Keep the counter only when the bot is already wearing its Elytra.
        if (opponentElytra && wearingElytra && windSlot > 0
            && elytraRetreatStep == 0
            && startElytraWindChargeRetreat(client, bot, -1, windSlot)) return;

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
        boolean chooseWind = hasWind && (!hasSpear || RANDOM.nextBoolean());
        if (chooseWind) {
            if (queueManualAction(client, bot, null, "wcrun", windSlot)) {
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
        // Never hot-swap chest armor during combat: it causes the visible armor
        // disappearance/reappearance when the bot is hit or the inventory syncs.
        if (windSlot < 1 || !bot.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) return false;
        requestActionPriority(client);
        elytraRetreatSlot = -1;
        elytraRetreatTempSlot = -1;
        elytraRetreatWindSlot = windSlot;
        elytraRetreatTicks = 0;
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
        // The sequence never changes armor slots; only clear its timing state.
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
                // HeroBot receives both inputs in the same tick, matching manual wcrun.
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
        // Use the same upper-hitbox scan as BotRinex's own headweb detector.
        AABB box = opponent.getBoundingBox();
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

    private void tryHeadwebPressurePlateTrap(Minecraft client, Player bot, Player opponent) {
        Level level = client.level;
        if (level == null || bot == null || opponent == null || !opponent.isAlive()
            || pressurePlateTrapCooldown > 0 || bot.distanceTo(opponent) > 10.0
            || !bot.hasLineOfSight(opponent) || !isLookingDirectlyAt(bot, opponent)) return;

        boolean opponentHeadWebbed = isOpponentHeadWebbed(level, opponent);
        boolean opponentBubbleWebbed = isOpponentBubbleWebbed(level, opponent);
        if (!opponentHeadWebbed && !opponentBubbleWebbed) return;

        BlockPos target = opponent.blockPosition();
        // The plate's support must be a real solid block directly below the feet.
        if (!level.getBlockState(target.below()).isSolidRender()) return;
        BlockState existing = level.getBlockState(target);
        // Air, cobweb, plants and other replaceable feet-cell blocks are valid targets.
        if (!existing.canBeReplaced()) return;

        String x = Integer.toString(target.getX()), y = Integer.toString(target.getY()), z = Integer.toString(target.getZ());
        String replaceableBlock = existing.is(Blocks.COBWEB) ? "minecraft:cobweb"
            : existing.isAir() ? "minecraft:air"
            : BuiltInRegistries.BLOCK.getKey(existing.getBlock()).toString();

        // Check the HeroBot's authoritative server inventory for each wooden
        // pressure-plate type; the client inventory mirror can be incomplete.
        for (net.minecraft.world.item.Item item : BuiltInRegistries.ITEM) {
            Identifier key = BuiltInRegistries.ITEM.getKey(item);
            if (key == null || !key.getPath().endsWith("_pressure_plate")) continue;
            String id = key.toString();
            sendCommand(client, "execute if block " + x + " " + y + " " + z + " " + replaceableBlock
                + " if items entity " + botName + " container.* " + id
                + " run setblock " + x + " " + y + " " + z + " " + id + " replace");
            if (existing.is(Blocks.COBWEB)) {
                sendCommand(client, "execute if block " + x + " " + y + " " + z + " " + id
                    + " run playsound minecraft:block.cobweb.break block @a " + x + " " + y + " " + z + " 1.0 1.0");
            }
            sendCommand(client, "execute if block " + x + " " + y + " " + z + " " + id
                + " run clear " + botName + " " + id + " 1");
            sendCommand(client, "execute if block " + x + " " + y + " " + z + " " + id
                + " run playsound minecraft:block.wood.place block @a " + x + " " + y + " " + z + " 1.0 1.0");
        }
        pressurePlateTrapCooldown = 20;
    }

    private boolean isOpponentBubbleWebbed(Level level, Player opponent) {
        if (level == null || opponent == null) return false;
        AABB box = opponent.getBoundingBox();
        double x = opponent.getX();
        double z = opponent.getZ();
        boolean feetWeb = level.getBlockState(BlockPos.containing(x, box.minY + 0.12, z)).is(Blocks.COBWEB);
        boolean torsoWeb = level.getBlockState(BlockPos.containing(x, box.minY + 0.90, z)).is(Blocks.COBWEB);
        boolean headWeb = level.getBlockState(BlockPos.containing(x, box.maxY - 0.12, z)).is(Blocks.COBWEB);
        return feetWeb && torsoWeb && headWeb;
    }

    private boolean isPressurePlateBlock(BlockState state) {
        return state != null && state.getBlock().getDescriptionId().contains("pressure_plate");
    }

    private boolean isLookingDirectlyAt(Player bot, Player target) {
        Vec3 toTarget = target.getEyePosition().subtract(bot.getEyePosition()).normalize();
        return bot.getLookAngle().dot(toTarget) >= 0.90;
    }

    private void tickPressurePlateAimAndSneak(Minecraft client, Player bot, Player opponent) {
        if (client.level == null || opponent == null || !opponent.isAlive()) return;
        BlockPos feet = opponent.blockPosition();
        BlockPos platePos = isPressurePlateBlock(client.level.getBlockState(feet)) ? feet
            : isPressurePlateBlock(client.level.getBlockState(feet.below())) ? feet.below() : null;
        boolean shouldSneakOnPlate = platePos != null
            && isOpponentHeadWebbed(client.level, opponent)
            && bot.distanceTo(opponent) <= 3.3
            && bot.hasLineOfSight(opponent);
        if (shouldSneakOnPlate) {
            sendCommand(client, buildPlayerLookCommand(bot, Vec3.atCenterOf(platePos)));
            if (!sneakingForHeadweb) {
                sendCommand(client, "player " + botName + " sneak");
                sneakingForHeadweb = true;
            }
        } else if (sneakingForHeadweb) {
            sendCommand(client, "player " + botName + " unsneak");
            sneakingForHeadweb = false;
        }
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
        if (!isSafeCobwebPos(bot, headPos) || !hasWallOrCeilingSupport(level, headPos) || cobwebCooldownTicks > 0) return;

        if (placeOpponentCobweb(client, bot, opponent, headPos, true)) {
            headWebbingCooldownRemaining = 100;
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
            candidate -> isEligibleCombatOpponent(candidate, bot)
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

    private void setSelectedHotbarIndex(Player bot, int index) {
        if (bot == null || index < 0 || index > 8) return;
        Object inventory = bot.getInventory();
        for (Class<?> type = inventory.getClass(); type != null; type = type.getSuperclass()) {
            for (String fieldName : new String[] {"selected", "selectedSlot", "field_7545"}) {
                try {
                    Field field = type.getDeclaredField(fieldName);
                    field.setAccessible(true);
                    field.setInt(inventory, index);
                    return;
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // Continue through the inventory class hierarchy.
                }
            }
        }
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
        // Baiting deliberately holds a golden apple as a fake threat. Do not grant
        // the BotRinex food-hold effects during either an active or attempted bait.
        if (customHealMode == CustomHealMode.BAIT
            || customHealMode == CustomHealMode.SHIELD_BAIT
            || customHealMode == CustomHealMode.WEB_BAIT) {
            wasHoldingGapples = false;
            wasHoldingOtherFood = false;
            return;
        }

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
        return placeOpponentCobweb(client, bot, opponent, pos, requireSupport, bypassCooldown, allowCloseRange, false);
    }

    private boolean placeOpponentCobweb(
        Minecraft client, Player bot, Player opponent, BlockPos pos,
        boolean requireSupport, boolean bypassCooldown, boolean allowCloseRange, boolean headWeb
    ) {
        boolean inRange = isInCobwebRange(bot, opponent);
        if (client == null || client.level == null || bot == null || opponent == null
            || !opponent.isAlive() || pos == null || !inRange || !isSafeCobwebPos(bot, pos)
            || isHoldingFood(bot) || isBotHeadWebbed(client.level, bot)
            || !bot.hasLineOfSight(opponent)
            || getEffectiveCobwebCount(bot) <= 0 || (!bypassCooldown && cobwebCooldownTicks > 0)) return false;
        if (lockedOpponentUuid != null && !lockedOpponentUuid.equals(opponent.getUUID())) return false;

        Level level = client.level;
        // Normal COB targets the opponent's feet. Deliberate HEADWEB keeps the
        // supplied head cell instead of snapping it down to the floor.
        pos = headWeb ? pos.immutable() : resolveGroundWebPos(level, pos);
        if (pos == null) return false;

        // Deliberate human-like placement error: 25% of ordinary COB attempts land
        // one block to the left, right, or behind the intended target cell.
        // Intentional head-webs stay exact so the head-web mechanic remains reliable.
        if (!headWeb && RANDOM.nextFloat() < 0.25F) {
            Direction facing = opponent.getDirection();
            Direction missDirection = switch (RANDOM.nextInt(3)) {
                case 0 -> facing.getCounterClockWise();
                case 1 -> facing.getClockWise();
                default -> facing.getOpposite();
            };
            pos = pos.relative(missDirection);
        }
        if (!isSafeCobwebPos(bot, pos)
            || !isGroundWebReplaceable(level.getBlockState(pos))
            || !isGroundWebReplaceable(level.getBlockState(pos.above()))) return false;
        // Ray-trace to the exact placement cell. A clear view of the opponent
        // alone is not enough: a wall may still block the actual COB position.
        if (!hasClearCobPlacementSight(bot, level, pos)) return false;
        if (requireSupport && !hasWallOrCeilingSupport(level, pos)) return false;

        double dx = (pos.getX() + 0.5) - opponent.getX();
        double dz = (pos.getZ() + 0.5) - opponent.getZ();
        if (dx * dx + dz * dz > 4.0) return false;
        AABB placementBox = new AABB(pos);
        for (Player nearby : level.players()) {
            if (nearby == bot || nearby == opponent || !nearby.isAlive()) continue;
            if (placementBox.intersects(nearby.getBoundingBox())) return false;
        }

        cobwebCooldownTicks = 40;
        // Aim at the exact placement cell before issuing COB. For a deliberate
        // head-web this naturally aims at the head cell; normal COB aims at feet.
        sendCommand(client, buildPlayerLookCommand(bot, Vec3.atCenterOf(pos)));
        // The bot must have a clear view and not be eating/head-webbed before this
        // server-side placement is issued, just like a real player attempting the web.
        String x = Integer.toString(pos.getX()), y = Integer.toString(pos.getY()), z = Integer.toString(pos.getZ());
        sendCommand(client, "execute if items entity " + botName
            + " container.* minecraft:cobweb run setblock " + x + " " + y + " " + z
            + " minecraft:cobweb keep");
        sendCommand(client, "execute if block " + x + " " + y + " " + z
            + " minecraft:cobweb run clear " + botName + " minecraft:cobweb 1");
        sendCommand(client, "execute if block " + x + " " + y + " " + z
            + " minecraft:cobweb run playsound minecraft:block.cobweb.place block @a "
            + x + " " + y + " " + z + " 1.0 1.0");
        // The server-side clear above consumes the web. Do not shrink the client's
        // mirrored fake-player inventory locally; it can be stale for remote bots.
        botPlacedCobwebBlocks.add(pos.immutable());
        botCobwebsPlacedAgainstOpponent++;
        return true;
    }

    private boolean hasClearCobPlacementSight(Player bot, Level level, BlockPos pos) {
        if (bot == null || level == null || pos == null) return false;
        Vec3 from = bot.getEyePosition(1.0F);
        Vec3 to = Vec3.atCenterOf(pos);
        net.minecraft.world.phys.HitResult hit = level.clip(new net.minecraft.world.level.ClipContext(
            from, to,
            net.minecraft.world.level.ClipContext.Block.COLLIDER,
            net.minecraft.world.level.ClipContext.Fluid.NONE,
            bot
        ));
        // A MISS means the full ray to the requested cell was unobstructed.
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS
            || (hit instanceof net.minecraft.world.phys.BlockHitResult blockHit
                && blockHit.getBlockPos().equals(pos));
    }

    private void clearGoldenAppleBaitEffects(Minecraft client) {
        // Baiting is only a fake golden-apple hold. Do not grant apple buffs to
        // the immortal bot; keep the separate Slowness effect used for retreat.
        sendCommand(client, "effect clear " + botName + " minecraft:regeneration");
        sendCommand(client, "effect clear " + botName + " minecraft:absorption");
        sendCommand(client, "effect clear " + botName + " minecraft:resistance");
        sendCommand(client, "effect clear " + botName + " minecraft:fire_resistance");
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
        placeOpponentCobweb(client, bot, opponent, type == CobwebType.HEADWEBBING ? targetPos : groundPos,
            false, stunWeb, false, type == CobwebType.HEADWEBBING);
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
        botPlacedCobwebBlocks.removeIf(pos -> {
            if (!client.level.getBlockState(pos).is(Blocks.COBWEB)) return true;
            double dx = pos.getX() + 0.5 - opponent.getX();
            double dy = pos.getY() + 0.5 - opponent.getY();
            double dz = pos.getZ() + 0.5 - opponent.getZ();
            return dx * dx + dy * dy + dz * dz > 64.0;
        });
        // Conservation tracks currently existing nearby webs, not every web
        // the bot has ever placed during a long fight.
        botCobwebsPlacedAgainstOpponent = botPlacedCobwebBlocks.size();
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
        estimatedOpponentCobwebs = currentlyVisibleOpponentWebs.size();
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

        if (opponent != null && isEligibleCombatOpponent(opponent, bot)
            && isInCobwebRange(bot, opponent)) {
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
        UUID id = candidate.getUUID();
        float health = candidate.getHealth();
        int hurtTime = candidate.hurtTime;
        Integer previousHurt = trackedHitHurtTime.put(id, hurtTime);
        Float previousHealth = trackedHitHealth.put(id, health);
        return hurtTime > 0 && (previousHurt == null || hurtTime > previousHurt
            || (previousHealth != null && health < previousHealth - 0.01F));
    }

    private Player detectBotHitOpponent(Minecraft client, Player bot, Player lockedOpponent, boolean botTouchingCobweb) {
        if (botTouchingCobweb || client.level == null || clientTicks - lastBotSwingTick > 4
            || clientTicks <= lastBotSwingTick) return null;
        Player hitTarget = null;
        double nearest = Double.MAX_VALUE;
        for (Player candidate : client.level.getEntitiesOfClass(Player.class, bot.getBoundingBox().inflate(4.5),
            p -> isEligibleCombatOpponent(p, bot))) {
            double distance = bot.distanceToSqr(candidate);
            if (distance > 3.85 * 3.85 || !isGenerallyFacing(bot, candidate)
                || !isFreshOpponentHurtEvent(candidate)) continue;
            if (distance < nearest) { nearest = distance; hitTarget = candidate; }
        }
        return hitTarget;
    }
    private void tickQueuedCritJump(Minecraft client, Player bot) {
        if (!pendingCritJumpAfterLanding) return;

        // Only chain if the bot lands within four ticks of the confirmed crit.
        if (!criticalsEnabled || false || client.level == null
            || isEntityTouchingAnyCobweb(client.level, bot)) {
            pendingCritJumpAfterLanding = false;
            pendingCritJumpDelayTicks = -1;
            return;
        }

        if (bot.onGround()) {
            pendingCritJumpAfterLanding = false;
            pendingCritJumpDelayTicks = -1;
            sendCommand(client, "player " + botName + " jump once");
            return;
        }

        if (pendingCritJumpDelayTicks > 0) {
            pendingCritJumpDelayTicks--;
        } else {
            pendingCritJumpAfterLanding = false;
            pendingCritJumpDelayTicks = -1;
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

        // Experimental W/S tap after a confirmed grounded melee hit. PvPBot already owns forward
        // pursuit, so use HeroBot's move command rather than trying to hold a physical W key.
        if (bot.onGround() && opponent != null && opponent.isAlive()
            && !isEntityTouchingAnyCobweb(client.level, opponent)
            && !isHoldingFood(bot) && !actionPriorityTagActive && !isSpecialActionLocked()
            && movementTapCooldownTicks <= 0 && bot.distanceTo(opponent) >= 1.8
            && bot.distanceTo(opponent) <= 3.4) {
            if (hasReducedStrafeLoadout(bot)) {
                // On the requested cobweb + shield + gapple loadout, replace lateral strafes
                // with short grounded S-taps or brief forward-input pauses after a hit.
                movementTapIsSTap = RANDOM.nextBoolean();
                movementTapTicksRemaining = movementTapIsSTap ? 2 : randomRange(2, 3);
                movementTapStep = 1;
                movementTapCooldownTicks = randomRange(8, 14);
            } else if (RANDOM.nextFloat() < 0.45F) {
                movementTapIsSTap = RANDOM.nextBoolean();
                movementTapTicksRemaining = movementTapIsSTap ? 1 : randomRange(2, 3);
                movementTapStep = 1;
                movementTapCooldownTicks = randomRange(10, 16);
            }
        }

        // Knockback heal: sprint-hit, then immediately eat when critically low and behind in health.
        if (opponent != null && opponent.isAlive() && bot.isSprinting()
            && bot.getHealth() <= bot.getMaxHealth() * 0.35F
            && opponent.getHealth() > bot.getHealth() && customHealMode == CustomHealMode.NONE
            && knockbackWebDelayTicks <= 0) {
            if (cobwebEnabled && getEffectiveCobwebCount(bot) > 0) {
                knockbackWebDelayTicks = 8;
                requestActionPriority(client);
            } else {
                startCustomHeal(client, bot, opponent, CustomHealMode.KNOCKBACK, false);
            }
        }

        // Briefly break strafing rhythm after a grounded hit against a healthy opponent
        // who is eating or trying to disengage. This is rolled independently per hit.
        if (bot.onGround() && opponent != null && opponent.isAlive()
            && opponent.getHealth() >= 14.0F
            && (isHoldingFood(opponent) || isOpponentRunningAway(opponent, bot))
            && RANDOM.nextFloat() < 0.85F) {
            postHitMovementPauseTicks = randomRange(3, 5);
            stopBotMove(client);
            sendCommand(client, "player " + botName + " move");
        }

        // Queue the jump for this bot. It fires only after the bot next lands on the ground.
        boolean confirmedCritHit = !bot.onGround()
            && bot.getDeltaMovement().y < -0.01
            && bot.fallDistance > 0.0F
            && !bot.isInWater();
        if (criticalsEnabled && confirmedCritHit && criticalModeActive) {
            criticalModeAwaitingHit = false;
            criticalModeAttackTimeoutTicks = 0;
            if (!isEntityTouchingAnyCobweb(client.level, opponent)) criticalModeJumpAfterLanding = true;
            else criticalModeJumpCooldownTicks = 0;
        }

        boolean opponentWebbed = client.level != null && isEntityTouchingAnyCobweb(client.level, opponent);
        if (opponentWebbed) {
            // Do not chase into the opponent's web.
            stopAggroMovement(client);
            if (isEntityTouchingAnyCobweb(client.level, bot)) {
                webCombatSideDir = RANDOM.nextBoolean() ? "move left" : "move right";
            }
        }

        double dist = bot.distanceTo(opponent);

        if (!opponentWebbed && !isHoldingFood(opponent) && !isOpponentRunningAway(opponent, bot)) {
            if (dist <= 2.3 && RANDOM.nextFloat() < 0.70F) {
                startBotForcedShield(client, bot, 20);
            } else if (dist >= 2.5 && dist <= 3.0 && RANDOM.nextFloat() < 0.45F) {
                startBotForcedShield(client, bot, 8);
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

        // When two or more players are actively attacking this bot, focus the one
        // whose armor has the least remaining durability; resume the normal lock otherwise.
        Player weakestAttacker = findLowestDurabilityAttacker(client, bot);
        if (weakestAttacker != null) {
            lockedOpponentUuid = weakestAttacker.getUUID();
            return weakestAttacker;
        }

        // Keep one opponent locked. Nearby players (even other aggressive bots)
        // must never become extra COB targets or steal the current target mid-fight.
        if (lockedOpponentUuid != null) {
            for (Player p : client.level.players()) {
                if (p.getUUID().equals(lockedOpponentUuid) && isEligibleCombatOpponent(p, bot)) {
                    return p;
                }
            }
            // The locked opponent disappeared or died; only then acquire a new one.
            lockedOpponentUuid = null;
        }

        // No target until this bot actually lands a hit. Never guess from proximity
        // or from the human player's attacks; that caused unrelated players to be webbed.
        return null;
    }

    private void trackIncomingAttackers(Minecraft client, Player bot) {
        if (client.level == null) return;
        recentAttackerTicks.entrySet().removeIf(entry -> clientTicks - entry.getValue() > 30);
        if (bot.hurtTime <= 0) return;
        for (Player candidate : client.level.getEntitiesOfClass(Player.class, bot.getBoundingBox().inflate(6.0),
            p -> isEligibleCombatOpponent(p, bot))) {
            if ((candidate.swinging || candidate.isSprinting()) && candidate.distanceTo(bot) <= 5.5
                && isGenerallyFacing(candidate, bot)) recentAttackerTicks.put(candidate.getUUID(), clientTicks);
        }
    }

    private List<Player> getRecentAttackers(Minecraft client, Player bot) {
        List<Player> result = new ArrayList<>();
        if (client.level == null) return result;
        for (Player candidate : client.level.players()) {
            Integer seen = recentAttackerTicks.get(candidate.getUUID());
            if (seen != null && clientTicks - seen <= 30 && isEligibleCombatOpponent(candidate, bot)
                && candidate.distanceTo(bot) <= 9.0) result.add(candidate);
        }
        return result;
    }

    private int getRemainingArmorDurability(Player player) {
        if (player == null) return Integer.MAX_VALUE;
        int total = 0;
        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            ItemStack stack = player.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.isDamageableItem())
                total += Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
        }
        return total;
    }

    private Player findLowestDurabilityAttacker(Minecraft client, Player bot) {
        List<Player> attackers = getRecentAttackers(client, bot);
        if (attackers.size() < 2) return null;
        Player weakest = null;
        int lowest = Integer.MAX_VALUE;
        double nearest = Double.MAX_VALUE;
        for (Player attacker : attackers) {
            int durability = getRemainingArmorDurability(attacker);
            double distance = bot.distanceToSqr(attacker);
            if (weakest == null || durability < lowest || (durability == lowest && distance < nearest)) {
                weakest = attacker; lowest = durability; nearest = distance;
            }
        }
        return weakest;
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

    private boolean isEligibleCombatOpponent(Player candidate, Player bot) {
        if (candidate == null || bot == null || candidate == bot || !candidate.isAlive()) return false;
        // Allow other BotRinex-managed bots to be opponents, while still ignoring
        // unrelated Carpet fake players that are not controlled by this mod.
        return !isBotEntity(candidate) || isManagedBotName(candidate.getName().getString());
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
        Player bot = findBotEntity(client);
        if (bot != null && hasReducedStrafeLoadout(bot)) {
            strafeTicksRemaining = 0;
            strafeSideDir = null;
            return;
        }
        Player controlledBot = findBotEntity(client);
        if (client.player == null || (controlledBot != null && getRecentAttackers(client, controlledBot).size() >= 2)) return;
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

    private boolean hasReducedStrafeLoadout(Player bot) {
        if (bot == null) return false;
        boolean hasCobweb = false;
        boolean hasShield = bot.getOffhandItem().is(Items.SHIELD);
        boolean hasGoldenApple = false;
        for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.is(Items.COBWEB)) hasCobweb = true;
            if (stack.is(Items.SHIELD)) hasShield = true;
            if (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)) hasGoldenApple = true;
        }
        return hasCobweb && hasShield && hasGoldenApple;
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
        boolean shieldJustDisabled = wasOpponentShielding && !shieldingNow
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

    private void stopCriticalMode(Minecraft client) {
        criticalModeActive = false;
        criticalModeAwaitingHit = false;
        criticalModeJumpAfterLanding = false;
        criticalModeOpponentHealthBeforeAttack = -1.0F;
        criticalModeOpponentHurtTimeBeforeAttack = 0;
        criticalModeOpponentUuid = null;
        criticalModeJumpCooldownTicks = 0;
        criticalModeAttackTimeoutTicks = 0;
        if (client != null) {
            sendCommand(client, "player " + botName + " stop");
            stopBotForcedShield(client);
        }
    }

    private void startCriticalMode(Minecraft client, Player opponent) {
        criticalModeActive = true;
        criticalModeAwaitingHit = false;
        criticalModeJumpAfterLanding = false;
        criticalModeOpponentHealthBeforeAttack = -1.0F;
        criticalModeOpponentHurtTimeBeforeAttack = 0;
        criticalModeOpponentUuid = opponent.getUUID();
        criticalModeWebStopHealth = randomRange(4, 10);
        criticalModeJumpCooldownTicks = 0;
        stopBotForcedShield(client);
        sendCommand(client, "player " + botName + " stop");
    }

    private void tickCriticalMode(Minecraft client, Player bot, Player opponent) {
        if (!criticalsEnabled) {
            if (criticalModeActive) stopCriticalMode(client);
            criticalModeEncounterUuid = null;
            criticalModeEncounterRollMade = false;
            criticalModeRandomEncounterSelected = false;
            return;
        }
        if (opponent == null || !opponent.isAlive()) {
            if (criticalModeActive) stopCriticalMode(client);
            criticalModeEncounterUuid = null;
            criticalModeEncounterRollMade = false;
            criticalModeRandomEncounterSelected = false;
            return;
        }

        // Make exactly one random activation roll for each newly encountered opponent.
        // A later low-health or cobweb trigger can still activate the mode if this roll fails.
        if (!opponent.getUUID().equals(criticalModeEncounterUuid)) {
            if (criticalModeActive) stopCriticalMode(client);
            criticalModeEncounterUuid = opponent.getUUID();
            criticalModeEncounterRollMade = true;
            criticalModeRandomEncounterSelected = RANDOM.nextFloat() < 0.30F;
        }

        boolean botWebbed = isEntityTouchingAnyCobweb(client.level, bot);
        boolean opponentWebbed = isEntityTouchingAnyCobweb(client.level, opponent);

        // No critical mode while both players are trapped in cobwebs.
        if (botWebbed && opponentWebbed) {
            if (criticalModeActive) stopCriticalMode(client);
            return;
        }

        // The bot cannot perform a crit chain while it is trapped in a web.
        if (botWebbed) {
            if (criticalModeActive) stopCriticalMode(client);
            return;
        }

        boolean opponentLowHealth = opponent.getHealth() <= 12.0F;
        boolean activateForEncounter = criticalModeEncounterRollMade
            && criticalModeRandomEncounterSelected;
        boolean activateForSituation = opponentLowHealth || opponentWebbed;

        if (criticalModeActive && criticalModeOpponentUuid != null
            && !criticalModeOpponentUuid.equals(opponent.getUUID())) {
            stopCriticalMode(client);
        }

        // Randomly activate once at first encounter, or activate immediately for
        // a low-health/webbed opponent even if the encounter roll did not pass.
        if (!criticalModeActive && (activateForEncounter || activateForSituation)) {
            startCriticalMode(client, opponent);
        }

        if (!criticalModeActive) return;

        double distance = bot.distanceTo(opponent);

        if (criticalModeJumpAfterLanding) {
            if (bot.onGround()) {
                criticalModeJumpAfterLanding = false;
                criticalModeJumpCooldownTicks = 2;
                sendCommand(client, "player " + botName + " jump once");
            }
            return;
        }
        if (criticalModeAwaitingHit) {
            boolean opponentTookDamage = opponent.getHealth() < criticalModeOpponentHealthBeforeAttack - 0.01F
                || (opponent.hurtTime > 0
                    && opponent.hurtTime > criticalModeOpponentHurtTimeBeforeAttack);
            if (opponentTookDamage) {
                criticalModeAwaitingHit = false;
                criticalModeAttackTimeoutTicks = 0;
                criticalModeOpponentHealthBeforeAttack = -1.0F;
                if (!opponentWebbed) criticalModeJumpAfterLanding = true;
            } else {
                return;
            }
        }

        if (bot.onGround() && criticalModeJumpCooldownTicks <= 0) {
            stopBotForcedShield(client);
            sendCommand(client, "player " + botName + " jump once");
            criticalModeJumpCooldownTicks = 2;
            return;
        }

        // Attack only during descent, never while rising or merely airborne.
        if (!bot.onGround() && bot.getDeltaMovement().y < -0.01 && bot.fallDistance > 0.0F
            && !bot.isInWater() && !bot.isPassenger()
            && bot.getAttackStrengthScale(0.0F) >= 0.85F
            && distance <= 3.6 && bot.hasLineOfSight(opponent)) {
            sendCommand(client, "player " + botName + " unsprint");
            float[] rotation = computeLookYawPitch(bot.getEyePosition(1.0F), opponent.getEyePosition(0.65F));
            sendCommand(client, "execute as " + botName + " at " + botName + " run rotate @s "
                + String.format(Locale.ROOT, "%.1f %.1f", rotation[0], rotation[1]));
            sendCommand(client, "player " + botName + " attack once");
            criticalModeAwaitingHit = true;
            criticalModeOpponentHealthBeforeAttack = opponent.getHealth();
            criticalModeOpponentHurtTimeBeforeAttack = opponent.hurtTime;
            criticalModeAttackTimeoutTicks = 16;
            criticalModeJumpCooldownTicks = 5;
        }
    }

    private void tickPendingCriticalAttack(Minecraft client, Player bot, Player opponent) {
        if (!pendingCriticalAttack) return;
        if (!criticalsEnabled || false || opponent == null
            || !opponent.isAlive() || botTouchingCobwebForCritical(client, bot)) {
            pendingCriticalAttack = false;
            pendingCriticalAttackTicks = -1;
            return;
        }

        if (pendingCriticalAttackTicks > 0) pendingCriticalAttackTicks--;
        if (pendingCriticalAttackTicks <= 0 || bot.onGround()) {
            pendingCriticalAttack = false;
            pendingCriticalAttackTicks = -1;
            return;
        }

        // A critical hit is only possible during the falling portion of the jump.
        // Aim at the opponent at the moment of descent, then issue one real attack.
        if (bot.getDeltaMovement().y < -0.05 && bot.fallDistance > 0.05F
            && !bot.isSprinting() && !bot.isInWater() && !bot.isPassenger()
            && bot.distanceTo(opponent) <= 3.1 && bot.hasLineOfSight(opponent)) {
            float[] rotation = computeLookYawPitch(bot.getEyePosition(1.0F), opponent.getEyePosition(0.65F));
            sendCommand(client, "execute as " + botName + " at " + botName + " run rotate @s "
                + String.format(Locale.ROOT, "%.1f %.1f", rotation[0], rotation[1]));
            sendCommand(client, "player " + botName + " attack once");
            pendingCriticalAttack = false;
            pendingCriticalAttackTicks = -1;
            aggroJumpCooldownTicks = Math.max(aggroJumpCooldownTicks, randomRange(5, 8));
        }
    }

    private boolean botTouchingCobwebForCritical(Minecraft client, Player bot) {
        return client.level == null || isEntityTouchingAnyCobweb(client.level, bot);
    }

    private void tickAggressiveCombat(
        Minecraft client, Player bot, Player opponent,
        boolean botTouchingCobweb, boolean opponentTouchingCobweb
    ) {
        if (opponent == null || !opponent.isAlive() || isSpecialActionLocked()) {
            pendingCriticalAttack = false;
            pendingCriticalAttackTicks = -1;
            aggressiveAirComboHits = 0;
            lastAggressiveHurtTime = bot.hurtTime;
            return;
        }

        // Resolve an already-started crit jump before considering another jump.
        tickPendingCriticalAttack(client, bot, opponent);

        if (false) return;

        // Never attempt jump chains while the bot itself is webbed.
        if (botTouchingCobweb) {
            pendingCriticalAttack = false;
            pendingCriticalAttackTicks = -1;
            aggressiveJumpStopTicks = Math.max(aggressiveJumpStopTicks, randomRange(30, 55));
            aggressiveAirComboHits = 0;
            lastAggressiveHurtTime = bot.hurtTime;
            return;
        }

        if (bot.onGround()) aggressiveAirComboHits = 0;
        else if (bot.hurtTime > 0 && lastAggressiveHurtTime == 0) aggressiveAirComboHits++;
        lastAggressiveHurtTime = bot.hurtTime;

        if (aggressiveAirComboHits >= 2 + RANDOM.nextInt(2)) {
            aggressiveJumpStopTicks = randomRange(30, 55);
            aggressiveAirComboHits = 0;
        }
        if (pendingCriticalAttack || aggressiveJumpStopTicks > 0 || !bot.onGround()
            || aggroJumpCooldownTicks > 0) return;

        boolean opponentLowHealth = opponent.getHealth() <= 12.0F;
        boolean opponentWebbedOrEating = opponentTouchingCobweb
            || (opponent.isUsingItem() && isHoldingFood(opponent));

        // Trapped or actively eating opponents trigger a deliberate crit attempt every
        // grounded cycle; low-health and neutral targets retain lower-probability jumps.
        boolean criticalJump = criticalsEnabled
            && (opponentWebbedOrEating
                || (opponentLowHealth && RANDOM.nextFloat() < 0.45F)
                || RANDOM.nextFloat() < 0.035F);
        boolean aggressivePressureJump = opponentLowHealth && RANDOM.nextFloat() < 0.18F;

        if (criticalJump || aggressivePressureJump) {
            if (criticalJump) {
                pendingCriticalAttack = true;
                pendingCriticalAttackTicks = 20;
            }
            sendCommand(client, "player " + botName + " jump once");
            aggroJumpCooldownTicks = randomRange(5, 7);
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

    private void clearLowHealthEscape() {
        lowHealthEscapeStep = 0;
        lowHealthEscapeType = 0;
        lowHealthEscapeDelayTicks = 0;
        lowHealthEscapeWindSlot = -1;
        lowHealthEscapeSpearSlot = -1;
        lowHealthEscapeFoodSlot = -1;
        lowHealthEscapeAimPoint = null;
    }

    private void startWindChargeBump(Minecraft client, Player bot, Player opponent, int windSlot) {
        if (windSlot < 1 || opponent == null || !opponent.isAlive() || isSpecialActionLocked()) return;
        requestActionPriority(client);
        sendCommand(client, "player " + botName + " stop");
        windChargeBumpStep = 1;
        windChargeBumpDelayTicks = 1;
        windChargeBumpFoodSlot = findOrMoveHotbarSlot(bot, this::isAnyFoodStack, 3);
        int actualWindSlot = findOrMoveHotbarSlot(bot,
            stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
        if (actualWindSlot < 1) { clearWindChargeBumpState(); return; }
        windChargeBumpFoodReturnTicks = 0;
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
        windChargeBumpAimPoint = null;
        windBumpIsHeal = false;
    }

    private void tickWindChargeBump(Minecraft client, Player bot) {
        if (windChargeBumpStep == 0) {
            if (windChargeBumpFoodReturnTicks > 0) {
                windChargeBumpFoodReturnTicks--;
                if (windChargeBumpFoodReturnTicks == 0 && windChargeBumpFoodSlot > 0) {
                    sendCommand(client, "player " + botName + " hotbar " + windChargeBumpFoodSlot);
                    windChargeBumpFoodSlot = -1;
                    windChargeBumpAimPoint = null;
                }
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
            windChargeBumpDelayTicks = 0;
            if (windBumpIsHeal) {
                if (windChargeBumpFoodSlot > 0) {
                    sendCommand(client, "player " + botName + " hotbar " + windChargeBumpFoodSlot);
                }
                windChargeBumpFoodSlot = -1;
                windChargeBumpFoodReturnTicks = 0;
                windChargeBumpAimPoint = null;
                windBumpIsHeal = false;
            } else {
                windChargeBumpFoodReturnTicks = 32;
            }
        }
    }

    private boolean tickCustomHealing(Minecraft client, Player bot, Player opponent, boolean botTouchingCobweb) {
        if (pendingWindHealTicks >= 0) {
            if (manualActionIndex < manualActionCommands.size() || pendingManualAction != null) return true;
            if (windChargeBumpStep > 0) {
                tickWindChargeBump(client, bot);
                return true;
            }
            if (isSpecialActionLocked()) return true;
            if (pendingWindHealTicks > 0) pendingWindHealTicks--;
            if (pendingWindHealTicks <= 0) {
                pendingWindHealTicks = -1;
                if (opponent != null && opponent.isAlive()) {
                    boolean started = startCustomHeal(client, bot, opponent, CustomHealMode.NORMAL, true);
                    if (windChargeBumpStep == 0) clearWindChargeBumpState();
                    if (started) return true;
                }
            }
        }
        if (knockbackWebDelayTicks > 0) {
            requestActionPriority(client);
            knockbackWebDelayTicks--;
            if (knockbackWebDelayTicks == 0 && opponent != null && opponent.isAlive()
                && getEffectiveCobwebCount(bot) > 0) {
                executeCob(client, bot, opponent, getBehindOpponentLandingPos(opponent, false), CobwebType.HEALWEB);
                startCustomHeal(client, bot, opponent, CustomHealMode.KNOCKBACK, true);
            }
            return true;
        }

        if (customHealMode != CustomHealMode.NONE) {
            // Reassert priority each tick; the general action arbiter may have cleared the tag.
            if (opponent == null || !opponent.isAlive()
                || (customHealOpponentUuid != null && !customHealOpponentUuid.equals(opponent.getUUID()))) {
                stopCustomHeal(client);
                return false;
            }
            double distance = bot.distanceTo(opponent);
            if (customHealMode == CustomHealMode.BAIT || customHealMode == CustomHealMode.SHIELD_BAIT
                || customHealMode == CustomHealMode.WEB_BAIT || customHealMode == CustomHealMode.FORCED_GAPPLE) {
                if (customHealMode == CustomHealMode.WEB_BAIT && distance <= 3.5
                    && cobwebEnabled && getEffectiveCobwebCount(bot) > 0) {
                    // The COB routine rejects a bot holding food, so stop the gapple and
                    // equip a non-food hand before calling the existing COB placement pipeline.
                    sendCommand(client, "player " + botName + " stop");
                    int preCobSlot = findOrMoveHotbarSlot(bot,
                        stack -> !stack.isEmpty() && !stack.has(DataComponents.FOOD), 0);
                    if (preCobSlot <= 0) preCobSlot = findOrMoveHotbarSlot(bot, ItemStack::isEmpty, 0);
                    if (preCobSlot > 0) {
                        sendCommand(client, "player " + botName + " hotbar " + preCobSlot);
                        setSelectedHotbarIndex(bot, preCobSlot - 1);
                    }
                    executeCob(client, bot, opponent, opponent.blockPosition(), CobwebType.HEALWEB);
                    int swordSlot = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
                        && stack.is(ItemTags.SWORDS), 0);
                    if (swordSlot > 0) {
                        sendCommand(client, "player " + botName + " hotbar " + swordSlot);
                        setSelectedHotbarIndex(bot, swordSlot - 1);
                    }
                    boolean needsExtraGapple = opponent.getHealth() >= bot.getHealth() + 8.0F;
                    stopCustomHeal(client);
                    if (needsExtraGapple) {
                        if (!startCustomHeal(client, bot, opponent, CustomHealMode.FORCED_GAPPLE, false)) {
                            startCustomHeal(client, bot, opponent, CustomHealMode.NORMAL, false);
                        }
                        return true;
                    }
                    return false;
                }
                if (customHealMode == CustomHealMode.SHIELD_BAIT && distance <= 3.2) {
                    sendCommand(client, "player " + botName + " stop");
                    int swordSlot = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
                        && stack.is(ItemTags.SWORDS), 0);
                    if (swordSlot <= 0) {
                        swordSlot = findOrMoveHotbarSlot(bot, ItemStack::isEmpty, 0);
                    }
                    if (swordSlot > 0) sendCommand(client, "player " + botName + " hotbar " + swordSlot);
                    sendCommand(client, "player " + botName + " use continuous");
                    customHealTicks = 20;
                    customHealMode = CustomHealMode.SHIELD_WAIT;
                    customHealStartedUse = true;
                    return true;
                }
                if (customHealMode == CustomHealMode.BAIT && distance <= 3.2) {
                    stopCustomHeal(client);
                    return false;
                }
            }
            if (customHealMode == CustomHealMode.BAIT || customHealMode == CustomHealMode.SHIELD_BAIT
                || customHealMode == CustomHealMode.WEB_BAIT || customHealMode == CustomHealMode.FORCED_GAPPLE) {
                // Baiting is a slow retreat while watching the opponent, not a real food buff.
                wasHoldingGapples = false;
                wasHoldingOtherFood = false;
                sendCommand(client, "effect give " + botName + " minecraft:slowness 2 0 true");
                sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set 0.02");
                clearGoldenAppleBaitEffects(client);
                // Face the opponent once when bait starts; keep that facing while
                // backing away instead of issuing a fresh look command every tick.
                sendCommand(client, "player " + botName + " move backward");
            } else if (customHealMode != CustomHealMode.SHIELD_WAIT) {
                handleAutomaticFoodBuffs(client, bot);
            }
            if (customHealTicks > 0) customHealTicks--;
            if (customHealMode == CustomHealMode.SHIELD_WAIT) {
                if (bot.hurtTime > 0 || customHealTicks <= 0) {
                    sendCommand(client, "player " + botName + " stop");
                    stopCustomHeal(client);
                    return false;
                }
            } else if (customHealTicks <= 0) {
                boolean canTakeSecondBite = customHealMode == CustomHealMode.NORMAL
                    && customHealSecondEatAllowed && !customHealSecondEatUsed
                    && distance >= 5.0
                    && (bot.getHealth() < bot.getMaxHealth() * 0.80F
                        || bot.getFoodData().getFoodLevel() < 18);
                if (canTakeSecondBite) {
                    customHealSecondEatUsed = true;
                    customHealTicks = 32;
                    sendCommand(client, "pvpbot-heal " + botName + " start food");
                    return true;
                }
                stopCustomHeal(client);
                return false;
            }
            // Healing/bait owns this bot's tick: no automatic weapon swap, utilities, or combat aim changes.
            return true;
        }

        if ((!botActionTestRequested && customHealCooldownTicks > 0)
            || opponent == null || !opponent.isAlive()
            || (isSpecialActionLocked() && !botActionTestRequested)) return false;

        float botHealth = bot.getHealth();
        float opponentHealth = opponent.getHealth();
        float botMax = bot.getMaxHealth();
        float opponentMax = opponent.getMaxHealth();
        double distance = bot.distanceTo(opponent);
        boolean opponentAlsoCritical = botHealth <= botMax * 0.30F && opponentHealth <= opponentMax * 0.30F;

        // The server owns the real Carpet fake-player inventory. Do not use the
        // client mirror here: remote inventory slots can be missing/stale, which
        // caused false "no wind charge" results and a WCRUN-without-food handoff.
        if ((botHealth <= botMax * 0.35F || botActionTestRequested) && windHealCooldownTicks <= 0
            && windChargesEnabled && !botTouchingCobweb && isWcrunWaterSafe(bot)) {
            boolean wasTest = botActionTestRequested;
            sendCommand(client, "pvpbot-heal " + botName + " windrun");
            botActionTestRequested = false;
            windHealCooldownTicks = 100;
            if (wasTest && client.player != null) {
                client.player.displayClientMessage(Component.literal(
                    "§8[§bBotRinex§8] §eRequested server-side WCRUN. The server will check the real inventory, launch the wind charge, wait 9 ticks, then start eating."
                ), false);
            }
            return true;
        }

        // Gamble heal: a 30% chance in a close trade, but do not gamble against a long food hold.
        boolean opponentWebbedForGamble = client.level != null
            && isEntityTouchingAnyCobweb(client.level, opponent);
        boolean invalidWebGamble = botTouchingCobweb && !opponentWebbedForGamble && distance <= 3.4;
        float gambleChance = opponentWindChargeUses > 0 ? 0.15F : 0.30F;
        if (opponentAlsoCritical && distance <= 6.0 && opponentFoodHoldTicks <= 20
            && !invalidWebGamble && RANDOM.nextFloat() < gambleChance) {
            return startCustomHeal(client, bot, opponent, CustomHealMode.GAMBLE, false);
        }

        // Bait: hold the gapple at range, or when the opponent is at least five HP lower.
        if (botHealth >= 7.0F && (distance >= 3.0 && distance <= 6.0
            || opponentHealth <= botHealth - 5.0F)) {
            if (cobwebEnabled && getEffectiveCobwebCount(bot) > 0 && webBaitCooldownTicks <= 0) {
                return startCustomHeal(client, bot, opponent, CustomHealMode.WEB_BAIT, false);
            }
            if (bot.getOffhandItem().is(Items.SHIELD)) {
                return startCustomHeal(client, bot, opponent, CustomHealMode.SHIELD_BAIT, false);
            }
            return startCustomHeal(client, bot, opponent, CustomHealMode.BAIT, false);
        }
        return false;
    }

    private boolean startCustomHeal(Minecraft client, Player bot, Player opponent,
                                    CustomHealMode mode, boolean moveBackward) {
        if (customHealMode != CustomHealMode.NONE || opponent == null || !opponent.isAlive()) return false;
        boolean baiting = mode == CustomHealMode.BAIT || mode == CustomHealMode.SHIELD_BAIT
            || mode == CustomHealMode.WEB_BAIT || mode == CustomHealMode.FORCED_GAPPLE;

        // Healing is higher priority than a queued manual combat action. Clear that queue
        // before issuing the food commands so a stale WCRUN/spear sequence cannot starve it.
        if (manualActionIndex < manualActionCommands.size() || pendingManualAction != null
            || manualSpearHoldActive) {
            manualActionCommands.clear();
            manualActionIndex = 0;
            pendingManualAction = null;
            manualInventoryLookupTicks = 0;
            manualSpearHoldActive = false;
            manualSpearHoldTicks = 0;
            manualSpearTargetUuid = null;
            manualSpearTargetHealth = -1.0F;
            sendCommand(client, "attribute " + botName + " minecraft:attack_speed base set 4");
        }
        customHealMode = mode;
        customHealOpponentUuid = opponent.getUUID();
        customHealTicks = 32;
        if (mode == CustomHealMode.WEB_BAIT) {
            webBaitCooldownTicks = randomRange(500, 1200); // 25–60 seconds
        }
        customHealSecondEatAllowed = mode == CustomHealMode.NORMAL && bot.distanceTo(opponent) >= 5.0;
        customHealSecondEatUsed = false;
        customHealStartedUse = false;
        requestActionPriority(client);
        if (baiting) {
            // Briefly make eye contact before the fake golden-apple hold begins.
            sendCommand(client, buildPlayerLookCommand(bot, opponent.getEyePosition(0.65F)));
            sendCommand(client, "effect give " + botName + " minecraft:slowness 2 0 true");
            sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set 0.02");
            clearGoldenAppleBaitEffects(client);
            sendCommand(client, "player " + botName + " move backward");
        }
        sendCommand(client, "pvpbot-heal " + botName + " start " + (baiting ? "golden" : "food"));
        if (baiting) clearGoldenAppleBaitEffects(client);
        customHealStartedUse = true;
        if (moveBackward && !baiting) sendCommand(client, "player " + botName + " move backward");
        return true;
    }

    private void stopCustomHeal(Minecraft client) {
        sendCommand(client, "pvpbot-heal " + botName + " stop");
        // Always restore the bot's normal movement after a bait ends.
        sendCommand(client, "effect clear " + botName + " minecraft:slowness");
        sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set 0.10");
        customHealMode = CustomHealMode.NONE;
        customHealTicks = 0;
        customHealOpponentUuid = null;
        customHealStartedUse = false;
        customHealSecondEatAllowed = false;
        customHealSecondEatUsed = false;
        customHealCooldownTicks = 60;
        if (actionPriorityTagActive && manualActionCommands.isEmpty() && pendingManualAction == null
            && !isSpecialActionLocked()) {
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
            actionPriorityTagActive = false;
        }
    }

    private void tickPreGap(Minecraft client, Player bot) {
        if (preGapActiveTicks <= 0) return;
        preGapActiveTicks--;
        if (webGappleRetreatTicks > 0) webGappleRetreatTicks--;
        if (preGapActiveTicks == 0) {
            webGappleRetreatTicks = 0;
            sendCommand(client, "player " + botName + " stop");
            sendCommand(client, "attribute " + botName + " minecraft:movement_speed base set 0.10");
        }
    }

    private void tickNewCombatTriggers(Minecraft client, Player bot, Player opponent, boolean botTouchingCobweb) {
        // A bored bot occasionally tests a WCRUN, with a long randomized interval.
        if (boredWindRunCooldownTicks <= 0 && windChargesEnabled && !botTouchingCobweb
            && isWcrunWaterSafe(bot) && !isSpecialActionLocked()) {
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

        // Low-durability armor pressure: when the bot has 100 or less total
        // remaining armor durability, use WCBUMP at close range on a 1-7s interval.
        if (windChargesEnabled && getRemainingArmorDurability(bot) <= 100
            && distance >= 2.9 && distance <= 4.0
            && lowDurabilityWindBumpCooldownTicks <= 0
            && !botTouchingCobweb && !opponentWebbed && !bot.isInWater()
            && !isSpecialActionLocked()) {
            int weakArmorWindSlot = findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
            if (weakArmorWindSlot > 0) {
                lowDurabilityWindBumpCooldownTicks = randomRange(20, 140);
                startWindChargeBump(client, bot, opponent, weakArmorWindSlot);
                return;
            }
            lowDurabilityWindBumpCooldownTicks = 40;
        }

        // Legacy low-health escape is replaced by the custom wind-charge healing sequence.

        // Universal saturation heal: mirror an opponent who is actively eating/using food.
        // It is deliberately independent of health lead and has an 85% activation roll.
        boolean opponentActivelyEatingFood = opponent.isUsingItem()
            && opponent.getUseItem().has(DataComponents.FOOD);
        if (preGapActiveTicks == 0 && preGapCooldownTicks <= 0
            && bot.getHealth() <= 18.0F && opponent.getHealth() > bot.getHealth()
            && distance >= 5.0 && distance <= 15.0
            && !(distance <= 8.0 && isEntityTouchingAnyCobweb(client.level, opponent))
            && opponentActivelyEatingFood) {
            int gappleSlot = findOrMoveHotbarSlot(bot, this::isGoldenApple, 3);
            float universalHealChance = isEntityTouchingAnyCobweb(client.level, bot) ? 1.0F : 0.86F;
            if (gappleSlot > 0 && RANDOM.nextFloat() < universalHealChance) {
                requestActionPriority(client);
                sendCommand(client, "player " + botName + " hotbar " + gappleSlot);
                sendCommand(client, "player " + botName + " use continuous");
                preGapActiveTicks = 32;
                preGapCooldownTicks = 160;
                return;
            }
        }

        // A periodic WCBUMP: roughly every 15-23 seconds, independently of combo triggers.
        if (windChargeBumpCooldownTicks <= 0 && windChargesEnabled && !botTouchingCobweb
            && !opponentWebbed && !bot.isInWater() && !isSpecialActionLocked()) {
            int windSlot = findOrMoveHotbarSlot(bot,
                stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
            if (windSlot > 0) {
                startWindChargeBump(client, bot, opponent, windSlot);
                return;
            }
            windChargeBumpCooldownTicks = 100;
        }

    }

    private boolean tickCobwebMaceMode(Minecraft client, Player bot, Player opponent) {
        if (!maceModeEnabled) {
            if (maceModeActive) stopCobwebMaceMode(client);
            return false;
        }
        if (maceModeActive) {
            // Timed open-ground mace mode is deliberately separate from ordinary
            // toe-to-toe weapon selection. Never continue it while either player is webbed.
            if (opponent == null || !opponent.isAlive()
                || (maceModeOpponentUuid != null && !maceModeOpponentUuid.equals(opponent.getUUID()))
                || client.level == null || isEntityTouchingAnyCobweb(client.level, bot)
                || isEntityTouchingAnyCobweb(client.level, opponent) || bot.distanceTo(opponent) > 16.0
                || !bot.hasLineOfSight(opponent)) {
                stopCobwebMaceMode(client);
                return false;
            }
            if (maceModeWcrunPending) {
                if (manualActionIndex < manualActionCommands.size() || pendingManualAction != null) return true;
                maceModeWcrunPending = false;
                int maceSlot = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
                    && stack.getItem() instanceof MaceItem, 4);
                if (maceSlot > 0) sendCommand(client, "player " + botName + " hotbar " + maceSlot);
                maceModeWasOnGround = bot.onGround();
                maceModeAttackCooldownTicks = 0;
                maceModeAttackedThisFall = false;
                return true;
            }
            if (maceModeAwaitingHit && opponent.hurtTime > 0 && maceModeLastOpponentHurtTime <= 0) {
                maceModeAwaitingHit = false;
            }
            maceModeLastOpponentHurtTime = opponent.hurtTime;
            maceModeTicksRemaining--;
            if (maceModeTicksRemaining <= 0) {
                stopCobwebMaceMode(client);
                return false;
            }

            int maceSlot = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
                && stack.getItem() instanceof MaceItem, 4);
            if (maceSlot > 0 && !bot.getMainHandItem().getItem().equals(bot.getInventory().getItem(maceSlot - 1).getItem())) {
                sendCommand(client, "player " + botName + " hotbar " + maceSlot);
            }

            if (bot.onGround()) {
                maceModeAttackedThisFall = false;
                if (!maceModeWasOnGround) {
                    int windSlot = findOrMoveHotbarSlot(bot,
                        stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
                    if (windSlot > 0 && queueManualAction(client, bot, opponent, "wcrun", windSlot)) {
                        maceModeWcrunPending = true;
                        maceModeAwaitingHit = false;
                        automaticWcrunFollowupPending = false;
                        pendingPostWindChargeSpearTicks = -1;
                        requestActionPriority(client);
                        maceModeWasOnGround = true;
                        return true;
                    }
                }
            }
            maceModeWasOnGround = bot.onGround();

            // One mace swing per real descending arc; never spam while grounded or rising.
            boolean validMaceFall = !bot.onGround() && bot.getDeltaMovement().y < -0.05
                && bot.fallDistance >= 0.5F;
            if (validMaceFall && !maceModeAttackedThisFall
                && bot.distanceTo(opponent) <= 3.6 && maceModeAttackCooldownTicks <= 0) {
                Vec3 aimPoint = opponent.getEyePosition(0.65F);
                sendCommand(client, buildPlayerLookCommand(bot, aimPoint));
                sendCommand(client, "player " + botName + " attack once");
                maceModeAttackedThisFall = true;
                maceModeAwaitingHit = true;
                maceModeAttackCooldownTicks = 10;
            }
            requestActionPriority(client);
            return true;
        }

        if (opponent == null || !opponent.isAlive()
            || client.level == null || isEntityTouchingAnyCobweb(client.level, bot)
            || isEntityTouchingAnyCobweb(client.level, opponent) || bot.distanceTo(opponent) > 16.0
            || !bot.hasLineOfSight(opponent) || !hasMaceModeRoofClearance(client.level, bot)
            || bot.isAlliedTo(opponent)) return false;

        int maceSlot = findOrMoveHotbarSlot(bot, stack -> !stack.isEmpty()
            && stack.getItem() instanceof MaceItem, 4);
        int windSlot = findOrMoveHotbarSlot(bot,
            stack -> !stack.isEmpty() && stack.is(Items.WIND_CHARGE), 1);
        if (maceSlot <= 0 || windSlot <= 0) return false;

        // Normal mode: one random attempt every 19-40 seconds. Low-health
        // opponents get a separate 75% emergency roll and a shorter retry window.
        boolean emergency = opponent.getHealth() <= 9.0F;
        if (emergency) {
            if (maceModeEmergencyCooldownTicks > 0) return false;
            if (RANDOM.nextFloat() >= 0.75F) {
                maceModeEmergencyCooldownTicks = randomRange(40, 80);
                return false;
            }
        } else {
            if (maceModeEntryCooldownTicks > 0) return false;
            maceModeEntryCooldownTicks = randomRange(380, 800);
        }

        if (!queueManualAction(client, bot, opponent, "wcrun", windSlot)) return false;
        automaticWcrunFollowupPending = false;
        pendingPostWindChargeSpearTicks = -1;

        maceModeActive = true;
        maceModeWcrunPending = true;
        maceModeTicksRemaining = 140; // exactly seven seconds at 20 TPS
        maceModeOpponentUuid = opponent.getUUID();
        maceModeLastOpponentHurtTime = opponent.hurtTime;
        maceModeAwaitingHit = false;
        maceModeWasOnGround = bot.onGround();
        if (emergency) maceModeEmergencyCooldownTicks = randomRange(80, 140);
        requestActionPriority(client);
        return true;
    }

    private boolean hasMaceModeRoofClearance(Level level, Player bot) {
        if (level == null || bot == null) return false;
        BlockPos base = bot.blockPosition();
        for (int y = 1; y < maceModeRoofClearanceBlocks; y++) {
            BlockState above = level.getBlockState(base.above(y));
            if (!above.isAir() && !above.canBeReplaced()) return false;
        }
        return true;
    }

    private boolean isOpponentHitboxExposed(Level level, Player opponent) {
        if (level == null || opponent == null) return false;
        AABB box = opponent.getBoundingBox();
        double[] heights = {0.12, 0.55, 1.0, Math.max(1.15, opponent.getBbHeight() - 0.12)};
        double[] fractions = {0.2, 0.5, 0.8};
        for (double height : heights) {
            for (double xf : fractions) {
                for (double zf : fractions) {
                    double x = box.minX + (box.maxX - box.minX) * xf;
                    double z = box.minZ + (box.maxZ - box.minZ) * zf;
                    if (!level.getBlockState(BlockPos.containing(x, box.minY + height, z)).is(Blocks.COBWEB)) return true;
                }
            }
        }
        return false;
    }

    private Vec3 getExposedOpponentAimPoint(Level level, Player opponent) {
        if (level == null || opponent == null) return null;
        AABB box = opponent.getBoundingBox();
        double[] heights = {0.25, 0.65, 1.0, Math.max(1.15, opponent.getBbHeight() - 0.15)};
        double[] fractions = {0.2, 0.5, 0.8};
        for (double height : heights) {
            for (double xf : fractions) {
                for (double zf : fractions) {
                    double x = box.minX + (box.maxX - box.minX) * xf;
                    double z = box.minZ + (box.maxZ - box.minZ) * zf;
                    double y = box.minY + height;
                    if (!level.getBlockState(BlockPos.containing(x, y, z)).is(Blocks.COBWEB)) {
                        return new Vec3(x, y, z);
                    }
                }
            }
        }
        return null;
    }

    private void stopCobwebMaceMode(Minecraft client) {
        maceModeActive = false;
        maceModeWcrunPending = false;
        maceModeTicksRemaining = 0;
        maceModeOpponentUuid = null;
        maceModeAwaitingHit = false;
        maceModeLastOpponentHurtTime = 0;
        maceModeAttackedThisFall = false;
        if (client != null) sendCommand(client, "player " + botName + " stop");
        if (actionPriorityTagActive && manualActionCommands.isEmpty()
            && pendingManualAction == null && customHealMode == CustomHealMode.NONE
            && !isSpecialActionLocked()) {
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
            actionPriorityTagActive = false;
        }
    }

    private void requestActionPriority(Minecraft client) {
        if (!actionPriorityTagActive) {
            sendCommand(client, "tag " + botName + " add botrinex_action_priority");
            actionPriorityTagActive = true;
        }
    }

    private void syncActionPriorityTag(Minecraft client) {
        if (!actionPriorityTagActive) return;
        boolean actionStillRunning = pendingManualAction != null
            || manualActionIndex < manualActionCommands.size()
            || manualSpearHoldActive
            || customHealMode != CustomHealMode.NONE
            || knockbackWebDelayTicks > 0
            || pendingWindHealTicks >= 0
            || preGapActiveTicks > 0
            || maceModeActive
            || isSpecialActionLocked();
        if (!actionStillRunning) {
            sendCommand(client, "tag " + botName + " remove botrinex_action_priority");
            actionPriorityTagActive = false;
        }
    }

    private static void sendCommand(Minecraft client, String commandWithoutSlash) {
        if (commandWithoutSlash != null && (commandWithoutSlash.startsWith("player ")
            || commandWithoutSlash.startsWith("pvpbot-heal ")
            || commandWithoutSlash.startsWith("tag ")
            || commandWithoutSlash.startsWith("attribute "))) {
            if (RECENT_ACTION_DIAGNOSTICS.size() >= 24) RECENT_ACTION_DIAGNOSTICS.remove(0);
            RECENT_ACTION_DIAGNOSTICS.add(commandWithoutSlash);
        }
        if (client != null && client.getConnection() != null) {
            client.getConnection().sendCommand(commandWithoutSlash);
        }
    }

    private int randomRange(int min, int max) {
        return RANDOM.nextInt((max - min) + 1) + min;
    }

    private class BotSettingsScreen extends Screen {
        private static final int PANEL_WIDTH = 360;
        private static final int PANEL_HEIGHT = 300;
        private static final int ROW_HEIGHT = 23;
        private static final String[] CATEGORY_NAMES = {
            "Movement", "Cobweb", "Combat", "Wind Charges", "Spear", "Pearl", "Mace", "General"
        };
        private static final ItemStack[] CATEGORY_ICONS = {
            new ItemStack(Items.DIAMOND_BOOTS),
            new ItemStack(Items.COBWEB),
            new ItemStack(Items.DIAMOND_SWORD),
            new ItemStack(Items.WIND_CHARGE),
            new ItemStack(Items.TRIDENT),
            new ItemStack(Items.ENDER_PEARL),
            new ItemStack(Items.MACE),
            new ItemStack(Items.REDSTONE)
        };
        private int panelLeft;
        private int panelTop;
        private String selectedCategory = null;

        protected BotSettingsScreen() {
            super(Component.literal("BotRinex"));
        }

        private String[] settingsFor(String category) {
            return switch (category) {
                case "Movement" -> new String[] {"strafe", "movementfix", "jumpreset", "ankles", "jumpcopy"};
                case "Cobweb" -> new String[] {"cobweb", "dodgeweb", "headwebbing"};
                case "Combat" -> new String[] {"spacing", "stun", "criticals"};
                case "Wind Charges" -> new String[] {"windcharges"};
                case "Spear" -> new String[] {"spear"};
                case "Pearl" -> new String[] {"pearlaggro"};
                case "Mace" -> new String[] {"macemode"};
                default -> new String[0];
            };
        }

        @Override
        protected void init() {
            clearWidgets();
            panelLeft = (this.width - PANEL_WIDTH) / 2;
            panelTop = Math.max(6, (this.height - PANEL_HEIGHT) / 2);

            if (selectedCategory == null) {
                for (int i = 0; i < CATEGORY_NAMES.length; i++) {
                    final int index = i;
                    int col = i % 3;
                    int row = i / 3;
                    int x = panelLeft + 12 + col * 114;
                    int y = panelTop + 38 + row * 78;
                    this.addRenderableWidget(Button.builder(
                        Component.literal("Right-click"),
                        button -> {}
                    ).bounds(x, y + 48, 106, 20).build());
                }
                return;
            }

            String[] settingKeys = settingsFor(selectedCategory);
            Map<String, Boolean> snapshot = getSettingsSnapshot();
            for (int i = 0; i < settingKeys.length; i++) {
                final String key = settingKeys[i];
                int col = i / 8;
                int row = i % 8;
                int x = panelLeft + 12 + col * 170;
                int y = panelTop + 42 + row * ROW_HEIGHT;
                boolean enabled = snapshot.getOrDefault(key, false);
                Button toggle = Button.builder(
                    Component.literal(settingLabel(key, enabled)),
                    button -> {
                        boolean next = !getSettingsSnapshot().getOrDefault(key, false);
                        setSettingByName(key, next, Minecraft.getInstance());
                        button.setMessage(Component.literal(settingLabel(key, next)));
                    }
                ).bounds(x, y, 160, 20).build();
                this.addRenderableWidget(toggle);
            }

            if (selectedCategory.equals("General")) {
                int y = panelTop + 44;
                this.addRenderableWidget(Button.builder(Component.literal("Delay -"), button -> {
                    if (actionDelayMinTicks > 1) actionDelayMinTicks--;
                    actionDelayMaxTicks = Math.max(actionDelayMinTicks, actionDelayMaxTicks - 1);
                }).bounds(panelLeft + 12, y, 76, 20).build());
                this.addRenderableWidget(Button.builder(Component.literal("Delay +"), button -> {
                    if (actionDelayMaxTicks < 20) actionDelayMaxTicks++;
                }).bounds(panelLeft + 94, y, 76, 20).build());
                this.addRenderableWidget(Button.builder(Component.literal("COB extra -"), button -> {
                    cobwebExtraAllowance = Math.max(0, cobwebExtraAllowance - 1);
                }).bounds(panelLeft + 12, y + 28, 100, 20).build());
                this.addRenderableWidget(Button.builder(Component.literal("COB extra +"), button -> {
                    cobwebExtraAllowance = Math.min(20, cobwebExtraAllowance + 1);
                }).bounds(panelLeft + 118, y + 28, 100, 20).build());
            }

            this.addRenderableWidget(Button.builder(Component.literal("< Back"), button -> {
                selectedCategory = null;
                init();
            }).bounds(panelLeft + 12, panelTop + PANEL_HEIGHT - 30, 90, 20).build());

            if (selectedCategory.equals("Mace")) {
                this.addRenderableWidget(Button.builder(Component.literal("Roof - " + maceModeRoofClearanceBlocks), button -> {
                    maceModeRoofClearanceBlocks = Math.max(5, maceModeRoofClearanceBlocks - 1);
                    button.setMessage(Component.literal("Roof - " + maceModeRoofClearanceBlocks));
                }).bounds(panelLeft + 118, panelTop + PANEL_HEIGHT - 30, 100, 20).build());
                this.addRenderableWidget(Button.builder(Component.literal("Roof + " + maceModeRoofClearanceBlocks), button -> {
                    maceModeRoofClearanceBlocks = Math.min(12, maceModeRoofClearanceBlocks + 1);
                    button.setMessage(Component.literal("Roof + " + maceModeRoofClearanceBlocks));
                }).bounds(panelLeft + 224, panelTop + PANEL_HEIGHT - 30, 100, 20).build());
            }
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent click, boolean doubleClick) {
            double mouseX = click.x();
            double mouseY = click.y();
            if (selectedCategory == null && click.button() == 1) {
                for (int i = 0; i < CATEGORY_NAMES.length; i++) {
                    int col = i % 3;
                    int row = i / 3;
                    int x = panelLeft + 12 + col * 114;
                    int y = panelTop + 38 + row * 78;
                    if (mouseX >= x && mouseX <= x + 106 && mouseY >= y && mouseY <= y + 68) {
                        selectedCategory = CATEGORY_NAMES[i];
                        init();
                        return true;
                    }
                }
            }
            return super.mouseClicked(click, doubleClick);
        }

        private String settingLabel(String key, boolean enabled) {
            String name = key.replace("headwebbing", "Head webbing")
                .replace("pearlaggro", "Pearl aggro")
                .replace("jumpreset", "Jump reset")
                .replace("jumpcopy", "Jump copy")
                .replace("dodgeweb", "Dodge web")
                .replace("movementfix", "Movement fix")
                .replace("windcharges", "Wind charges")
                .replace("macemode", "Mace mode");
            if (name.equals(key)) {
                name = Character.toUpperCase(key.charAt(0)) + key.substring(1);
            }
            return name + ": " + (enabled ? "ON" : "OFF");
        }

        @Override
        public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
            guiGraphics.fill(panelLeft, panelTop, panelLeft + PANEL_WIDTH, panelTop + PANEL_HEIGHT, 0xFF373737);
            guiGraphics.fill(panelLeft + 1, panelTop + 1, panelLeft + PANEL_WIDTH - 1, panelTop + PANEL_HEIGHT - 1, 0xFFC6C6C6);
            guiGraphics.fill(panelLeft + 4, panelTop + 4, panelLeft + PANEL_WIDTH - 4, panelTop + PANEL_HEIGHT - 4, 0xFF8B8B8B);
            guiGraphics.fill(panelLeft + 7, panelTop + 7, panelLeft + PANEL_WIDTH - 7, panelTop + PANEL_HEIGHT - 7, 0xFFC6C6C6);
            if (selectedCategory == null) {
                guiGraphics.drawCenteredString(this.font, "BotRinex Settings", this.width / 2, panelTop + 12, 0x404040);
                guiGraphics.drawCenteredString(this.font, "Right-click a category to open it", this.width / 2, panelTop + 25, 0x404040);
                for (int i = 0; i < CATEGORY_NAMES.length; i++) {
                    int col = i % 3;
                    int row = i / 3;
                    int x = panelLeft + 12 + col * 114;
                    int y = panelTop + 38 + row * 78;
                    guiGraphics.fill(x, y, x + 106, y + 70, 0xFF777777);
                    guiGraphics.renderItem(CATEGORY_ICONS[i], x + 45, y + 7);
                    guiGraphics.drawCenteredString(this.font, CATEGORY_NAMES[i], x + 53, y + 32, 0xFFFFFF);
                }
            } else {
                guiGraphics.drawCenteredString(this.font, selectedCategory, this.width / 2, panelTop + 14, 0x404040);
                if (selectedCategory.equals("General")) {
                    guiGraphics.drawString(this.font, "Action delay: " + getActionDelayLabel(), panelLeft + 12, panelTop + 112, 0x404040);
                    guiGraphics.drawString(this.font, "COB extra: +" + cobwebExtraAllowance, panelLeft + 12, panelTop + 140, 0x404040);
                }
            }
            super.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
