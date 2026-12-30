package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.guide.Observation;
import net.minecraft.block.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.registry.Registries;
import net.minecraft.screen.CrafterScreenHandler;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.HopperScreenHandler;
import net.minecraft.state.property.Properties;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;

import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.projects.Blueprint.*;
import static io.github.smallling.mcguide.projects.Survey.Status;

/** Read-only probes. No chunk enumeration, entity searches, server calls or inventory writes. */
final class SiteReader {
    private SiteReader() {}

    static BlockPos block(Pos pos) { return new BlockPos(pos.x(), pos.y(), pos.z()); }

    static Survey.Stock stock(MinecraftClient mc, Observation obs) {
        return new Survey.Stock(obs.count(CHEST), mc.player.getInventory().count(Items.HOPPER),
                obs.count(FURNACE), obs.count(IRON_INGOT), obs.count(PLANKS), obs.count(STONE));
    }

    static Pos target(MinecraftClient mc, Project project, HitResult target) {
        if (!(target instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        BlockPos pos = hit.getBlockPos();
        if (mc.world == null || !mc.world.isChunkLoaded(pos)) return null;
        var state = mc.world.getBlockState(pos);
        if (state.isAir() || project.spawner() && !state.isOf(Blocks.SPAWNER)) return null;
        if (project.smelter() && !state.isOf(Blocks.CHEST)) {
            if (hit.getSide() != Direction.UP) return null;
            pos = pos.up();
        }
        return new Pos(pos.getX(), pos.getY(), pos.getZ());
    }

    static String focus(MinecraftClient mc) {
        if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK)
            return "准星对准部件可检查读数";
        var state = mc.world.getBlockState(hit.getBlockPos());
        if (state.isOf(Blocks.HOPPER)) return "漏斗朝" + Face.parse(state.get(HopperBlock.FACING).asString()).text
                + (state.get(HopperBlock.ENABLED) ? " · 已启用" : " · 已锁定");
        if (state.isOf(Blocks.REDSTONE_WIRE)) return "红石粉强度 " + state.get(Properties.POWER) + " / 15";
        if (state.isOf(Blocks.REPEATER)) return "中继器 " + state.get(RepeaterBlock.DELAY) + " 红石刻"
                + (state.get(RepeaterBlock.LOCKED) ? " · 已锁定" : " · 未锁定");
        if (state.isOf(Blocks.COMPARATOR)) return "比较器 · " +
                (state.get(ComparatorBlock.MODE).asString().equals("subtract") ? "减法" : "比较") + " · 请看输出粉";
        if (state.isOf(Blocks.DAYLIGHT_DETECTOR)) return "阳光探测器 · "
                + (state.get(Properties.INVERTED) ? "反转" : "普通") + " · 强度 " + state.get(Properties.POWER);
        if (state.isOf(Blocks.REDSTONE_LAMP)) return state.get(Properties.LIT) ? "红石灯亮" : "红石灯灭";
        if (state.isOf(Blocks.OBSERVER)) return "侦测器观察面朝" + face(state.get(Properties.FACING))
                + (state.get(ObserverBlock.POWERED) ? " · 有脉冲" : " · 当前无脉冲");
        if (state.getBlock() instanceof PistonBlock) return (state.isOf(Blocks.STICKY_PISTON) ? "黏性活塞" : "活塞")
                + "朝" + face(state.get(Properties.FACING)) + (state.get(PistonBlock.EXTENDED) ? " · 伸出" : " · 收回");
        if (state.getBlock() instanceof DoorBlock) return state.get(DoorBlock.OPEN) ? "门已打开" : "门已关闭";
        if (state.isOf(Blocks.CRAFTER)) return "合成器出料朝" + face(state.get(Properties.ORIENTATION).getFacing());
        if (state.isOf(Blocks.DROPPER)) return "投掷器 · 送出物品";
        if (state.isOf(Blocks.DISPENSER)) return "发射器 · 可操作水桶";
        return "";
    }

    private static String face(Direction direction) {
        return direction == Direction.UP ? "上" : Face.parse(direction.asString()).text;
    }

    static java.util.UUID sleepingAdult(MinecraftClient mc, Pos origin) {
        if (origin != null && mc.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() instanceof VillagerEntity villager && !villager.isBaby()
                && villager.isSleeping() && block(origin).isWithinDistance(villager.getBlockPos(), 12)
                && mc.player.canSee(villager)) return villager.getUuid();
        return null;
    }

    static String localLight(MinecraftClient mc, Pos point) {
        if (point == null) return "";
        BlockPos pos = block(point);
        if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !hit.getBlockPos().equals(pos) || hit.getSide() != Direction.UP) return "";
        return "平台上方 · 方块光 " + mc.world.getLightLevel(LightType.BLOCK, pos.up())
                + " · 天空光 " + mc.world.getLightLevel(LightType.SKY, pos.up());
    }

