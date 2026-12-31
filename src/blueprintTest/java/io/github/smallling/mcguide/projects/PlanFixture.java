package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.PlanHook;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.HopperBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.BlockFace;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.ComparatorMode;
import net.minecraft.block.enums.DoorHinge;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.Orientation;
import net.minecraft.block.enums.RailShape;
import net.minecraft.block.enums.SlabType;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

import static net.minecraft.state.property.Properties.*;

/** Test JAR only. Replay the same ordered coordinates players see into an isolated, fresh save. */
public final class PlanFixture implements PlanHook {
    private final Map<String, Project> projects = new HashMap<>();

    public PlanFixture() {
        for (var project : Project.load()) projects.put(project.id(), project);
    }

    @Override public void build(ServerWorld world, String id, BlockPos origin) {
        place(world, id, origin, 0, c -> true);
    }

    void place(ServerWorld world, String id, BlockPos origin, int turns, Predicate<BuildPlan.Cell> include) {
        boolean xp = id.equals("natural_xp");
        var plan = BuildPlan.create(projects.get(xp ? "natural" : id), xp);
        String hinge = "right";
        int cells = 0;
        for (var c : plan.steps()) {
            if (c.tile() == Tile.CHECK || !include.test(c)) continue;
            BlockPos p = origin.add(SiteReader.block(c.at().turn(turns)));
            BlockState state = state(world, p, c, turns);
            int flags = Block.NOTIFY_ALL;
            switch (c.tile()) {
                case DOOR_LEFT, DOOR_RIGHT, WOOD_DOOR -> {
                    hinge = c.tile() == Tile.DOOR_LEFT ? "left" : "right";
                    flags = Block.FORCE_STATE | Block.NOTIFY_LISTENERS;
                }
                case DOOR_TOP, WOOD_TOP -> state = state.with(DOOR_HINGE, hinge.equals("left") ? DoorHinge.LEFT : DoorHinge.RIGHT);
                case BED -> flags = Block.FORCE_STATE | Block.NOTIFY_LISTENERS;
                default -> { }
            }
            world.setBlockState(p, state, flags);
            if (c.tile() != Tile.AIR && !world.getBlockState(p).isOf(state.getBlock()))
                throw new AssertionError("Could not place " + id + " " + c + " at " + p);
            if (c.tile() != Tile.AIR) {
                var result = BuildProbe.compare(world, p, world.getBlockState(p), c, turns);
                if (result.state() != BuildProbe.State.FIT)
                    throw new AssertionError("Plan and client disagree in " + id + " " + c + " " + result);
            }
            cells++;
        }
        System.out.println("MCGUIDE PLAN placed " + id + " cells=" + cells + " turns=" + turns);
    }

    static BlockState state(ServerWorld world, BlockPos p, BuildPlan.Cell c, int turns) {
        var tile = c.tile();
        var block = Registries.BLOCK.get(Identifier.ofVanilla(tile.block));
        var state = block.getDefaultState();
        var face = c.direction(turns);
        if (face != null) {
            var direction = Direction.valueOf(face.name());
            if (tile.inverted()) direction = direction.getOpposite();
            if (tile.track()) {
                var shape = direction.getAxis() == Direction.Axis.X ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
                state = state.with(state.contains(RAIL_SHAPE) ? RAIL_SHAPE : STRAIGHT_RAIL_SHAPE, shape);
            } else if (tile == Tile.HOPPER) state = state.with(HopperBlock.FACING, direction);
            else if (tile == Tile.CRAFTER) state = state.with(ORIENTATION, Orientation.valueOf(face.name() + "_UP"));
            else if (state.contains(HORIZONTAL_FACING)) state = state.with(HORIZONTAL_FACING, direction);
            else state = state.with(FACING, direction);
        }
        return switch (tile) {
            case WIRE -> {
                var player = world.getServer().getPlayerManager().getPlayerList().getFirst();
                var hit = new BlockHitResult(Vec3d.ofBottomCenter(p), Direction.UP, p.down(), false);
                yield Blocks.REDSTONE_WIRE.getPlacementState(new ItemPlacementContext(player, Hand.MAIN_HAND,
                        new ItemStack(Items.REDSTONE), hit));
            }
            case LEVER, FLOOR_BUTTON -> state.with(BLOCK_FACE, BlockFace.FLOOR);
            case BUTTON -> state.with(BLOCK_FACE, BlockFace.WALL);
            case BED -> state.with(BED_PART, BedPart.FOOT);
            case HEAD -> state.with(BED_PART, BedPart.HEAD);
            case DOOR_LEFT -> state.with(DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER).with(DOOR_HINGE, DoorHinge.LEFT);
            case DOOR_RIGHT, WOOD_DOOR -> state.with(DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER).with(DOOR_HINGE, DoorHinge.RIGHT);
            case DOOR_TOP, WOOD_TOP -> state.with(DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
            case LEAVES -> state.with(PERSISTENT, true);
            case PENDANT -> state.with(HANGING,true);
            case TOP_SLAB -> state.with(SLAB_TYPE, SlabType.TOP);
            case TRAPDOOR -> state.with(BLOCK_HALF, BlockHalf.TOP);
            case SHUTTER -> {
                boolean powered = world.isReceivingRedstonePower(p);
                yield state.with(BLOCK_HALF, BlockHalf.BOTTOM)
                        .with(POWERED, powered).with(OPEN, powered);
            }
            case DAY -> state.with(INVERTED, true);
            case SUBTRACT -> state.with(COMPARATOR_MODE, ComparatorMode.SUBTRACT);
            case DELAY -> state.with(DELAY, 4);
            case FARMLAND -> state.with(MOISTURE, 7);
            case RED_TORCH -> state.with(LIT, !world.isReceivingRedstonePower(p.down()));
            default -> state;
        };
    }

    static void switchAt(ServerWorld world, BlockPos pos, boolean on) {
        var state = world.getBlockState(pos);
        world.setBlockState(pos, state.with(POWERED, on));
        // Floor-mounted switches also notify neighbors of their supporting block.
        if (state.contains(BLOCK_FACE)) {
            var mount = state.get(BLOCK_FACE) == BlockFace.FLOOR ? pos.down()
                    : pos.offset(state.get(HORIZONTAL_FACING).getOpposite());
            world.updateNeighbors(mount, state.getBlock());
        }
    }
}
