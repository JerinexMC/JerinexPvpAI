package org.stepan1411.pvp_bot.bot;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;

public final class BotAStarPathfinder {
    private static final int MAX_EXPANSIONS = 900;
    private static final int HORIZONTAL_LIMIT = 24;
    private static final int VERTICAL_LIMIT = 8;
    private static final int REPATH_INTERVAL = 10;

    private static final Direction[] CARDINALS = {
        Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST
    };

    private static final class Node {
        final BlockPos pos;
        final double cost;
        final double score;

        Node(BlockPos pos, double cost, double score) {
            this.pos = pos;
            this.cost = cost;
            this.score = score;
        }
    }

    private static final class PathState {
        BlockPos target;
        List<BlockPos> points = List.of();
        int index;
        int repathTicks;
        boolean computed;
    }

    private static final Map<String, PathState> cache = new HashMap<>();

    private BotAStarPathfinder() {}

    public static void removeState(String botName) {
        cache.remove(botName);
    }

    /**
     * Returns the next safe block-space waypoint, or null when direct steering
     * should be used. Paths are cached and refreshed every ten ticks.
     */
    public static Vec3d getWaypoint(ServerPlayerEntity bot, Vec3d requestedTarget) {
        if (bot.isTouchingWater() || bot.isSubmergedInWater()) return null;

        World world = bot.getEntityWorld();
        BlockPos start = bot.getBlockPos();
        BlockPos goal = new BlockPos(
            MathHelper.floor(requestedTarget.x),
            MathHelper.floor(requestedTarget.y),
            MathHelper.floor(requestedTarget.z));

        if (Math.abs(goal.getX() - start.getX()) > HORIZONTAL_LIMIT ||
            Math.abs(goal.getZ() - start.getZ()) > HORIZONTAL_LIMIT ||
            Math.abs(goal.getY() - start.getY()) > VERTICAL_LIMIT) {
            return null;
        }

        if (world.getBlockState(start).isOf(Blocks.COBWEB) ||
            world.getBlockState(start.up()).isOf(Blocks.COBWEB)) return null;

        PathState state = cache.computeIfAbsent(bot.getName().getString(), ignored -> new PathState());
        boolean targetMoved = state.target == null ||
            state.target.getManhattanDistance(goal) > 2;
        boolean nextBlocked = state.computed && state.index < state.points.size() &&
            !isStandable(world, state.points.get(state.index));

        if (!state.computed || targetMoved || state.repathTicks <= 0 || nextBlocked) {
            state.target = goal.toImmutable();
            state.points = findPath(world, start, goal);
            state.index = 0;
            state.repathTicks = REPATH_INTERVAL;
            state.computed = true;
        } else {
            state.repathTicks--;
        }

        while (state.index < state.points.size()) {
            BlockPos next = state.points.get(state.index);
            double dx = bot.getX() - (next.getX() + 0.5);
            double dy = bot.getY() - next.getY();
            double dz = bot.getZ() - (next.getZ() + 0.5);
            if (dx * dx + dy * dy + dz * dz < 0.36) state.index++;
            else break;
        }

        if (state.index >= state.points.size()) return null;
        BlockPos next = state.points.get(state.index);
        return new Vec3d(next.getX() + 0.5, next.getY(), next.getZ() + 0.5);
    }

    private static List<BlockPos> findPath(World world, BlockPos start, BlockPos requestedGoal) {
        BlockPos goal = requestedGoal;
        if (!isStandable(world, goal)) {
            BlockPos nearby = findNearbyStandable(world, requestedGoal);
            if (nearby == null) return List.of();
            goal = nearby;
        }
        if (start.equals(goal)) return List.of();

        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(n -> n.score));
        Map<BlockPos, Double> costs = new HashMap<>();
        Map<BlockPos, BlockPos> previous = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();

        costs.put(start, 0.0);
        open.add(new Node(start, 0.0, heuristic(start, goal)));
        int expanded = 0;

