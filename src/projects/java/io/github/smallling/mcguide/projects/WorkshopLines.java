package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideUi;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.*;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.MotionGuide.Channel;
import static io.github.smallling.mcguide.projects.WorkshopRun.Mode;

/** Thin, depth-tested overlay. Every coordinate comes from the drawing or a visible
 * construction suggestion. Animation uses the client clock; no block renderer is ticked. */
final class WorkshopLines {
    private static final int MINT=0x55f7c3, GOLD=0xffd272, RED=0xff6956,
            BLUE=0x52c8ff, LILAC=0xde99ff, ORANGE=0xff9238, WHITE=0xffffff;
    private final MatrixStack matrices;
    private final VertexConsumer pen;
    private final Vec3d camera;
    private final WorkshopRun run;
    private final Projection projection;
    private final double time;
    private final boolean textured;

    private WorkshopLines(WorldRenderContext ctx,VertexConsumerProvider out,WorkshopRun r,boolean textured) {
        this.textured=textured;
        matrices=ctx.matrixStack(); camera=ctx.camera().getPos();
        pen=out.getBuffer(PreviewLayer.MARKER);
        run=r; projection=r.display.projection();
        time=r.time(ctx);
    }
    static void draw(WorldRenderContext ctx, VertexConsumerProvider out, WorkshopRun run, boolean textured) {
        new WorkshopLines(ctx,out,run,textured).draw();
    }
    private void draw() {
        if(run.mode==Mode.BUILD) {
            if(run.reading.outlined() || run.task().check())
                frame(position(run.current()),.515,run.reading.problem()?RED:GOLD);
            var guide=run.coach;
            if(guide.foot()!=null) {
                var p=Vec3d.ofBottomCenter(guide.foot()).add(0,.025,0);
                box(p,.405,.014,.405,MINT);
                arrow(p,p.add(Vec3d.ofCenter(SiteReader.block(run.current())).subtract(p).multiply(1,0,1)
                        .normalize().multiply(.38)),MINT);
            }
            if(guide.mount()!=null) {
                var side=guide.side();
                Vec3d v=Vec3d.of(side.getVector());
                var center=PlacementCoach.surface(guide.mount(),side).add(v.multiply(.012));
                box(center,side.getOffsetX()!=0?.012:.365,side.getOffsetY()!=0?.012:.365,side.getOffsetZ()!=0?.012:.365,BLUE);
                frame(PlacementCoach.aim(guide.mount(),side,run.task().state()).add(v.multiply(.012)),.045,WHITE);
            }
            for(var p:guide.supports()) frame(position(p),.47,LILAC);
        } else if(run.mode==Mode.DIAGNOSE) {
            var faults=run.audit.faults();
            for(int i=0;i<Math.min(96,faults.size());i++) {
                var f=faults.get(i);
                frame(position(f.pos()),.51,f.missing()?GOLD:RED);
            }
            var selected=run.selected==null && !faults.isEmpty()?faults.getFirst():run.selected;
            if(selected!=null) {
                var p=position(selected.pos());
                frame(p,.55,WHITE);
                arrow(p.add(0,1.7,0),p.add(0,.59,0),GOLD);
            }
        } else if(run.mode==Mode.CLEANUP && !run.scaffolds.isEmpty()) {
            frame(position(run.scaffolds.getLast()),.52,LILAC);
        }
        if(run.rangesVisible && run.explode==0) ranges();
        if(run.arrows || run.channel!=Channel.STILL) flows();
    }

    private void ranges() {
        var b=run.plan.box.shift(run.origin);
        bounds(b,WHITE);
        for(var zone:run.plan.zones) bounds(zone.bounds().shift(run.origin),zone.reserved()?LILAC:BLUE);
        for(var area:run.ranges.areas) {
            bounds(area.box(),MINT);
            var center=position(area.center());
            switch(area.type()) {
                case CAGE -> sphere(center,16,BLUE);
                case TOWER -> {
                    var stand=position(area.stand());
                    frame(stand,.6,BLUE);
                    line(stand,center,BLUE);
                    var p=MinecraftClient.getInstance().player.getPos();
                    sphere(p,24,ORANGE);
                    sphere(p,128,BLUE);
                }
                case IRON -> box(center,8.5,6.5,8.5,GOLD);
                case VILLAGE -> box(center,12,4,12,GOLD);
            }
        }
    }