    static Survey scan(MinecraftClient mc, Blueprint plan, Progress site) {
        var result = new ArrayList<Status>();
        for (Piece piece : plan.steps()) {
            BlockPos pos = block(site.origin.plus(piece.offset(site.turns)));
            result.add(inspect(mc, pos, piece, site.turns));
        }
        return new Survey(plan, result);
    }

    private static Status inspect(MinecraftClient mc, BlockPos pos, Piece piece, int turns) {
        Vec3d eye = mc.player.getEyePos(), center = Vec3d.ofCenter(pos);
        if (eye.squaredDistanceTo(center) > 100 || !mc.world.isChunkLoaded(pos)) return Status.UNKNOWN;
        // Trace to the exact blueprint cell. Never evaluate a block behind an occluder.
        var ray = mc.world.raycast(new RaycastContext(eye, center, RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE, mc.player));
        if (ray.getType() != HitResult.Type.MISS && !ray.getBlockPos().equals(pos)) return Status.UNKNOWN;
        BlockState state = mc.world.getBlockState(pos);
        if (state.isAir() || state.isReplaceable()) return Status.EMPTY;
        if (ray.getType() == HitResult.Type.MISS) return Status.UNKNOWN;
        if (!Registries.BLOCK.getId(state.getBlock()).toString().equals(piece.block())) return Status.BLOCKED;
        boolean hopper = state.isOf(Blocks.HOPPER);
        Direction facing = state.get(hopper ? HopperBlock.FACING : Properties.HORIZONTAL_FACING);
        if (!facing.asString().equalsIgnoreCase(piece.face(turns).name())) return Status.FACING;
        if (hopper && !state.get(HopperBlock.ENABLED)) return Status.LOCKED;
        return Status.FIT;
    }

    static boolean lookingAtChest(MinecraftClient mc) {
        if (mc.world == null || !(mc.crosshairTarget instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !mc.world.isChunkLoaded(hit.getBlockPos())) return false;
        var state = mc.world.getBlockState(hit.getBlockPos());
        return state.isOf(Blocks.CHEST) || state.isOf(Blocks.TRAPPED_CHEST);
    }

    /** Count only the chest portion of an open screen. Never retain inventory or infer a farm's rate. */
    static String storage(GenericContainerScreenHandler handler) {
        int slots = handler.getRows() * 9;
        if ((slots != 27 && slots != 54) || !handler.getCursorStack().isEmpty()) return "";
        int used = 0;
        boolean partial = false;
        for (int i = 0; i < slots; i++) {
            var slot = handler.getSlot(i);
            var stack = slot.getStack();
            if (stack.isEmpty()) continue;
            used++;
            if (stack.getCount() < slot.getMaxItemCount(stack)) partial = true;
        }
        return Checks.storage(slots, used, partial);
    }

    static String crafter(CrafterScreenHandler handler) {
        int disabled = 0, iron = 0, other = 0;
        for (int i = 0; i < 9; i++) {
            if (handler.isSlotDisabled(i)) disabled++;
            else if (handler.getSlot(i).getStack().isOf(Items.IRON_INGOT)) iron++;
            else if (handler.getSlot(i).hasStack()) other++;
        }
        return Checks.crafter(disabled, iron, other);
    }

    static String sorter(HopperScreenHandler handler) {
        int count = 0;
        for (int i = 0; i < 5; i++) {
            var stack = handler.getSlot(i).getStack();
            if (stack.isEmpty() || stack.getMaxCount() != 64 || i == 0 && !stack.isOf(Items.IRON_INGOT)
                    || i > 0 && stack.getCount() != 1) return "核对铁锭槽和四个填充槽";
            count += stack.getCount();
        }
        return "首格 " + (count - 4) + " · 预计强度 " + Checks.signalFor64(count, 5) + " · 核对填充物名称";
    }
}
