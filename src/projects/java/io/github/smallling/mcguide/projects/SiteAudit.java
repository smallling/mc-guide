package io.github.smallling.mcguide.projects;

import net.minecraft.block.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.CrafterScreenHandler;
import net.minecraft.screen.HopperScreenHandler;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

import java.util.*;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.BuildProbe.*;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;
import static net.minecraft.state.property.Properties.*;

/** Findings are evidence, not permanent marks. Every lookup is on a loaded, visible
 * design target, or an inventoried slot of a menu the player just opened. */
final class SiteAudit {
    record Issue(Pos pos,int step,String label,String fix,boolean missing) {}
    record Timed(Issue issue,int tick) {}
    final WorkshopPlan plan;
    final Projection view;
    final WorkRanges ranges;
    private final Project project;
    private final PortalLinks portals;
    private final Map<Pos,Timed> extra=new LinkedHashMap<>();
    private final BlockState[] observed;
    private final FieldSurvey survey;
    private int frame,scan;
    private int clearSeen;
    private final List<String> tips=new ArrayList<>();
    private final List<Issue> faults=new ArrayList<>();
    private final List<Issue> visible=Collections.unmodifiableList(faults);
    private String opened="";
    private int seenAt;
    private BlockPos click;
    private int pending;
    private net.minecraft.screen.ScreenHandler observedMenu;
    private double lastX,lastY,lastZ;
    private int blink;

    SiteAudit(WorkshopPlan plan, Projection projection, WorkRanges ranges, Project project, PortalLinks portals) {
        this.plan=plan; this.view=projection; this.ranges=ranges; this.project=project; this.portals=portals;
        observed=new BlockState[plan.steps.size()];
        survey=new FieldSurvey(plan,projection);
    }

    void invalidate() {
        view.invalidate();
        extra.clear(); tips.clear(); faults.clear();
        scan=0; blink=0; clearSeen=0;
        survey.clear();
    }

    void panelTarget(BlockHitResult hit) {
        observedMenu=null;
        pending=24; click=hit.getBlockPos().toImmutable();
    }

    void panel(MinecraftClient mc) {
        if (pending<=0 || click==null || mc.player==null) return;
        pending--;
        var cell=view.at(PlacementCoach.pos(click));
        if(cell==null || cell.air) return;
        var expected=plan.at(cell.step).state();
        var handler=mc.player.currentScreenHandler;
        if(observedMenu!=null && handler!=observedMenu) { pending=0;observedMenu=null;return; }
        if(handler.getRevision()==0) return;
        if (handler instanceof HopperScreenHandler hopper && expected.isOf(Blocks.HOPPER)) {
            if (WorkshopBlocks.facing(expected).getAxis().isVertical()) return;
            var next=view.at(PlacementCoach.pos(click.offset(WorkshopBlocks.facing(expected))));
            if (next==null || !plan.at(next.step).state().isOf(Blocks.COMPARATOR)) return;
            String section=plan.at(cell.step).section();
            opened=filter(hopper,section.contains("骨头")?"bone":section.contains("甘蔗")?"sugar_cane":
                    section.contains("小麦")?"wheat":plan.id.equals("sorter") || section.contains("铁锭")
                    || plan.id.equals(Lessons.SORT.id())?"iron_ingot":"");
        } else if(handler instanceof CrafterScreenHandler crafter && expected.isOf(Blocks.CRAFTER)) {
            opened=SiteReader.crafter(crafter);
        } else return;
        seenAt=frame; pending=24; observedMenu=handler;
    }