    private void flows() {
        int count=0;
        if(run.arrows) for(var a:run.motion.arrows) {
            if(!shown(a.cell())) continue;
            Vec3d point=relative(a.cell());
            if(point.squaredDistanceTo(camera)>1024) continue;
            Vec3d dir=Vec3d.of(a.face().getVector());
            Vec3d up=a.face().getAxis().isVertical()?new Vec3d(1,0,0):new Vec3d(0,1,0);
            Vec3d normal=dir.crossProduct(up);
            int color=a.eye()?LILAC:a.hopper()?BLUE:GOLD;
            for(Vec3d n:new Vec3d[]{up,up.negate(),normal,normal.negate()}) {
                if(n.dotProduct(camera.subtract(point))<.1) continue;
                var c=point.add(n.multiply(.522));
                arrow(c.subtract(dir.multiply(.34)),c.add(dir.multiply(.36)),color);
            }
            if(++count>=160) break;
        }
        if(run.channel==Channel.STILL || run.mode!=Mode.PREVIEW) return;
        double phase=time%run.motion.period;
        DemoFrame lesson=run.lesson==null?null:run.frame(run.lesson,time);
        count=0;
        for(var path:run.motion.paths) {
            if(!run.channel.shows(path.channel()) || !shown(path.from())) continue;
            var p=relative(path.from());
            if(p.squaredDistanceTo(camera)>2304) continue;
            var q=relative(path.to());
            if(path.channel()==Channel.PISTON) {
                if(textured && run.modelPistons()) continue;
                var dir=q.subtract(p).normalize();
                double t=.5-.5*Math.cos(time*Math.PI/16);
                if(lesson!=null) {
                    var local=run.author(path.from());
                    t=switch(run.lesson) {
                        case CLOCK -> local.x()==1?1-lesson.clockSide():lesson.clockSide();
                        case FLY -> lesson.a() && lesson.flight()<240?t:0;
                        default -> lesson.slide(local,true);
                    };
                }
                Vec3d base=p.add(dir.multiply(.35));
                Vec3d face=base.add(dir.multiply(t));
                Vec3d middle=base.lerp(face,.5);
                box(middle,.09+t*.5*Math.abs(dir.x),.09+t*.5*Math.abs(dir.y),.09+t*.5*Math.abs(dir.z),ORANGE);
                box(face,.47-.39*Math.abs(dir.x),.47-.39*Math.abs(dir.y),.47-.39*Math.abs(dir.z),ORANGE);
            } else {
                if(!shown(path.to())) continue;
                boolean item=path.channel()==Channel.GOODS;
                if(lesson!=null && (item ? !lesson.cargo(run.author(path.from()),run.author(path.to())) :
                        !powered(lesson,path.from()) || !powered(lesson,path.to()))) continue;
                if(!item) {
                    p=liftSignal(path.from(),p);
                    q=liftSignal(path.to(),q);
                }
                double t=(phase-(path.start()%run.motion.period))/path.span();
                if(t<0 || t>1) {
                    if(!item && t>1 && t<3) line(p,q,0xff6730);
                    continue;
                }
                Vec3d cursor=p.lerp(q,t);
                int color=item?BLUE:RED;
                line(p,cursor,color);
                frame(cursor,item?.145:.085,color);
                if(item) frame(cursor,.095,WHITE);
                else bar(cursor,path.power());
            }
            if(++count>160) break;
        }
    }
    private boolean powered(DemoFrame frame,Pos at) {
        var cell=run.plan.block(at);
        if(cell==null) return false;
        var state=cell.state();
        Pos local=run.author(at);
        if(state.isOf(Blocks.REDSTONE_WIRE)) return frame.dust(local)>0;
        if(state.isOf(Blocks.REDSTONE_LAMP)) return frame.lamp(local);
        if(state.isOf(Blocks.LEVER)) return frame.lever(local);
        if(state.isOf(Blocks.OBSERVER)) return frame.lab()!=Lessons.OBSERVE || frame.pulse();
        if(state.getBlock() instanceof net.minecraft.block.RedstoneTorchBlock) return frame.torch(local);
        if(state.getBlock() instanceof net.minecraft.block.AbstractRedstoneGateBlock) return frame.gate(local);
        if(state.isOf(Blocks.STONE_BUTTON)) return frame.pulse() && (local.x()<0)==frame.a();
        return true;
    }
    private Vec3d liftSignal(Pos pos,Vec3d p) {
        var t=run.plan.block(pos);
        return t!=null && t.state().isOf(Blocks.REDSTONE_WIRE)?p.add(0,-.36,0):p;
    }
    private void bar(Vec3d p,int strength) {
        Vec3d foot=p.add(0,.12,0);
        line(foot,foot.add(0,strength/33.0,0),GOLD);
    }
    private boolean shown(Pos local) { return projection.includes(run.display.y(local.y())); }
    private Vec3d relative(Pos p) { return position(run.origin.plus(run.display.lift(p))); }
    private static Vec3d position(Pos p) { return Vec3d.ofCenter(SiteReader.block(p)); }
    private void bounds(WorkshopPlan.Bounds b,int color) {
        var lo=Vec3d.of(SiteReader.block(b.min())).add(-.02,-.02,-.02);
        var hi=Vec3d.of(SiteReader.block(b.max())).add(1.02,1.02,1.02);
        drawBox(new Box(lo,hi),color);
    }
    private void frame(Vec3d p,double r,int color) { box(p,r,r,r,color); }
    private void box(Vec3d p,double x,double y,double z,int color) {
        drawBox(new Box(p.x-x,p.y-y,p.z-z,p.x+x,p.y+y,p.z+z),color);
    }
    private void drawBox(Box box,int color) {
        if(box.squaredMagnitude(camera)>16384) return;
        WorldRenderer.drawBox(matrices,pen,box.offset(camera.negate()),((color>>16)&255)/255f,
                ((color>>8)&255)/255f,(color&255)/255f,1f);
    }
    private void sphere(Vec3d p,double r,int color) {
        for(int axis=0;axis<3;axis++) {
            Vec3d last=null;
            for(int i=0;i<=80;i++) {
                double a=i*Math.PI/40, x=r*Math.cos(a), z=r*Math.sin(a);
                Vec3d next=switch(axis) {
                    case 0 -> p.add(x,0,z); case 1 -> p.add(x,z,0); default -> p.add(0,x,z);
                };
                if(last!=null) line(last,next,color);
                last=next;
            }
        }
    }
    private void arrow(Vec3d p,Vec3d q,int color) {
        var dir=q.subtract(p).normalize();
        var right=dir.crossProduct(camera.subtract(p)).normalize().multiply(.115);
        var base=q.subtract(dir.multiply(.175));
        line(p,q,color); line(base.add(right),q,color); line(base.subtract(right),q,color);
    }
    private void line(Vec3d p,Vec3d q,int color) {
        if(p.squaredDistanceTo(q)<1e-8 || camera.squaredDistanceTo(p)>256*256) return;
        var n=q.subtract(p).normalize();
        var mat=matrices.peek();
        for(var v:new Vec3d[]{p,q})
            pen.vertex(mat,(float)(v.x-camera.x),(float)(v.y-camera.y),(float)(v.z-camera.z))
                    .color((color>>16)&255,(color>>8)&255,color&255,239).normal(mat,(float)n.x,(float)n.y,(float)n.z);
    }

