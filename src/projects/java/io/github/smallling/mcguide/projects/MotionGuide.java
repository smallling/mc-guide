package io.github.smallling.mcguide.projects;

import net.minecraft.block.*;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.*;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopBlocks.*;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;
import static net.minecraft.state.property.Properties.DELAY;

/** Read-only teaching paths, computed once from a drawing. A phase is deliberately
 * slowed down. The graph is not a redstone simulator and never supplies audit evidence. */
final class MotionGuide {
    enum Channel {
        STILL("静态"), ALL("综合演示"), POWER("信号"), PISTON("活塞"), GOODS("物流");
        final String label;
        Channel(String label) { this.label=label; }
        boolean shows(Channel c) { return this==ALL || this==c; }
    }
    record Arrow(Pos cell,Direction face,boolean eye,boolean hopper) {}
    record Track(Channel channel,Pos from,Pos to,int start,int span,int power) {}
    private record Wave(Pos pos,int time,int power) {}
    private static final Direction[] DIRS=Direction.values();
    final List<Arrow> arrows=new ArrayList<>();
    final List<Track> paths=new ArrayList<>();
    final int period;
    private final WorkshopPlan plan;
    private int end;

    MotionGuide(WorkshopPlan plan) {
        this.plan=plan;
        var start=new ArrayDeque<Wave>();
        var goods=new LinkedHashMap<Pos,List<Pos>>();
        Set<Pos> ends=new HashSet<>();
        for(int i:plan.last.values()) {
            Task t=plan.at(i);
            Pos at=t.pos();
            var s=t.state();
            var d=arrow(s);
            if(d!=null) arrows.add(new Arrow(at,d,s.isOf(Blocks.OBSERVER),s.isOf(Blocks.HOPPER)));
            if(s.getBlock() instanceof PistonBlock) {
                paths.add(new Track(Channel.PISTON,at,move(at,d),0,16,0));
            }
            if(s.isOf(Blocks.HOPPER) || s.isOf(Blocks.DROPPER) || s.isOf(Blocks.CRAFTER)) {
                Pos next=move(at,d);
                var receiver=plan.block(next);
                if(receiver!=null && receiver.state().hasBlockEntity() && acceptsItems(receiver.state()))
                    link(goods,ends,at,next);
            }
            if(s.isOf(Blocks.HOPPER)) {
                var top=at.plus(new Pos(0,1,0));
                var sender=plan.block(top);
                if(sender!=null && acceptsItems(sender.state())) link(goods,ends,top,at);
            }
            if(source(s) || s.isOf(Blocks.COMPARATOR)) start.add(new Wave(at,0,15));
        }
        cargo(goods,ends);
        signal(start);
        period=Math.max(64,Math.min(300,end+16));
    }

    static Pos move(Pos a,Direction d) { return new Pos(a.x()+d.getOffsetX(),a.y()+d.getOffsetY(),a.z()+d.getOffsetZ()); }
    private static boolean source(BlockState s) {
        return s.isOf(Blocks.REDSTONE_BLOCK) || s.getBlock() instanceof LeverBlock || s.getBlock() instanceof ButtonBlock
                || s.getBlock() instanceof RedstoneTorchBlock || s.getBlock() instanceof ObserverBlock
                || s.isOf(Blocks.DAYLIGHT_DETECTOR) || s.isOf(Blocks.DETECTOR_RAIL) || s.getBlock() instanceof AbstractPressurePlateBlock;
    }
    private static boolean acceptsItems(BlockState s) {
        return s.getBlock() instanceof ChestBlock || s.getBlock() instanceof AbstractFurnaceBlock || s.isOf(Blocks.BARREL)
                || s.isOf(Blocks.HOPPER) || s.isOf(Blocks.CRAFTER) || s.getBlock() instanceof DispenserBlock
                || s.getBlock() instanceof ShulkerBoxBlock || s.isOf(Blocks.BREWING_STAND);
    }
    private static void link(Map<Pos,List<Pos>> graph,Set<Pos> ends,Pos a,Pos b) {
        var out=graph.computeIfAbsent(a,k->new ArrayList<>());
        if(!out.contains(b)) out.add(b);
        ends.add(b);
    }
    private void cargo(Map<Pos,List<Pos>> graph,Set<Pos> ends) {
        Map<Pos,Integer> times=new HashMap<>();
        var queue=new ArrayDeque<Pos>();
        for(var p:graph.keySet()) if(!ends.contains(p)) { times.put(p,0); queue.add(p); }
        // Include closed hopper clocks even if no chest feeds them.
        var seen=new HashSet<Pos>();
        for(var root:graph.keySet()) {
            if(!times.containsKey(root) && queue.isEmpty()) { times.put(root,0); queue.add(root); }
            while(!queue.isEmpty()) {
                var p=queue.remove();
                if(!seen.add(p)) continue;
                int start=times.get(p);
                for(var q:graph.getOrDefault(p,List.of())) {
                    paths.add(new Track(Channel.GOODS,p,q,start,8,0));
                    end=Math.max(end,start+8);
                    if(times.putIfAbsent(q,start+8)==null) queue.add(q);
                }
            }
        }
    }

