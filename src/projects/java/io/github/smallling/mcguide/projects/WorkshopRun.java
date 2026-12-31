package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.guide.GuideOverlay;
import io.github.smallling.mcguide.guide.Observation;
import io.github.smallling.mcguide.guide.Step;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.BuildProbe.*;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;

final class WorkshopRun implements GuideOverlay, TexturePreview.Overlay {
    enum Mode {
        PREVIEW("试摆"), BUILD("施工"), DIAGNOSE("诊断"), GATHER("备料"), CLEANUP("拆支架");
        final String label;
        Mode(String label) { this.label=label; }
    }
    enum Sky { WORLD("随维度",null), DAY("日景",true), NIGHT("夜景",false);
        final String label;
        final Boolean sun;
        Sky(String label,Boolean sun) { this.label=label; this.sun=sun; }
    }

    final Workshop workshop;
    final WorkshopBook.Config config;
    final WorkshopPlan source,plan;
    final Project project;
    final Lessons lesson;
    final Pos origin;
    final long signature;
    final WorkRanges ranges;
    final MotionGuide motion;
    final SiteAudit audit;
    final Model real;
    final List<Pos> scaffolds=new ArrayList<>();
    final List<PlanFiles.Note> notes=new ArrayList<>();
    Model display;
    Mode mode=Mode.PREVIEW;
    Sky sky=Sky.WORLD;
    ProjectionView view=ProjectionView.DEFAULT.enabled(true);
    MotionGuide.Channel channel=MotionGuide.Channel.STILL;
    int index, explode;
    boolean arrows,rangesVisible,marked,playing=true,auto=true;
    boolean inputA,inputB,previousA,previousB,pushed,cycle;
    private DemoModels animated;
    double clock;
    int speed=1;
    boolean autoSupply,accepted;
    private int declinedAt=-1;
    Reading reading=UNKNOWN;
    PlacementCoach coach=PlacementCoach.NONE;
    SiteAudit.Issue selected;
    Supply collecting;
    private int age,lastSaved=-1,savedSize=-1;
    private boolean dirty;
    private boolean pendingRefresh;

    WorkshopRun(Workshop workshop, WorkshopBook.Config config,WorkshopPlan source,Project project,Lessons lesson,
                Pos origin,int cursor,boolean marked) {
        this.workshop=workshop; this.config=config; this.source=source; this.project=project; this.lesson=lesson;
        this.origin=origin; this.marked=marked;
        this.plan=source.styled(config.style());
        index=plan.clamp(cursor);
        motion=new MotionGuide(plan);
        ranges=new WorkRanges(source,config.style(),config.xp(),origin,project);
        display=real=plan.model(origin,0);
        audit=new SiteAudit(plan,real.projection(),ranges,project,workshop.owner.links);
        long stamp=17;
        for(Task t:plan.steps) {
            stamp=31*stamp+t.pos().hashCode();
            stamp=31*stamp+(t.check()?t.label():WorkshopBlocks.encode(t.state())).hashCode();
        }
        signature=stamp;
        arrows=plan.circuits>0 && plan.circuits<80;
        if(lesson!=null) { channel=MotionGuide.Channel.ALL; cycle=true; }
        sync();
    }

    Task task() { return plan.at(index); }
    Pos current() { return origin.plus(task().pos()); }
    boolean full() { return mode==Mode.PREVIEW; }
    int layer() { return view.mode()==ProjectionView.Mode.SINGLE || view.mode()==ProjectionView.Mode.BELOW
            ?Math.clamp(view.layer(),plan.box.min().y(),plan.box.max().y()):task().pos().y(); }
    String stepCount() { return (index+1)+" / "+plan.steps.size(); }
    String summary() { return plan.box.size()+" · "+plan.solids+" 块 · "+plan.circuits+" 元件"; }
    String local(Pos at) {
        var p=MinecraftClient.getInstance().player;
        String diff=BuildRun.offset(at,p.getBlockX(),p.getBlockY(),p.getBlockZ());
        return diff.isEmpty()?"脚下":diff;
    }
    String address() { return MinecraftClient.getInstance().hasReducedDebugInfo()?"相对 "+local(origin):origin.display(); }