        while (!open.isEmpty() && expanded < MAX_EXPANSIONS) {
            Node current = open.poll();
            if (closed.contains(current.pos)) continue;
            if (current.pos.equals(goal)) return reconstruct(previous, start, goal);
            closed.add(current.pos);
            expanded++;

            for (Map.Entry<BlockPos, Double> neighbor : getNeighbors(world, current.pos, start).entrySet()) {
                BlockPos next = neighbor.getKey();
                if (closed.contains(next)) continue;
                double newCost = current.cost + neighbor.getValue();
                if (newCost >= costs.getOrDefault(next, Double.MAX_VALUE)) continue;
                costs.put(next, newCost);
                previous.put(next, current.pos);
                open.add(new Node(next, newCost, newCost + heuristic(next, goal)));
            }
        }
        return List.of();
    }

    private static Map<BlockPos, Double> getNeighbors(World world, BlockPos current, BlockPos start) {
        Map<BlockPos, Double> neighbors = new LinkedHashMap<>();

        for (Direction direction : CARDINALS) {
            BlockPos sameLevel = current.offset(direction);
            addIfSafe(world, neighbors, sameLevel, start, 1.0);

            // One-block step up: the obstacle itself becomes the support block.
            addIfSafe(world, neighbors, sameLevel.up(), start, 1.35);

            // One-block step down only. Deeper drops are deliberately excluded.
            addIfSafe(world, neighbors, sameLevel.down(), start, 1.35);
        }

        // Diagonal movement is allowed only when both side spaces are clear.
        for (int i = 0; i < CARDINALS.length; i++) {
            Direction first = CARDINALS[i];
            Direction second = CARDINALS[(i + 1) % CARDINALS.length];
            BlockPos sideA = current.offset(first);
            BlockPos sideB = current.offset(second);
            BlockPos diagonal = sideA.offset(second);

            if (isPassable(world, sideA) && isPassable(world, sideA.up()) &&
                isPassable(world, sideB) && isPassable(world, sideB.up())) {
                addIfSafe(world, neighbors, diagonal, start, 1.4142);
            }
        }
        return neighbors;
    }

    private static void addIfSafe(World world, Map<BlockPos, Double> neighbors,
            BlockPos pos, BlockPos start, double cost) {
        if (Math.abs(pos.getX() - start.getX()) > HORIZONTAL_LIMIT ||
            Math.abs(pos.getZ() - start.getZ()) > HORIZONTAL_LIMIT ||
            Math.abs(pos.getY() - start.getY()) > VERTICAL_LIMIT) return;
        if (isStandable(world, pos)) neighbors.put(pos.toImmutable(), cost);
    }

    private static boolean isStandable(World world, BlockPos feet) {
        if (!isPassable(world, feet) || !isPassable(world, feet.up())) return false;
        BlockPos supportPos = feet.down();
        BlockState support = world.getBlockState(supportPos);
        if (support.isOf(Blocks.LAVA) || support.isOf(Blocks.MAGMA_BLOCK) ||
            support.isOf(Blocks.CACTUS) || support.isOf(Blocks.FIRE) ||
            support.isOf(Blocks.SOUL_FIRE)) return false;
        return support.isSolidBlock(world, supportPos);
    }

    private static boolean isPassable(World world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isOf(Blocks.COBWEB) || state.isOf(Blocks.LAVA) ||
            state.isOf(Blocks.FIRE) || state.isOf(Blocks.SOUL_FIRE) ||
            state.isOf(Blocks.CACTUS)) return false;
        return state.getCollisionShape(world, pos).isEmpty();
    }

    private static BlockPos findNearbyStandable(World world, BlockPos goal) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos candidate = goal.add(dx, dy, dz);
                    if (!isStandable(world, candidate)) continue;
                    double distance = dx * dx + dy * dy * 1.5 + dz * dz;
                    if (distance < bestDistance) {
                        best = candidate.toImmutable();
                        bestDistance = distance;
                    }
                }
            }
        }
        return best;
    }

    private static double heuristic(BlockPos from, BlockPos to) {
        double dx = Math.abs(from.getX() - to.getX());
        double dz = Math.abs(from.getZ() - to.getZ());
        double dy = Math.abs(from.getY() - to.getY());
        double min = Math.min(dx, dz);
        double max = Math.max(dx, dz);
        return max - min + min * 1.4142 + dy * 1.35;
    }

    private static List<BlockPos> reconstruct(Map<BlockPos, BlockPos> previous,
            BlockPos start, BlockPos goal) {
        List<BlockPos> result = new ArrayList<>();
        BlockPos cursor = goal;
        while (!cursor.equals(start)) {
            result.add(cursor);
            cursor = previous.get(cursor);
            if (cursor == null) return List.of();
        }
        Collections.reverse(result);
        return result;
    }
}
