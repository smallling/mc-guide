package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.projects.mixin.StairShapeAccess;
import io.github.smallling.mcguide.projects.mixin.WireShapeAccess;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.*;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.Registries;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockRenderView;
import net.minecraft.world.LightType;
import net.minecraft.world.biome.ColorResolver;
import net.minecraft.world.chunk.light.LightingProvider;

import java.util.ArrayList;
import java.util.List;

import static net.minecraft.state.property.Properties.*;

/**
 * A read-only world for the client's block and fluid renderers. Connections are resolved
 * on the complete drawing before any floors are cut. An invisible neighbor then counts
 * as air for face culling, so cutting through a solid wall exposes its top surface.
 */
final class ProjectionBlocks implements BlockRenderView {
    private static final BlockState AIR = Blocks.AIR.getDefaultState();
    private static final BlockRotation[] ROTATION = {BlockRotation.NONE, BlockRotation.CLOCKWISE_90,
            BlockRotation.CLOCKWISE_180, BlockRotation.COUNTERCLOCKWISE_90};

    static final class Piece {
        final Projection.Cell cell;
        final BlockPos pos;
        BlockState state;
        boolean visible = true;
        boolean dynamic;

        Piece(Projection.Cell cell, BlockState state) {
            this.cell = cell;
            this.pos = SiteReader.block(cell.pos);
            this.state = state;
        }
    }

    final Projection projection;
    final List<Piece> pieces;
    private final ClientWorld world;
    private ProjectionLight lighting;
    private boolean fullPreview;
    private final Boolean daylight;
    final int visualRange;
    private final Long2ObjectOpenHashMap<Piece> index;

    ProjectionBlocks(Projection projection, ClientWorld world) {
        this(projection,world,null,null);
    }

    ProjectionBlocks(Projection projection,ClientWorld world,java.util.Map<Integer,BlockState> states,Boolean daylight) {
        this.daylight=daylight;
        visualRange=states==null?Projection.RANGE:Math.min(192,Math.max(Projection.RANGE,32+Math.max(
                projection.plan.max().x()-projection.plan.min().x(),
                Math.max(projection.plan.max().z()-projection.plan.min().z(),
                        projection.plan.max().y()-projection.plan.min().y()))));
        this.projection = projection;
        this.world = world;
        pieces = new ArrayList<>();
        index = new Long2ObjectOpenHashMap<>(projection.cells.length);
        for (var cell : projection.cells) {
            if (cell.air) continue;
            var piece = new Piece(cell, states==null ? state(projection.plan.at(cell.step), projection.turns)
                    : java.util.Objects.requireNonNull(states.get(cell.step)));
            pieces.add(piece);
            index.put(piece.pos.asLong(),piece);
        }
        for (var piece : pieces) piece.state = connect(piece.state, piece.pos);
    }