    void prepare(MinecraftClient mc,Mode next) {
        var footprint=plan.box.shift(origin);
        if(!origin.valid() || !footprint.min().valid() || !footprint.max().valid())
            throw new IllegalArgumentException("原点超出世界范围");
        if((next==Mode.BUILD || next==Mode.GATHER || next==Mode.CLEANUP) && (footprint.min().y()<mc.world.getBottomY() || footprint.max().y()>=mc.world.getTopY()
                || !mc.world.getWorldBorder().contains(SiteReader.block(footprint.min()))
                || !mc.world.getWorldBorder().contains(SiteReader.block(footprint.max()))))
            throw new IllegalArgumentException("原点高度或范围不合适，请先移位");
        if(next==Mode.GATHER && collecting==null) throw new IllegalArgumentException("先从备料页选择缺少的物品");
        if(next==Mode.CLEANUP && scaffolds.isEmpty()) throw new IllegalArgumentException("还没有登记支架");
        if(next!=Mode.PREVIEW) {
            if(explode!=0) { explode=0; display=real; }
            channel=MotionGuide.Channel.STILL;
        }
        if(next==Mode.PREVIEW) view=view.filter(ProjectionView.Filter.PLAN);
        boolean construction=next==Mode.BUILD || next==Mode.GATHER || next==Mode.CLEANUP;
        if(next==Mode.DIAGNOSE) {
            if(selected==null) view=view.mode(ProjectionView.Mode.ALL,0);
            view=view.filter(ProjectionView.Filter.ERRORS);
        } else if(view.filter()==ProjectionView.Filter.ERRORS && construction)
            view=view.filter(ProjectionView.Filter.PLAN);
        if(construction && (view.mode()==ProjectionView.Mode.SINGLE || view.mode()==ProjectionView.Mode.BELOW))
            view=view.mode(ProjectionView.Mode.FOLLOW,task().pos().y());
        view=view.enabled(true);
        if(mode==Mode.GATHER && next==Mode.BUILD) declinedAt=index;
        mode=next;
        sync();
        reading=UNKNOWN; coach=PlacementCoach.NONE;
        if(next==Mode.BUILD || next==Mode.DIAGNOSE) pendingRefresh=true;
        workshop.preview.close();
    }

    void sync() {
        var shown=view.mode(view.mode(),display.y(layer()));
        display.projection().select(shown,index);
        if(display!=real) real.projection().select(view,index);
    }

    void spread(int gap) {
        Model next=gap==0?real:plan.model(origin,gap);
        explode=gap; display=next;
        sync();
    }
    void shortcut(MinecraftClient mc,boolean toggle,int delta) {
        if(toggle) view=view.enabled(!view.enabled());
        else if(view.enabled()) {
            int y=Math.clamp(layer()+delta,plan.box.min().y(),plan.box.max().y());
            view=view.mode(view.mode()==ProjectionView.Mode.BELOW?ProjectionView.Mode.BELOW:ProjectionView.Mode.SINGLE,y);
        }
        sync();
        say(mc,view.enabled()?view.label(layer()):"已隐藏投影 · J 工坊");
    }

    void move(int cursor) {
        index=plan.clamp(cursor); reading=UNKNOWN; coach=PlacementCoach.NONE;
        if(index!=plan.steps.size()-1) accepted=false;
        selected=null; pendingRefresh=true; sync();
    }

    void playback() {
        if(channel==MotionGuide.Channel.STILL) {
            channel=MotionGuide.Channel.ALL;
            playing=true;
        } else playing=!playing;
    }

