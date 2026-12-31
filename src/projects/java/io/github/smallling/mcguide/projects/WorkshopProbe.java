package io.github.smallling.mcguide.projects;

import net.minecraft.block.*;
import net.minecraft.block.enums.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.state.property.Property;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;

import java.util.List;
import java.util.Objects;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.BuildProbe.*;
import static io.github.smallling.mcguide.projects.WorkshopBlocks.*;
import static io.github.smallling.mcguide.projects.WorkshopPlan.Task;
import static net.minecraft.state.property.Properties.*;

/** The same range, line-of-sight and pending-server checks as the classic manual. */
final class WorkshopProbe {
    private WorkshopProbe() {}
    private static final List<Property<?>> FIXED = List.of(AXIS, HORIZONTAL_AXIS, BLOCK_HALF, SLAB_TYPE,
            BED_PART, DOUBLE_BLOCK_HALF, DOOR_HINGE, HANGING, INVERTED, WATERLOGGED, BLOCK_FACE, ORIENTATION,
            CANDLES, PICKLES, LAYERS, EGGS, ROTATION, FLOWER_AMOUNT);
    static Reading read(MinecraftClient mc,Task task,Pos world) {
        return read(mc,task,world,null);
    }

    static Reading read(MinecraftClient mc,Task task,Pos world,java.util.function.Consumer<BlockState> observed) {
        if (task.check()) return new Reading(State.MANUAL,"完成现场试验后再确认");
        if (task.original()!=null) return BuildProbe.inspect(mc,task.original().tile(),world,(view,pos,actual) -> {
            if(observed!=null) observed.accept(actual);
            var result=BuildProbe.compare(view,pos,actual,task.original(),0);
            if(result.state()==State.FIT && actual.isOf(Blocks.REDSTONE_WIRE) && dot(actual)!=dot(task.state()))
                return wireFix(actual);
            return result;
        });
        BlockState target=task.state();
        Tile tile=target.isAir()?Tile.AIR:target.isOf(Blocks.WATER)?Tile.WATER:target.isOf(Blocks.LAVA)?Tile.LAVA:Tile.STONE;
        return BuildProbe.inspect(mc,tile,world,(view,pos,actual) -> {
            if(observed!=null) observed.accept(actual);
            return compare(view,pos,actual,target);
        });
    }

    static Reading compare(BlockView view,BlockPos pos,BlockState actual,BlockState expected) {
        if (!actual.isOf(expected.getBlock())) {
            if(actual.isOf(Blocks.LAVA)) return fix("退开，先隔离熔岩");
            if(expected.isOf(Blocks.FARMLAND) && actual.isOf(Blocks.DIRT)) return fix("在上方留空并用锄头耕地");
            if(expected.isOf(Blocks.REDSTONE_WIRE) && actual.isReplaceable()) return fix("线路缺口 · 先断电再补红石粉");
            return new Reading(State.BLOCKED,"此处是"+actual.getBlock().getName().getString()+"，先核对能否移除");
        }
        if (expected.isAir()) return MATCH;
        if(expected.isOf(Blocks.REDSTONE_WIRE) && dot(expected)!=dot(actual)) return wireFix(actual);
        if (facing(expected)!=facing(actual)) {
            var arrow=arrow(expected);
            return fix(arrow==null?"朝向应为"+face(facing(expected)):arrowName(expected)+"应朝"+face(arrow));
        }
        if (expected.contains(DELAY) && !Objects.equals(expected.get(DELAY),actual.get(DELAY)))
            return fix("中继器 "+actual.get(DELAY)+" 档 → 右击调到 "+expected.get(DELAY)+" 档");
        if (expected.contains(COMPARATOR_MODE) && expected.get(COMPARATOR_MODE)!=actual.get(COMPARATOR_MODE))
            return fix(expected.get(COMPARATOR_MODE)==ComparatorMode.SUBTRACT?"右击切减法模式":"右击切比较模式");
        if (expected.contains(CHEST_TYPE) && expected.get(CHEST_TYPE)!=ChestType.SINGLE
                && expected.get(CHEST_TYPE)!=actual.get(CHEST_TYPE))
            return fix("大箱未按图连接 · 并排放同向箱子，检查左右半边");
        if (expected.getBlock() instanceof AbstractRailBlock && shape(actual)!=shape(expected))
            return fix("调整邻轨为"+railName(shape(expected)));
        if (expected.getBlock() instanceof FluidBlock && expected.getFluidState().isStill()!=actual.getFluidState().isStill())
            return fix(expected.getFluidState().isStill()?"这里应为源方块":"核对水流方向");
        for(var property:FIXED) if(expected.contains(property) &&
                !Objects.equals(actual.getEntries().get(property),expected.getEntries().get(property))) {
            if (property==INVERTED) return fix(expected.get(INVERTED)?"右击日光探测器切为反向":"右击日光探测器切回正向");
            if (property==DOOR_HINGE) return fix(expected.get(DOOR_HINGE)==DoorHinge.RIGHT?"门轴应在右侧":"门轴应在左侧");
            if (property==WATERLOGGED) return fix(expected.get(WATERLOGGED)?"用水桶补含水":"排掉含水");
            if (property==HANGING) return fix(expected.get(HANGING)?"应挂在梁底":"应放在顶面");
            if (property==SLAB_TYPE || property==BLOCK_HALF) return fix("核对上下半格或双层台阶");
            if (property==BED_PART || property==DOUBLE_BLOCK_HALF) return fix("核对另一半是否生成");
            return fix("姿态不符 · "+placement(expected));
        }
        // Running power, lit lamps, crop ages, water levels and open doors change legitimately.
        return MATCH;
    }

