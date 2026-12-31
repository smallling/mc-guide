package io.github.smallling.mcguide.projects;

import java.util.*;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;

/** Dimension-specific campus layouts. All offsets, link runs and reserves share the
 * same frame. A duplicate voxel is an error, never silent last-module-wins. */
enum District {
    IRON("铁锭压块线","刷铁机 → 铁锭分类 → 九格压块 → 铁块仓。分拣前停机，虞美人走旁路。"),
    MOB("刷怪分拣线","刷怪塔 → 骨头分类 → 骨料仓。其他掉落物去旁路，随时检查容量。"),
    FARM("田园仓储线","甘蔗与小麦分流入仓，分别保留异物箱。小麦仍需手动收水和补种。"),
    WORKS("综合工业区","主世界四条产线，沿主干道分设检修梯。逐条开机，先核对整片区域加载与防刷。"),
    NETHER("下界双线港","传送门连接折返车站与冰道。只在同一维度拼接，先封端再测试线路。");

    final String title, summary;
    District(String title,String summary) { this.title=title; this.summary=summary; }
    String id() { return "base:"+name().toLowerCase(Locale.ROOT); }

    WorkshopPlan design(List<Project> projects,int gap,boolean reserve) {
        if(gap<0 || gap>8) throw new IllegalArgumentException("间距超出范围");
        var b=new Layout(projects,gap, reserve);
        if(this==NETHER) b.hub();
        else {
            if(this==IRON || this==WORKS) b.line("panic",5,3,0,"铁锭",true);
            if(this==MOB || this==WORKS) b.line("natural",16,4,this==WORKS?-26:0,"骨头",false);
            if(this==FARM || this==WORKS) {
                int z=this==WORKS?24:0;
                b.line("cane",3,0,z,"甘蔗",false);
                b.line("wheat",7,0,z+18,"小麦",false);
            }
            b.road();
        }
        return b.finish(this);
    }

    private static final class Layout {
        private final List<Project> catalog;
        private final int gap;
        private final boolean reserve;
        private final List<Task> tasks=new ArrayList<>();
        private final List<Zone> zones=new ArrayList<>();
        private final Map<Pos,String> occupied=new HashMap<>();
        private int roadMin=999, roadMax=-999;
        private Layout(List<Project> catalog,int gap,boolean reserve) {
            this.catalog=catalog; this.gap=gap; this.reserve=reserve;
        }

        private void add(WorkshopPlan plan,Pos at,String label,String item) {
            Bounds box=plan.box.shift(at);
            for (Zone zone:zones) if(zone.reserved() && zone.bounds().overlaps(box,0))
                throw new IllegalArgumentException(label+" 侵入 "+zone.name());
            for (var p:plan.last.keySet()) {
                String conflict=occupied.putIfAbsent(p.plus(at),label);
                if (conflict!=null) throw new IllegalArgumentException(label+" 与 "+conflict+" 重叠 "+p.plus(at));
            }
            zones.add(new Zone(label,box,false));
            for (Task task:plan.steps) {
                Task shifted=task.move(at,label+" / ");
                if(item!=null && !item.equals("铁锭"))
                    shifted=new Task(shifted.pos(),shifted.state(),shifted.section(),
                            shifted.label().replace("铁锭",item),shifted.tip().replace("铁锭",item)
                            .replace("1 锭","1 件"),shifted.original());
                tasks.add(shifted);
            }
        }
        private void site(String id,int x,int y,int z,String item) {
            Project project=catalog.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
            var build=BuildPlan.create(project,false);
            add(WorkshopPlan.classic(project,build),new Pos(x,y,z),
                    (item==null?"":item+" · ")+project.name(),item);
        }
        private void spare(String name,Pos a,Pos b) {
            if(!reserve) return;
            var space=Bounds.of(a,b);
            if(occupied.keySet().stream().anyMatch(space::contains))
                throw new IllegalArgumentException("预留空间不足 "+name);
            zones.add(new Zone(name,space,true));
        }
        private void join(Draft d,String name) {
            add(d.finish("link",name,"按接口逐格连接",false),ZERO,name,null);
        }