    static void hud(DrawContext c,MinecraftClient mc,WorkshopRun run) {
        if(!run.view.enabled() || !run.view.labels() || run.mode==Mode.GATHER || mc.inGameHud.getChatHud().isChatFocused()) return;
        int w=c.getScaledWindowWidth(), h=c.getScaledWindowHeight();
        if(h<215 || w<310) return;
        String msg="";
        int tint=GuideUi.GREEN;
        if (run.mode==Mode.BUILD) {
            var coach=run.coach;
            if (!coach.danger().isEmpty()) { msg=coach.danger(); tint=GuideUi.RED; }
            else if(!coach.hint().isEmpty()) msg=(coach.foot()==null?"":"绿框站位 · 蓝框点击  ")+coach.hint();
            else msg=run.task().check()?run.tip():run.reading.note();
        } else if(run.mode==Mode.PREVIEW && run.channel!=Channel.STILL) {
            msg=(run.playing?"原理演示":"已暂停")+"   "+run.phase()+"   K 暂停 / 播放";
            tint=GuideUi.GOLD;
        } else if(run.mode==Mode.DIAGNOSE) {
            msg="红 错放   金 缺块   K 切换   ·   "+run.audit.faults().size()+" 项可见差异";
        } else if(run.rangesVisible) msg="白 占地   青 功能区   蓝 分区 / 候选点   紫 预留";
        else if(run.explode>0) msg="分解预览 · 相邻层额外分开 "+run.explode+" 格 · 施工自动合回";
        else if(run.arrows) msg="蓝 漏斗出口   紫 侦测面   金 推出 / 输出";
        if (msg.isEmpty()) return;
        var font=mc.textRenderer;
        String label=GuideUi.fit(font,msg,Math.min(376,w-36));
        int x=(w-font.getWidth(label))/2,y=h-96;
        c.fill(x-6,y-4,w-x+6,y+13,0xd9102925);
        c.fill(x-6,y-4,x-4,y+13,tint);
        c.drawText(font,label,x,y,tint,false);
    }
}
