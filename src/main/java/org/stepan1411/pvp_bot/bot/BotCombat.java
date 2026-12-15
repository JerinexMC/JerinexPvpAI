package org.stepan1411.pvp_bot.bot;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.Blocks;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.*;

public class BotCombat {
    

    private static final Map<String, CombatState> combatStates = new HashMap<>();
    
    public static class CombatState {
        public Entity target = null;
        public String forcedTargetName = null;
        public int attackCooldown = 0;
        public int realisticAimDisconnectTicks = 0;
        public int realisticAimCooldownTicks = 0;
        public float realisticAimHealthThreshold = 13.0f;
        public boolean realisticAimFirstCloseHit = true;
        public int backstabCooldownTicks = 0;
        public boolean backstabAttemptActive = false;
        public java.util.UUID backstabTargetUuid = null;
        public int firstEncounterDelayTicks = 0;
        public java.util.UUID encounterTargetUuid = null;
        public float encounterTargetLastHealth = -1.0f;
        public float encounterBotLastHealth = -1.0f;
        public boolean encounterHadHit = false;
        public long lastCombatActivityTick = 0L;
        public boolean critPriorityChosen = false;
        public boolean critPriorityForAttack = false;
        public int bowDrawTicks = 0;
        public boolean isDrawingBow = false;
        public Entity lastAttacker = null;
        public long lastAttackTime = 0;
        public PlayerEntity lastHitOpponent = null;
        public long lastHitOpponentTime = 0;
        public WeaponMode currentMode = WeaponMode.MELEE;
        public float lastHealth = 20.0f;
        public boolean isRetreating = false;
        public String maceGroundChoiceTarget = null;
        public boolean useGroundMeleeAgainstMace = false;
        

        public boolean isChargingSpear = false;
        public int spearChargeTicks = 0;
        

        public int cobwebCooldown = 0;
        

        public boolean isUsingShield = false;
        public int shieldToggleCooldown = 0;
        public int airTimeTicks = 0;
        public boolean shieldBroken = false;
        public long shieldBrokenTime = 0;
        public boolean isPlacingCobweb = false;
        public int cobwebPlaceTicks = 0;
        public int cobwebWaterDelay = -1;
        public int cobwebWaterCooldown = 0;
        public int cobwebWaterRemoveTicks = -1;
        public BlockPos cobwebWaterPos = null;
        public boolean wasTouchingCobwebForWater = false;
        public boolean waterEscapeAttemptedThisWeb = false;
        public int waterBucketRestoreTicks = 0;
        public int waterBucketRestoreSlot = -1;
        public int headCobwebTicks = 0;
        public boolean headCobwebMiningStopped = false;
        

        public boolean isCrystalPvping = false;
        public int crystalCooldown = 0;
        public net.minecraft.util.math.BlockPos lastObsidianPos = null;
        public int crystalPvpStep = 0;
        public int crystalPvpTicks = 0;
        

        public boolean isMaceDefending = false;
        public int maceDefenseCooldown = 0;

        public int enemyCooldown = 0;
        public double lastEnemyDist = 99;
        public int shieldFlickerTicks = 0;
        public int shieldPredictTicks = 0;
        public int shieldHoldTicks = 0;
        public int shieldHitTicks = 0;
        public int shieldBreakDelay = -1;
        public int shieldBreakCooldown = 0;
        public int realisticShieldBreakCooldownTicks = 0;
        public int realisticShieldBreakDelayTicks = -1;
        public boolean realisticShieldBreakRollMade = false;
        public PlayerEntity shieldBreakTarget = null;
        public long shieldBreakStartedAt = 0L;
        public int critFallTicks = 0;
        public boolean criticalAttackUsedThisFall = false;
        public int hitSelectDelayTicks = 0;
        public int strafeCooldown = 0;
        public int strafeDir = 1;
        
        public enum WeaponMode {
            MELEE,
            RANGED,
            MACE,
            SPEAR,
            CRYSTAL,
            ANCHOR
        }
    }
    
    // ========== ELYTRA MACE TEST ==========

    public static class ElytraMaceState {
        public String targetName;
        public int phase = 0;
        public int tickCounter = 0;
        public int totalTicks = 0;
        public double phaseStartY = 0;
        public ItemStack savedElytra = ItemStack.EMPTY;
        public int windBurstDelay = 0;
    }

    private static final Map<String, ElytraMaceState> elytraMaceStates = new HashMap<>();
    private static final Map<String, ItemStack> pendingElytraRestore = new HashMap<>();
    private static final Map<String, AntiElytraMaceState> antiElytraMaceStates = new HashMap<>();

    private static class AntiElytraMaceState {
        int ticks;
        int uses;
        int maxUses = 1 + random.nextInt(2);
        int nextActionTick = 3;
        int selectedSlot = -1;
        boolean fireworkSelected;
    }

    public static boolean isElytraMaceActive(String botName) {
        return elytraMaceStates.containsKey(botName);
    }

    public static void startElytraMace(String botName, String targetName) {
        ElytraMaceState state = new ElytraMaceState();
        state.targetName = targetName;
        state.phase = 0;
        state.tickCounter = 0;
        elytraMaceStates.put(botName, state);
    }

    public static void stopElytraMace(String botName) {
        elytraMaceStates.remove(botName);
    }

    // ========== WIND BURST ==========

    public static class WindBurstState {
        public String targetName;
        public int phase = 0;
        public int tickCounter = 0;
    }

    private static final Map<String, WindBurstState> windBurstStates = new HashMap<>();

    public static boolean isWindBurstActive(String botName) {
        return windBurstStates.containsKey(botName);
    }

    public static void startWindBurst(String botName, String targetName) {
        WindBurstState state = new WindBurstState();
        state.targetName = targetName;
        state.phase = 0;
        state.tickCounter = 0;
        windBurstStates.put(botName, state);
    }