        private void line(String project,int outlet,int offsetZ,int root,String item,boolean press) {
            int s=project.equals("panic")?19+gap:outlet+7+gap;
            int z=root+offsetZ, c=s+10+gap, warehouse=press?c+7:s+10;
            tasks.add(Task.note(new Pos(outlet,0,z),item+"线 · 开工","留出下沉检修层",
                    "先围栏、照明并排干。分流箱在地基以下四格，压块层更低。先测单机，再接料。"));
            site(project,0,0,root,null);
            site("sorter",s,-4,z,item);
            if(press) site("crafter",c,-8,z+1,null);
            var pipe=new Draft();
            pipe.phase("输入转接","停料后从过滤层上方倒着装，潜行点下一只漏斗。不要让管线接触红石电源。");
            for(int x=s-1;x>=outlet;x--) pipe.put(x,-1,z,"hopper[facing=east]");
            if(project.equals("wheat")) {
                // The classic field's chest sits on a foundation block. Replace only this one
                // documented support after the field and drainage have passed their test.
                Pos support=new Pos(outlet,0,z);
                if(!occupied.containsKey(support)) throw new IllegalArgumentException("缺少出料底座");
                tasks.add(new Task(support,WorkshopBlocks.parse("air"),"小麦 · 转接口","只拆箱下的一格地基",
                        "箱子保留。先收水并停止投料，别从脚下向下挖。",null));
                tasks.add(new Task(support,WorkshopBlocks.parse("hopper[facing=down]"),"小麦 · 转接口",
                        "向下补转接漏斗","接下层水平线，不要误拆上方箱子。",null));
            }
            pipe.phase("分类出料","先把异物旁路箱留空。管线只接下层箱，不要破坏过滤层。");
            for(int x=(press?c+1:warehouse)-1;x>=s;x--)
                pipe.put(x,-5,z+1,"hopper[facing=east]");
            if(press) {
                pipe.phase("压块出料","箱子下方接独立铁块输出，勿给漏斗供电。");
                for(int x=warehouse-1;x>c+2;x--) pipe.put(x,-8,z+1,"hopper[facing=east]");
                Pos base=new Pos(c+2,-8,z+1);
                if(!occupied.containsKey(base)) throw new IllegalArgumentException("未找到压块机出料口");
                tasks.add(new Task(base,WorkshopBlocks.parse("air"),"压块 · 出口","只拆成品箱下方的地基",
                        "先停料并确认仓库方向的水平管线可以架设。",null));
                tasks.add(new Task(base,WorkshopBlocks.parse("hopper[facing=east]"),"压块 · 出口",
                        "箱底接水平输出","临时支点对准仓库方向，装好后移除支点接下游。",null));
            }
            int floor=press?-9:-6;
            pipe.put(warehouse,floor+1,z+1,"barrel[facing=south]");
            pipe.check(outlet,-1,z,"投一件，再试异物","核对旁路和成品仓。压块线累计九锭后才出铁块。先慢投，不要用满箱做首次测试。");
            join(pipe,item+" · 输送");
            var walk=new Draft();
            int end=55+gap*2;
            walk.phase("检修梯","沿仓库外墙上下。先从地面向下做防护，再逐层接检修走道。");
            walk.floor(warehouse-1,z+2,warehouse+3,z+4,floor,Draft.MASON);
            walk.put(warehouse,floor,z+3,Draft.LIGHT);
            walk.climb(warehouse+2,z+3,floor+1,0,Draft.MASON);
            walk.floor(warehouse+3,z+2,end-1,z+4,0,Draft.CAP);
            walk.floor(warehouse+1,z+4,warehouse+2,z+4,0,Draft.CAP);
            walk.put(warehouse+3,0,z+3,Draft.LIGHT);
            join(walk,item+" · 取货通道");
            roadMin=Math.min(roadMin,z+2); roadMax=Math.max(roadMax,z+4);
            spare(item+" · 扩仓",new Pos(warehouse+4,floor,z+6),new Pos(warehouse+9,3,z+11));
        }
        private void road() {
            int x=55+gap*2;
            var d=new Draft();
            d.phase("低半砖路","铺检修主路。注意不要在刷铁机附近添床或其他可生成面。");
            d.floor(x,roadMin-2,x+2,roadMax+2,0,Draft.CAP);
            for(int z=roadMin-1;z<=roadMax;z+=8) d.put(x+1,0,z,Draft.LIGHT);
            d.check(x+1,1,roadMin,"分区试车","从主路走到每处梯口，确认能返回。每次只启用一条线，挂机点另做计时复测。");
            join(d,"检修主路");
        }

        private void hub() {
            int east=10+gap,west=-10-gap;
            site("portal_hub",0,0,0,null);
            site("rail_station",east,0,0,null);
            site("rail_line",east,0,8,null);
            site("rail_switch",east,0,29,null);
            site("ice_line",west,0,3,null);
            site("ice_junction",west,0,24,null);
            var d=new Draft();
            d.phase("步行换乘","使用不可燃石材封好两侧，门与线路之间步行换乘。");
            d.floor(5,-1,east-4,1,0,Draft.MASON);
            d.floor(west-2,-2,-4,2,0,Draft.MASON);
            for(int z:new int[]{-2,2}) d.fill(5,0,z,east-4,3,z,Draft.MASON);
            d.floor(5,-2,east-4,2,4,Draft.MASON);
            d.floor(west-2,-2,-4,2,4,Draft.MASON);
            d.fill(west-2,1,-2,-4,3,-2,Draft.MASON);
            d.fill(west-2,1,-1,west-2,3,2,Draft.MASON);
            d.fill(west+2,1,2,-4,3,2,Draft.MASON);
            d.put(west,4,0,"glowstone");
            d.check(0,1,0,"验收两组分支","先封住四个未完工端口。传送门只步行通过，逐一复测门、车、船和回程。");
            join(d,"换乘连廊");
            spare("冰道延长",new Pos(west-14,0,22),new Pos(west-6,4,26));
            spare("轨道延长",new Pos(east+6,0,27),new Pos(east+14,4,31));
        }

        private WorkshopPlan finish(District area) {
            return new WorkshopPlan(area.id(),area.title,area.summary,tasks,false,zones);
        }
    }
}