    // A preview is a static placement. Do not tick redstone, fluids, crops or block entities.
    static BlockState state(BuildPlan.Cell cell, int turns) {
        Tile tile = cell.tile();
        BlockState s = Registries.BLOCK.get(Identifier.ofVanilla(tile.block)).getDefaultState();
        var face = cell.direction(turns);
        if (face != null) {
            Direction direction = Direction.valueOf(face.name());
            if (tile.inverted()) direction = direction.getOpposite();
            if (tile.track()) {
                RailShape shape = direction.getAxis() == Direction.Axis.X ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
                if (tile == Tile.JUNCTION) shape = switch (direction) {
                    case NORTH -> RailShape.NORTH_EAST;
                    case EAST -> RailShape.SOUTH_EAST;
                    case SOUTH -> RailShape.SOUTH_WEST;
                    case WEST -> RailShape.NORTH_WEST;
                    default -> throw new IllegalArgumentException("Vertical junction");
                };
                s = s.with(s.contains(RAIL_SHAPE) ? RAIL_SHAPE : STRAIGHT_RAIL_SHAPE, shape);
            } else if (tile == Tile.HOPPER) s = s.with(HopperBlock.FACING, direction);
            else if (tile == Tile.CRAFTER) s = s.with(ORIENTATION, Orientation.valueOf(face.name()+"_UP"));
            else s = s.with(s.contains(HORIZONTAL_FACING) ? HORIZONTAL_FACING : FACING, direction);
        } else {
            // Even an unlabelled component should turn with its room.
            s = s.rotate(ROTATION[turns]);
        }
        return switch (tile) {
            case LEVER, FLOOR_BUTTON -> s.with(BLOCK_FACE, BlockFace.FLOOR);
            case BUTTON -> s.with(BLOCK_FACE, BlockFace.WALL);
            case BED -> s.with(BED_PART, BedPart.FOOT);
            case HEAD -> s.with(BED_PART, BedPart.HEAD);
            case DOOR_LEFT, DOOR_RIGHT, WOOD_DOOR -> s.with(DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)
                    .with(DOOR_HINGE, tile == Tile.DOOR_LEFT ? DoorHinge.LEFT : DoorHinge.RIGHT);
            case DOOR_TOP, WOOD_TOP -> s.with(DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
            case LEAVES -> s.with(PERSISTENT, true);
            case PENDANT -> s.with(HANGING, true);
            case TOP_SLAB -> s.with(SLAB_TYPE, SlabType.TOP);
            case TRAPDOOR -> s.with(BLOCK_HALF, BlockHalf.TOP);
            case SHUTTER -> s.with(BLOCK_HALF, BlockHalf.BOTTOM);
            case DAY -> s.with(INVERTED, true);
            case SUBTRACT -> s.with(COMPARATOR_MODE, ComparatorMode.SUBTRACT);
            case DELAY -> s.with(DELAY, 4);
            case FARMLAND -> s.with(MOISTURE, 7);
            case BOOST -> s.with(POWERED, true);
            // Start with a cross, as when placing dust from the hotbar.
            case WIRE -> s.with(NORTH_WIRE_CONNECTION, WireConnection.SIDE).with(SOUTH_WIRE_CONNECTION, WireConnection.SIDE)
                    .with(EAST_WIRE_CONNECTION, WireConnection.SIDE).with(WEST_WIRE_CONNECTION, WireConnection.SIDE);
            default -> s;
        };
    }

    private BlockState connect(BlockState state, BlockPos pos) {
        Block block = state.getBlock();
        if (block instanceof StairsBlock)
            return state.with(STAIR_SHAPE, StairShapeAccess.mcguideProjects$stairs(state,this,pos));
        if (block instanceof RedstoneWireBlock)
            return ((WireShapeAccess) block).mcguideProjects$wire(this,state,pos);
        if (block instanceof DoorBlock && state.get(DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            var lower = getBlockState(pos.down());
            if (lower.isOf(block)) return state.with(DOOR_HINGE,lower.get(DOOR_HINGE));
        }
        if (block instanceof PaneBlock || block instanceof FenceBlock) {
            for (Direction dir : Direction.Type.HORIZONTAL) {
                var adjacent = pos.offset(dir);
                var next = getBlockState(adjacent);
                var side = dir.getOpposite();
                boolean full = next.isSideSolidFullSquare(this,adjacent,side);
                boolean join = block instanceof PaneBlock pane ? pane.connectsTo(next,full)
                        : ((FenceBlock)block).canConnect(next,full,side);
                state = state.with(ConnectingBlock.FACING_PROPERTIES.get(dir),join);
            }
        }
        return state;
    }

    BlockState planned(BlockPos pos) {
        Piece piece = index.get(pos.asLong());
        return piece == null ? AIR : piece.state;
    }

    @Override public BlockState getBlockState(BlockPos pos) {
        Piece piece = index.get(pos.asLong());
        return piece == null || !piece.visible ? AIR : piece.state;
    }

    @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public int getHeight() { return world.getHeight(); }
    @Override public int getBottomY() { return world.getBottomY(); }
    @Override public float getBrightness(Direction dir, boolean shade) { return world.getBrightness(dir,shade); }
    @Override public LightingProvider getLightingProvider() { return world.getLightingProvider(); }

    // No hidden-world light samples. Construction and cutaways keep even fill light
    // for readability. Calculate light for the intact building only once per site.
    boolean light(boolean appearanceOnly) {
        boolean whole = appearanceOnly && projection.view().mode()==ProjectionView.Mode.ALL;
        if (whole==fullPreview) return false;
        fullPreview = whole;
        if (whole && lighting==null) {
            var first = projection.origin.plus(projection.plan.min().turn(projection.turns));
            var last = projection.origin.plus(projection.plan.max().turn(projection.turns));
            lighting = new ProjectionLight(first,last,daylight==null?world.getDimension().hasSkyLight():daylight);
            var sides = Direction.values();
            for (var piece : pieces) {
                var s = piece.state;
                var pos = piece.pos;
                int opacity = s.getOpacity(this,pos);
                int faces = 0;
                if (opacity<15 && s.isOpaque() && s.hasSidedTransparency()) {
                    for (var side : sides) if (s.isSideSolidFullSquare(this,pos,side))
                        faces |= 1 << side.getId();
                }
                lighting.source(pos.getX(),pos.getY(),pos.getZ(),s.getLuminance(),opacity,faces);
            }
            lighting.calculate();
        }
        return true;
    }

    @Override public int getLightLevel(LightType type, BlockPos pos) {
        boolean sun = type==LightType.SKY;
        if (!fullPreview) return sun ? 15 : 10;
        int level = lighting.level(sun,pos.getX(),pos.getY(),pos.getZ());
        return sun ? level : Math.max(Boolean.FALSE.equals(daylight)?2:5,level);
    }
    @Override public int getBaseLightLevel(BlockPos pos, int ambientDarkness) {
        return Math.max(getLightLevel(LightType.BLOCK,pos),getLightLevel(LightType.SKY,pos)-ambientDarkness);
    }
    @Override public int getColor(BlockPos pos, ColorResolver resolver) {
        return world.isChunkLoaded(pos) ? world.getColor(pos,resolver) : 0xffffff;
    }
}
