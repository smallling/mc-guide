package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.projects.mixin.PredictionsAccess;
import io.github.smallling.mcguide.projects.mixin.WorldUpdatesAccess;
import net.minecraft.block.*;
import net.minecraft.block.enums.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.state.property.Properties;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;

import static io.github.smallling.mcguide.projects.Blueprint.Face;
import static io.github.smallling.mcguide.projects.Blueprint.Pos;

/** A bounded, client-side sight check of one requested position. Never searches adjacent chunks or containers. */
final class BuildProbe {
    enum State { HIDDEN, FAR, EMPTY, BLOCKED, ADJUST, PENDING, FIT, MANUAL }
    enum Detail { NORMAL, TILL, FLOW, PORTAL }
    record Reading(State state, String note, Detail detail) {
        Reading(State state, String note) { this(state, note, Detail.NORMAL); }
        boolean outlined() { return state != State.HIDDEN && state != State.FAR; }
        boolean problem() { return state == State.BLOCKED || state == State.ADJUST; }
    }
    static final Reading UNKNOWN = new Reading(State.HIDDEN, "换个角度看目标格");
    static final Reading MATCH = new Reading(State.FIT, "可见方块相符");
    static final Reading PENDING = new Reading(State.PENDING, "等待服务器确认方块状态");
    private static final Reading EMPTY = new Reading(State.EMPTY, "等你放置");
    private static final Reading CHECK = new Reading(State.MANUAL, "现场确认后再继续");
    // Height samples for wire and top/bottom slabs. Side samples for signs, buttons and thin doors.
    private static final double[][] SAMPLES = {{.5,.5,.5}, {.5,.025,.5}, {.5,.95,.5},
            {.055,.5,.5}, {.945,.5,.5}, {.5,.5,.055}, {.5,.5,.945}};

    private BuildProbe() {}