    static String filter(HopperScreenHandler hopper,String target) {
        if(!hopper.getCursorStack().isEmpty()) return "先把光标物品放回，再读过滤层";
        var first=hopper.getSlot(0).getStack();
        if(first.isEmpty() || first.getMaxCount()!=64) return "首格需可堆叠 64 件的目标物";
        if(!target.isEmpty() && !net.minecraft.registry.Registries.ITEM.getId(first.getItem()).getPath().equals(target))
            return "首格品种不符 · 检查这一路的分类物";
        for(int i=1;i<5;i++) {
            var s=hopper.getSlot(i).getStack();
            if(s.getCount()!=1 || s.getMaxCount()!=64 || ItemStack.areItemsAndComponentsEqual(first,s))
                return "第 "+(i+1)+" 槽需单个独立填充物";
            if(!s.contains(DataComponentTypes.CUSTOM_NAME)) return "第 "+(i+1)+" 槽请用铁砧改名，避免混料";
        }
        int n=first.getCount();
        return "首格 "+n+" · 强度 "+Checks.signalFor64(n+4,5)+(n==41?" · 静态配比相符":" · 停料后应回到 41");
    }

    String recentBox() { return frame-seenAt<=400?opened:""; }
    List<Issue> faults() { return visible; }
    List<String> tips() { return List.copyOf(tips); }

    void tick(MinecraftClient mc,int current,boolean diagnose) {
        frame++;
        var eye=mc.player.getEyePos();
        if(eye.squaredDistanceTo(lastX,lastY,lastZ)>2.25) {
            lastX=eye.x;lastY=eye.y;lastZ=eye.z;
            extra.clear(); clearSeen=0; survey.clear();
        }
        view.sample(eye.x,eye.y,eye.z,current,
                (i,p) -> {
                    observed[i]=null;
                    return WorkshopProbe.read(mc,plan.at(i),p,s->observed[i]=s);
                });
        if(diagnose) {
            survey.sample(mc,frame);
            int size=ranges.clearance.size();
            for(int i=0;i<Math.min(size,4);i++) {
                Pos point=ranges.clearance.get(scan++%size);
                if(point.distance(eye.x,eye.y,eye.z,.5)>10) continue;
                examine(mc,point);
            }
        }
        if(blink++%8==0) refresh(mc,current);
    }

    private void examine(MinecraftClient mc,Pos point) {
        var cell=view.at(point);
        if (cell!=null && !cell.air && !plan.at(cell.step).state().isOf(Blocks.WATER)) return;
        Reading r=BuildProbe.inspect(mc,Tile.AIR,point,(v,p,state) -> {
            if(state.isOf(Blocks.WATER)) return MATCH;
            return new Reading(State.BLOCKED,"生成位被"+state.getBlock().getName().getString()+"占用");
        });
        extra.remove(point);
        if (!r.outlined() || r.state()==State.PENDING) return;
        String problem=r.problem()?r.note():"";
        if (!r.problem()) {
            clearSeen=frame;
            var area=ranges.nearest(net.minecraft.util.math.Vec3d.ofCenter(SiteReader.block(point)));
            if(area!=null && area.type()==WorkRanges.Type.TOWER) {
                var pos=SiteReader.block(point);
                int artificial=mc.world.getLightLevel(LightType.BLOCK,pos);
                int sky=mc.world.getLightLevel(LightType.SKY,pos);
                if(artificial>0 || sky>0) problem="查顶板和光源 · 方块光 "+artificial+" / 天空光 "+sky;
            }
        }
        if(!problem.isEmpty()) extra.put(point,new Timed(new Issue(point,-1,problem,"先停机。检查此格净空、侧墙和临时照明。",false),frame));
    }