    void confirm(MinecraftClient mc) {
        switch(mode) {
            case PREVIEW -> {
                if(lesson==null && motion.paths.isEmpty()) {
                    say(mc,"这张图没有可演示的信号、活塞或物流路径");
                    return;
                }
                if(channel==MotionGuide.Channel.STILL) workshop.preview.close();
                playback();
                say(mc,playing?"教学演示 · 与机器实况分开":"已暂停演示");
            }
            case DIAGNOSE -> {
                var issues=audit.faults();
                if(issues.isEmpty()) { say(mc,"附近没有已确认的差异，换角度再查"); return; }
                // With no explicit selection, the first issue is already highlighted.
                int next=selected==null?1:issues.indexOf(selected)+1;
                selected=issues.get(next%issues.size());
                say(mc,selected.label()+" · "+local(selected.pos()));
            }
            case GATHER -> {
                declinedAt=index;
                mode=Mode.BUILD; pendingRefresh=true; sync(); store();
                say(mc,"已回到第 "+(index+1)+" 步");
            }
            case CLEANUP -> {
                var p=scaffolds.getLast();
                var check=BuildProbe.inspect(mc,Tile.AIR,p,(w,q,s)->new Reading(State.BLOCKED,"仍有方块"));
                if(check.state()!=State.FIT) { say(mc,"先从侧面确认支架已拆且此处可见"); return; }
                scaffolds.removeLast(); dirty=true; store();
                if(scaffolds.isEmpty()) mode=Mode.BUILD;
            }
            case BUILD -> {
                var test=WorkshopProbe.read(mc,task(),current());
                if(!task().check() && test.state()!=State.FIT) {
                    say(mc,test.note()+" · 已人工核对可在 G 继续");
                    return;
                }
                if(index==plan.steps.size()-1) {
                    accepted=true;
                    dirty=true;
                    store();
                    workshop.stop();
                    say(mc,"已自验 · 回到生存引导"+(scaffolds.isEmpty()?"":" · 请复核 "+scaffolds.size()+" 处临时支撑"));
                    return;
                }
                move(index+1);
                store();
            }
        }
    }

    void tick(MinecraftClient mc) {
        age++;
        if(mode==Mode.PREVIEW && playing) clock+=speed==0?.5:speed;
        if(mode==Mode.GATHER && age%5==0 && collecting!=null && mc.currentScreen==null) {
            int have=PackList.read(mc.player.getInventory()).getOrDefault(collecting.key(),0);
            if(have>=collecting.need()) {
                mode=Mode.BUILD; pendingRefresh=true; sync();
                say(mc,"补给完成 · 回到第 "+(index+1)+" 步");
            }
        }
        if(mode!=Mode.BUILD && mode!=Mode.DIAGNOSE) return;
        if(pendingRefresh) { audit.invalidate(); pendingRefresh=false; }
        audit.tick(mc,index,mode==Mode.DIAGNOSE);
        if(mode==Mode.DIAGNOSE) {
            if(selected!=null && age%8==0) {
                var match=audit.faults().stream().filter(i -> i.pos().equals(selected.pos())).findFirst();
                if(match.isPresent()) selected=match.get();
                else selected=null;
            }
            return;
        }
        int first=index;
        do {
            reading=WorkshopProbe.read(mc,task(),current());
            if(!auto || task().check() || reading.state()!=State.FIT || index==plan.steps.size()-1 || index-first>=4) break;
            index++;
        } while(true);
        if(index!=first) { coach=PlacementCoach.NONE; sync(); }
        if(index!=first || age%5==1) coach=PlacementCoach.advise(mc,task(),current(),reading);
        else if(reading.state()!=State.EMPTY && (!coach.supports().isEmpty() || coach.mount()!=null))
            coach=PlacementCoach.NONE;
        if(index!=lastSaved && (age%40==0 || task().check())) store();
        if(index!=declinedAt) declinedAt=-1;
        if(autoSupply && declinedAt<0 && mc.currentScreen==null && age%10==0
                && reading.state()==State.EMPTY && !task().check() && !task().air() && coach.danger().isBlank()) {
            var item=WorkshopBlocks.item(task().state());
            if(item==net.minecraft.item.Items.AIR) return;
            var stock=PackList.read(mc.player.getInventory());
            var original=task().original();
            if(original!=null && stock.keySet().stream().anyMatch(key->PackList.accepts(original.tile(),key))) return;
            int have=stock.getOrDefault(net.minecraft.registry.Registries.ITEM.getId(item).getPath(),0);
            int amount=WorkshopBlocks.units(task().state());
            if(have>=amount) return;
            collecting=new Supply(item,amount,have);
            mode=Mode.GATHER;
            store();
            say(mc,"当前格缺 "+collecting.name()+" · 补齐后自动返回，K 跳过");
        }
    }

