package io.github.smallling.mcguide.projects;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;

/** Ranges describe design geometry, not a scan of spawnable or unlit terrain. */
final class WorkRanges {
    enum Type { IRON, TOWER, CAGE, VILLAGE }
    record Area(Type type,Bounds box,Pos center,Pos stand,Pos exit,int need,boolean hostile) {}
    final List<Area> areas=new ArrayList<>();
    final List<Pos> clearance=new ArrayList<>();
    private final java.util.Map<Pos,SleepLog> sessions=new java.util.HashMap<>();

    WorkRanges(WorkshopPlan source, Style style,boolean xp,Pos origin,Project project) {
        String key=source.id;
        for(int copy=0;copy<style.count();copy++) {
            Pos shift=style.delta(source.box,copy);
            Pos base=origin.plus(style.transform(shift));
            if(key.equals("panic") || key.equals("social") || key.equals("base:iron") || key.equals("base:works")) {
                Bounds pad=box(base,style,new Pos(-3,6,-4),new Pos(3,8,1));
                Pos center=base.plus(style.transform(new Pos(0,3,-1)));
                areas.add(new Area(Type.IRON,pad,center,null,null,key.equals("social")?5:3,!key.equals("social")));
                for(int x=-3;x<=3;x++) for(int z=-4;z<=1;z++) for(int y=6;y<=8;y++)
                    clearance.add(base.plus(style.transform(new Pos(x,y,z))));
            }
            if(key.equals("natural") || key.equals("creeper") || key.equals("base:mob") || key.equals("base:works")) {
                int deck=xp?20:30;
                Pos root=key.equals("base:works")?base.plus(style.transform(new Pos(0,0,-26))):base;
                Bounds pad=box(root,style,new Pos(0,deck+1,-4),new Pos(15,deck+2,2));
                Pos center=root.plus(style.transform(new Pos(7,deck+1,-1)));
                Pos exit=root.plus(style.transform(new Pos(7,0,4)));
                Pos stand=root.plus(style.transform(new Pos(7,0,xp?20:9)));
                areas.add(new Area(Type.TOWER,pad,center,stand,exit,0,false));
                for(int x=0;x<=15;x++) for(int z=-4;z<=2;z++) if(!key.equals("creeper") || x%3!=2)
                    clearance.add(root.plus(style.transform(new Pos(x,deck+1,z))));
            }
            if(key.equals("spawner")) areas.add(new Area(Type.CAGE,box(base,style,new Pos(-4,-2,-4),new Pos(4,2,4)),
                    base,null,null,0,false));
            if(project!=null && project.village())
                areas.add(new Area(Type.VILLAGE,box(base,style,source.box.min(),source.box.max()),base,null,null,0,false));
        }
    }

    private static Bounds box(Pos base,Style style,Pos x,Pos y) {
        return Bounds.of(base.plus(style.transform(x)),base.plus(style.transform(y)));
    }

    Area nearest(Vec3d p) {
        Area best=null;
        double dist=Double.POSITIVE_INFINITY;
        for(var a:areas) {
            double candidate=a.center.distance(p.x,p.y,p.z,.5);
            if(candidate<dist) { dist=candidate; best=a; }
        }
        return best;
    }

    static double distance(Bounds b, Vec3d p, boolean far) {
        double x=axis(p.x,b.min().x()+.5,b.max().x()+.5,far);
        double z=axis(p.z,b.min().z()+.5,b.max().z()+.5,far);
        double y=p.y-b.min().y();
        return Math.sqrt(x*x+y*y+z*z);
    }
    private static double axis(double p,double a,double b,boolean far) {
        return far?Math.max(Math.abs(p-a),Math.abs(p-b)):Math.max(0,Math.max(a-p,p-b));
    }

    List<String> report(MinecraftClient mc,WorkshopPlan plan,Projection model,Area a) {
        List<String> notes=new ArrayList<>();
        var p=mc.player.getPos();
        Pos center=a.center;
        if (a.type==Type.TOWER) {
            double near=distance(a.box,p,false), far=distance(a.box,p,true);
            double exit=a.exit.distance(p.x,p.y,p.z,1);
            notes.add("生成面 "+Checks.format(near)+" – "+Checks.format(far)+" · 落点 "+Checks.format(exit));
            notes.add(Checks.distance(false,near,far,exit,mc.world.getPlayers().size()>1));
            notes.add("蓝色候选点只验距离。先搭站台和护栏，核对模拟距离、漏光与冲水。");
            if (near>24 && near<=32) notes.add("若蜘蛛滞留，试退到 32 格外并用相同冲水周期对照。");
        } else if(a.type==Type.CAGE) {
            double r=center.distance(p.x,p.y,p.z,.5);
            notes.add("距笼 "+Checks.format(r)+" · "+Checks.distance(true,r,null,null,false));
        } else {
            int people=0, zombies=0, golems=0;
            SleepLog sleep=sessions.computeIfAbsent(center,k->new SleepLog());
            int slept=sleep.sample(center,mc.world.getTime(),null);
            double dist=center.distance(p.x,p.y,p.z,.5);
            if(dist<=24) {
                var area=new Box(SiteReader.block(center)).expand(a.type==Type.VILLAGE?12:7,5,9);
                for(var e:mc.world.getOtherEntities(mc.player,area)) {
                    if(!e.isAlive() || e.isInvisibleTo(mc.player) || mc.player.squaredDistanceTo(e)>256 || !mc.player.canSee(e)) continue;
                    if(e instanceof VillagerEntity v && !v.isBaby()) {
                        people++;
                        if(v.isSleeping()) slept=sleep.sample(center,mc.world.getTime(),v.getUuid());
                    } else if(e instanceof ZombieEntity z && !z.isBaby()) zombies++;
                    else if(e instanceof IronGolemEntity) golems++;
                }
            }
            if (a.type==Type.IRON) {
                int beds=0;
                for(var cell:model.cells) if(plan.at(cell.step).state().isOf(Blocks.RED_BED)
                        && plan.at(cell.step).state().get(net.minecraft.state.property.Properties.BED_PART)==net.minecraft.block.enums.BedPart.FOOT
                        && cell.pos.distance(center.x(),center.y(),center.z(),.5)<6 && model.matched(cell.step)) beds++;
                notes.add("可见成年村民 "+people+"/"+a.need+" · 床尾 "+beds+"/"+a.need+" · 未见需复核");
                notes.add(SleepLog.status(slept,a.need)+" · 不读取村民记忆");
                if(a.hostile) notes.add("可见成年僵尸 "+zombies+" · 先挡视线让村民睡下，再开遮挡");
                notes.add("可见铁傀儡 "+golems+" · 若滞留，检查槽口、贴墙面和水流");
                notes.add("检查生成平台上三格、周边防刷与床外干扰。范围从本组床估算。");
            } else {
                notes.add("可见成年村民 "+people+" · 逐人隔离，工作时间只放一个工位");
                notes.add("用职业、认领粒子和实际补货交叉核对。客户端无法确认服务端绑定。");
            }
        }
        return notes;
    }
}