    static Pos anchor(MinecraftClient mc, Project project, HitResult target) {
        if (project.spawner() || project.smelter()) return SiteReader.target(mc, project, target);
        if (mc.world == null || !(target instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || hit.getSide() != Direction.UP
                || !mc.world.isChunkLoaded(hit.getBlockPos()) || mc.world.getBlockState(hit.getBlockPos()).isAir()) return null;
        var pos = hit.getBlockPos().up();
        return new Pos(pos.getX(), pos.getY(), pos.getZ());
    }

    static Reading inspect(MinecraftClient mc, BuildPlan.Cell cell, Pos at, int turns) {
        return inspect(mc,cell.tile(),at,(world,pos,state) -> compare(world,pos,state,cell,turns));
    }

    interface Comparison { Reading read(BlockView world, BlockPos pos, BlockState state); }

    static Reading inspect(MinecraftClient mc, Tile tile, Pos at, Comparison comparison) {
        if (mc.world == null || mc.player == null) return UNKNOWN;
        BlockPos pos = SiteReader.block(at);
        var eye = mc.player.getEyePos();
        if (eye.squaredDistanceTo(Vec3d.ofCenter(pos)) > 100) return new Reading(State.FAR, "靠近到 10 格内");
        if (!mc.world.isChunkLoaded(pos)) return UNKNOWN;
        var fluids = tile == Tile.WATER || tile == Tile.LAVA || tile == Tile.AIR
                ? RaycastContext.FluidHandling.ANY : RaycastContext.FluidHandling.NONE;
        for (var sample : SAMPLES) {
            var to = Vec3d.of(pos).add(sample[0], sample[1], sample[2]);
            var hit = mc.world.raycast(new RaycastContext(eye, to, RaycastContext.ShapeType.OUTLINE, fluids, mc.player));
            boolean miss = hit.getType() == HitResult.Type.MISS;
            if (!miss && !hit.getBlockPos().equals(pos)) continue;
            if (tile == Tile.CHECK) return CHECK;
            // A newly placed rail can look unpowered for a frame even on top of a redstone
            // block. Only inspect the visible target, and wait for the vanilla acknowledgement.
            var updates = ((WorldUpdatesAccess) mc.world).mcguideProjects$updates();
            if (((PredictionsAccess) updates).mcguideProjects$predictions().containsKey(pos.asLong()))
                return PENDING;
            var state = mc.world.getBlockState(pos);
            if (state.isAir()) return tile == Tile.AIR ? MATCH : EMPTY;
            if (!miss || state.getBlock() instanceof FluidBlock) return comparison.read(mc.world, pos, state);
            if (state.isReplaceable() && tile != Tile.AIR) return EMPTY;
        }
        return UNKNOWN;
    }

    private static Reading adjust(String note) { return new Reading(State.ADJUST, note); }
    private static boolean sameMaterial(BlockView world, BlockPos p, BlockState s, Tile tile) {
        return switch (tile) {
            case STONE, WALL -> s.isOpaqueFullCube(world, p) && s.isSolidBlock(world, p)
                    && !s.hasBlockEntity() && !(s.getBlock() instanceof FallingBlock)
                    && !s.emitsRedstonePower() && (tile != Tile.WALL || !s.isBurnable());
            case GLASS -> s.isOf(Blocks.GLASS) || s.getBlock() instanceof StainedGlassBlock;
            case SIGN -> s.getBlock() instanceof WallSignBlock;
            case TRAPDOOR -> s.isIn(BlockTags.WOODEN_TRAPDOORS);
            case BED, HEAD -> s.getBlock() instanceof BedBlock;
            case CARPET -> s.isIn(BlockTags.WOOL_CARPETS);
            case DIRT -> s.isOf(Blocks.DIRT) || s.isOf(Blocks.GRASS_BLOCK);
            case SLAB, TOP_SLAB -> s.getBlock() instanceof SlabBlock && !s.isBurnable();
            case JOB -> job(s) != null;
            default -> Registries.BLOCK.getId(s.getBlock()).toString().equals("minecraft:" + tile.block);
        };
    }

    static TradeGuide.Job job(BlockState state) {
        var id = Registries.BLOCK.getId(state.getBlock());
        return id.getNamespace().equals("minecraft") ? TradeGuide.byBlock(id.getPath()) : null;
    }

    static String railName(RailShape shape) {
        return switch (shape) {
            case NORTH_SOUTH -> "南北直线";
            case EAST_WEST -> "东西直线";
            case SOUTH_EAST -> "南接东";
            case SOUTH_WEST -> "南接西";
            case NORTH_WEST -> "北接西";
            case NORTH_EAST -> "北接东";
            case ASCENDING_EAST -> "向东上坡";
            case ASCENDING_WEST -> "向西上坡";
            case ASCENDING_NORTH -> "向北上坡";
            case ASCENDING_SOUTH -> "向南上坡";
        };
    }

    static RailShape shape(BlockState state) {
        return state.contains(Properties.RAIL_SHAPE) ? state.get(Properties.RAIL_SHAPE)
                : state.get(Properties.STRAIGHT_RAIL_SHAPE);
    }

    private static Reading rail(BlockState state, Tile tile, Face facing) {
        var shape = shape(state);
        if (tile == Tile.JUNCTION) {
            boolean connected = switch (shape) {
                case SOUTH_EAST -> facing == Face.SOUTH || facing == Face.EAST;
                case SOUTH_WEST -> facing == Face.SOUTH || facing == Face.WEST;
                case NORTH_WEST -> facing == Face.NORTH || facing == Face.WEST;
                case NORTH_EAST -> facing == Face.NORTH || facing == Face.EAST;
                default -> false;
            };
            return connected ? MATCH : adjust("接好三臂，重铺岔心并切换拉杆");
        }
        boolean ns = facing == Face.NORTH || facing == Face.SOUTH;
        if (shape != (ns ? RailShape.NORTH_SOUTH : RailShape.EAST_WEST))
            return adjust("改成" + (ns ? "南北" : "东西") + "直轨，检查邻轨");
        if (tile == Tile.BOOST && !state.get(Properties.POWERED)) return adjust("检查下方红石块，动力轨应常亮");
        if (tile == Tile.STOP && state.get(Properties.POWERED)) return adjust("停车轨应熄灭，等脉冲结束再查");
        return MATCH;
    }

    static Reading compare(BlockView world, BlockPos pos, BlockState s, BuildPlan.Cell cell, int turns) {
        Tile tile = cell.tile();
        // A source can be replaceable, but cannot count as a clear shaft or the opposite fluid.
        if (s.isOf(Blocks.LAVA) && tile != Tile.LAVA) return adjust("先退开，隔离熔岩");
        if (s.isOf(Blocks.WATER) && (tile == Tile.AIR || tile == Tile.LAVA))
            return new Reading(State.ADJUST, "先截水并排干此格", s.getFluidState().isStill() ? Detail.NORMAL : Detail.FLOW);
        if (tile == Tile.AIR && s.isOf(Blocks.NETHER_PORTAL))
            return new Reading(State.BLOCKED, "门已点燃，先核对门框", Detail.PORTAL);
        if (!sameMaterial(world, pos, s, tile)) {
            if (tile == Tile.FARMLAND && (s.isOf(Blocks.DIRT) || s.isOf(Blocks.GRASS_BLOCK)))
                return new Reading(State.ADJUST, "用锄头耕地", Detail.TILL);
            if (tile == Tile.AIR) return new Reading(State.BLOCKED, "先核对这里能否清空");
            if (s.isReplaceable()) return EMPTY;
            return new Reading(State.BLOCKED, "此处已有" + s.getBlock().getName().getString());
        }
        if (s.contains(Properties.WATERLOGGED) && s.get(Properties.WATERLOGGED)) return adjust("先排掉这里的水");
        Face facing = cell.direction(turns);
        if (tile.track()) return rail(s, tile, facing);
        if (tile == Tile.POST || tile == Tile.HAY)
            return s.get(Properties.AXIS) == Direction.Axis.Y ? MATCH : adjust("点下方顶面，改成竖放");
        if (tile.stairs() && s.get(Properties.BLOCK_HALF) != BlockHalf.BOTTOM)
            return adjust("楼梯倒置，点侧面下半部重放");
        if (tile.trim() && s.get(Properties.SLAB_TYPE) != SlabType.BOTTOM)
            return adjust("台阶应在下半格");
        if (tile == Tile.LAMP || tile == Tile.PENDANT)
            return s.get(Properties.HANGING) == (tile == Tile.PENDANT) ? MATCH
                    : adjust(tile == Tile.LAMP ? "灯笼立在顶面" : "灯笼挂在梁底");
        if (tile == Tile.HEARTH && !s.get(Properties.LIT)) return adjust("用打火石点燃营火");
        if (tile == Tile.GATE) {
            if (s.get(Properties.HORIZONTAL_FACING).getAxis() != Direction.valueOf(facing.name()).getAxis())
                return adjust("栅栏门转九十度");
            return s.get(Properties.OPEN) ? adjust("先关栅栏门") : MATCH;
        }
        if (facing != null) {
            var wanted = Direction.valueOf(facing.name());
            if (tile.inverted()) wanted = wanted.getOpposite();
            Direction actual = switch (tile) {
                case HOPPER -> s.get(HopperBlock.FACING);
                case CRAFTER -> s.get(Properties.ORIENTATION).getFacing();
                case PISTON, STICKY, OBSERVER, DISPENSER, DROPPER -> s.get(Properties.FACING);
                default -> s.get(Properties.HORIZONTAL_FACING);
            };
            if (actual != wanted) return adjust("转向 · " + tile.arrow() + facing.text);
        }
        return switch (tile) {
            case WATER, LAVA -> s.getFluidState().isStill() ? MATCH : adjust("这里需要源方块");
            case SLAB, TOP_SLAB -> s.get(Properties.SLAB_TYPE) == (tile == Tile.SLAB ? SlabType.BOTTOM : SlabType.TOP)
                    ? MATCH : adjust(tile == Tile.SLAB ? "换成下半砖" : "换成上半砖");
            case TRAPDOOR -> s.get(Properties.BLOCK_HALF) != BlockHalf.TOP ? adjust("活板门要贴顶")
                    : s.get(Properties.OPEN) ? adjust("合上活板门") : MATCH;
            case SHUTTER -> s.get(Properties.BLOCK_HALF) == BlockHalf.BOTTOM ? MATCH : adjust("改装在下半格");
            case BED, HEAD -> s.get(Properties.BED_PART) == (tile == Tile.BED ? BedPart.FOOT : BedPart.HEAD)
                    ? MATCH : adjust("检查床头和床尾");
            case DAY -> s.get(Properties.INVERTED) ? MATCH : adjust("切换到反转模式");
            case REPEATER -> s.get(Properties.DELAY) == 1 ? MATCH : adjust("中继器调回一档");
            case DELAY -> s.get(Properties.DELAY) == 4 ? MATCH : adjust("右击中继器到四档");
            case LECTERN -> s.get(Properties.HAS_BOOK) ? adjust("先取走讲台上的书") : MATCH;
            case COMPARE, SUBTRACT -> s.get(Properties.COMPARATOR_MODE) ==
                    (tile == Tile.COMPARE ? ComparatorMode.COMPARE : ComparatorMode.SUBTRACT)
                    ? MATCH : adjust(tile == Tile.COMPARE ? "切到比较模式" : "切到减法模式");
            case LEVER, FLOOR_BUTTON -> s.get(Properties.BLOCK_FACE) == BlockFace.FLOOR ? MATCH : adjust("装在地上");
            case BUTTON -> s.get(Properties.BLOCK_FACE) == BlockFace.WALL ? MATCH : adjust("装在侧面");
            case DOOR_LEFT, DOOR_RIGHT -> s.get(Properties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER
                    ? adjust("应在铁门下半格")
                    : s.get(Properties.DOOR_HINGE) == (tile == Tile.DOOR_LEFT ? DoorHinge.LEFT : DoorHinge.RIGHT)
                    ? MATCH : adjust(tile == Tile.DOOR_LEFT ? "门轴应在左边" : "门轴应在右边");
            case DOOR_TOP -> s.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER ? MATCH : adjust("检查门的高度");
            case WOOD_DOOR, WOOD_TOP -> s.get(Properties.DOUBLE_BLOCK_HALF)
                    != (tile == Tile.WOOD_DOOR ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER)
                    ? adjust("核对木门上下两格") : s.get(Properties.OPEN) ? adjust("先把木门关好") : MATCH;
            case CRAFTER -> s.get(Properties.ORIENTATION).getRotation() == Direction.UP ? MATCH : adjust("合成器顶面朝上");
            default -> MATCH;
        };
    }
}