    void registerSupports() {
        if(coach.supports().isEmpty()) throw new IllegalArgumentException("未见可用垫块路线");
        for(Pos p:coach.supports()) {
            if(scaffolds.size()>=96) throw new IllegalArgumentException("先清理部分支架");
            if(!scaffolds.contains(p)) scaffolds.add(p);
        }
        dirty=true;
        if(marked && this==workshop.live && mode!=Mode.PREVIEW && mode!=Mode.DIAGNOSE) store();
    }

    void annotate(String text) {
        String clean=PlanFiles.clean(text,120);
        if (task().check() || task().air()) throw new IllegalArgumentException("请选择一个方块，再标注文字");
        notes.removeIf(n -> n.pos().equals(task().pos()));
        if (!clean.isEmpty()) {
            if(notes.size()>=128) throw new IllegalArgumentException("最多 128 条注释");
            notes.add(new PlanFiles.Note(task().pos(),clean));
        }
        dirty=true;
        if(marked && this==workshop.live && mode!=Mode.PREVIEW && mode!=Mode.DIAGNOSE) store();
    }
    String annotation() {
        if(task().check() || task().air()) return "";
        for(var note:notes) if(note.pos().equals(task().pos())) return note.text();
        return "";
    }

    void store() {
        if(!marked || config.id().equals("capture") || !dirty && index==lastSaved && savedSize==scaffolds.size()) return;
        workshop.book.mark(new WorkshopBook.Bookmark(config,origin,index,plan.steps.size(),signature,plan.name,
                List.copyOf(scaffolds),List.copyOf(notes),accepted));
        lastSaved=index; savedSize=scaffolds.size(); dirty=false;
    }
    List<Supply> supply(int from,Integer y) {
        return plan.supplies(from,y,PackList.read(MinecraftClient.getInstance().player.getInventory()),real.projection()::matched);
    }

    void draw(WorldRenderContext context) {
        if(!view.enabled() || mode==Mode.GATHER || context.matrixStack()==null) return;
        workshop.preview.draw(context,display.projection(),full(),this,false);
    }
    @Override public ProjectionBlocks blocks(MinecraftClient mc) {
        var blocks=new ProjectionBlocks(display.projection(),mc.world,display.states(),sky.sun);
        animated=full() && channel!=MotionGuide.Channel.STILL ? new DemoModels(this,blocks) : null;
        return blocks;
    }
    @Override public void motion(WorldRenderContext ctx,net.minecraft.client.util.BufferAllocator scratch) {
        if(animated!=null) animated.render(ctx,scratch);
    }
    double time(WorldRenderContext ctx) {
        return clock+(playing?ctx.tickCounter().getTickDelta(false)*(speed==0?.5:speed):0);
    }
    void input(boolean a,boolean b,boolean reset) {
        previousA=!reset && inputA;
        previousB=!reset && inputB;
        pushed=!reset && (pushed || previousA);
        cycle=false;
        inputA=a; inputB=b;
        clock=0;
    }

    Pos author(Pos placed) {
        var style=config.style();
        Pos raw=style.inverse(placed);
        if(style.count()==1) return raw;
        for(int i=0;i<style.count();i++) {
            var offset=style.delta(source.box,i);
            var cell=new Pos(raw.x()-offset.x(),raw.y(),raw.z()-offset.z());
            if(source.box.contains(cell)) return cell;
        }
        return raw;
    }

    DemoFrame frame(Lessons lab,double t) {
        boolean loop=lesson==null || cycle;
        boolean left=lesson!=null?a(t):(lab==Lessons.REPEAT || lab==Lessons.DOOR) && (int)(t/40)%2==1;
        return new DemoFrame(lab,left,b(t),previousA,previousB,loop,loop?t>=48:pushed,t);
    }

    boolean a(double time) {
        if(!cycle || lesson==null) return inputA;
        return switch(lesson) {
            case CLOCK -> false;
            case SORT,CRAFT,FLY -> true;
            default -> (int)(time/40)%2==1;
        };
    }
    boolean b(double time) {
        if(!cycle || lesson==null || !lesson.two()) return inputB;
        return lesson!=Lessons.CLOCK && (int)(time/80)%2==1;
    }
    boolean modelPistons() { return animated!=null && animated.drivesPistons(); }
    @Override public void lines(WorldRenderContext ctx,VertexConsumerProvider buffers,boolean textured) {
        if(!textured || !full()) ProjectionRenderer.draw(ctx,display.projection(),textured,buffers);
        WorkshopLines.draw(ctx,buffers,this,textured);
    }