    static boolean dot(BlockState s) {
        return s.get(NORTH_WIRE_CONNECTION)==WireConnection.NONE && s.get(EAST_WIRE_CONNECTION)==WireConnection.NONE
                && s.get(SOUTH_WIRE_CONNECTION)==WireConnection.NONE && s.get(WEST_WIRE_CONNECTION)==WireConnection.NONE;
    }

    private static Reading wireFix(BlockState actual) {
        return fix(dot(actual)?"红石粉是点状 · 先断电，右击切回十字":"需要点状红石粉 · 隔开邻线再右击");
    }

    private static Reading fix(String note) { return new Reading(State.ADJUST,note); }

    static Direction requiredSide(BlockState s) {
        if (s.isOf(Blocks.HOPPER)) return facing(s).getOpposite();
        if (s.contains(BLOCK_FACE)) return switch (s.get(BLOCK_FACE)) {
            case CEILING -> Direction.DOWN; case FLOOR -> Direction.UP; case WALL -> facing(s);
        };
        if (s.getBlock() instanceof LadderBlock || s.getBlock() instanceof WallTorchBlock || s.getBlock() instanceof WallSignBlock
                || s.getBlock() instanceof AmethystClusterBlock || s.isOf(Blocks.LIGHTNING_ROD) || s.isOf(Blocks.END_ROD))
            return facing(s);
        if (s.getBlock() instanceof TrapdoorBlock) return facing(s);
        if(s.getBlock() instanceof LanternBlock) return s.get(HANGING)?Direction.DOWN:Direction.UP;
        if (s.getBlock() instanceof AbstractRedstoneGateBlock || s.getBlock() instanceof AbstractRailBlock
                || s.getBlock() instanceof DoorBlock || s.getBlock() instanceof BedBlock || s.isOf(Blocks.REDSTONE_WIRE)
                || s.getBlock() instanceof TorchBlock || s.getBlock() instanceof PlantBlock) return Direction.UP;
        if (s.contains(AXIS)) return Direction.get(Direction.AxisDirection.POSITIVE,s.get(AXIS));
        return null;
    }

    // A horizontal log can be placed against either end. Vertical clicks cannot
    // create an upside-down stair from below its base, even if the base is solid.
    static boolean acceptsFace(BlockState s, Direction side) {
        if (s.contains(AXIS)) return s.get(AXIS)==side.getAxis();
        if (s.getBlock() instanceof TrapdoorBlock)
            return side==facing(s) || side==(s.get(BLOCK_HALF)==BlockHalf.TOP?Direction.DOWN:Direction.UP);
        Direction fixed=requiredSide(s);
        if(fixed!=null) return side==fixed;
        if(side.getAxis().isHorizontal()) return true;
        if(s.contains(BLOCK_HALF)) return (s.get(BLOCK_HALF)==BlockHalf.TOP)==(side==Direction.DOWN);
        if(s.contains(SLAB_TYPE) && s.get(SLAB_TYPE)!=SlabType.DOUBLE)
            return (s.get(SLAB_TYPE)==SlabType.TOP)==(side==Direction.DOWN);
        return true;
    }