    void refresh(MinecraftClient mc,int current) {
        tips.clear(); faults.clear();
        var p=mc.player.getPos();
        Bounds region=plan.box.shift(view.origin);
        if(region.min().y()<mc.world.getBottomY() || region.max().y()>=mc.world.getTopY())
            tips.add("超出世界高度 · 移动原点，禁止直接施工");
        if(!mc.world.getWorldBorder().contains(SiteReader.block(region.min()))
                || !mc.world.getWorldBorder().contains(SiteReader.block(region.max())))
            tips.add("有角点超出世界边界");
        if(mc.world.getDimension().ultrawarm() && plan.steps.stream().anyMatch(t -> !t.check() && t.state().isOf(Blocks.WATER)))
            tips.add("当前维度会蒸发水源 · 请换址");
        if(plan.id.equals("base:nether") && mc.world.getRegistryKey()!=World.NETHER)
            tips.add("这是下界港图纸，当前维度只适合试摆");
        if (project!=null) {
            String restriction=Checks.difficulty(project,mc.world.getDifficulty()==net.minecraft.world.Difficulty.PEACEFUL,
                    mc.world.getRegistryKey()==World.OVERWORLD);
            if(!restriction.isBlank()) tips.add(restriction);
        }
        extra.values().removeIf(t -> frame-t.tick>50 || t.issue.pos.distance(p.x,p.y,p.z,.5)>11);
        for (Timed f:extra.values()) faults.add(f.issue);
        survey.report(frame,tips,faults);
        int locked=0,hot=0;
        for(var cell:view.cells) {
            Reading r=view.reading(cell);
            Task task=plan.at(cell.step);
            var s=task.state();
            if (r.problem() || r.state()==State.EMPTY && !cell.air) {
                boolean absent=r.state()==State.EMPTY;
                String label=absent?(s.isOf(Blocks.REDSTONE_WIRE)?"线路断点 · 补红石粉":"缺 "+s.getBlock().getName().getString()):r.note();
                String how=task.original()==null?WorkshopProbe.placement(s):task.original().placement(0);
                if(how.isEmpty()) how=task.tip().isEmpty()?WorkshopProbe.placement(s):task.tip();
                if(r.state()==State.ADJUST && s.isOf(Blocks.REDSTONE_WIRE)) how="切断电源，确认相邻线路是否连通后再测试。";
                faults.add(new Issue(cell.pos,cell.step,label,how,absent));
            } else if (r.state()==State.FIT && (s.isOf(Blocks.HOPPER) || s.isOf(Blocks.REDSTONE_WIRE))) {
                var actual=observed[cell.step];
                if(actual==null) continue;
                if (actual.isOf(Blocks.HOPPER) && !actual.get(ENABLED)) locked++;
                if (actual.isOf(Blocks.REDSTONE_WIRE) && actual.get(POWER)>0) hot++;
            }
        }
        faults.sort(Comparator.comparing(Issue::missing)
                .thenComparingDouble(i->i.pos.distance(p.x,p.y,p.z,.5)));
        if(locked>0) tips.add("可见 "+locked+" 只漏斗被锁 · 先区分过滤锁和意外供电");
        if(hot>0) tips.add("可见 "+hot+" 格粉带电 · 先断开电源再拆线");
        if(!recentBox().isBlank()) tips.add("上次开箱 · "+opened);
        var a=ranges.nearest(p);
        if(a!=null) {
            tips.addAll(ranges.report(mc,plan,view,a));
            if(!ranges.clearance.isEmpty() && (clearSeen==0 || frame-clearSeen>50))
                tips.add("尚未看清平台净空 · 靠近，再逐面巡查");
        }
        if(project!=null && (project.transport() || project.village())) {
            var detail=RouteReader.focus(mc,project);
            if(!detail.isEmpty()) tips.add(detail);
        }
        if ((plan.id.equals("portal_hub") || plan.id.equals("base:nether")) && !mc.hasReducedDebugInfo()) {
            boolean surface=mc.world.getRegistryKey()==World.OVERWORLD;
            if (surface || mc.world.getRegistryKey()==World.NETHER) {
                tips.add(portals.comparison(0,surface));
                tips.add("用同一组手记实测两端；换算只给候选。串门先核对高度与旧门。");
            }
        }
        if(plan.circuits>0) tips.add("检修从输入开始。用一次脉冲查中继方向、档位、比较器模式和漏斗出口。");
        if(plan.id.contains("sort") || plan.id.startsWith("base:"))
            tips.add("打开紧邻比较器的过滤漏斗，核实首格与四个改名填充物。");
        if(plan.id.equals("crafter") || plan.id.equals(Lessons.CRAFT.id()))
            tips.add("打开合成器核对禁用格。先试 8 锭，再补第 9 锭。");
        tips.add("仅核对附近可见目标；未见、未加载或待同步均不作通过。");
    }
}
