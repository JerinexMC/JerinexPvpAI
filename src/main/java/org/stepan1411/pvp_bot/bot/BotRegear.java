package org.stepan1411.pvp_bot.bot;

import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.RaycastContext;

import java.util.HashMap;
import java.util.Map;

public final class BotRegear {
    private BotRegear() {}

    private enum Stage { IDLE, WAIT_SHULKER, APPROACH_CHEST, WAIT_CHEST }

    private static final class RegearState {
        Stage stage = Stage.IDLE;
        BlockPos containerPos;
        int waitTicks;
        int searchCooldown;
    }

    private static final Map<String, RegearState> states = new HashMap<>();

    public static void removeState(String botName) { states.remove(botName); }

    /** Returns true while re-gearing so the ticker can pause combat and other movement. */
    public static boolean update(ServerPlayerEntity bot, MinecraftServer server) {
        String name = bot.getName().getString();
        RegearState state = states.computeIfAbsent(name, ignored -> new RegearState());

        if (state.stage == Stage.WAIT_SHULKER) {
            if (state.waitTicks-- > 0) return true;
            Inventory shulker = getInventoryAt(bot, state.containerPos);
            if (shulker != null) {
                BotNavigation.lookAtPosition(bot, Vec3d.ofCenter(state.containerPos));
                useOnce(bot, server); // second use opens the placed shulker
                transferNeededItems(bot, shulker);
                closeContainer(bot);
            }
            finish(state);
            return true;
        }

        if (state.stage == Stage.APPROACH_CHEST) {
            if (state.containerPos == null ||
                !(bot.getEntityWorld().getBlockEntity(state.containerPos) instanceof ChestBlockEntity chest) ||
                !hasNeededItems(bot, chest)) {
                finish(state);
                return true;
            }
            Vec3d center = Vec3d.ofCenter(state.containerPos);
            if (new Vec3d(bot.getX(), bot.getY(), bot.getZ()).distanceTo(center) <= 4.0) {
                BotNavigation.lookAtPosition(bot, center);
                useOnce(bot, server);
                state.stage = Stage.WAIT_CHEST;
                state.waitTicks = 1;
            } else {
                Vec3d approach = approachPoint(bot, state.containerPos);
                BotNavigation.lookAtPosition(bot, approach);
                BotNavigation.moveTowardPosition(bot, approach, 1.0);
            }
            return true;
        }

        if (state.stage == Stage.WAIT_CHEST) {
            if (state.waitTicks-- > 0) return true;
            Inventory chest = getInventoryAt(bot, state.containerPos);
            if (chest != null) {
                transferNeededItems(bot, chest);
                closeContainer(bot);
            }
            finish(state);
            return true;
        }

        if (state.searchCooldown > 0) {
            state.searchCooldown--;
            return false;
        }
        if (!hasShortage(bot)) {
            state.searchCooldown = 40;
            return false;
        }

        if (tryPlaceShulker(bot, server, state)) return true;

        BlockPos chest = findVisibleChest(bot);
        if (chest != null) {
            state.containerPos = chest;
            state.stage = Stage.APPROACH_CHEST;
            return true;
        }
        state.searchCooldown = 40;
        return false;
    }