    static Direction standSide(BlockState s) {
        var f=facing(s);
        if (f==null || s.isOf(Blocks.HOPPER)) return null;
        if (s.getBlock() instanceof AnvilBlock) return f.rotateYClockwise();
        if (s.contains(BLOCK_FACE) && s.get(BLOCK_FACE)!=BlockFace.WALL
                || s.getBlock() instanceof ObserverBlock || s.getBlock() instanceof StairsBlock || s.getBlock() instanceof DoorBlock
                || s.getBlock() instanceof BedBlock || s.getBlock() instanceof FenceGateBlock) return f.getOpposite();
        return f;
    }

    static String placement(BlockState state) {
        if (state==null) return "现场确认后继续";
        if (state.isAir()) return "保留净空，先核对地形和相邻液体";
        if (generated(state)) return "由另一格或运行时生成，核对即可";
        var f=facing(state);
        var side=requiredSide(state);
        if (state.isOf(Blocks.HOPPER)) return "潜行点接收方的"+face(side)+"面，出口朝"+face(f);
        if (state.contains(BLOCK_FACE)) return switch(state.get(BLOCK_FACE)) {
            case WALL -> "贴墙，点墙的"+face(side)+"面";
            case FLOOR -> "面朝"+face(f)+"，点地面";
            case CEILING -> "面朝"+face(f)+"，点支撑块的底面";
        };
        if (state.isOf(Blocks.OBSERVER)) return "面向"+face(f)+"放，脸朝"+face(f)+"，红点在背面";
        if (state.isOf(Blocks.REPEATER)) return "面向"+face(f.getOpposite())+"放，右击调到"+state.get(DELAY)+"档";
        if (state.isOf(Blocks.COMPARATOR)) return "向"+face(f.getOpposite())+"输出，"+
                (state.get(COMPARATOR_MODE)==ComparatorMode.SUBTRACT?"右击切减法":"保持比较模式");
        if (state.getBlock() instanceof AbstractRailBlock) return "点地面，调整邻轨成"+railName(shape(state));
        if (state.getBlock() instanceof StairsBlock) return "面朝"+face(f)+
                (state.get(BLOCK_HALF)==BlockHalf.TOP?"，点底面或侧面上半格":"，点顶面或侧面下半格");
        if (state.getBlock() instanceof TrapdoorBlock)
            return "站在"+face(f)+"侧，点侧面"+(state.get(BLOCK_HALF)==BlockHalf.TOP?"上半格":"下半格");
        if (state.contains(AXIS)) return switch (state.get(AXIS)) {
            case X -> "点东面或西面，纹理沿东西轴";
            case Y -> "点顶面或底面，纹理竖直";
            case Z -> "点南面或北面，纹理沿南北轴";
        };
        if (state.contains(SLAB_TYPE)) return switch(state.get(SLAB_TYPE)) {
            case BOTTOM -> "点顶面或侧面下半格"; case TOP -> "点底面或侧面上半格";
            case DOUBLE -> "连续放两片台阶，合成整格";
        };
        if (state.isOf(Blocks.FARMLAND)) return "先放泥土再用锄头耕地，附近留水";
        if (state.isOf(Blocks.WATER_CAULDRON)) return "先放炼药锅，再用水桶注水";
        if (state.getBlock() instanceof DoorBlock)
            return "面向"+face(f)+"，靠"+(state.get(DOOR_HINGE)==DoorHinge.LEFT?"左":"右")+"边点击地面";
        if (state.getBlock() instanceof BedBlock) return "面向"+face(f)+"，床头处也需腾空";
        if (state.contains(INVERTED)) return state.get(INVERTED)?"放下后右击一次，切为反向":"保持正向日光模式";
        if (state.isOf(Blocks.CRAFTER)) return "站在"+face(standSide(state))+"侧，出口朝"+face(f)+
                "，顶面朝"+face(state.get(ORIENTATION).getRotation());
        if (side!=null) return "点击支撑块的"+face(side)+"面";
        if (f!=null) return "站在"+face(standSide(state))+"侧放，朝向应为"+face(f);
        return "先找相邻支点，交互方块要潜行点击";
    }
}
