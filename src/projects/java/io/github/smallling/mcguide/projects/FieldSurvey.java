package io.github.smallling.mcguide.projects;

import net.minecraft.block.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Direction;

import java.util.*;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.BuildProbe.*;
import static io.github.smallling.mcguide.projects.SiteAudit.Issue;

/** Optional, bounded preflight of the planned foundation and exposed edges. No
 * search of arbitrary terrain. Limit the extra rays independently of diagram size. */
final class FieldSurvey {
    private static final Reading OCCUPIED=new Reading(State.FIT,"已见支承");
    private static final Direction[] SIDES=Direction.values();
    private final WorkshopPlan plan;
    private final Projection model;
    private int cursor,turn;
    private final Map<Pos,Finding> findings=new HashMap<>();
    private record Finding(int frame, boolean ground, Issue issue) {}

    FieldSurvey(WorkshopPlan plan,Projection model) {
        this.plan=plan;
        this.model=model;
    }
    void clear() { findings.clear(); }

    void sample(MinecraftClient mc,int frame) {
        int budget=5;
        var eye=mc.player.getEyePos();
        for(int n=0;n<Math.min(model.cells.length,512) && budget>0;n++) {
            if(cursor==model.cells.length) { cursor=0;turn=(turn+1)%SIDES.length; }
            var cell=model.cells[cursor++];
            if(cell.air || cell.distanceSquared(eye.x,eye.y,eye.z)>121) continue;
            var state=plan.at(cell.step).state();
            boolean foundation=cell.offset.y()==plan.box.min().y();
            boolean circuit=WorkshopBlocks.circuit(state);
            if(!foundation && !circuit) continue;
            Direction dir=circuit?SIDES[turn]:Direction.DOWN;
            var point=MotionGuide.move(cell.pos,dir);
            if(model.at(point)!=null || point.distance(eye.x,eye.y,eye.z,.5)>10) continue;
            budget--;
            boolean ground=foundation && dir==Direction.DOWN;
            var r=BuildProbe.inspect(mc,Tile.AIR,point,(w,p,actual)->{
                if(actual.isOf(Blocks.LAVA)) return new Reading(State.BLOCKED,"紧邻岩浆");
                if(ground && !actual.isSideSolidFullSquare(w,p,Direction.UP))
                    return new Reading(State.ADJUST,"基础下方非整面");
                if(circuit && (WorkshopBlocks.circuit(actual) || actual.isOf(Blocks.REDSTONE_BLOCK)))
                    return new Reading(State.ADJUST,"邻接图外红石 · 核对串电");
                if(circuit && !actual.getFluidState().isEmpty())
                    return new Reading(State.ADJUST,"线路临水 · 先支挡");
                return OCCUPIED;
            });
            findings.remove(point);
            if(!r.outlined() || r.state()==State.PENDING) continue;
            String why=r.problem()?r.note():ground && r==MATCH?"基础下方悬空":"";
            Issue issue=why.isEmpty()?null:new Issue(point,-1,why,ground?
                    "按选址核实落差，必要时打桩。架空或水上设计可保留。":"先确认安全距离。临时断电、围挡液体或调整试摆原点。",false);
            findings.put(point,new Finding(frame,ground,issue));
        }
    }

    void report(int frame,List<String> tips,List<Issue> issues) {
        findings.values().removeIf(s->frame-s.frame>50);
        int foot=0,gaps=0,conflicts=0;
        for(var f:findings.values()) {
            if(f.ground) foot++;
            if(f.issue==null) continue;
            if(f.ground) gaps++; else conflicts++;
            issues.add(f.issue);
        }
        if(foot>0) tips.add("可见基底抽查 "+foot+" 格 · 悬空或支承待核 "+gaps+" 格。架空设计可忽略。");
        if(conflicts>0) tips.add("图纸边缘有 "+conflicts+" 处干扰风险 · 先核对外接红石与邻水。");
    }
}