    private static boolean tryPlaceShulker(ServerPlayerEntity bot, MinecraftServer server, RegearState state) {
        PlayerInventory inventory = bot.getInventory();
        int slot = -1;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && stack.getItem() instanceof BlockItem blockItem &&
                blockItem.getBlock() instanceof ShulkerBoxBlock) { slot = i; break; }
        }
        if (slot < 0) return false;

        if (slot >= 9) {
            ItemStack box = inventory.getStack(slot);
            ItemStack displaced = inventory.getStack(0);
            inventory.setStack(0, box);
            inventory.setStack(slot, displaced);
            slot = 0;
        }
        org.stepan1411.pvp_bot.utils.InventoryHelper.setSelectedSlot(inventory, slot);

        BlockPos feet = bot.getBlockPos();
        Direction[] directions = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        for (Direction direction : directions) {
            BlockPos placePos = feet.offset(direction);
            BlockPos support = placePos.down();
            if (!bot.getEntityWorld().getBlockState(placePos).isAir() ||
                !bot.getEntityWorld().getBlockState(support).isSolidBlock(bot.getEntityWorld(), support)) continue;

            // Aim at the supporting block, place once, then open it on the next tick.
            BotNavigation.lookAtPosition(bot, Vec3d.ofCenter(support).add(0, 0.45, 0));
            useOnce(bot, server);
            state.containerPos = placePos;
            state.stage = Stage.WAIT_SHULKER;
            state.waitTicks = 1;
            return true;
        }
        return false;
    }

    private static BlockPos findVisibleChest(ServerPlayerEntity bot) {
        BlockPos origin = bot.getBlockPos();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        var world = bot.getEntityWorld();
        for (int x = -10; x <= 10; x++) {
            for (int y = -5; y <= 5; y++) {
                for (int z = -10; z <= 10; z++) {
                    double squared = x*x + y*y + z*z;
                    if (squared > 100 || squared >= bestDistance) continue;
                    BlockPos pos = origin.add(x, y, z);
                    if (!(world.getBlockEntity(pos) instanceof ChestBlockEntity chest)) continue;
                    if (!hasNeededItems(bot, chest) || !hasLineOfSight(bot, pos)) continue;
                    best = pos.toImmutable();
                    bestDistance = squared;
                }
            }
        }
        return best;
    }

    private static boolean hasLineOfSight(ServerPlayerEntity bot, BlockPos pos) {
        Vec3d start = bot.getEyePos();
        Vec3d end = Vec3d.ofCenter(pos);
        var hit = bot.getEntityWorld().raycast(new RaycastContext(start, end,
            RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, bot));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos);
    }

    private static Vec3d approachPoint(ServerPlayerEntity bot, BlockPos pos) {
        double dx = bot.getX() - (pos.getX() + 0.5);
        double dz = bot.getZ() - (pos.getZ() + 0.5);
        double length = Math.sqrt(dx*dx + dz*dz);
        if (length < 0.001) { dx = 1; dz = 0; length = 1; }
        return new Vec3d(pos.getX() + 0.5 + dx/length*1.6, pos.getY(),
            pos.getZ() + 0.5 + dz/length*1.6);
    }

    private static Inventory getInventoryAt(ServerPlayerEntity bot, BlockPos pos) {
        if (pos == null) return null;
        var blockEntity = bot.getEntityWorld().getBlockEntity(pos);
        return blockEntity instanceof Inventory inventory ? inventory : null;
    }

    private static boolean hasShortage(ServerPlayerEntity bot) {
        Item[] items = {Items.TOTEM_OF_UNDYING, Items.GOLDEN_APPLE, Items.COBWEB,
            Items.FIREWORK_ROCKET, Items.EXPERIENCE_BOTTLE, Items.WIND_CHARGE,
            Items.ENDER_PEARL, Items.END_CRYSTAL, Items.OBSIDIAN, Items.WATER_BUCKET};
        for (Item item : items) if (count(bot.getInventory(), item) < targetCount(item)) return true;
        return false;
    }

    private static int targetCount(Item item) {
        if (item == Items.TOTEM_OF_UNDYING) return 2;
        if (item == Items.GOLDEN_APPLE) return 8;
        if (item == Items.COBWEB) return 8;
        if (item == Items.FIREWORK_ROCKET) return 32;
        if (item == Items.EXPERIENCE_BOTTLE) return 32;
        if (item == Items.WIND_CHARGE) return 8;
        if (item == Items.ENDER_PEARL) return 8;
        if (item == Items.END_CRYSTAL) return 16;
        if (item == Items.OBSIDIAN) return 32;
        if (item == Items.WATER_BUCKET) return 1;
        return 0;
    }

    private static int count(Inventory inventory, Item item) {
        int total = 0;
        for (int i = 0; i < Math.min(36, inventory.size()); i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isOf(item)) total += stack.getCount();
        }
        return total;
    }

    private static boolean hasNeededItems(ServerPlayerEntity bot, Inventory container) {
        for (int i = 0; i < container.size(); i++) {
            ItemStack stack = container.getStack(i);
            if (!stack.isEmpty() && targetCount(stack.getItem()) > count(bot.getInventory(), stack.getItem())) return true;
        }
        return false;
    }

    private static void transferNeededItems(ServerPlayerEntity bot, Inventory container) {
        PlayerInventory player = bot.getInventory();
        for (int i = 0; i < container.size(); i++) {
            ItemStack source = container.getStack(i);
            if (source.isEmpty()) continue;
            int needed = targetCount(source.getItem()) - count(player, source.getItem());
            if (needed <= 0) continue;
            ItemStack moving = container.removeStack(i, Math.min(needed, source.getCount()));
            if (moving.isEmpty()) continue;
            player.insertStack(moving);
            if (!moving.isEmpty()) {
                ItemStack remainder = container.getStack(i);
                if (remainder.isEmpty()) container.setStack(i, moving);
                else remainder.increment(moving.getCount());
            }
        }
        container.markDirty();
        player.markDirty();
    }

    private static void useOnce(ServerPlayerEntity bot, MinecraftServer server) {
        try {
            server.getCommandManager().getDispatcher().execute(
                "player " + bot.getName().getString() + " use once", server.getCommandSource());
        } catch (Exception ignored) {}
    }

    private static void closeContainer(ServerPlayerEntity bot) {
        try { bot.closeHandledScreen(); } catch (Exception ignored) {}
    }

    private static void finish(RegearState state) {
        state.stage = Stage.IDLE;
        state.containerPos = null;
        state.waitTicks = 0;
        state.searchCooldown = 200;
    }
}
