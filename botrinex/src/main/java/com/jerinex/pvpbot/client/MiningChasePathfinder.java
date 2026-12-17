package com.jerinex.pvpbot.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Small local path search for Mining Chase.
 *
 * First pass permits only ordinary walkable feet positions. The second pass
 * assigns a higher cost to solid body blocks, allowing the caller to mine the
 * first obstruction only when no ordinary route was found.
 */
final class MiningChasePathfinder {
    private MiningChasePathfinder() {}

    private record Node(BlockPos pos, double cost) {}

    static List<BlockPos> findRoute(Level level, BlockPos start, BlockPos target,
                                    boolean allowMining, int horizontalRange, int verticalRange) {
        if (level == null || start == null || target == null) return null;

        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::cost));
        Map<BlockPos, Double> costs = new HashMap<>();
        Map<BlockPos, BlockPos> previous = new HashMap<>();
        BlockPos origin = start.immutable();
        costs.put(origin, 0.0);
        open.add(new Node(origin, 0.0));
        BlockPos destination = null;
        int visited = 0;

        while (!open.isEmpty() && visited++ < 9000) {
            Node current = open.poll();
            Double bestKnown = costs.get(current.pos());
            if (bestKnown == null || current.cost() > bestKnown + 0.0001) continue;

            if (isNearTarget(current.pos(), target)) {
                destination = current.pos();
                break;
            }

            for (Direction direction : Direction.values()) {
                BlockPos next = current.pos().relative(direction);
                if (Math.abs(next.getX() - origin.getX()) > horizontalRange
                    || Math.abs(next.getZ() - origin.getZ()) > horizontalRange
                    || Math.abs(next.getY() - origin.getY()) > verticalRange) continue;

                double stepCost = positionCost(level, next, allowMining);
                if (Double.isInfinite(stepCost)) continue;

                // Avoid climbing or dropping through arbitrary vertical shafts.
                if ((direction == Direction.UP || direction == Direction.DOWN) && !verticalTransitionAllowed(level, current.pos(), next, allowMining)) {
                    continue;
                }

                double newCost = current.cost() + stepCost;
                Double oldCost = costs.get(next);
                if (oldCost == null || newCost < oldCost) {
                    costs.put(next, newCost);
                    previous.put(next, current.pos());
                    open.add(new Node(next, newCost));
                }
            }
        }

        if (destination == null) return null;
        List<BlockPos> route = new ArrayList<>();
        BlockPos cursor = destination;
        route.add(cursor);
        while (!cursor.equals(origin)) {
            cursor = previous.get(cursor);
            if (cursor == null) return null;
            route.add(cursor);
        }
        Collections.reverse(route);
        return route;
    }

    private static boolean isNearTarget(BlockPos feet, BlockPos target) {
        return Math.abs(feet.getX() - target.getX()) <= 1
            && Math.abs(feet.getZ() - target.getZ()) <= 1
            && Math.abs(feet.getY() - target.getY()) <= 1;
    }

    private static double positionCost(Level level, BlockPos feet, boolean allowMining) {
        BlockPos head = feet.above();
        BlockPos floor = feet.below();
        BlockState feetState = level.getBlockState(feet);
        BlockState headState = level.getBlockState(head);
        BlockState floorState = level.getBlockState(floor);

        boolean feetBlocked = !feetState.getCollisionShape(level, feet).isEmpty();
        boolean headBlocked = !headState.getCollisionShape(level, head).isEmpty();
        if (!allowMining) {
            if (feetBlocked || headBlocked || floorState.getCollisionShape(level, floor).isEmpty()) return Double.POSITIVE_INFINITY;
            return 1.0;
        }

        if (isUnbreakable(feetState) || isUnbreakable(headState)) return Double.POSITIVE_INFINITY;
        if (floorState.getCollisionShape(level, floor).isEmpty()
            && !level.getFluidState(floor).isEmpty()) return Double.POSITIVE_INFINITY;

        // Solid cells cost much more than open cells, so the selected mining
        // route remains as short and direct as possible after the walk search fails.
        return 1.0 + (feetBlocked ? 7.0 : 0.0) + (headBlocked ? 7.0 : 0.0);
    }

    private static boolean verticalTransitionAllowed(Level level, BlockPos from, BlockPos to, boolean allowMining) {
        if (to.getY() > from.getY()) {
            BlockPos step = from.above();
            BlockState state = level.getBlockState(step);
            return allowMining || state.getCollisionShape(level, step).isEmpty();
        }
        BlockPos landingFloor = to.below();
        BlockState floor = level.getBlockState(landingFloor);
        return !floor.getCollisionShape(level, landingFloor).isEmpty()
            || !level.getFluidState(landingFloor).isEmpty()
            || allowMining;
    }

    private static boolean isUnbreakable(BlockState state) {
        if (state.isAir() || false) return false;
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return id.equals("bedrock") || id.equals("barrier") || id.equals("end_portal")
            || id.equals("end_portal_frame") || id.equals("reinforced_deepslate")
            || id.equals("obsidian") || id.equals("crying_obsidian");
    }
}