    private static boolean points(BlockState s, Direction step) {
        if (s.isOf(Blocks.OBSERVER)) return step==facing(s).getOpposite();
        if (s.getBlock() instanceof AbstractRedstoneGateBlock) return step==arrow(s);
        return true;
    }

    private void signal(ArrayDeque<Wave> queue) {
        Map<Pos,Integer> reached=new HashMap<>();
        while(!queue.isEmpty()) {
            Wave wave=queue.removeFirst();
            if (reached.getOrDefault(wave.pos,-1)>=wave.power) continue;
            reached.put(wave.pos,wave.power);
            var from=plan.block(wave.pos).state();
            boolean dust=from.isOf(Blocks.REDSTONE_WIRE);
            for(var d:DIRS) {
                if(!points(from,d)) continue;
                var next=move(wave.pos,d);
                var cell=plan.block(next);
                if(dust && d.getAxis().isHorizontal() && (cell==null || !circuit(cell.state()))) {
                    // One-block risers/sinks only. This is an illustrative path, not a
                    // prediction of quasi-connectivity, locking, power budgets or tick order.
                    var up=plan.block(move(next,Direction.UP));
                    var down=plan.block(move(next,Direction.DOWN));
                    if(up!=null && up.state().isOf(Blocks.REDSTONE_WIRE)) cell=up;
                    else if(down!=null && down.state().isOf(Blocks.REDSTONE_WIRE)) cell=down;
                    if(cell!=null) next=cell.pos();
                }
                if(cell==null || cell.air()) continue;
                var s=cell.state();
                if(s.getBlock() instanceof AbstractRedstoneGateBlock && d!=arrow(s)) continue;
                boolean through=s.isOf(Blocks.REDSTONE_WIRE) || s.getBlock() instanceof AbstractRedstoneGateBlock;
                if (!through && !circuit(s)) {
                    if(!(source(from) || from.getBlock() instanceof AbstractRedstoneGateBlock) || !s.isOpaque()) continue;
                    through=true;
                }
                if(source(s) || s.isOf(Blocks.COMPARATOR) && !dust) continue;
                int power=s.isOf(Blocks.REDSTONE_WIRE) && dust?wave.power-1:wave.power;
                if(power<=0 || reached.containsKey(next)) continue;
                int cost=s.contains(DELAY)?s.get(DELAY)*4:3;
                paths.add(new Track(Channel.POWER,wave.pos,next,wave.time,cost,power));
                end=Math.max(end,wave.time+cost);
                if(through) queue.add(new Wave(next,wave.time+cost,s.getBlock() instanceof AbstractRedstoneGateBlock?15:power));
            }
        }
    }

    String phase(Channel channel,double time) {
        if(paths.isEmpty()) return "本图无信号或物流路径";
        double step=time%period;
        return switch(channel) {
            case POWER -> {
                int power=0;
                for(var p:paths) if(p.channel==Channel.POWER && step>=p.start && step<p.start+p.span)
                    power=Math.max(power,p.power);
                yield power==0?"输入与复位":"路径脉冲 · 示意强度 "+power;
            }
            case GOODS -> "蓝色方粒 · 沿输送方向移动";
            case PISTON -> time%32<16?"橙色推杆 · 伸出":"橙色推杆 · 缩回";
            case ALL -> "红 信号   橙 推杆   蓝 物品";
            case STILL -> "静态模型";
        };
    }
}
