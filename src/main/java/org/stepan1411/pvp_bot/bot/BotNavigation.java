package org.stepan1411.pvp_bot.bot;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.VineBlock;
import net.minecraft.block.FallingBlock;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;

public class BotNavigation {

    private static final Map<String, NavigationState> navStates = new HashMap<>();

    public static class NavigationState {
        public int stuckTicks = 0;
        public Vec3d lastPosition = null;
        public int avoidDirection = 0;
        public int avoidTicks = 0;
        public int jumpCooldown = 0;

        public Vec3d spawnPosition = null;
        public Vec3d wanderTarget = null;
        public int wanderCooldown = 0;
        public int idleTicks = 0;

        public java.util.LinkedList<Vec3d> pathHistory = new java.util.LinkedList<>();
        public static final int MAX_PATH_HISTORY = 15;

        // Strafe
        public int strafeDir = 1;
        public int strafeTicks = 0;

        // W-tap
        public boolean wtapActive = false;
        public boolean stapActive = false;
        public int tapCooldownTicks = 0;

        // Short lateral recovery after a confirmed incoming hit.
        public int knockbackTicks = 0;
        public int knockbackDirection = 1;
        public int recoveryCooldown = 0;
    }

    public static NavigationState getState(String botName) {
        return navStates.computeIfAbsent(botName, k -> new NavigationState());
    }

    public static void removeState(String botName) {
        navStates.remove(botName);
    }

    public static void startWtap(String botName) {
        NavigationState state = navStates.get(botName);
        if (state != null) state.wtapActive = true;
    }

