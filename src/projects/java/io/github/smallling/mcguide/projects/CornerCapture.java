package io.github.smallling.mcguide.projects;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.Registries;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;

import java.util.*;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;

/** Explicit selection only. On remote servers capture only faces which pass a current
 * sight test. Never read server chunk data or block entity contents. */
final class CornerCapture {
    static final int LIMIT=32768;
    Pos a,b;
    Bounds box;
    private int cursor,total;
    private final BitSet observed=new BitSet();
    private final Map<Pos,BlockState> cells=new LinkedHashMap<>();
    boolean running;
    static boolean local(MinecraftClient mc) {
        return mc.getServer()!=null && !mc.getServer().isRemote();
    }
    String message="";

    void mark(MinecraftClient mc,BlockHitResult hit,boolean first) {
        if(mc.hasReducedDebugInfo()) throw new IllegalArgumentException("当前世界限制调试信息，框选已停用");
        if(hit==null || hit.getType()!=HitResult.Type.BLOCK || !mc.world.isChunkLoaded(hit.getBlockPos()))
            throw new IllegalArgumentException("请先瞄准角上的方块，再按 J");
        var p=PlacementCoach.pos(hit.getBlockPos());
        if(first) a=p; else b=p;
        reset();
        if(a!=null && b!=null) {
            var candidate=Bounds.of(a,b);
            candidate.validate();
            if((long)candidate.width()*candidate.depth()*candidate.height()>LIMIT) {
                throw new IllegalArgumentException("选区超过 32768 格，请缩小");
            }
            box=candidate;
            total=box.width()*box.depth()*box.height();
        }
    }

    private void reset() {
        running=false; message=""; box=null; total=0;
        cells.clear(); observed.clear(); cursor=0;
    }
    void clear() { reset(); a=null; b=null; }
    void begin() {
        if(box==null || total<1) throw new IllegalArgumentException("先分别记录选区两角");
        if(complete()) {
            cursor=0;
            observed.clear();
            cells.clear();
        }
        running=true;
        message="采集中 · J 返回";
    }
    int size() { return cells.size(); }
    String progress() { return observed.cardinality()+"/"+total+" 格已核对 · 有块 "+size(); }
    boolean complete() { return total>0 && observed.cardinality()==total; }
    private void put(int index,Pos local,BlockState state) {
        if(state!=null && !state.isAir()) {
            if(!Registries.BLOCK.getId(state.getBlock()).getNamespace().equals("minecraft")) {
                running=false;
                message="发现非原版方块，请缩小范围";
                return;
            }
            if(cells.size()>=MAX_CELLS-1) {
                running=false; message="方块超过 8190，请分段"; return;
            }
            cells.put(local,state);
        }
        observed.set(index);
    }

    void tick(MinecraftClient mc) {
        if(!running || mc.player==null || mc.world==null) return;
        if(mc.hasReducedDebugInfo()) { clear(); return; }
        boolean local=local(mc);
        int budget=local?512:14;
        for(int n=0;n<Math.min(1024,total) && budget>0 && running;n++) {
            int i=cursor; cursor=(cursor+1)%total;
            if(observed.get(i)) continue;
            Pos off=new Pos(i%box.width(),i/(box.width()*box.depth()),(i/box.width())%box.depth());
            Pos point=box.min().plus(off);
            BlockPos at=SiteReader.block(point);
            if(!mc.world.isChunkLoaded(at)) continue;
            if(local) {
                put(i,off,mc.world.getBlockState(at)); budget--;
            } else {
                var eye=mc.player.getEyePos();
                if(point.distance(eye.x,eye.y,eye.z,.5)>10) continue;
                budget--;
                var answer=BuildProbe.inspect(mc,Tile.AIR,point,(world,p,state)->{
                    put(i,off,state);
                    return BuildProbe.MATCH;
                });
                if(answer==BuildProbe.MATCH && !observed.get(i)) put(i,off,null);
            }
        }
        if(complete()) { running=false; message="已采集 · 检查后另存图纸"; }
    }

    WorkshopPlan drawing(boolean partial) {
        if(box==null || cells.isEmpty()) throw new IllegalArgumentException("选区里还没有可用方块");
        if(!complete() && !partial) throw new IllegalArgumentException("仍有未见格。绕行采集或明确选择仅可见部分");
        running=false;
        return PlanFiles.drawing("capture","我的选区",complete()?"从选区最小角开始。仅含方块状态。":
                "仅含采集时可见的方块，遮挡处需要手动补全。",cells);
    }
}