    @Override public void openDetails() { workshop.open(null,true); }
    @Override public void detached() {
        if(marked && mode!=Mode.PREVIEW && mode!=Mode.DIAGNOSE) store();
        if(workshop.live==this) {
            workshop.live=null;
            workshop.preview.close();
        }
        audit.invalidate();
    }

    static void say(MinecraftClient mc,String msg) { mc.player.sendMessage(Text.literal(msg),true); }
    String tip() {
        String extra=annotation();
        if(!extra.isBlank()) return extra;
        if(!task().tip().isBlank()) return task().tip();
        return WorkshopProbe.placement(task().state());
    }
    String phase() {
        if(lesson!=null) {
            boolean a=a(clock),b=b(clock);
            String result=frame(lesson,clock).result();
            return cycle && lesson!=Lessons.FLY && lesson!=Lessons.CLOCK ?
                    "A"+(a?1:0)+(lesson.two()?" B"+(b?1:0):"")+"  "+result:result;
        }
        if(plan.id.equals("piston") && channel.shows(MotionGuide.Channel.PISTON))
            return frame(Lessons.DOOR,clock).result();
        if(plan.id.equals("clock") && channel.shows(MotionGuide.Channel.PISTON))
            return frame(Lessons.CLOCK,clock).result();
        return motion.phase(channel,clock);
    }
    @Override public Step update(Observation obs) {
        var mc=MinecraftClient.getInstance();
        if(mc.world==null || mc.player==null) return null;
        String title=plan.name+" · "+mode.label;
        String action, count=stepCount(), why=plan.note, how=tip(), next="J 工坊 · G 详情";
        switch(mode) {
            case PREVIEW -> {
                action=channel==MotionGuide.Channel.STILL?view.label(layer())+" · "+sky.label:"教学演示 · "+phase();
                count=plan.solids+" 块";
                how=explode>0?"分解图不可施工，开工时将合回原位":"只显示图纸。确认场地后从 G 开始施工。";
                next="H 显隐 · [ ] 分层 · K 演示";
            }
            case BUILD -> {
                action=task().title()+" · "+local(current());
                why=coach.danger().isBlank()?reading.note():coach.danger();
                if(why.isBlank()) why=task().section();
                if(!coach.danger().isBlank()) action=coach.danger();
                next=index==plan.steps.size()-1?"实测通过后按 K 结束工程":
                        task().check()?"人工复核通过后按 K":"G 看细节 · K 核对下一步";
            }
            case DIAGNOSE -> {
                var issues=audit.faults();
                var f=selected==null && !issues.isEmpty()?issues.getFirst():selected;
                action=f==null?"走近图纸，逐面检查可见格":f.label()+" · "+local(f.pos());
                count="差异 "+issues.size();
                how=f==null?"红框异常，金框缺块。被遮挡与未加载处仍需复核。":f.fix();
                next="K 下一处 · G 看诊断";
            }
            case GATHER -> {
                var needed=collecting;
                int have=PackList.read(mc.player.getInventory()).getOrDefault(needed.key(),0);
                action=(have>=needed.need()?"已经备齐 ":"先取 ")+needed.name();
                count=have+" / "+needed.need();
                how=SupplyHints.get(needed.item());
                next="补齐自动返回 · K 跳过";
            }
            case CLEANUP -> {
                if(scaffolds.isEmpty()) return null;
                var p=scaffolds.getLast();
                action="核实临时支撑 · "+local(p);
                count="还剩 "+scaffolds.size();
                how="先撤离上方，确认不是永久构件后自上而下拆除。";
                next="拆完看向空格按 K";
            }
            default -> throw new IllegalStateException();
        }
        return Step.of("projects.workshop",title,action,count,why.isBlank()?title:why,how.isBlank()?action:how,next);
    }
}