    private static boolean hasWindBurstMace(ServerPlayerEntity bot) {
        for (int i = 0; i < 36; i++) {
            ItemStack stack = bot.getInventory().getStack(i);
            if (stack.getItem() == Items.MACE) {
                var enchantments = stack.get(DataComponentTypes.ENCHANTMENTS);
                if (enchantments != null) {
                    for (var entry : enchantments.getEnchantments()) {
                        String id = entry.getIdAsString().toLowerCase();
                        if (id.contains("wind_burst")) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    public static CombatState getState(String botName) {
        return combatStates.computeIfAbsent(botName, k -> new CombatState());
    }
    
    public static void removeState(String botName) {
        combatStates.remove(botName);
    }
    
    
    public static void update(ServerPlayerEntity bot, net.minecraft.server.MinecraftServer server) {
        String botName = bot.getName().getString();

        // Cobweb contact immediately interrupts every Elytra/Wind Burst sequence.
        CombatState contactState = getState(botName);
        tickCobwebWaterIllusion(bot, contactState);
        if (handleHeadCobwebMining(bot, server, contactState)) return;

        boolean inWater = bot.isTouchingWater() || bot.isSubmergedInWater();
        if (inWater) {
            antiElytraMaceStates.remove(botName);
            boolean interruptedFlight = elytraMaceStates.remove(botName) != null ||
                windBurstStates.remove(botName) != null;
            ItemStack pending = pendingElytraRestore.remove(botName);
            if (interruptedFlight || pending != null) {
                restoreChestplateFromInventory(bot);
                boolean hasElytra = false;
                for (int i = 0; i < 41; i++) {
                    if (bot.getInventory().getStack(i).isOf(Items.ELYTRA)) { hasElytra = true; break; }
                }
                if (!hasElytra && pending != null && !pending.isEmpty()) storeItemSafely(bot, pending);
            }
        }

        if (touchingCobweb(bot)) {
            elytraMaceStates.remove(botName);
            windBurstStates.remove(botName);
            antiElytraMaceStates.remove(botName);
            ItemStack pendingElytra = pendingElytraRestore.remove(botName);
            restoreChestplateFromInventory(bot);
            if (pendingElytra != null && !pendingElytra.isEmpty()) {
                storeItemSafely(bot, pendingElytra);
            }
            // Being webbed must not suppress the normal combat loop. Head-web mining
            // has its own bounded handler above; otherwise keep targeting and fighting.
        }

        if (handleAntiElytraMaceEscape(bot, server)) return;

        if (pendingElytraRestore.containsKey(botName)) {
            if (bot.isOnGround() || bot.getHealth() <= 0) {
                ItemStack elytra = pendingElytraRestore.remove(botName);
                if (!elytra.isEmpty()) {
                    var inv = bot.getInventory();
                    boolean placed = false;
                    if (inv.getStack(38).isEmpty()) {
                        inv.setStack(38, elytra.copy());
                        placed = true;
                    }
                    if (!placed) {
                        for (int i = 0; i < 41; i++) {
                            if (inv.getStack(i).isEmpty()) {
                                inv.setStack(i, elytra.copy());
                                placed = true;
                                break;
                            }
                        }
                    }
                    if (!placed) {
                        bot.dropItem(elytra.copy(), true, true);
                    }
                }
                if (bot.isAlive() && !windBurstStates.containsKey(botName)) {
                    CombatState st = getState(botName);
                    if (st.forcedTargetName != null) {
                        Entity t = server.getPlayerManager().getPlayer(st.forcedTargetName);
                        if (t != null && t.isAlive() && hasElytraMaceItems(bot)) {
                            startElytraMace(botName, st.forcedTargetName);
                        }
                    }
                }
            }
        }

        // Handle Wind Burst before Elytra Mace
        if (windBurstStates.containsKey(botName)) {
            handleWindBurst(bot, server);
            return;
        }

        if (!elytraMaceStates.containsKey(botName) && !pendingElytraRestore.containsKey(botName) && !windBurstStates.containsKey(botName)) {
            CombatState st = getState(botName);
            String targetName = null;
            if (st.lastAttacker instanceof PlayerEntity && st.lastAttacker.isAlive() && System.currentTimeMillis() - st.lastAttackTime < 2000) {
                targetName = st.lastAttacker.getName().getString();
            } else if (st.forcedTargetName != null) {
                Entity forced = server.getPlayerManager().getPlayer(st.forcedTargetName);
                if (forced != null && forced.isAlive()) {
                    targetName = st.forcedTargetName;
                }
            }
            if (targetName != null && hasElytraMaceItems(bot)) {
                startElytraMace(botName, targetName);
            }
        }

        // Handle Elytra Mace Test before normal combat
        if (elytraMaceStates.containsKey(botName)) {
            handleElytraMace(bot, server);
            return;
        }

        BotSettings settings = BotSettings.get();
        if (!settings.isCombatEnabled()) return;
        
        CombatState state = getState(bot.getName().getString());
        

        float currentHealth = bot.getHealth();
        if (currentHealth < state.lastHealth) {
            Entity attacker = bot.getAttacker();
            if (attacker != null && attacker != bot && attacker instanceof LivingEntity) {
                state.lastAttacker = attacker;
                state.lastAttackTime = System.currentTimeMillis();
                if (attacker.isAlive() && bot.distanceTo(attacker) <= 4.2) {
                    state.hitSelectDelayTicks = 3;
                }
            }
        }
        if (currentHealth < state.lastHealth && state.target != null && state.target.isAlive()
            && bot.distanceTo(state.target) <= 4.2) {
            state.hitSelectDelayTicks = 3;
        }
        state.lastHealth = currentHealth;
        

        if (state.attackCooldown > 0) {
            state.attackCooldown--;
        }
        if (state.realisticShieldBreakCooldownTicks > 0) state.realisticShieldBreakCooldownTicks--;
        if (state.realisticAimDisconnectTicks > 0) state.realisticAimDisconnectTicks--;
        if (state.realisticAimCooldownTicks > 0) state.realisticAimCooldownTicks--;
        if (state.backstabCooldownTicks > 0) {
            state.backstabCooldownTicks--;
        }
        if (state.hitSelectDelayTicks > 0) {
            state.hitSelectDelayTicks--;
        }
        if (state.shieldToggleCooldown > 0) {
            state.shieldToggleCooldown--;
        }
        if (state.cobwebCooldown > 0) {
            state.cobwebCooldown--;
        }
        if (state.crystalCooldown > 0) {
            state.crystalCooldown--;
        }
        

        Entity target = findTarget(bot, state, settings, server);
        state.target = target;
        long encounterTick = bot.getEntityWorld().getTime();
        if (target == null) {
            state.encounterTargetUuid = null;
            state.encounterTargetLastHealth = -1.0f;
            state.encounterBotLastHealth = -1.0f;
            state.firstEncounterDelayTicks = 0;
            state.encounterHadHit = false;
            state.critPriorityChosen = false;
        } else {
            boolean targetChanged = !target.getUuid().equals(state.encounterTargetUuid);
            if (targetChanged) {
                state.encounterTargetUuid = target.getUuid();
                state.realisticAimFirstCloseHit = true;
                state.realisticAimHealthThreshold = 13.0f + random.nextFloat() * 7.0f;
                state.encounterTargetLastHealth = target instanceof LivingEntity living ? living.getHealth() : -1.0f;
                state.encounterBotLastHealth = bot.getHealth();
                state.lastCombatActivityTick = encounterTick;
                state.encounterHadHit = false;
                int reactionDelay = random.nextInt(settings.getFirstEncounterDelayMaxTicks() - settings.getFirstEncounterDelayMinTicks() + 1) + settings.getFirstEncounterDelayMinTicks();
                state.firstEncounterDelayTicks = reactionDelay == 0 ? 0 : reactionDelay + 1;
                state.critPriorityChosen = false;
            } else {
                boolean tookDamage = state.encounterBotLastHealth >= 0.0f
                    && bot.getHealth() < state.encounterBotLastHealth - 0.001f;
                state.encounterBotLastHealth = bot.getHealth();
                if (target instanceof LivingEntity living) {
                    float targetHealth = living.getHealth();
                    if (state.encounterTargetLastHealth >= 0.0f && targetHealth < state.encounterTargetLastHealth - 0.001f) tookDamage = true;
                    state.encounterTargetLastHealth = targetHealth;
                }
                if (tookDamage) {
                    state.lastCombatActivityTick = encounterTick;
                    state.encounterHadHit = true;
                } else if (state.encounterHadHit && encounterTick - state.lastCombatActivityTick >= settings.getEncounterResetTicks()) {
                    state.encounterHadHit = false;
                    state.lastCombatActivityTick = encounterTick;
                    int reactionDelay = random.nextInt(settings.getFirstEncounterDelayMaxTicks() - settings.getFirstEncounterDelayMinTicks() + 1) + settings.getFirstEncounterDelayMinTicks();
                    state.firstEncounterDelayTicks = reactionDelay == 0 ? 0 : reactionDelay + 1;
                    state.critPriorityChosen = false;
                }
            }
        }
        if (state.firstEncounterDelayTicks > 0) state.firstEncounterDelayTicks--;

        if (target == null) {

            if (state.isDrawingBow) {
                stopUsingBow(bot, state);
            }

            BotNavigation.idleWander(bot);
            return;
        }
        

        BotNavigation.resetIdle(bot.getName().getString());
        

        double distance = bot.distanceTo(target);
        

        float health = bot.getHealth();
        float maxHealth = bot.getMaxHealth();
        float healthPercent = health / maxHealth;
        boolean lowHealth = healthPercent <= settings.getRetreatHealthPercent();
        boolean criticalHealth = healthPercent <= settings.getCriticalHealthPercent();
        

        boolean hasFood = BotUtils.hasFood(bot);
        

        if (state.shieldBroken && System.currentTimeMillis() - state.shieldBrokenTime > 5000) {
            state.shieldBroken = false;
        }
        

        var utilsState = BotUtils.getState(bot.getName().getString());
        
        if (utilsState.isEscapingCobweb) {
            return;
        }
        
        if (utilsState.needsToCollectWater) {
            return;
        }
        
        boolean isEating = utilsState.isEating;
        
        if (isEating && settings.isRetreatEnabled()) {

            state.isRetreating = true;
            if (state.isDrawingBow) {
                stopUsingBow(bot, state);
            }

            BotNavigation.lookAway(bot, target);
            BotNavigation.moveAway(bot, target, 1.2);
            return;
        } else if (isEating) {

            if (state.isDrawingBow) {
                stopUsingBow(bot, state);
            }

        }
        

        if (lowHealth && settings.isAutoPotionEnabled()) {
            if (BotUtils.tryUseHealingPotion(bot, server)) {

                return;
            }
        }
        




        boolean shouldRetreat = settings.isRetreatEnabled() && hasFood && 
                               (criticalHealth || (lowHealth && !state.shieldBroken));
        


        if (shouldRetreat) {
            state.isRetreating = true;
            

            if (settings.isAutoShieldEnabled()) {
                var inventory = bot.getInventory();

                if (!utilsState.isEating && !utilsState.isBlocking) {
                    if (org.stepan1411.pvp_bot.bot.BotUtils.shouldUseMainHandShield(bot)) {
                        org.stepan1411.pvp_bot.bot.BotUtils.equipShieldToMainHand(bot);
                    } else {
                        ItemStack offhandItem = bot.getOffHandStack();
                        if (offhandItem.isEmpty() || !offhandItem.getItem().toString().contains("shield")) {
                            int shieldSlot = findShield(inventory);
                            if (shieldSlot >= 0) {
                                ItemStack shield = inventory.getStack(shieldSlot);
                                inventory.setStack(40, shield);
                                inventory.setStack(shieldSlot, ItemStack.EMPTY);
                            }
                        }
                    }
                }

                if (!state.isUsingShield && state.shieldToggleCooldown <= 0) {
                    if (!utilsState.isEating && !utilsState.isBlocking) {
                        startUsingShield(bot, server);
                        state.isUsingShield = true;
                    }
                }
            }
            

            if (distance < 25.0) {

                BotNavigation.lookAway(bot, target);
                BotNavigation.moveAway(bot, target, 1.5);
            }

            return;
        }
        
        // === RANGED RETREAT: low HP + no food → back up and use bow ===
        boolean shouldRangedRetreat = settings.isRetreatEnabled() && !hasFood &&
                                      healthPercent < 0.5f && hasRangedWeaponInInventory(bot) &&
                                      settings.isRangedEnabled();
        
        if (shouldRangedRetreat) {
            var inv = bot.getInventory();
            int rangedSlot = findRangedWeapon(inv);
            if (rangedSlot >= 0 && hasArrows(inv)) {
                state.isRetreating = true;
                double safeDist = settings.getRangedOptimalRange();
                if (distance < safeDist - 5) {
                    if (state.isDrawingBow) {
                        stopUsingBow(bot, state);
                    }
                    BotNavigation.lookAway(bot, target);
                    BotNavigation.moveAway(bot, target, 1.3);
                    return;
                }
                state.currentMode = CombatState.WeaponMode.RANGED;
            } else {
                state.isRetreating = false;
            }
        } else {
            state.isRetreating = false;
        }
        
 
        if (utilsState.isMending) {
            return;
        }




        selectWeaponMode(bot, state, distance, settings);
        


        boolean shouldLookAt = !utilsState.isThrowingPotion;
        
        if (shouldLookAt && bot.canSee(target) && state.realisticAimDisconnectTicks <= 0) {
            BotNavigation.lookAt(bot, target);
        }
        

        double maxRange = switch (state.currentMode) {
            case MELEE -> settings.getMeleeRange() * 2;
            case RANGED -> settings.getRangedMaxRange();
            case MACE -> settings.getMaceRange() * 2;
            case SPEAR -> settings.getSpearChargeRange();
            case CRYSTAL -> 10.0;
            case ANCHOR -> 10.0;
        };
        
        if (distance > maxRange) {

            BotNavigation.moveToward(bot, target, settings.getMoveSpeed());
            return;
        }
        

        handleMaceDefense(bot, target, settings, server);
        

        switch (state.currentMode) {
            case MELEE -> handleMeleeCombat(bot, target, state, distance, settings, server);
            case RANGED -> handleRangedCombat(bot, target, state, distance, settings, server);
            case MACE -> handleMaceCombat(bot, target, state, distance, settings, server);
            case SPEAR -> handleSpearCombat(bot, target, state, distance, settings, server);
            case CRYSTAL -> {
                boolean handled = BotCrystalPvp.doCrystalPvp(bot, target, settings, server);
                if (!handled) {
                    state.currentMode = CombatState.WeaponMode.MELEE;
                    handleMeleeCombat(bot, target, state, distance, settings, server);
                }
            }
            case ANCHOR -> {
                boolean handled = BotAnchorPvp.doAnchorPvp(bot, target, settings, server);
                if (!handled) {
                    state.currentMode = CombatState.WeaponMode.MELEE;
                    handleMeleeCombat(bot, target, state, distance, settings, server);
                }
            }
        }
    }
    
    
    private static Entity findTarget(ServerPlayerEntity bot, CombatState state, BotSettings settings, net.minecraft.server.MinecraftServer server) {

        if (state.forcedTargetName != null) {
            Entity forced = findEntityByName(bot, state.forcedTargetName, server);
            if (forced != null && forced.isAlive()) {
                if (forced instanceof PlayerEntity player && !settings.isAttackInvincible() && (player.isSpectator() || player.isCreative() || player.isInvulnerable())) {
                    state.forcedTargetName = null;
                } else {
                    double dist = bot.distanceTo(forced);
                    if (dist <= settings.getMaxTargetDistance()) {
                        return forced;
                    }
                }
            }


        }
        

        if (settings.isRevengeEnabled() && state.lastAttacker != null) {

            if (!state.lastAttacker.isRemoved() && state.lastAttacker.isAlive()) {

                if (state.lastAttacker instanceof PlayerEntity lastPlayer) {
                    if (!settings.isAttackInvincible() && (lastPlayer.isSpectator() || lastPlayer.isCreative() || lastPlayer.isInvulnerable())) {
                        state.lastAttacker = null;
                    } else if (!settings.isFriendlyFireEnabled()) {
                        String attackerName = lastPlayer.getName().getString();
                        if (BotFaction.areAllies(bot.getName().getString(), attackerName)) {
                            state.lastAttacker = null;
                        }
                    }
                }
                
                if (state.lastAttacker != null) {
                    double dist = bot.distanceTo(state.lastAttacker);
                    if (dist <= settings.getMaxTargetDistance()) {

                        if (dist <= 10.0) {
                            state.lastAttackTime = System.currentTimeMillis();
                        }
                        return state.lastAttacker;
                    }
                }
            }

            if (state.lastAttacker == null || state.lastAttacker.isRemoved() || !state.lastAttacker.isAlive() || 
                System.currentTimeMillis() - state.lastAttackTime >= 30000) {
                state.lastAttacker = null;
            }
        }
        

        if (settings.isFactionsEnabled()) {
            Entity factionEnemy = findFactionEnemy(bot, settings, server);
            if (factionEnemy != null) {
                return factionEnemy;
            }
        }
        

        if (settings.isAutoTargetEnabled()) {
            return findNearestEnemy(bot, settings, server);
        }
        
        return null;
    }
    
    
    private static Entity findFactionEnemy(ServerPlayerEntity bot, BotSettings settings, net.minecraft.server.MinecraftServer server) {
        String botName = bot.getName().getString();
        String botFaction = BotFaction.getFaction(botName);
        

        if (botFaction == null) return null;
        
        double maxDist = settings.getMaxTargetDistance();
        Entity nearest = null;
        double nearestDist = maxDist + 1;
        
        if (server != null) {
            for (var player : server.getPlayerManager().getPlayerList()) {
                if (player == bot) continue;
                if (!player.isAlive()) continue;
                if (!settings.isAttackInvincible() && (player.isSpectator() || player.isCreative() || player.isInvulnerable())) continue;
                
                String targetName = player.getName().getString();
                

                if (BotFaction.areEnemies(botName, targetName)) {
                    double dist = bot.distanceTo(player);
                    if (dist < nearestDist && dist <= maxDist) {
                        nearestDist = dist;
                        nearest = player;
                    }
                }
            }
        }
        
        return nearest;
    }
    
    private static Entity findEntityByName(ServerPlayerEntity bot, String name, net.minecraft.server.MinecraftServer server) {

        if (server != null) {
            var player = server.getPlayerManager().getPlayer(name);
            if (player != null && player != bot) return player;
        }
        

        if (server != null) {
            for (var world : server.getWorlds()) {
                for (Entity entity : world.iterateEntities()) {
                    if (entity.getName().getString().equalsIgnoreCase(name) && entity != bot) {
                        return entity;
                    }
                }
            }
        }
        return null;
    }
    
    private static Entity findNearestEnemy(ServerPlayerEntity bot, BotSettings settings, net.minecraft.server.MinecraftServer server) {
        double maxDist = settings.getMaxTargetDistance();
        Box searchBox = bot.getBoundingBox().expand(maxDist);
        
        Entity nearest = null;
        double nearestDist = maxDist + 1;
        

        if (server != null) {
            for (var world : server.getWorlds()) {
                for (Entity entity : world.getOtherEntities(bot, searchBox)) {
                    if (!isValidTarget(bot, entity, settings)) continue;
                    
                    double dist = bot.distanceTo(entity);
                    if (dist < nearestDist) {
                        nearestDist = dist;
                        nearest = entity;
                    }
                }
            }
        }
        
        return nearest;
    }
    
    private static boolean isValidTarget(ServerPlayerEntity bot, Entity entity, BotSettings settings) {
        if (entity == bot) return false;
        if (!entity.isAlive()) return false;
        if (!(entity instanceof LivingEntity living)) return false;
        
        String botName = bot.getName().getString();
        

        if (entity instanceof PlayerEntity player) {
            if (!settings.isAttackInvincible() && (player.isSpectator() || player.isCreative() || player.isInvulnerable())) return false;
            
            String targetName = player.getName().getString();
            

            if (settings.isFactionsEnabled()) {

                if (!settings.isFriendlyFireEnabled() && BotFaction.areAllies(botName, targetName)) {
                    return false;
                }

                if (BotFaction.areEnemies(botName, targetName)) {
                    return true;
                }
            }
            

            if (BotManager.getAllBots().contains(targetName)) {
                if (!settings.isTargetOtherBots()) return false;
            } else {
                if (!settings.isTargetPlayers()) return false;
            }
            
            return true;
        }
        

        if (entity instanceof HostileEntity) {
            return settings.isTargetHostileMobs();
        }
        

        if (living instanceof net.minecraft.entity.mob.MobEntity) {
            return settings.isTargetHostileMobs();
        }
        
        return false;
    }

    
    
    private static void selectWeaponMode(ServerPlayerEntity bot, CombatState state, double distance, BotSettings settings) {
        if (state.isRetreating) return;
        if (state.isDrawingBow && settings.isRangedRetreatOnClose()) return;
        var inventory = bot.getInventory();
        Entity target = state.target;
        
        boolean hasMelee = findMeleeWeapon(inventory) >= 0;
        boolean hasRanged = findRangedWeapon(inventory) >= 0;
        boolean hasMace = findMace(inventory) >= 0;
        boolean hasSpear = findSpear(inventory) >= 0;

        // Ordinary weapon selection never chooses a mace. Ground mace attempts
        // are reserved for BotRinex's explicitly timed WCRUN -> mace sequence.
        // Elytra mace remains handled by the independent ElytraMace state machine.
        state.maceGroundChoiceTarget = null;
        state.useGroundMeleeAgainstMace = false;

        double meleeRange = settings.getMeleeRange();
        double rangedMinRange = settings.getRangedMinRange();
        double maceRange = settings.getMaceRange();
        double spearRange = settings.getSpearRange();
        

        if (target != null && BotCrystalPvp.canUseCrystalPvp(bot, target, settings)) {
            state.currentMode = CombatState.WeaponMode.CRYSTAL;
        } else if (target != null && BotAnchorPvp.canUseAnchorPvp(bot, target, settings)) {
            state.currentMode = CombatState.WeaponMode.ANCHOR;
        } else if (hasMelee && distance <= meleeRange * 2) {
            state.currentMode = CombatState.WeaponMode.MELEE;
        } else if (hasSpear && distance <= spearRange && settings.isSpearEnabled()) {
            state.currentMode = CombatState.WeaponMode.SPEAR;
        } else if (!settings.isRangedRetreatOnClose() && hasMelee && distance <= meleeRange * 2) {
            state.currentMode = CombatState.WeaponMode.MELEE;
        } else if (hasRanged && distance > rangedMinRange && settings.isRangedEnabled()) {
            state.currentMode = CombatState.WeaponMode.RANGED;
        } else if (hasSpear && settings.isSpearEnabled()) {
            state.currentMode = CombatState.WeaponMode.SPEAR;
        } else if (hasRanged && settings.isRangedEnabled()) {
            state.currentMode = CombatState.WeaponMode.RANGED;
        } else {
            state.currentMode = CombatState.WeaponMode.MELEE;
        }
    }
    
    
    private static boolean isTargetMaceAttacking(Entity target) {
            if (!(target instanceof PlayerEntity player)) return false;

            // Check if target has mace in main hand
            ItemStack mainHand = player.getMainHandStack();
            boolean hasMace = mainHand.getItem() == Items.MACE;

            if (!hasMace) return false;

            // Check if target is not on ground (in air)
            boolean inAir = !player.isOnGround();
            if (!inAir) return false;

            // Check if target is falling (negative Y velocity) - predict earlier for shield bug
            double velocityY = player.getVelocity().y;

            // Predict mace attack when player is falling down
            // Use -0.08 threshold to catch falling but still give 10+ ticks warning
            // This compensates for vanilla shield bug where shield needs to be raised earlier
            boolean willAttackSoon = velocityY < -0.08; // Only when actually falling

            return willAttackSoon;
        }

    
    
    private static void handleMaceDefense(ServerPlayerEntity bot, Entity target, BotSettings settings, net.minecraft.server.MinecraftServer server) {
        if (!settings.isShieldMace()) {
            return;
        }
        
        var inventory = bot.getInventory();
        var utilsState = BotUtils.getState(bot.getName().getString());
        var combatState = getState(bot.getName().getString());
        

        if (combatState.maceDefenseCooldown > 0) {
            combatState.maceDefenseCooldown--;
        }
        
        boolean isMaceAttacking = isTargetMaceAttacking(target);
        
        if (isMaceAttacking) {

            combatState.maceDefenseCooldown = 20;
            combatState.isMaceDefending = true;
        }
        

        boolean shouldDefend = combatState.isMaceDefending && combatState.maceDefenseCooldown > 0;
        
        if (!shouldDefend) {

            if (combatState.isUsingShield && combatState.isMaceDefending) {
                try {
                    server.getCommandManager().getDispatcher().execute(
                        "player " + bot.getName().getString() + " stop", 
                        server.getCommandSource()
                    );
                } catch (Exception e) {
                    bot.clearActiveItem();
                }
                if (org.stepan1411.pvp_bot.bot.BotUtils.shouldUseMainHandShield(bot)) {
                    org.stepan1411.pvp_bot.bot.BotUtils.unequipShieldFromMainHand(bot);
                }
                combatState.isUsingShield = false;
                combatState.isMaceDefending = false;
            }
            return;
        }
        

        if (!utilsState.isEating) {
            if (org.stepan1411.pvp_bot.bot.BotUtils.shouldUseMainHandShield(bot)) {
                org.stepan1411.pvp_bot.bot.BotUtils.equipShieldToMainHand(bot);
            } else {
                int shieldSlot = findShield(inventory);
                if (shieldSlot < 0) {
                    return;
                }

                if (shieldSlot != 40) {
                    ItemStack shield = inventory.getStack(shieldSlot);
                    ItemStack current = inventory.getStack(40);
                    inventory.setStack(shieldSlot, current);
                    inventory.setStack(40, shield);
                }
            }
        }

        if (!combatState.isUsingShield) {
            try {
                server.getCommandManager().getDispatcher().execute(
                    "player " + bot.getName().getString() + " use continuous", 
                    server.getCommandSource()
                );
            } catch (Exception e) {
                bot.setCurrentHand(Hand.OFF_HAND);
            }
            combatState.isUsingShield = true;
        }
    }
    
    
    private static boolean tryBackstabPositioning(ServerPlayerEntity bot, Entity target, CombatState state, BotSettings settings) {
        if (!bot.getCommandTags().contains("botrinex_backstab")
                || !(target instanceof PlayerEntity opponent) || !opponent.isAlive()) {
            state.backstabAttemptActive = false;
            state.backstabTargetUuid = null;
            return false;
        }

        if (!opponent.getUuid().equals(state.backstabTargetUuid)) {
            state.backstabTargetUuid = opponent.getUuid();
            state.backstabAttemptActive = false;
        }
        if (!state.backstabAttemptActive) {
            if (state.backstabCooldownTicks > 0) return false;
            // Apply the cooldown to failed rolls too, so a low chance stays genuinely occasional.
            state.backstabCooldownTicks = settings.getBackstabCooldownTicks();
            if (random.nextInt(100) >= settings.getBackstabChance()) return false;
            state.backstabAttemptActive = true;
        }

        Vec3d facing = opponent.getRotationVec(1.0f);
        Vec3d flatFacing = new Vec3d(facing.x, 0.0, facing.z);
        if (flatFacing.lengthSquared() < 1.0E-6) return false;
        flatFacing = flatFacing.normalize();

        Vec3d fromTargetToBot = new Vec3d(
            bot.getX() - opponent.getX(), 0.0, bot.getZ() - opponent.getZ());
        if (fromTargetToBot.lengthSquared() < 1.0E-6) return true;
        double behindDot = flatFacing.dotProduct(fromTargetToBot.normalize());

        // A negative dot means the bot is behind the opponent's facing direction.
        if (behindDot <= -0.62) {
            state.backstabAttemptActive = false;
            state.backstabCooldownTicks = settings.getBackstabCooldownTicks();
            return false;
        }

        Vec3d backPosition = new Vec3d(
            opponent.getX() - flatFacing.x * 1.15,
            bot.getY(),
            opponent.getZ() - flatFacing.z * 1.15);
        BotNavigation.moveTowardPosition(bot, backPosition, settings.getMoveSpeed());
        BotNavigation.lookAt(bot, opponent);
        return true;
    }

    private static void handleMeleeCombat(ServerPlayerEntity bot, Entity target, CombatState state, double distance, BotSettings settings, net.minecraft.server.MinecraftServer server) {
        var utilsState = BotUtils.getState(bot.getName().getString());
        if (state.realisticAimDisconnectTicks > 0) return;
        
 
        if (state.isUsingShield && !bot.isBlocking()) {
            state.isUsingShield = false;
        }
        
        if (state.isMaceDefending && state.maceDefenseCooldown > 0) {
 
            lookAtTarget(bot, target);
            return;
        }
        
        if (utilsState.isEating) {
            System.out.println("[COMBAT] " + bot.getName().getString() + " is eating, skipping combat");
            return;
        }

        if (tryBackstabPositioning(bot, target, state, settings)) return;

        var inventory = bot.getInventory();

        // Start a quick 1-3 tick reaction as soon as a player raises their shield.
        if (settings.isShieldBreakEnabled() && distance <= settings.getMeleeRange() + 1.0 &&
            target instanceof PlayerEntity blockingPlayer && blockingPlayer.isBlocking()) {
            if (state.shieldBreakCooldown > 0) state.shieldBreakCooldown--;
            if (state.shieldBreakTarget != blockingPlayer) {
                state.shieldBreakTarget = blockingPlayer;
                state.shieldBreakStartedAt = System.currentTimeMillis();
                state.shieldBreakDelay = -1;
                state.realisticShieldBreakDelayTicks = -1;
                state.realisticShieldBreakRollMade = false;
            }

            // RealisticAimPlus: sometimes reacts more slowly to a close shield on the surface.
            // Sky visibility on both players prevents this behavior from activating underground/in Mole.
            if (!state.realisticShieldBreakRollMade && state.shieldBreakCooldown <= 0) {
                state.realisticShieldBreakRollMade = true;
                boolean surfaceOnly = bot.getEntityWorld().isSkyVisible(bot.getBlockPos())
                    && blockingPlayer.getEntityWorld().isSkyVisible(blockingPlayer.getBlockPos());
                if (settings.isRealisticAimPlusEnabled() && surfaceOnly && distance <= 2.0
                    && state.realisticShieldBreakCooldownTicks <= 0 && random.nextInt(100) < 65) {
                    state.realisticShieldBreakDelayTicks = 15 + random.nextInt(6);
                    state.realisticShieldBreakCooldownTicks = 200 + random.nextInt(201);
                }
                state.shieldBreakDelay = state.realisticShieldBreakDelayTicks >= 0
                    ? state.realisticShieldBreakDelayTicks : 1 + random.nextInt(9);
            } else if (state.shieldBreakDelay < 0 && state.shieldBreakCooldown <= 0) {
                state.shieldBreakDelay = 1 + random.nextInt(9);
            } else if (state.shieldBreakDelay > 0) {
                state.shieldBreakDelay--;
            }
            if (state.shieldBreakDelay == 0 && state.shieldBreakCooldown <= 0) {
                int axeSlot = findAxe(inventory);
                if (axeSlot >= 0) {
                    if (axeSlot >= 9) {
                        ItemStack axe = inventory.getStack(axeSlot);
                        ItemStack current = inventory.getStack(0);
                        inventory.setStack(axeSlot, current);
                        inventory.setStack(0, axe);
                        axeSlot = 0;
                    }
                    org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, axeSlot);
                    lookAtTarget(bot, blockingPlayer);
                    // Bypass attackWithCarpet's random miss chance for shield breaking.
                    bot.swingHand(Hand.MAIN_HAND);
                    bot.attack(blockingPlayer);
                    state.shieldBreakCooldown = 4;
                    state.shieldBreakDelay = -1;
                    if (!blockingPlayer.isBlocking()) {
                        state.shieldBroken = true;
                        state.shieldBrokenTime = System.currentTimeMillis();
                    }
                    return;
                } else {
                    state.shieldBreakDelay = 1 + random.nextInt(9);
                }
            }
        } else {
            if (state.shieldBreakTarget != null && !state.shieldBreakTarget.isBlocking()) {
                state.shieldBroken = true;
                state.shieldBrokenTime = System.currentTimeMillis();
            }
            state.shieldBreakTarget = null;
            state.shieldBreakDelay = -1;
            state.realisticShieldBreakDelayTicks = -1;
            state.realisticShieldBreakRollMade = false;
            state.shieldBreakStartedAt = 0L;
            if (state.shieldBreakCooldown > 0) state.shieldBreakCooldown--;
        }

        if (state.isDrawingBow) {
            stopUsingBow(bot, state);
        }

        // Critical-only mode owns the entire melee attack decision. It deliberately
        // bypasses the legacy attackCooldown / auto-hit / carpet path, which otherwise
        // delays or competes with a falling critical.
        if (settings.isCriticalsEnabled()) {
            state.critPriorityChosen = false;
            state.critPriorityForAttack = false;
            state.critFallTicks = 0;

            // A new fall is available only after the bot has landed.
            if (bot.isOnGround() || bot.getVelocity().y >= 0.0) {
                state.criticalAttackUsedThisFall = false;
            }

            boolean validCriticalFall = !bot.isOnGround()
                && bot.getVelocity().y < -0.05
                && bot.fallDistance > 0.0f
                && !bot.isTouchingWater()
                && !bot.isSubmergedInWater()
                && !touchingCobweb(bot)
                && !bot.hasVehicle();

            if (validCriticalFall && !state.criticalAttackUsedThisFall
                && bot.getAttackCooldownProgress(0.5f) >= 0.85f
                && bot.canSee(target)) {
                if (bot.isSprinting()) bot.setSprinting(false);
                // Mark before invoking attack so another tick cannot duplicate it.
                state.criticalAttackUsedThisFall = true;
                attack(bot, target);
            }
            return;
        }

        state.criticalAttackUsedThisFall = false;

        double meleeRange = settings.getMeleeRange();

        // Automatic cobweb placement is disabled; the separate /bot cobweb command is untouched.

        if (distance > meleeRange) {
            // Do not orbit a target trapped in cobwebs; approach directly so the
            // bot keeps its crosshair on the exposed hitbox instead of circling.
            if (touchingCobweb(target)) {
                BotNavigation.moveToward(bot, target, settings.getMoveSpeed());
            } else {
                BotNavigation.moveTowardCombat(
                    bot,
                    new Vec3d(target.getX(), target.getY(), target.getZ()),
                    settings.getMoveSpeed(),
                    0.0f
                );
            }
        } else if (distance < 1.5) {
            // Stay in the fight at point-blank range; use a lateral correction,
            // not a backward retreat that gives the opponent free space.
            bot.sidewaysSpeed = 0.35f * state.strafeDir;
        }
        

        // === ENEMY ATTACK PREDICTION ===
        if (target instanceof ServerPlayerEntity enemy) {
            state.enemyCooldown--;
            if (state.enemyCooldown < 0) state.enemyCooldown = 0;
            double enemyDist = bot.distanceTo(enemy);
            boolean enemyClosing = enemyDist < state.lastEnemyDist;
            state.lastEnemyDist = enemyDist;
            boolean enemySprinting = enemy.isSprinting();
            boolean inMelee = distance <= meleeRange + 1;

            // Enemy sprinting toward + in range + distance decreasing = about to attack
            if (inMelee && enemySprinting && enemyClosing && state.enemyCooldown <= 0) {
                state.shieldPredictTicks = settings.getShieldRaiseTicks();
                state.shieldHoldTicks = Math.max(6, settings.getShieldRaiseTicks() / 2);
                state.enemyCooldown = 15 + random.nextInt(10);
            }
        }
        if (state.shieldPredictTicks > 0) state.shieldPredictTicks--;
        if (state.shieldFlickerTicks > 0) state.shieldFlickerTicks--;
        if (state.shieldHoldTicks > 0) state.shieldHoldTicks--;

        float healthPercent = bot.getHealth() / bot.getMaxHealth();
        boolean lowHealth = healthPercent < settings.getShieldHealthThreshold();
        boolean willAttack = distance <= meleeRange && state.attackCooldown == 1;

        // Combat shield management (predicts attacks, equips shield)
        boolean isEating = utilsState.isEating;
        boolean holdShield = false;
        if (state.shieldPredictTicks > 0 || state.shieldHoldTicks > 0) {
            holdShield = true;
        } else if (!willAttack && lowHealth) {
            holdShield = true;
        } else if (!willAttack && healthPercent < 0.8f && random.nextFloat() < 0.004f && state.shieldToggleCooldown <= 0) {
            holdShield = true;
            state.shieldFlickerTicks = 3 + random.nextInt(3);
        }
        if (state.shieldFlickerTicks > 0) holdShield = true;

        // Equip shield: main hand (slot 1) when totemPriority, else offhand
        boolean hasShieldInOffhand = bot.getOffHandStack().getItem() == Items.SHIELD;
        if (holdShield && !hasShieldInOffhand && !isEating) {
            if (org.stepan1411.pvp_bot.bot.BotUtils.shouldUseMainHandShield(bot)) {
                org.stepan1411.pvp_bot.bot.BotUtils.equipShieldToMainHand(bot);
            } else {
                int shieldSlot = findShield(inventory);
                if (shieldSlot >= 0) {
                    ItemStack shield = inventory.getStack(shieldSlot);
                    inventory.setStack(40, shield);
                    inventory.setStack(shieldSlot, ItemStack.EMPTY);
                }
            }
        }

        // Toggle shield (only when autoShield is NOT active to avoid double-toggling)
        boolean autoShieldActive = settings.isAutoShieldEnabled() && utilsState.isBlocking;
        if (!autoShieldActive) {
            if (holdShield && !state.isUsingShield && state.shieldToggleCooldown <= 0) {
                if (!isEating) {
                    startUsingShield(bot, server);
                    state.isUsingShield = true;
                }
            } else if (!holdShield && state.isUsingShield && state.shieldToggleCooldown <= 0) {
                stopUsingShield(bot, server);
                state.isUsingShield = false;
                state.shieldToggleCooldown = 5;
            }
        }

        // Restore main hand when not holding shield and totemPriority
        if (!holdShield && org.stepan1411.pvp_bot.bot.BotUtils.shouldUseMainHandShield(bot) && !isEating && !autoShieldActive) {
            org.stepan1411.pvp_bot.bot.BotUtils.unequipShieldFromMainHand(bot);
        }

        if (distance <= meleeRange && state.attackCooldown <= 0) {
            if (!bot.canSee(target)) return;
            if (state.firstEncounterDelayTicks > 0) return;
            if (state.hitSelectDelayTicks > 0) {
                return;
            }
            if (bot.isBlocking() && (state.shieldPredictTicks > 0 || state.shieldHoldTicks > 0 || utilsState.blockHoldTicks > 0)) {
                return;
            }

            if (bot.getAttackCooldownProgress(0.5f) < 1.0f) {
                return;
            }

            // RealisticAimPlus occasionally gives a close-range opponent a fair opening.
            // The health gate is randomized per encounter between 6.5 and 10 hearts.
            boolean realisticAimEligible = settings.isRealisticAimPlusEnabled()
                && target instanceof PlayerEntity
                && distance <= 1.5
                && (bot.isBlocking() || bot.getHealth() <= state.realisticAimHealthThreshold);
            if (realisticAimEligible && state.realisticAimCooldownTicks <= 0) {
                int missChance = state.realisticAimFirstCloseHit ? 50 : 65;
                state.realisticAimFirstCloseHit = false;
                if (random.nextInt(100) < missChance) {
                    state.realisticAimDisconnectTicks = 36; // 1.8 seconds at 20 TPS
                    state.realisticAimCooldownTicks = 140 + random.nextInt(201); // 7-17 seconds
                    float yawOffset = (random.nextBoolean() ? -1.0f : 1.0f)
                        * (18.0f + random.nextFloat() * 22.0f);
                    bot.setYaw(bot.getYaw() + yawOffset);
                    bot.swingHand(Hand.MAIN_HAND);
                    state.attackCooldown = settings.getAttackCooldown();
                    state.critPriorityChosen = false;
                    state.critPriorityForAttack = false;
                    return;
                }
            }

            // Shield breaking is handled independently of the normal attack cooldown above.
            

            int currentSlot = org.stepan1411.pvp_bot.utils.InventoryHelper.getSelectedSlot(inventory);
            ItemStack currentItem = inventory.getStack(currentSlot);
            double currentScore = getMeleeScore(currentItem.getItem(), settings.isPreferSword());
            
            int weaponSlot = findMeleeWeapon(inventory);
            if (weaponSlot >= 0 && weaponSlot < 9) {

                ItemStack newWeapon = inventory.getStack(weaponSlot);
                double newScore = getMeleeScore(newWeapon.getItem(), settings.isPreferSword());
                
                if (newScore > currentScore || currentScore == 0) {
                    org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, weaponSlot);
                }
            }
            

            if (!state.critPriorityChosen) {
                state.critPriorityForAttack = settings.isCriticalsEnabled()
                    && settings.isPrioritizeCritEnabled()
                    && random.nextInt(100) < settings.getPrioritizeCritChance();
                state.critPriorityChosen = true;
            }
            if (state.critPriorityForAttack && !bot.isTouchingWater() && !bot.isSubmergedInWater()) {
                if (bot.isOnGround()) {
                    bot.jump();
                    state.critFallTicks = 0;
                    return;
                } else if (bot.getVelocity().y < -0.05 && bot.fallDistance > 0.0f) {
                    // Critical-only mode always releases sprint while descending so
                    // vanilla can register the hit as a critical.
                    if (bot.isSprinting()) bot.setSprinting(false);
                    int requiredFallTicks = settings.getCriticalFallTicks();
                    state.critFallTicks++;
                    if (state.critFallTicks >= requiredFallTicks) {
                        // A real critical requires an actual descending fall and no sprint.
                        // Never manufacture fall distance: wait for vanilla's real fall state.
                        if (bot.isSprinting()) bot.setSprinting(false);
                        if (bot.fallDistance >= 0.1f) {
                            attack(bot, target);
                        } else {
                            return;
                        }
                        state.critFallTicks = 0;
                        state.critPriorityChosen = false;
                        state.critPriorityForAttack = false;
                        int cooldown = lowHealth ? (int)(settings.getAttackCooldown() * 1.5) : settings.getAttackCooldown();
                        state.attackCooldown = cooldown;
                    }
                }
            } else if (!state.critPriorityForAttack) {
                attackWithCarpet(bot, target, server);
                state.critPriorityChosen = false;
                state.critPriorityForAttack = false;

                int cooldown = lowHealth ? (int)(settings.getAttackCooldown() * 1.5) : settings.getAttackCooldown();
                state.attackCooldown = cooldown;
            }
        } else {
            state.critFallTicks = 0;
            state.critPriorityChosen = false;
            state.critPriorityForAttack = false;

            int currentSlot = org.stepan1411.pvp_bot.utils.InventoryHelper.getSelectedSlot(inventory);
            ItemStack currentItem = inventory.getStack(currentSlot);
            double currentScore = getMeleeScore(currentItem.getItem(), settings.isPreferSword());
            
            int weaponSlot = findMeleeWeapon(inventory);
            if (weaponSlot >= 0 && weaponSlot < 9) {

                ItemStack newWeapon = inventory.getStack(weaponSlot);
                double newScore = getMeleeScore(newWeapon.getItem(), settings.isPreferSword());
                
                if (newScore > currentScore || currentScore == 0) {
                    org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, weaponSlot);
                }
            }
        }
    }
    
    
    private static void handleRangedCombat(ServerPlayerEntity bot, Entity target, CombatState state, double distance, BotSettings settings, net.minecraft.server.MinecraftServer server) {


        if (state.isMaceDefending && state.maceDefenseCooldown > 0) {
            lookAtTarget(bot, target);
            return;
        }

        var utilsState = BotUtils.getState(bot.getName().getString());
        if (utilsState.isEating) {
            return;
        }
        

        if (distance <= settings.getMeleeRange()) {
            if (settings.isRangedRetreatOnClose()) {
                double dx = bot.getX() - target.getX();
                double dz = bot.getZ() - target.getZ();
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > 0) {
                    dx /= dist;
                    dz /= dist;
                    bot.addVelocity(dx * settings.getMoveSpeed() * 0.15, 0, dz * settings.getMoveSpeed() * 0.15);
                }
            } else if (findMeleeWeapon(bot.getInventory()) >= 0) {
                if (state.isDrawingBow) {
                    stopUsingBow(bot, state);
                }
                state.currentMode = CombatState.WeaponMode.MELEE;
                return;
            }
        }
        
        var inventory = bot.getInventory();
        

        int bowSlot = findRangedWeapon(inventory);
        if (bowSlot >= 0 && bowSlot < 9) {
            org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, bowSlot);
        }
        

        if (!hasArrows(inventory)) {

            state.currentMode = CombatState.WeaponMode.MELEE;
            return;
        }
        
        ItemStack weapon = bot.getMainHandStack();
        boolean isCrossbow = weapon.getItem() instanceof CrossbowItem;
        
        if (isCrossbow) {
            handleCrossbowCombat(bot, target, state, distance, settings);
        } else {
            handleBowCombat(bot, target, state, distance, settings);
        }
        

        if (settings.isRangedStrafeEnabled()) {
            state.strafeCooldown--;
            if (state.strafeCooldown <= 0) {
                state.strafeDir = -state.strafeDir;
                state.strafeCooldown = 20 + random.nextInt(20);
            }
            bot.sidewaysSpeed = (float) (settings.getMoveSpeed() * 0.6 * state.strafeDir);
        }

        double minRange = settings.getRangedMinRange();
        if (state.isRetreating) {
            double safeDist = settings.getRangedOptimalRange();
            if (distance < safeDist) {
                double dx = bot.getX() - target.getX();
                double dz = bot.getZ() - target.getZ();
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > 0) {
                    dx /= dist;
                    dz /= dist;
                    bot.addVelocity(dx * settings.getMoveSpeed() * 0.05, 0, dz * settings.getMoveSpeed() * 0.05);
                }
            }
        } else if (distance < minRange) {

            double dx = bot.getX() - target.getX();
            double dz = bot.getZ() - target.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > 0) {
                dx /= dist;
                dz /= dist;
                bot.addVelocity(dx * settings.getMoveSpeed() * 0.05, 0, dz * settings.getMoveSpeed() * 0.05);

            }
        } else if (distance > minRange + 2) {
            BotNavigation.moveToward(bot, target, settings.getMoveSpeed());
        }
    }
    
    private static void handleBowCombat(ServerPlayerEntity bot, Entity target, CombatState state, double distance, BotSettings settings) {
        if (!state.isDrawingBow) {

            bot.setCurrentHand(Hand.MAIN_HAND);
            state.isDrawingBow = true;
            state.bowDrawTicks = 0;
        } else {
            state.bowDrawTicks++;
            

            float drawProgress = Math.min(1.0f, state.bowDrawTicks / 20.0f);
            lookAtTargetWithPrediction(bot, target, drawProgress, settings);

            int minDrawTime = settings.getBowMinDrawTime();
            if (state.bowDrawTicks >= minDrawTime) {

                lookAtTargetWithPrediction(bot, target, drawProgress, settings);
                bot.stopUsingItem();
                state.isDrawingBow = false;
                state.bowDrawTicks = 0;
                state.attackCooldown = 5;
            }
        }
    }
    
    private static void handleCrossbowCombat(ServerPlayerEntity bot, Entity target, CombatState state, double distance, BotSettings settings) {
        ItemStack crossbow = bot.getMainHandStack();
        
        if (CrossbowItem.isCharged(crossbow)) {

            lookAtTargetWithPrediction(bot, target, 1.0f, settings);
            bot.stopUsingItem();
            state.attackCooldown = 5;
            state.isDrawingBow = false;
        } else if (!state.isDrawingBow) {

            bot.setCurrentHand(Hand.MAIN_HAND);
            state.isDrawingBow = true;
            state.bowDrawTicks = 0;
        } else {
            state.bowDrawTicks++;

            if (state.bowDrawTicks >= 25) {
                lookAtTargetWithPrediction(bot, target, 1.0f, settings);
                bot.stopUsingItem();
                state.isDrawingBow = false;
            }
        }
    }
    
    private static void stopUsingBow(ServerPlayerEntity bot, CombatState state) {
        if (state.isDrawingBow) {
            bot.stopUsingItem();
            state.isDrawingBow = false;
            state.bowDrawTicks = 0;
        }
    }
    
    
    private static void handleMaceCombat(ServerPlayerEntity bot, Entity target, CombatState state, double distance, BotSettings settings, net.minecraft.server.MinecraftServer server) {


        if (state.isMaceDefending && state.maceDefenseCooldown > 0) {
            lookAtTarget(bot, target);
            return;
        }

        var utilsState = BotUtils.getState(bot.getName().getString());
        if (utilsState.isEating) {
            return;
        }
        
        var inventory = bot.getInventory();
        
        if (state.isDrawingBow) {
            stopUsingBow(bot, state);
        }
        

        if (!bot.isOnGround()) {
            int maceSlot = findMace(inventory);
            if (maceSlot >= 0 && maceSlot < 9) {
                org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, maceSlot);
            }
            


            double verticalSpeed = bot.getVelocity().y;
            if (verticalSpeed < 0 && distance <= 5.0 && state.attackCooldown <= 0) {

                attackWithCarpet(bot, target, server);
                state.attackCooldown = 1;
            }
            return;
        }
        

        if (bot.isOnGround() && distance <= settings.getMaceRange() && !bot.isTouchingWater() && !bot.isSubmergedInWater()) {

            int windChargeSlot = findWindCharge(inventory);
            
            if (windChargeSlot >= 0) {

                BotUtils.useWindCharge(bot, server);
                bot.jump();
            } else {

                int maceSlot = findMace(inventory);
                if (maceSlot >= 0 && maceSlot < 9) {
                    org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, maceSlot);
                }
                
                bot.jump();
                double dx = target.getX() - bot.getX();
                double dz = target.getZ() - bot.getZ();
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > 0) {
                    dx /= dist;
                    dz /= dist;
                }
                bot.addVelocity(dx * 0.3, 0.3, dz * 0.3);
            }
        }
        

        if (bot.isOnGround() && distance <= 3.5 && state.attackCooldown <= 0) {
            int maceSlot = findMace(inventory);
            if (maceSlot >= 0 && maceSlot < 9) {
                org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, maceSlot);
            }
            attackWithCarpet(bot, target, server);
            state.attackCooldown = settings.getAttackCooldown();
        }
        

        if (distance > settings.getMaceRange()) {
            BotNavigation.moveToward(bot, target, settings.getMoveSpeed());
        }
    }
    
    
    private static void handleSpearCombat(ServerPlayerEntity bot, Entity target, CombatState state, double distance, BotSettings settings, net.minecraft.server.MinecraftServer server) {


        if (state.isMaceDefending && state.maceDefenseCooldown > 0) {
            lookAtTarget(bot, target);
            return;
        }

        var utilsState = BotUtils.getState(bot.getName().getString());
        if (utilsState.isEating) {
            return;
        }
        
        var inventory = bot.getInventory();
        

        if (state.isDrawingBow) {
            stopUsingBow(bot, state);
        }
        

        int spearSlot = findSpear(inventory);
        if (spearSlot >= 0 && spearSlot < 9) {
            org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, spearSlot);
        }
        
        double chargeStartDistance = 10.0;
        double chargeHitDistance = 0.1;
        





        
        if (distance > chargeStartDistance) {

            if (state.isChargingSpear) {
                bot.stopUsingItem();
                state.isChargingSpear = false;
                state.spearChargeTicks = 0;
            }
            BotNavigation.moveToward(bot, target, settings.getMoveSpeed());
            
        } else if (distance > chargeHitDistance) {

            if (!state.isChargingSpear) {

                bot.setCurrentHand(Hand.MAIN_HAND);
                state.isChargingSpear = true;
                state.spearChargeTicks = 0;
            }
            
            state.spearChargeTicks++;
            

            BotNavigation.moveToward(bot, target, settings.getMoveSpeed() * 1.3);
            

            if (state.spearChargeTicks > 60) {

                bot.stopUsingItem();
                state.isChargingSpear = false;
                state.spearChargeTicks = 0;
            }
            
        } else {

            if (state.isChargingSpear) {

                bot.stopUsingItem();
                state.isChargingSpear = false;
                state.spearChargeTicks = 0;

                state.attackCooldown = 0;
            }
            

            BotNavigation.moveAway(bot, target, settings.getMoveSpeed());
        }
    }

    
    private static final java.util.Random random = new java.util.Random();
    
    
    private static void attack(ServerPlayerEntity bot, Entity target) {
        BotSettings settings = BotSettings.get();
        

        if (random.nextInt(100) < settings.getMissChance()) {

            bot.swingHand(Hand.MAIN_HAND);
            return;
        }
        
        bot.attack(target);
        bot.swingHand(Hand.MAIN_HAND);
        BotNavigation.startWtap(bot.getName().getString());
    }
    
    
    private static void attackWithCarpet(ServerPlayerEntity bot, Entity target, net.minecraft.server.MinecraftServer server) {
        BotSettings settings = BotSettings.get();
        
        var utilsState = BotUtils.getState(bot.getName().getString());
        if (!BotUtils.canAttack(bot, utilsState)) {
            System.out.println("[COMBAT] " + bot.getName().getString() + " cannot attack - cobweb escape active");
            bot.swingHand(Hand.MAIN_HAND);
            return;
        }



        if (!settings.isFriendlyFireEnabled() && target instanceof PlayerEntity) {
            String botName = bot.getName().getString();
            String targetName = target.getName().getString();
            if (BotFaction.areAllies(botName, targetName)) {
                System.out.println("[COMBAT] " + bot.getName().getString() + " skipping ally " + targetName);
                bot.swingHand(Hand.MAIN_HAND);
                return;
            }
        }
        

        if (random.nextInt(100) < settings.getMissChance()) {
            try {
                server.getCommandManager().getDispatcher().execute(
                    "player " + bot.getName().getString() + " swinghand", 
                    server.getCommandSource()
                );
            } catch (Exception e) {
                bot.swingHand(Hand.MAIN_HAND);
            }
            return;
        }
        

        if (random.nextInt(100) < settings.getMistakeChance()) {
            float yawOffset = (random.nextFloat() - 0.5f) * 60;
            bot.setYaw(bot.getYaw() + yawOffset);
        }
        

        try {
            server.getCommandManager().getDispatcher().execute(
                "player " + bot.getName().getString() + " attack once", 
                server.getCommandSource()
            );
        } catch (Exception e) {
            bot.swingHand(Hand.MAIN_HAND);
        }
    }
    
    
    private static void startUsingShield(ServerPlayerEntity bot, net.minecraft.server.MinecraftServer server) {
        try {
            server.getCommandManager().getDispatcher().execute(
                "player " + bot.getName().getString() + " use continuous", 
                server.getCommandSource()
            );
        } catch (Exception e) {

            bot.setCurrentHand(Hand.OFF_HAND);
        }
    }
    
    
    private static void stopUsingShield(ServerPlayerEntity bot, net.minecraft.server.MinecraftServer server) {
        try {
            server.getCommandManager().getDispatcher().execute(
                "player " + bot.getName().getString() + " stop", 
                server.getCommandSource()
            );
        } catch (Exception e) {

            bot.clearActiveItem();
        }
    }
    
    
    private static void lookAtTarget(ServerPlayerEntity bot, Entity target) {
        // Shared smooth upper-chest aim; BotNavigation lowers the aim point for head-webs.
        BotNavigation.lookAt(bot, target);
    }
    
    
    private static void lookAwayFromTarget(ServerPlayerEntity bot, Entity target) {
        Vec3d targetPos = target.getEyePos();
        Vec3d botPos = bot.getEyePos();
        

        double dx = botPos.x - targetPos.x;
        double dz = botPos.z - targetPos.z;
        
        double horizontalDist = Math.sqrt(dx * dx + dz * dz);
        
        float yaw = (float) (MathHelper.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        
        bot.setYaw(yaw);
        bot.setPitch(0);
        bot.setHeadYaw(yaw);
    }
    
    
    private static void lookAtTargetWithPrediction(ServerPlayerEntity bot, Entity target, float drawProgress, BotSettings settings) {
        if (!settings.isArrowPredictionEnabled()) {
            lookAtTarget(bot, target);
            return;
        }

        double arrowSpeed = Math.max(0.5, drawProgress * 3.0);

        Vec3d botPos = bot.getEyePos();
        Vec3d targetPos = target.getEyePos();
        Vec3d targetVel = target.getVelocity();

        double dx = targetPos.x - botPos.x;
        double dy = targetPos.y - botPos.y;
        double dz = targetPos.z - botPos.z;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

        double effectiveSpeed = arrowSpeed * 0.95;
        if (effectiveSpeed <= 0) effectiveSpeed = 1.0;

        double flightTime = distance / effectiveSpeed;
        flightTime = Math.min(flightTime, 60);

        double px = targetPos.x + targetVel.x * flightTime;
        double py = targetPos.y + targetVel.y * flightTime;
        double pz = targetPos.z + targetVel.z * flightTime;

        double gravityDrop = 0.5 * 0.05 * flightTime * flightTime;
        py += gravityDrop;

        double aimDx = px - botPos.x;
        double aimDy = py - botPos.y;
        double aimDz = pz - botPos.z;

        double horizontalDist = Math.sqrt(aimDx * aimDx + aimDz * aimDz);

        float yaw = (float) (MathHelper.atan2(aimDz, aimDx) * (180.0 / Math.PI)) - 90.0f;
        float pitch = (float) -(MathHelper.atan2(aimDy, horizontalDist) * (180.0 / Math.PI));

        bot.setYaw(yaw);
        bot.setPitch(pitch);
        bot.setHeadYaw(yaw);
    }

    private static void moveToward(ServerPlayerEntity bot, Entity target, double speed) {
        double botX = bot.getX(), botY = bot.getY(), botZ = bot.getZ();
        double targetX = target.getX(), targetY = target.getY(), targetZ = target.getZ();
        double dx = targetX - botX;
        double dz = targetZ - botZ;
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > 0) {
            dx /= dist;
            dz /= dist;
        }
        
        bot.setSprinting(true);
        bot.forwardSpeed = (float) speed;
        bot.sidewaysSpeed = 0;
        

        if (bot.isOnGround()) {
            bot.addVelocity(dx * speed * 0.1, 0, dz * speed * 0.1);
        }
    }
    
    
    private static void moveAway(ServerPlayerEntity bot, Entity target, double speed) {
        double botX = bot.getX(), botY = bot.getY(), botZ = bot.getZ();
        double targetX = target.getX(), targetY = target.getY(), targetZ = target.getZ();
        double dx = botX - targetX;
        double dz = botZ - targetZ;
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > 0) {
            dx /= dist;
            dz /= dist;
        }
        

        bot.setSprinting(true);
        bot.forwardSpeed = (float) speed;
        
        if (bot.isOnGround()) {
            bot.addVelocity(dx * speed * 0.1, 0, dz * speed * 0.1);
        }
    }
    

    
    private static int findMeleeWeapon(net.minecraft.entity.player.PlayerInventory inventory) {
        BotSettings settings = BotSettings.get();
        boolean preferSword = settings.isPreferSword();
        
        int bestSlot = -1;
        double bestScore = 0;
        
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isEmpty()) continue;
            
            Item item = stack.getItem();
            double score = getMeleeScore(item, preferSword);
            
            if (score > bestScore) {
                bestScore = score;
                bestSlot = i;
            }
        }
        
        return bestSlot;
    }
    
    
    private static int findAxe(net.minecraft.entity.player.PlayerInventory inventory) {
        int bestSlot = -1;
        double bestDamage = 0;
        
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isEmpty()) continue;
            
            Item item = stack.getItem();
            if (item instanceof AxeItem) {
                double damage = getAxeDamage(item);
                if (damage > bestDamage) {
                    bestDamage = damage;
                    bestSlot = i;
                }
            }
        }
        
        return bestSlot;
    }
    
    
    private static int findShield(net.minecraft.entity.player.PlayerInventory inventory) {

        if (inventory.getStack(40).getItem() == Items.SHIELD) return 40;
        

        for (int i = 0; i < 36; i++) {
            if (inventory.getStack(i).getItem() == Items.SHIELD) return i;
        }
        return -1;
    }
    
    private static double getAxeDamage(Item item) {
        if (item == Items.NETHERITE_AXE) return 10;
        if (item == Items.DIAMOND_AXE) return 9;
        if (item == Items.IRON_AXE) return 9;
        if (item == Items.STONE_AXE) return 9;
        if (item == Items.GOLDEN_AXE) return 7;
        if (item == Items.WOODEN_AXE) return 7;
        return 0;
    }
    
    
    private static double getMeleeScore(Item item, boolean preferSword) {
        double baseDamage = getMeleeDamage(item);
        if (baseDamage == 0) return 0;
        

        if (preferSword && isSword(item)) {
            return baseDamage + 5;
        }
        
        return baseDamage;
    }
    
    
    private static boolean isSword(Item item) {
        return item == Items.NETHERITE_SWORD || 
               item == Items.DIAMOND_SWORD || 
               item == Items.IRON_SWORD || 
               item == Items.GOLDEN_SWORD || 
               item == Items.STONE_SWORD || 
               item == Items.WOODEN_SWORD;
    }
    
    private static double getMeleeDamage(Item item) {
        if (item == Items.NETHERITE_SWORD) return 8;
        if (item == Items.NETHERITE_AXE) return 10;
        if (item == Items.DIAMOND_SWORD) return 7;
        if (item == Items.DIAMOND_AXE) return 9;
        if (item == Items.IRON_SWORD) return 6;
        if (item == Items.IRON_AXE) return 9;
        if (item == Items.STONE_SWORD) return 5;
        if (item == Items.STONE_AXE) return 9;
        if (item == Items.GOLDEN_SWORD) return 4;
        if (item == Items.GOLDEN_AXE) return 7;
        if (item == Items.WOODEN_SWORD) return 4;
        if (item == Items.WOODEN_AXE) return 7;
        if (item == Items.TRIDENT) return 9;
        return 0;
    }
    
    private static int findRangedWeapon(net.minecraft.entity.player.PlayerInventory inventory) {

        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() instanceof CrossbowItem) return i;
        }
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() instanceof BowItem) return i;
        }
        return -1;
    }
    
    private static int findMace(net.minecraft.entity.player.PlayerInventory inventory) {
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() == Items.MACE) return i;
        }
        return -1;
    }
    
    private static int findWindCharge(net.minecraft.entity.player.PlayerInventory inventory) {
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() == Items.WIND_CHARGE) return i;
        }
        return -1;
    }
    
    
    private static int findSpear(net.minecraft.entity.player.PlayerInventory inventory) {
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getStack(i);

            String itemName = stack.getItem().toString().toLowerCase();
            if (itemName.contains("spear")) return i;
        }
        return -1;
    }
    
    
    private static boolean hasArrows(net.minecraft.entity.player.PlayerInventory inventory) {
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.getItem() instanceof ArrowItem) return true;
        }
        return false;
    }
    
    private static boolean hasRangedWeaponInInventory(ServerPlayerEntity bot) {
        var inv = bot.getInventory();
        return findRangedWeapon(inv) >= 0;
    }
    

    
    
    public static void setTarget(String botName, String targetName) {
        CombatState state = getState(botName);
        state.forcedTargetName = targetName;
    }
    
    
    public static void clearTarget(String botName) {
        CombatState state = getState(botName);
        state.forcedTargetName = null;
        state.target = null;
        state.lastAttacker = null;
        state.lastAttackTime = 0;
        state.isRetreating = false;
        elytraMaceStates.remove(botName);
        pendingElytraRestore.remove(botName);
        windBurstStates.remove(botName);
    }
    
    
    public static void onBotDamaged(ServerPlayerEntity bot, DamageSource source) {

        Entity attacker = source.getAttacker();
        if (attacker == null) {
            attacker = source.getSource();
        }
        if (attacker == null || attacker == bot) return;
        

        if (!(attacker instanceof LivingEntity)) return;
        
        CombatState state = getState(bot.getName().getString());
        state.lastAttacker = attacker;
        state.lastAttackTime = System.currentTimeMillis();

        String botName = bot.getName().getString();
        if (!elytraMaceStates.containsKey(botName) && !pendingElytraRestore.containsKey(botName) && !windBurstStates.containsKey(botName)) {
            if (attacker instanceof PlayerEntity && attacker.isAlive() && hasElytraMaceItems(bot)) {
                startElytraMace(botName, attacker.getName().getString());
            }
        }
    }
    
    
    public static void onBotHitOpponent(ServerPlayerEntity bot, PlayerEntity opponent) {
        if (bot == null || opponent == null || opponent == bot || !opponent.isAlive()) return;
        CombatState state = getState(bot.getName().getString());
        state.lastHitOpponent = opponent;
        state.lastHitOpponentTime = System.currentTimeMillis();
    }

    private static boolean touchingCobweb(Entity bot) {
        Box box = bot.getBoundingBox();
        int minX = MathHelper.floor(box.minX);
        int minY = MathHelper.floor(box.minY);
        int minZ = MathHelper.floor(box.minZ);
        int maxX = MathHelper.floor(box.maxX);
        int maxY = MathHelper.floor(box.maxY);
        int maxZ = MathHelper.floor(box.maxZ);
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (!bot.getEntityWorld().getBlockState(new BlockPos(x, y, z)).isOf(Blocks.COBWEB)) continue;
                    if (box.intersects(new Box(x, y, z, x + 1, y + 1, z + 1))) return true;
                }
            }
        }
        return false;
    }

    private static void restoreChestplateFromInventory(ServerPlayerEntity bot) {
        var inventory = bot.getInventory();
        ItemStack equipped = inventory.getStack(38);
        for (int slot = 0; slot < 36; slot++) {
            ItemStack candidate = inventory.getStack(slot);
            Item item = candidate.getItem();
            boolean chestplate = item == Items.NETHERITE_CHESTPLATE ||
                item == Items.DIAMOND_CHESTPLATE || item == Items.IRON_CHESTPLATE ||
                item == Items.CHAINMAIL_CHESTPLATE || item == Items.GOLDEN_CHESTPLATE ||
                item == Items.LEATHER_CHESTPLATE;
            if (chestplate) {
                inventory.setStack(38, candidate.copy());
                inventory.setStack(slot, equipped.copy());
                return;
            }
        }
    }

    private static void storeItemSafely(ServerPlayerEntity bot, ItemStack stack) {
        var inventory = bot.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            if (inventory.getStack(slot).isEmpty()) {
                inventory.setStack(slot, stack.copy());
                return;
            }
        }
        bot.dropItem(stack.copy(), true, true);
    }

    private static int findCobweb(net.minecraft.entity.player.PlayerInventory inventory) {
        for (int i = 0; i < 36; i++) {
            if (inventory.getStack(i).getItem() == Items.COBWEB) return i;
        }
        return -1;
    }

    private static boolean tryPlaceCobweb(ServerPlayerEntity bot, Entity target, net.minecraft.server.MinecraftServer server) {
        CombatState state = getState(bot.getName().getString());
        if (state.isPlacingCobweb) return false;
        var inventory = bot.getInventory();
        int slot = findCobweb(inventory);
        if (slot < 0 || target.getEntityWorld().getBlockState(target.getBlockPos()).isOf(Blocks.COBWEB)) return false;
        if (slot >= 9) {
            ItemStack web = inventory.getStack(slot);
            ItemStack displaced = inventory.getStack(0);
            inventory.setStack(0, web);
            inventory.setStack(slot, displaced);
            slot = 0;
        }
        org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, slot);
        state.isPlacingCobweb = true;
        state.cobwebPlaceTicks = 0;
        return true;
    }

    private static void handleCobwebPlacement(ServerPlayerEntity bot, Entity target, CombatState state,
                                               net.minecraft.server.MinecraftServer server) {
        state.cobwebPlaceTicks++;
        Vec3d targetFeet = new Vec3d(target.getX(), target.getY() - 0.5, target.getZ());
        Vec3d eye = bot.getEyePos();
        double dx = targetFeet.x - eye.x, dy = targetFeet.y - eye.y, dz = targetFeet.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        float pitch = (float) -(Math.atan2(dy, horizontal) * (180.0 / Math.PI));
        bot.setYaw(yaw);
        bot.setPitch(pitch);
        bot.setHeadYaw(yaw);

        if (state.cobwebPlaceTicks % 2 == 0 && state.cobwebPlaceTicks <= 6) {
            try {
                server.getCommandManager().getDispatcher().execute(
                    "player " + bot.getName().getString() + " use once", server.getCommandSource());
            } catch (Exception ignored) {}
        }
        if (state.cobwebPlaceTicks >= 8) {
            state.isPlacingCobweb = false;
            state.cobwebPlaceTicks = 0;
            state.cobwebCooldown = 20;
        }
    }

    private static void tickCobwebWaterIllusion(ServerPlayerEntity bot, CombatState state) {
        var world = bot.getEntityWorld();
        var inventory = bot.getInventory();

        // The temporary water is an escape illusion, not a permanent world edit.
        if (state.cobwebWaterRemoveTicks > 0 && --state.cobwebWaterRemoveTicks == 0) {
            BlockPos pos = state.cobwebWaterPos;
            if (pos != null && world.getBlockState(pos).isOf(Blocks.WATER)) {
                world.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
                world.playSound(null, pos, SoundEvents.ITEM_BUCKET_FILL, SoundCategory.BLOCKS, 1.0f, 1.0f);
            }
            state.cobwebWaterPos = null;
            state.cobwebWaterRemoveTicks = -1;
        }

        // Fake the normal empty-bucket interval, then restore the water bucket.
        if (state.waterBucketRestoreTicks > 0 && --state.waterBucketRestoreTicks == 0) {
            int slot = state.waterBucketRestoreSlot;
            boolean restored = false;
            if (slot >= 0 && slot < 36 && inventory.getStack(slot).isOf(Items.BUCKET)) {
                inventory.setStack(slot, new ItemStack(Items.WATER_BUCKET));
                restored = true;
            }
            if (!restored) {
                // If another action moved the temporary empty bucket, restore
                // that bucket in its new slot instead of creating a duplicate.
                for (int i = 0; i < 36; i++) {
                    if (inventory.getStack(i).isOf(Items.BUCKET)) {
                        inventory.setStack(i, new ItemStack(Items.WATER_BUCKET));
                        restored = true;
                        break;
                    }
                }
            }
            state.waterBucketRestoreSlot = -1;
        }

        boolean touching = touchingCobweb(bot);
        if (!touching) {
            // A new web entry starts a fresh escape attempt; no stale cooldown.
            state.wasTouchingCobwebForWater = false;
            state.waterEscapeAttemptedThisWeb = false;
            state.cobwebWaterDelay = -1;
            state.cobwebWaterCooldown = 0;
            return;
        }
        if (!state.wasTouchingCobwebForWater) {
            state.wasTouchingCobwebForWater = true;
            state.waterEscapeAttemptedThisWeb = false;
            state.cobwebWaterDelay = -1;
            state.cobwebWaterCooldown = 0;
        }
        // One water-out attempt per web entry. It can trigger again only after
        // the bot has escaped and later becomes webbed again.
        if (state.waterEscapeAttemptedThisWeb) return;

        int bucketSlot = -1;
        for (int i = 0; i < 36; i++) {
            if (inventory.getStack(i).isOf(Items.WATER_BUCKET)) { bucketSlot = i; break; }
        }
        if (bucketSlot < 0) {
            state.cobwebWaterDelay = -1;
            return;
        }

        if (state.cobwebWaterDelay < 0) {
            state.cobwebWaterDelay = getCobwebWaterDelay(bot, state);
            return;
        }
        if (--state.cobwebWaterDelay > 0) return;

        BlockPos placePos = findAirBesideIntersectingCobweb(bot);
        if (placePos == null) {
            state.cobwebWaterDelay = getCobwebWaterDelay(bot, state);
            return;
        }

        if (bucketSlot >= 9) {
            ItemStack bucket = inventory.getStack(bucketSlot);
            ItemStack displaced = inventory.getStack(0);
            inventory.setStack(0, bucket);
            inventory.setStack(bucketSlot, displaced);
            bucketSlot = 0;
        }
        org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, bucketSlot);
        bot.setPitch(90.0f);

        if (world.getBlockState(placePos).isAir()) {
            world.setBlockState(placePos, Blocks.WATER.getDefaultState(), 3);
            world.playSound(null, placePos, SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 1.0f, 1.0f);
            state.cobwebWaterPos = placePos.toImmutable();
            int denseWebCount = countCobwebsNear(bot, 2);
            int nearbyWebCount = countCobwebsNear(bot, 3);
            state.cobwebWaterRemoveTicks = denseWebCount >= 2 ? 16 : (nearbyWebCount <= 1 ? 8 : 14);
            state.waterBucketRestoreSlot = bucketSlot;
            state.waterBucketRestoreTicks = 14;
            inventory.setStack(bucketSlot, new ItemStack(Items.BUCKET));
            state.waterEscapeAttemptedThisWeb = true;
        }
        state.cobwebWaterDelay = -1;
    }

    private static int countCobwebsNear(ServerPlayerEntity bot, int radius) {
        BlockPos center = bot.getBlockPos();
        var world = bot.getEntityWorld();
        int count = 0;
        int radiusSquared = radius * radius;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x * x + y * y + z * z > radiusSquared) continue;
                    if (world.getBlockState(center.add(x, y, z)).isOf(Blocks.COBWEB)) count++;
                }
            }
        }
        return count;
    }

    private static int getCobwebWaterDelay(ServerPlayerEntity bot, CombatState state) {
        PlayerEntity opponent = getRecentOpponent(state);
        // Keep the original long delay when both fighters are trapped in webs.
        if (opponent instanceof ServerPlayerEntity serverOpponent
            && opponent.isAlive() && touchingCobweb(serverOpponent)) {
            return 10 + random.nextInt(16);
        }
        // Only the bot is webbed: cut the normal 10-25 tick wait approximately in half.
        return 5 + random.nextInt(8);
    }

    private static boolean shouldFightFromCobweb(ServerPlayerEntity bot, CombatState state) {
        PlayerEntity opponent = getRecentOpponent(state);
        return opponent != null && opponent.isAlive()
            && bot.distanceTo(opponent) <= 3.0
            && opponent.getHealth() <= 8.0f;
    }

    private static BlockPos findAirBesideIntersectingCobweb(ServerPlayerEntity bot) {
        Box box = bot.getBoundingBox();
        var world = bot.getEntityWorld();
        for (int x = MathHelper.floor(box.minX); x <= MathHelper.floor(box.maxX); x++) {
            for (int y = MathHelper.floor(box.minY); y <= MathHelper.floor(box.maxY); y++) {
                for (int z = MathHelper.floor(box.minZ); z <= MathHelper.floor(box.maxZ); z++) {
                    BlockPos web = new BlockPos(x, y, z);
                    if (!world.getBlockState(web).isOf(Blocks.COBWEB)) continue;
                    BlockPos[] candidates = {
                        web.up(), web.north(), web.south(), web.east(), web.west(),
                        web.up().north(), web.up().south(), web.up().east(), web.up().west(),
                        bot.getBlockPos().up()
                    };
                    for (BlockPos candidate : candidates) {
                        if (world.getBlockState(candidate).isAir()) return candidate.toImmutable();
                    }
                }
            }
        }
        return null;
    }

    private static boolean handleHeadCobwebMining(ServerPlayerEntity bot,
            net.minecraft.server.MinecraftServer server, CombatState state) {
        Box body = bot.getBoundingBox();
        Box head = new Box(body.minX, body.minY + bot.getHeight() * 0.55, body.minZ,
            body.maxX, body.maxY, body.maxZ);
        BlockPos webPos = null;
        for (int x = MathHelper.floor(head.minX); x <= MathHelper.floor(head.maxX) && webPos == null; x++) {
            for (int y = MathHelper.floor(head.minY); y <= MathHelper.floor(head.maxY) && webPos == null; y++) {
                for (int z = MathHelper.floor(head.minZ); z <= MathHelper.floor(head.maxZ); z++) {
                    BlockPos candidate = new BlockPos(x, y, z);
                    if (bot.getEntityWorld().getBlockState(candidate).isOf(Blocks.COBWEB) &&
                        head.intersects(new Box(x, y, z, x + 1, y + 1, z + 1))) {
                        webPos = candidate;
                        break;
                    }
                }
            }
        }

        if (webPos == null) {
            state.headCobwebTicks = 0;
            state.headCobwebMiningStopped = false;
            return false;
        }
        // Do not turn toward/mining-tap the web when a low-health opponent is in melee range.
        // Returning false lets BotCombat's existing automatic attack logic handle the fight.
        if (shouldFightFromCobweb(bot, state)) return false;
        // Low health or a completed mining attempt must release control to combat AI.
        // Never keep returning true forever while the head remains webbed.
        if (bot.getHealth() < 10.0f || state.headCobwebMiningStopped) return false;

        state.headCobwebTicks++;
        BotNavigation.lookAtPosition(bot, Vec3d.ofCenter(webPos));
        try {
            server.getCommandManager().getDispatcher().execute(
                "player " + bot.getName().getString() + " attack once", server.getCommandSource());
        } catch (Exception ignored) {
            bot.swingHand(Hand.MAIN_HAND);
        }
        if (state.headCobwebTicks >= 40) state.headCobwebMiningStopped = true;
        return true;
    }

    private static boolean opponentHasElytraMaceGear(PlayerEntity opponent) {
        var inventory = opponent.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            Item item = inventory.getStack(slot).getItem();
            if (item == Items.MACE || item == Items.ELYTRA) return true;
        }
        return false;
    }

    private static PlayerEntity getRecentOpponent(CombatState state) {
        long now = System.currentTimeMillis();
        boolean incomingRecent = state.lastAttacker instanceof PlayerEntity &&
            state.lastAttacker.isAlive() && now - state.lastAttackTime <= 15000;
        boolean outgoingRecent = state.lastHitOpponent != null &&
            state.lastHitOpponent.isAlive() && now - state.lastHitOpponentTime <= 15000;
        if (!incomingRecent && !outgoingRecent) return null;
        if (outgoingRecent && (!incomingRecent || state.lastHitOpponentTime >= state.lastAttackTime)) {
            return state.lastHitOpponent;
        }
        return (PlayerEntity) state.lastAttacker;
    }

    private static boolean handleAntiElytraMaceEscape(ServerPlayerEntity bot, net.minecraft.server.MinecraftServer server) {
        String botName = bot.getName().getString();
        if (touchingCobweb(bot)) {
            antiElytraMaceStates.remove(botName);
            return false;
        }

        CombatState combat = getState(botName);
        PlayerEntity opponent = getRecentOpponent(combat);
        if (opponent == null || !opponent.isAlive() || bot.distanceTo(opponent) > 40.0 ||
            !opponentHasElytraMaceGear(opponent) ||
            (!bot.isOnGround() && !antiElytraMaceStates.containsKey(botName))) {
            antiElytraMaceStates.remove(botName);
            return false;
        }

        AntiElytraMaceState state = antiElytraMaceStates.computeIfAbsent(botName, k -> new AntiElytraMaceState());
        state.ticks++;
        if (state.ticks > 24 || state.uses >= state.maxUses) {
            antiElytraMaceStates.remove(botName);
            return false;
        }

        try {
            // Keep the two-tick jump sequence, then vary the rocket timing by 1-3 ticks.
            if (state.ticks == 1 || state.ticks == 2) {
                server.getCommandManager().getDispatcher().execute(
                    "player " + botName + " jump once", server.getCommandSource());
                if (state.ticks == 2) {
                    state.nextActionTick = state.ticks + 1 + random.nextInt(9);
                }
                return true;
            }

            if (!state.fireworkSelected && state.ticks >= state.nextActionTick) {
                int rocketSlot = -1;
                for (int slot = 0; slot < 9; slot++) {
                    if (bot.getInventory().getStack(slot).getItem() == Items.FIREWORK_ROCKET) {
                        rocketSlot = slot;
                        break;
                    }
                }
                if (rocketSlot < 0) {
                    for (int slot = 9; slot < 36; slot++) {
                        if (bot.getInventory().getStack(slot).getItem() == Items.FIREWORK_ROCKET) {
                            ItemStack rocket = bot.getInventory().getStack(slot);
                            ItemStack displaced = bot.getInventory().getStack(0);
                            bot.getInventory().setStack(0, rocket);
                            bot.getInventory().setStack(slot, displaced);
                            rocketSlot = 0;
                            break;
                        }
                    }
                }
                if (rocketSlot < 0) {
                    antiElytraMaceStates.remove(botName);
                    return false;
                }

                state.selectedSlot = rocketSlot;
                bot.setPitch(-90.0f);
                server.getCommandManager().getDispatcher().execute(
                    "player " + botName + " hotbar " + (rocketSlot + 1), server.getCommandSource());
                state.fireworkSelected = true;
                state.nextActionTick = state.ticks + 1 + random.nextInt(3);
                return true;
            }

            if (state.fireworkSelected && state.ticks >= state.nextActionTick) {
                server.getCommandManager().getDispatcher().execute(
                    "player " + botName + " use once", server.getCommandSource());
                state.uses++;
                if (state.uses >= state.maxUses) {
                    antiElytraMaceStates.remove(botName);
                    return false;
                }
                state.nextActionTick = state.ticks + 1 + random.nextInt(3);
                return true;
            }
        } catch (Exception ignored) {
            antiElytraMaceStates.remove(botName);
            return false;
        }

        return true;
    }

    public static Entity getTarget(String botName) {
        return getState(botName).target;
    }

    // ========== ELYTRA MACE HANDLER ==========

    private static boolean hasElytraMaceItems(ServerPlayerEntity bot) {
        var inv = bot.getInventory();
        boolean hasElytra = false;
        boolean hasFireworks = false;
        boolean hasMace = false;
        for (int i = 0; i < 41; i++) {
            Item item = inv.getStack(i).getItem();
            if (item == Items.ELYTRA) hasElytra = true;
            if (item == Items.FIREWORK_ROCKET) hasFireworks = true;
            if (item == Items.MACE) hasMace = true;
        }
        return hasElytra && hasFireworks && hasMace;
    }

    private static void handleElytraMace(ServerPlayerEntity bot, net.minecraft.server.MinecraftServer server) {
        String botName = bot.getName().getString();
        ElytraMaceState state = elytraMaceStates.get(botName);
        if (state == null) return;

        var inventory = bot.getInventory();
        state.tickCounter++;
        state.totalTicks++;

        if (state.totalTicks > 300) {
            elytraMaceStates.remove(botName);
            return;
        }

        if (state.phase < 6) {
            boolean hasFireworks = false;
            for (int i = 0; i < 41; i++) {
                if (inventory.getStack(i).getItem() == Items.FIREWORK_ROCKET) {
                    hasFireworks = true;
                    break;
                }
            }
            if (!hasFireworks) {
                elytraMaceStates.remove(botName);
                return;
            }
        }

        Entity currentTarget = server.getPlayerManager().getPlayer(state.targetName);
        if (currentTarget == null || !currentTarget.isAlive()) {
            elytraMaceStates.remove(botName);
            return;
        }

        switch (state.phase) {
            case 0: {
                try {
                    server.getCommandManager().getDispatcher().execute(
                        "player " + botName + " stop",
                        server.getCommandSource()
                    );
                } catch (Exception ignored) {}
                for (int i = 0; i < 41; i++) {
                    if (inventory.getStack(i).getItem() == Items.ELYTRA) {
                        if (i != 38) {
                            ItemStack elytra = inventory.getStack(i);
                            ItemStack current38 = inventory.getStack(38);
                            inventory.setStack(i, current38);
                            inventory.setStack(38, elytra);
                        }
                        break;
                    }
                }
                // Do not start the takeoff sequence unless the Elytra is actually equipped.
                if (inventory.getStack(38).getItem() != Items.ELYTRA) {
                    elytraMaceStates.remove(botName);
                    return;
                }
                state.phase = 1;
                state.tickCounter = 0;
                break;
            }
            case 1: {
                for (int i = 0; i < 41; i++) {
                    if (inventory.getStack(i).getItem() == Items.FIREWORK_ROCKET) {
                        if (i != 0) {
                            ItemStack rocket = inventory.getStack(i);
                            ItemStack current = inventory.getStack(0);
                            inventory.setStack(i, current);
                            inventory.setStack(0, rocket);
                        }
                        org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, 0);
                        break;
                    }
                }
                state.phase = 2;
                state.tickCounter = 0;
                break;
            }
            case 2: {
                if (inventory.getStack(38).getItem() != Items.ELYTRA) {
                    elytraMaceStates.remove(botName);
                    return;
                }
                int rocketSlot = -1;
                for (int i = 0; i < 36; i++) {
                    if (inventory.getStack(i).getItem() == Items.FIREWORK_ROCKET) {
                        rocketSlot = i;
                        break;
                    }
                }
                if (rocketSlot < 0) {
                    elytraMaceStates.remove(botName);
                    return;
                }
                if (rocketSlot >= 9) {
                    ItemStack rocket = inventory.getStack(rocketSlot);
                    ItemStack displaced = inventory.getStack(0);
                    inventory.setStack(0, rocket);
                    inventory.setStack(rocketSlot, displaced);
                    rocketSlot = 0;
                }
                org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, rocketSlot);
                bot.setPitch(-90.0f);
                try {
                    server.getCommandManager().getDispatcher().execute(
                        "player " + botName + " jump once", server.getCommandSource());
                } catch (Exception ignored) {}
                state.phaseStartY = bot.getY();
                state.phase = 3;
                state.tickCounter = 0;
                break;
            }
            case 3: {
                // Second jump on the next tick; rocket is used one tick after that.
                if (inventory.getStack(38).getItem() != Items.ELYTRA) {
                    elytraMaceStates.remove(botName);
                    return;
                }
                org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, 0);
                try {
                    server.getCommandManager().getDispatcher().execute(
                        "player " + botName + " jump once", server.getCommandSource());
                } catch (Exception ignored) {}
                state.phase = 5;
                state.tickCounter = 0;
                break;
            }
            case 4: {
                state.phase = 5;
                state.tickCounter = 0;
                break;
            }
            case 5: {
                org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, 0);
                if (state.tickCounter >= 1) {
                    try {
                        server.getCommandManager().getDispatcher().execute(
                            "player " + botName + " use once",
                            server.getCommandSource()
                        );
                    } catch (Exception ignored) {}
                    state.phase = 6;
                    state.tickCounter = 0;
                }
                break;
            }
            case 6: {
                if (state.tickCounter >= 10) {
                    state.phase = 7;
                    state.tickCounter = 0;
                }
                break;
            }
            case 7: {
                state.savedElytra = inventory.getStack(38).copy();
                if (inventory.getStack(38).getItem() == Items.ELYTRA) {
                    inventory.setStack(38, ItemStack.EMPTY);
                }
                for (int i = 0; i < 41; i++) {
                    ItemStack stack = inventory.getStack(i);
                    if (stack.isEmpty()) continue;
                    Item item = stack.getItem();
                    boolean isChestplate = item == Items.NETHERITE_CHESTPLATE ||
                        item == Items.DIAMOND_CHESTPLATE ||
                        item == Items.IRON_CHESTPLATE ||
                        item == Items.CHAINMAIL_CHESTPLATE ||
                        item == Items.GOLDEN_CHESTPLATE ||
                        item == Items.LEATHER_CHESTPLATE;
                    if (isChestplate) {
                        inventory.setStack(38, stack.copy());
                        inventory.setStack(i, ItemStack.EMPTY);
                        break;
                    }
                }
                state.phase = 8;
                state.tickCounter = 0;
                break;
            }
            case 8: {
                if (state.tickCounter >= 1) {
                    state.phase = 9;
                    state.tickCounter = 0;
                }
                break;
            }
            case 9: {
                if (!state.savedElytra.isEmpty()) {
                    ItemStack current38 = inventory.getStack(38);
                    boolean isChestplate = current38.getItem() == Items.NETHERITE_CHESTPLATE ||
                        current38.getItem() == Items.DIAMOND_CHESTPLATE ||
                        current38.getItem() == Items.IRON_CHESTPLATE ||
                        current38.getItem() == Items.CHAINMAIL_CHESTPLATE ||
                        current38.getItem() == Items.GOLDEN_CHESTPLATE ||
                        current38.getItem() == Items.LEATHER_CHESTPLATE;
                    if (isChestplate) {
                        boolean placed = false;
                        for (int i = 0; i < 38; i++) {
                            if (inventory.getStack(i).isEmpty()) {
                                inventory.setStack(i, current38.copy());
                                placed = true;
                                break;
                            }
                        }
                        if (!placed) {
                            bot.dropItem(current38.copy(), true, true);
                        }
                    }
                    inventory.setStack(38, state.savedElytra.copy());
                }
                state.phase = 10;
                state.tickCounter = 0;
                break;
            }
            case 10: {
                org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, 0);
                if (state.tickCounter >= 2) {
                    try {
                        server.getCommandManager().getDispatcher().execute(
                            "player " + botName + " jump once",
                            server.getCommandSource()
                        );
                    } catch (Exception ignored) {}
                    state.phase = 11;
                    state.tickCounter = 0;
                }
                break;
            }
            case 11: {
                Entity targetEntity = server.getPlayerManager().getPlayer(state.targetName);
                if (targetEntity != null && targetEntity.isAlive()) {
                    lookAtTarget(bot, targetEntity);
                    BotNavigation.moveToward(bot, targetEntity, 1.0);
                    double dist = bot.distanceTo(targetEntity);
                    if (dist <= 8.0) {
                        ItemStack chestSlot = inventory.getStack(38);
                        if (chestSlot.getItem() == Items.ELYTRA) {
                            inventory.setStack(38, ItemStack.EMPTY);
                            pendingElytraRestore.put(botName, chestSlot.copy());
                            int maceSlot = findMace(inventory);
                            if (maceSlot >= 0) {
                                if (maceSlot >= 9) {
                                    ItemStack mace = inventory.getStack(maceSlot);
                                    ItemStack slot0 = inventory.getStack(0);
                                    inventory.setStack(maceSlot, slot0);
                                    inventory.setStack(0, mace);
                                    maceSlot = 0;
                                }
                                org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, maceSlot);
                            }
                            state.windBurstDelay = 0;
                        } else {
                            state.windBurstDelay++;
                            if (state.windBurstDelay >= 3) {
                                lookAtTarget(bot, targetEntity);
                                attackWithCarpet(bot, targetEntity, server);
                                CombatState combatState = getState(botName);
                                combatState.forcedTargetName = state.targetName;
                                if (hasWindBurstMace(bot)) {
                                    startWindBurst(botName, state.targetName);
                                }
                                elytraMaceStates.remove(botName);
                            }
                        }
                    }
                } else {
                    elytraMaceStates.remove(botName);
                }
                break;
            }
        }
    }

    // ========== WIND BURST HANDLER ==========

    private static void handleWindBurst(ServerPlayerEntity bot, net.minecraft.server.MinecraftServer server) {
        String botName = bot.getName().getString();
        WindBurstState state = windBurstStates.get(botName);
        if (state == null) {
            return;
        }

        net.minecraft.entity.player.PlayerInventory inventory = bot.getInventory();
        state.tickCounter++;

        if (state.tickCounter > 200) {
            windBurstStates.remove(botName);
            pendingElytraRestore.remove(botName);
            return;
        }

        Entity target = server.getPlayerManager().getPlayer(state.targetName);
        if (target == null || !target.isAlive()) {
            windBurstStates.remove(botName);
            return;
        }

        switch (state.phase) {
            case 0: {
                if (state.tickCounter >= 10) {
                    state.phase = 1;
                    state.tickCounter = 0;
                }
                break;
            }
            case 1: {
                ItemStack savedElytra = pendingElytraRestore.remove(botName);
                if (savedElytra != null && !savedElytra.isEmpty()) {
                    inventory.setStack(38, savedElytra.copy());
                } else {
                    for (int i = 0; i < 41; i++) {
                        if (inventory.getStack(i).getItem() == Items.ELYTRA) {
                            if (i != 38) {
                                ItemStack elytra = inventory.getStack(i);
                                ItemStack current38 = inventory.getStack(38);
                                inventory.setStack(i, current38);
                                inventory.setStack(38, elytra);
                            }
                            break;
                        }
                    }
                }
                try {
                    server.getCommandManager().getDispatcher().execute(
                        "player " + botName + " jump once",
                        server.getCommandSource()
                    );
                } catch (Exception ignored) {}
                state.phase = 2;
                state.tickCounter = 0;
                break;
            }
            case 2: {
                    if (state.tickCounter >= 1) {
                        boolean foundFirework = false;
                        for (int i = 0; i < 41; i++) {
                            if (inventory.getStack(i).getItem() == Items.FIREWORK_ROCKET) {
                                if (i != 0) {
                                    ItemStack rocket = inventory.getStack(i);
                                    ItemStack current = inventory.getStack(0);
                                    inventory.setStack(i, current);
                                    inventory.setStack(0, rocket);
                                }
                                org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, 0);
                                foundFirework = true;
                                break;
                            }
                        }
                        if (!foundFirework) {
                            windBurstStates.remove(botName);
                            break;
                        }
                        lookAtTarget(bot, target);
                        try {
                            server.getCommandManager().getDispatcher().execute(
                                "player " + botName + " use once",
                                server.getCommandSource()
                            );
                        } catch (Exception ignored) {}
                        state.phase = 3;
                        state.tickCounter = 0;
                    }
                break;
            }
            case 3: {
                double dist = bot.distanceTo(target);
                BotNavigation.moveToward(bot, target, 1.0);

                if (dist <= 6.0) {
                    lookAtTarget(bot, target);
                    ItemStack chestSlot = inventory.getStack(38);
                    if (chestSlot.getItem() == Items.ELYTRA) {
                        inventory.setStack(38, ItemStack.EMPTY);
                        pendingElytraRestore.put(botName, chestSlot.copy());

                        int maceSlot = findMace(inventory);
                        if (maceSlot >= 0) {
                            if (maceSlot >= 9) {
                                ItemStack mace = inventory.getStack(maceSlot);
                                ItemStack slot0 = inventory.getStack(0);
                                inventory.setStack(maceSlot, slot0);
                                inventory.setStack(0, mace);
                                maceSlot = 0;
                            }
                            org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, maceSlot);
                        }

                        if (bot.fallDistance < 1.5f) {
                            try {
                                server.getCommandManager().getDispatcher().execute(
                                    "player " + botName + " attack once",
                                    server.getCommandSource()
                                );
                            } catch (Exception ignored) {}
                            windBurstStates.remove(botName);
                            break;
                        }
                    }

                    try {
                        server.getCommandManager().getDispatcher().execute(
                            "player " + botName + " attack once",
                            server.getCommandSource()
                        );
                    } catch (Exception ignored) {}
                } else {
                    BotNavigation.lookAtPosition(bot, new Vec3d(target.getX(), target.getY() + 3, target.getZ()));
                    if (inventory.getStack(38).getItem() != Items.ELYTRA) {
                        state.phase = 0;
                        state.tickCounter = 0;
                    }
                }
                break;
            }
        }
    }
}