    /** Select a one-tick sprint reset or spacing tap after a real melee hit. */
    public static void startMeleeTap(ServerPlayerEntity bot, Entity target) {
        if (bot == null || target == null || !bot.isOnGround()) return;
        String name = bot.getName().getString();
        NavigationState state = getState(name);
        if (state.tapCooldownTicks > 0 || BotUtils.getState(name).isInCobweb) return;
        double dx = bot.getX() - target.getX();
        double dz = bot.getZ() - target.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance >= 2.2 && distance <= 2.95) {
            state.wtapActive = true;
            state.stapActive = false;
            state.tapCooldownTicks = 9;
        } else if (distance >= 1.2 && distance <= 2.15) {
            state.stapActive = true;
            state.wtapActive = false;
            state.tapCooldownTicks = 9;
        }
    }

    public static void startKnockbackDodge(String botName) {
        NavigationState state = getState(botName);
        state.knockbackTicks = 2;
        state.knockbackDirection = Math.random() < 0.5 ? -1 : 1;
    }

    public static void moveToward(ServerPlayerEntity bot, Entity target, double speed) {
        NavigationState state = getState(bot.getName().getString());
        if (state.jumpCooldown > 0) state.jumpCooldown--;
        if (state.avoidTicks > 0) state.avoidTicks--;
        Vec3d targetPos = new Vec3d(target.getX(), target.getY(), target.getZ());
        moveTowardPos(bot, targetPos, speed, state, false);
    }

    public static void moveAway(ServerPlayerEntity bot, Entity target, double speed) {
        NavigationState state = getState(bot.getName().getString());
        if (state.jumpCooldown > 0) state.jumpCooldown--;
        if (state.avoidTicks > 0) state.avoidTicks--;
        double dx = bot.getX() - target.getX();
        double dz = bot.getZ() - target.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > 0) { dx /= dist; dz /= dist; }
        Vec3d awayPos = new Vec3d(bot.getX() + dx * 10, bot.getY(), bot.getZ() + dz * 10);
        moveTowardPos(bot, awayPos, speed, state, false);
    }

    public static void moveTowardPosition(ServerPlayerEntity bot, Vec3d targetPos, double speed) {
        NavigationState state = getState(bot.getName().getString());
        if (state.jumpCooldown > 0) state.jumpCooldown--;
        if (state.avoidTicks > 0) state.avoidTicks--;
        moveTowardPos(bot, targetPos, speed, state, false);
    }

    public static void moveTowardCombat(ServerPlayerEntity bot, Vec3d targetPos, double speed, float strafeAngle) {
        NavigationState state = getState(bot.getName().getString());
        if (state.jumpCooldown > 0) state.jumpCooldown--;
        if (state.avoidTicks > 0) state.avoidTicks--;
        moveTowardPos(bot, targetPos, speed, state, true);
    }

    private static void updateStrafe(NavigationState state) {
        if (state.strafeTicks <= 0) {
            state.strafeDir = -state.strafeDir;
            state.strafeTicks = 8 + (int)(Math.random() * 11);
        }
        state.strafeTicks--;
    }

    private static void moveTowardPos(ServerPlayerEntity bot, Vec3d targetPos, double speed, NavigationState state, boolean combat) {
        var world = bot.getEntityWorld();
        // Combat pursuit stays direct; obstacle/web checks below still provide local detours.
        // Full A* remains available for path-following and non-combat navigation.
        Vec3d pathWaypoint = combat ? null : BotAStarPathfinder.getWaypoint(bot, targetPos);
        if (pathWaypoint != null) targetPos = pathWaypoint;
        Vec3d botPos = new Vec3d(bot.getX(), bot.getY(), bot.getZ());

        if (state.pathHistory.isEmpty() || botPos.distanceTo(state.pathHistory.getLast()) > 0.5) {
            state.pathHistory.add(botPos);
            if (state.pathHistory.size() > NavigationState.MAX_PATH_HISTORY)
                state.pathHistory.removeFirst();
        }

        if (state.tapCooldownTicks > 0) state.tapCooldownTicks--;
        boolean sTapThisTick = state.stapActive && bot.isOnGround();
        if (sTapThisTick) state.stapActive = false;
        boolean knockbackDodgeThisTick = state.knockbackTicks > 0;

        boolean wasStuck = state.stuckTicks >= 4;
        checkIfStuck(bot, state);
        if (state.recoveryCooldown > 0) state.recoveryCooldown--;

        double dx = targetPos.x - botPos.x;
        double dz = targetPos.z - botPos.z;
        double horizontalDist = Math.sqrt(dx * dx + dz * dz);

        if (horizontalDist > 0.1) { dx /= horizontalDist; dz /= horizontalDist; }

        // Swimming is a movement mode, not a reason to spam jump().
        if (bot.isTouchingWater() || bot.isSubmergedInWater()) {
            bot.setSwimming(true);
            handleWaterMovement(bot, targetPos, speed, state, dx, dz, horizontalDist, botPos);
            return;
        }
        bot.setSwimming(false);

        if (state.avoidTicks > 0) {
            Vec3d detour = findSafeDetour(world, botPos, dx, dz);
            if (detour != null) { dx = detour.x; dz = detour.z; }
        }

        if (combat) {
            updateStrafe(state);
            double tempDx = dx;
            dx = dx + dz * state.strafeDir * 0.4;
            dz = dz - tempDx * state.strafeDir * 0.4;
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 0) { dx /= len; dz /= len; }
        }

        if (knockbackDodgeThisTick) {
            double sideX = -dz * state.knockbackDirection * 0.65;
            double sideZ = dx * state.knockbackDirection * 0.65;
            dx += sideX;
            dz += sideZ;
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 0) { dx /= len; dz /= len; }
        }

        BlockPos feetPos = new BlockPos(MathHelper.floor(botPos.x + dx * 0.85), MathHelper.floor(botPos.y), MathHelper.floor(botPos.z + dz * 0.85));
        BlockPos headPos = feetPos.up();
        BlockPos aboveHeadPos = feetPos.up(2);
        boolean blockAtFeet = isBlockSolid(world, feetPos);
        boolean blockAtHead = isBlockSolid(world, headPos);
        boolean canJumpUp = blockAtFeet && !blockAtHead && !isBlockSolid(world, aboveHeadPos);
        boolean isWall = blockAtFeet && blockAtHead;
        boolean webAhead = isCobweb(world, feetPos) || isCobweb(world, headPos) || isCobweb(world, aboveHeadPos);
        if (webAhead || BotUtils.getState(bot.getName().getString()).isInCobweb) {
            state.knockbackTicks = 0;
            knockbackDodgeThisTick = false;
        }
        boolean onLadder = isClimbable(world, bot.getBlockPos()) || isClimbable(world, bot.getBlockPos().up());
        boolean holeAhead = isDeepHole(world, feetPos);

        if (webAhead || isWall || holeAhead) {
            Vec3d detour = findSafeDetour(world, botPos, dx, dz);
            if (detour != null) {
                dx = detour.x;
                dz = detour.z;
                state.avoidTicks = Math.max(state.avoidTicks, 6);
                feetPos = new BlockPos(MathHelper.floor(botPos.x + dx * 0.85), MathHelper.floor(botPos.y), MathHelper.floor(botPos.z + dz * 0.85));
                headPos = feetPos.up();
                aboveHeadPos = feetPos.up(2);
                blockAtFeet = isBlockSolid(world, feetPos);
                blockAtHead = isBlockSolid(world, headPos);
                canJumpUp = blockAtFeet && !blockAtHead && !isBlockSolid(world, aboveHeadPos);
                isWall = blockAtFeet && blockAtHead;
                webAhead = isCobweb(world, feetPos) || isCobweb(world, headPos) || isCobweb(world, aboveHeadPos);
                holeAhead = isDeepHole(world, feetPos);
            }
        }

        if ((webAhead || isWall || holeAhead) && wasStuck &&
            targetPos.y > botPos.y + 1.0 && state.recoveryCooldown <= 0) {
            if (tryPlaceRecoveryBlock(bot, dx, dz)) {
                state.recoveryCooldown = 12;
                state.jumpCooldown = 7;
            } else if (!tryUseWindCharge(bot, state)) {
                // Avoid hammering inventory scans every tick when no recovery
                // item is available, but retry quickly after the bot repositions.
                state.recoveryCooldown = 8;
            }
        }

        if (webAhead || isWall || holeAhead) {
            bot.setSprinting(false);
            bot.forwardSpeed = 0;
            bot.sidewaysSpeed = 0;
            state.lastPosition = botPos;
            return;
        }

        BotSettings settings = BotSettings.get();

        // === PATH WALK TYPE ===
        String botName = bot.getName().getString();
        String pathWalkType = null;
        if (BotPath.isFollowing(botName)) {
            var follower = BotPath.getFollower(botName);
            if (follower != null) {
                var pathData = BotPath.getPath(follower.pathName);
                if (pathData != null) {
                    pathWalkType = pathData.walkType;
                }
            }
        }

        // === JUMPING ===
        if (knockbackDodgeThisTick && bot.isOnGround() && !webAhead
                && !world.getBlockState(bot.getBlockPos()).isOf(Blocks.LAVA)
                && !world.getBlockState(bot.getBlockPos().down()).isOf(Blocks.LAVA)) {
            bot.jump();
            state.knockbackTicks--;
        } else if (knockbackDodgeThisTick) {
            state.knockbackTicks--;
        }

        if (bot.isOnGround() && state.jumpCooldown <= 0) {
            if (canJumpUp) { bot.jump(); bot.addVelocity(dx * 0.2, 0, dz * 0.2); state.jumpCooldown = 8; }
            else if (onLadder) { bot.jump(); state.jumpCooldown = 5; }
            // Deep holes, webs and two-block walls are routed around above.
            else if (holeAhead || isWall || webAhead) bot.forwardSpeed = 0;
        }

        // === LADDER ===
        if (onLadder) {
            bot.addVelocity(0, 0.12, 0);
            bot.setSprinting(false);
            bot.forwardSpeed = 1.0f;
            state.lastPosition = botPos;
            return;
        }

        // === BHOP ===
        boolean useBhop = (pathWalkType != null) ? pathWalkType.equals("bhop") : settings.isBhopEnabled();
        boolean shouldBhop = useBhop && speed >= 1.0 && !canJumpUp && !isWall && !holeAhead && !webAhead && state.jumpCooldown <= 0 && bot.isOnGround();
        if (shouldBhop) { bot.jump(); state.jumpCooldown = 10; }

        // === W-TAP ===
        boolean stopSprint = false;
        if (state.wtapActive && bot.isOnGround()) {
            stopSprint = true;
            state.wtapActive = false;
        }

        // === APPLY MOVEMENT ===
        boolean shouldSprint = pathWalkType == null || !pathWalkType.equals("walk");
        bot.setSprinting(shouldSprint && !stopSprint);
        bot.forwardSpeed = stopSprint ? 0.5f : 1.0f;
        bot.sidewaysSpeed = combat ? state.strafeDir * 0.3f : 0;

        double moveForce = bot.isOnGround() ? 0.1 : 0.02;
        double tapDirection = sTapThisTick ? -0.45 : 1.0;
        bot.addVelocity(dx * speed * moveForce * tapDirection, 0, dz * speed * moveForce * tapDirection);

        state.lastPosition = botPos;
    }

    private static void handleWaterMovement(ServerPlayerEntity bot, Vec3d targetPos, double speed, NavigationState state, double dx, double dz, double horizontalDist, Vec3d botPos) {
        bot.setSwimming(true);
        bot.setSprinting(true);
        bot.forwardSpeed = 1.0f;
        bot.sidewaysSpeed = 0;
        double waterLevel = bot.getY();
        if (targetPos.y > waterLevel + 0.5) bot.addVelocity(0, 0.035, 0);
        else if (targetPos.y < waterLevel - 0.5) bot.addVelocity(0, -0.025, 0);
        bot.addVelocity(dx * speed * 0.025, 0, dz * speed * 0.025);
        state.lastPosition = botPos;
    }

    private static void checkIfStuck(ServerPlayerEntity bot, NavigationState state) {
        Vec3d currentPos = new Vec3d(bot.getX(), bot.getY(), bot.getZ());
        if (state.lastPosition == null) { state.lastPosition = currentPos; return; }
        double moved = currentPos.distanceTo(state.lastPosition);
        if (moved < 0.05 && bot.isOnGround()) {
            state.stuckTicks++;
            if (state.stuckTicks > 10) {
                state.avoidDirection = (state.avoidDirection == 0) ? 1 : -state.avoidDirection;
                state.avoidTicks = 12;
                state.stuckTicks = 0;
            }
        } else {
            state.stuckTicks = 0;
        }
    }

    private static boolean isCobweb(World world, BlockPos pos) {
        return world.getBlockState(pos).isOf(Blocks.COBWEB);
    }

    private static boolean isDeepHole(World world, BlockPos feetPos) {
        // Permit a one-block step down, but never walk blindly into a two-block drop.
        return !isBlockSolid(world, feetPos.down()) &&
               !isBlockSolid(world, feetPos.down(2));
    }

    private static Vec3d findSafeDetour(World world, Vec3d botPos, double dx, double dz) {
        double leftX = -dz, leftZ = dx;
        double rightX = dz, rightZ = -dx;
        boolean leftSafe = isSafeDirection(world, botPos, leftX, leftZ);
        boolean rightSafe = isSafeDirection(world, botPos, rightX, rightZ);
        if (!leftSafe && !rightSafe) return null;
        if (leftSafe && !rightSafe) return new Vec3d(leftX, 0, leftZ);
        if (rightSafe && !leftSafe) return new Vec3d(rightX, 0, rightZ);
        return leftX * dx + leftZ * dz >= rightX * dx + rightZ * dz
            ? new Vec3d(leftX, 0, leftZ) : new Vec3d(rightX, 0, rightZ);
    }

    private static boolean isSafeDirection(World world, Vec3d botPos, double dx, double dz) {
        BlockPos feet = new BlockPos(MathHelper.floor(botPos.x + dx * 0.9),
            MathHelper.floor(botPos.y), MathHelper.floor(botPos.z + dz * 0.9));
        if (isBlockSolid(world, feet) || isBlockSolid(world, feet.up()) ||
            isCobweb(world, feet) || isCobweb(world, feet.up()) || isCobweb(world, feet.up(2))) return false;
        return isBlockSolid(world, feet.down()) || isBlockSolid(world, feet.down(2));
    }

    private static boolean tryPlaceRecoveryBlock(ServerPlayerEntity bot, double dx, double dz) {
        var world = bot.getEntityWorld();
        BlockPos feet = bot.getBlockPos();
        BlockPos below = feet.down();

        // If the bot is already over an air gap, fill directly beneath its feet.
        if (world.getBlockState(below).isAir() && placeBlockFromInventory(bot, below)) {
            bot.jump();
            return true;
        }

        // Otherwise create a one-block step in front or to either side, then jump onto it.
        int fx = (int)Math.round(dx);
        int fz = (int)Math.round(dz);
        if (fx == 0 && fz == 0) fx = 1;
        BlockPos[] candidates = {
            feet.add(fx, 0, fz),
            feet.add(-fz, 0, fx),
            feet.add(fz, 0, -fx)
        };
        for (BlockPos candidate : candidates) {
            BlockPos support = candidate.down();
            if (!world.getBlockState(candidate).isAir() ||
                !world.getBlockState(candidate.up()).isAir() ||
                !isBlockSolid(world, support)) continue;
            if (placeBlockFromInventory(bot, candidate)) {
                lookAtPosition(bot, Vec3d.ofCenter(candidate));
                bot.addVelocity((candidate.getX() + 0.5 - bot.getX()) * 0.18, 0,
                    (candidate.getZ() + 0.5 - bot.getZ()) * 0.18);
                bot.jump();
                return true;
            }
        }
        return false;
    }

    private static boolean placeBlockFromInventory(ServerPlayerEntity bot, BlockPos placePos) {
        var world = bot.getEntityWorld();
        var inventory = bot.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) continue;
            if (blockItem.getBlock() instanceof FallingBlock) continue;
            var blockState = blockItem.getBlock().getDefaultState();
            if (!blockState.isSolidBlock(world, placePos) || blockState.hasBlockEntity()) continue;
            lookAtPosition(bot, Vec3d.ofCenter(placePos));
            if (world.setBlockState(placePos, blockState, 3)) {
                stack.decrement(1);
                if (stack.isEmpty()) inventory.setStack(slot, ItemStack.EMPTY);
                world.playSound(null, placePos, SoundEvents.BLOCK_STONE_PLACE,
                    SoundCategory.BLOCKS, 1.0f, 1.0f);
                return true;
            }
        }
        return false;
    }

    private static boolean tryUseWindCharge(ServerPlayerEntity bot, NavigationState state) {
        if (state.recoveryCooldown > 0) return false;
        var inventory = bot.getInventory();
        int slot = -1;
        for (int i = 0; i < 36; i++) {
            if (inventory.getStack(i).isOf(Items.WIND_CHARGE)) { slot = i; break; }
        }
        if (slot < 0) return false;
        if (slot >= 9) {
            ItemStack charge = inventory.getStack(slot);
            ItemStack displaced = inventory.getStack(0);
            inventory.setStack(0, charge);
            inventory.setStack(slot, displaced);
            slot = 0;
        }
        org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, slot);
        bot.setPitch(90.0f);
        bot.setHeadYaw(bot.getYaw());
        try {
            bot.getEntityWorld().getServer().getCommandManager().getDispatcher().execute(
                "player " + bot.getName().getString() + " use once",
                bot.getEntityWorld().getServer().getCommandSource());
            state.recoveryCooldown = 80;
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isBlockSolid(World world, BlockPos pos) {
        BlockState bs = world.getBlockState(pos);
        return !bs.isAir() && bs.isSolidBlock(world, pos);
    }

    private static boolean isClimbable(World world, BlockPos pos) {
        BlockState bs = world.getBlockState(pos);
        return bs.getBlock() instanceof LadderBlock || bs.getBlock() instanceof VineBlock ||
               bs.isOf(Blocks.SCAFFOLDING) || bs.isOf(Blocks.TWISTING_VINES) ||
               bs.isOf(Blocks.TWISTING_VINES_PLANT) || bs.isOf(Blocks.WEEPING_VINES) ||
               bs.isOf(Blocks.WEEPING_VINES_PLANT);
    }

    // === SMOOTH LOOKING ===

    private static float wrapDegrees(float angle) {
        angle %= 360.0F;
        if (angle >= 180.0F) angle -= 360.0F;
        if (angle < -180.0F) angle += 360.0F;
        return angle;
    }

    private static float smoothAngle(float current, float desired) {
        float maxRot = (float) BotSettings.get().getAimSpeed();
        float delta = wrapDegrees(desired - current);
        if (delta > maxRot) delta = maxRot;
        if (delta < -maxRot) delta = -maxRot;
        return current + delta;
    }

    public static void lookAt(ServerPlayerEntity bot, Entity target) {
        Vec3d targetPos = target.getEyePos();
        Vec3d botPos = bot.getEyePos();
        double dx = targetPos.x - botPos.x;
        double dy = targetPos.y - botPos.y;
        double dz = targetPos.z - botPos.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        float pitch = (float) -(Math.atan2(dy, horiz) * (180.0 / Math.PI));
        bot.setYaw(smoothAngle(bot.getYaw(), yaw));
        bot.setPitch(smoothAngle(bot.getPitch(), pitch));
        bot.setHeadYaw(smoothAngle(bot.getHeadYaw(), yaw));
    }

    public static void lookAtPosition(ServerPlayerEntity bot, Vec3d targetPos) {
        Vec3d botPos = bot.getEyePos();
        double dx = targetPos.x - botPos.x;
        double dy = targetPos.y - botPos.y;
        double dz = targetPos.z - botPos.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        float pitch = (float) -(Math.atan2(dy, horiz) * (180.0 / Math.PI));
        bot.setYaw(smoothAngle(bot.getYaw(), yaw));
        bot.setPitch(smoothAngle(bot.getPitch(), pitch));
        bot.setHeadYaw(smoothAngle(bot.getHeadYaw(), yaw));
    }

    public static void lookAway(ServerPlayerEntity bot, Entity target) {
        Vec3d targetPos = target.getEyePos();
        Vec3d botPos = bot.getEyePos();
        double dx = botPos.x - targetPos.x;
        double dz = botPos.z - targetPos.z;
        float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        bot.setYaw(smoothAngle(bot.getYaw(), yaw));
        bot.setPitch(smoothAngle(bot.getPitch(), 0));
        bot.setHeadYaw(smoothAngle(bot.getHeadYaw(), yaw));
    }

    public static void idleWander(ServerPlayerEntity bot) {
        BotSettings settings = BotSettings.get();
        if (!settings.isIdleWanderEnabled()) return;
        NavigationState state = getState(bot.getName().getString());
        Vec3d botPos = new Vec3d(bot.getX(), bot.getY(), bot.getZ());
        if (state.spawnPosition == null) state.spawnPosition = botPos;
        if (state.jumpCooldown > 0) state.jumpCooldown--;
        if (state.avoidTicks > 0) state.avoidTicks--;
        if (state.wanderCooldown > 0) state.wanderCooldown--;
        double radius = settings.getIdleWanderRadius();
        if (state.wanderTarget == null || state.wanderCooldown <= 0 || botPos.distanceTo(state.wanderTarget) < 1.5) {
            double angle = Math.random() * Math.PI * 2;
            double dist = Math.random() * radius;
            state.wanderTarget = new Vec3d(
                state.spawnPosition.x + Math.cos(angle) * dist,
                state.spawnPosition.y,
                state.spawnPosition.z + Math.sin(angle) * dist
            );
            state.wanderCooldown = 60 + (int)(Math.random() * 100);
        }
        double dx = state.wanderTarget.x - botPos.x;
        double dz = state.wanderTarget.z - botPos.z;
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > 0.5) {
            dx /= dist; dz /= dist;
            float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
            bot.setYaw(smoothAngle(bot.getYaw(), yaw));
            bot.setHeadYaw(smoothAngle(bot.getHeadYaw(), yaw));
            bot.setPitch(0);
            bot.setSprinting(false);
            bot.forwardSpeed = 0.5f;
            bot.addVelocity(dx * 0.03, 0, dz * 0.03);
            var world = bot.getEntityWorld();
            BlockPos feetPos = new BlockPos((int) Math.floor(botPos.x + dx * 0.5), (int) Math.floor(botPos.y), (int) Math.floor(botPos.z + dz * 0.5));
            if (isBlockSolid(world, feetPos) && !isBlockSolid(world, feetPos.up()) && bot.isOnGround() && state.jumpCooldown <= 0) {
                bot.jump();
                state.jumpCooldown = 10;
            }
        } else {
            bot.forwardSpeed = 0;
            bot.sidewaysSpeed = 0;
        }
        state.lastPosition = botPos;
    }

    public static void resetIdle(String botName) {
        NavigationState state = navStates.get(botName);
        if (state != null) {
            state.wanderTarget = null;
            state.wanderCooldown = 0;
            state.idleTicks = 0;
        }
    }
}
