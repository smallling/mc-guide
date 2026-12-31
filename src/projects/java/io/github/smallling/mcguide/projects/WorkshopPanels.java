package io.github.smallling.mcguide.projects;

import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.world.World;

import java.io.IOException;
import java.util.*;

import static io.github.smallling.mcguide.client.GuideUi.*;
import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopBlocks.Palette;
import static io.github.smallling.mcguide.projects.WorkshopBook.Config;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;
import static io.github.smallling.mcguide.projects.WorkshopRun.Mode;
import static io.github.smallling.mcguide.projects.WorkshopScreen.Page.*;

final class WorkshopPanels {
    private final WorkshopScreen ui;
    private final Workshop work;
    private int orbit,scope,portalSlot;
    int cut;
    private boolean overhead,shortOnly;
    private int delta=1;

    WorkshopPanels(WorkshopScreen ui) { this.ui=ui; this.work=ui.work; }
    private WorkshopRun r() { return ui.run(); }

    void build(WorkshopScreen.Page page) {
        switch(page) {
            case PLAN -> plan();
            case MAP -> map();
            case POSITION -> shift();
            case STYLE -> style();
            case ROOF -> roof();
            case ZONES -> zones();
            case VIEW -> view();
            case BUILD -> build();
            case DETAIL -> detail();
            case STEPS -> steps();
            case TOOLS -> tools();
            case BILL -> supplies();
            case SUPPLY -> gather();
            case PROBLEM -> problems();
            case REPORT -> report();
            case ISSUES -> faults();
            case WATCH -> production();
            case TARGET -> monitorSettings();
            case PORTAL -> portals();
            default -> throw new IllegalArgumentException();
        }
    }
    private static <T extends Enum<T>> T next(T value) {
        T[] values=value.getDeclaringClass().getEnumConstants();
        return values[(value.ordinal()+1)%values.length];
    }

    private void replace(Config cfg,Pos origin,int cursor) throws IOException {
        work.change(cfg,origin,cursor);
        ui.refresh();
    }
    private void pose(Style value) throws IOException {
        var r=r();
        replace(r.config.pose(value),r.origin,r.config.style().efficient()!=value.efficient()?0:r.index);
    }

    void jump(int step) throws IOException {
        var r=r();
        int value=r.plan.clamp(step);
        if (r==work.live) work.change(r.config,r.origin,value);
        else r.move(value);
    }
    private void move(int step) throws IOException { jump(step); ui.refresh(); }
    private void anchor() throws IOException {
        var here=work.anchor(ui.game(),r().project);
        if(here==null) throw new IllegalArgumentException(r().project!=null && r().project.spawner()?
                "请先瞄准刷怪笼，再按 J":"请对准地面上表面再按 J");
        replace(r().config,here,0);
        ui.info("已记试摆原点 · 开工才另存书签");
    }
    private void plan() {
        var r=r();
        int w=ui.w, split=Math.min(177,w*37/100);
        ui.sketch(13,55,split-17,ui.low(2)-63,0,r.plan.box.max().y(),r.plan.box.width()>40);
        int left=split+6, available=w-left-12;
        ui.label(r.plan.name,left,55,available,GREEN);
        ui.label(r.summary(),left,69,available,WHITE);
        ui.label("原点 "+r.address(),left,83,available,MUTED);
        var style=r.config.style();
        ui.label(style.turns()*90+"°  ·  "+(style.mirror()?"镜像  ·  ":"")+style.palette().label+"  ·  "+style.count()+" 段",
                left,97,available,GOLD);
        ui.wrap(r.plan.note,left,111,available,ui.low(2)-3,MUTED);
        ui.row(4,0,ui.low(2),"标记原点",false,this::anchor);
        ui.row(4,1,ui.low(2),"微调",false,()->ui.go(POSITION));
        ui.row(4,2,ui.low(2),"旋转 90°",false,()->pose(style.rotate()));
        ui.row(4,3,ui.low(2),"镜像",style.mirror(),()->pose(style.reflect()));
        ui.row(3,0,ui.low(1),"材质拼接",false,()->ui.go(STYLE));
        ui.row(3,1,ui.low(1),"看剖面",false,()->ui.go(MAP));
        if(r.lesson!=null) ui.row(3,2,ui.low(1),"课程实验",false,()->ui.go(LESSON));
        else if(r.plan.id.equals(Architecture.ROOF.id())) ui.row(3,2,ui.low(1),"屋顶参数",false,()->ui.go(ROOF));
        else if(r.plan.id.startsWith("base:")) ui.row(3,2,ui.low(1),"基地分区",false,()->ui.go(ZONES));
        else if(r.plan.id.equals("natural")) ui.row(3,2,ui.low(1),r.config.xp()?"切到掉落版":"切到补刀版",false,
                    ()->replace(r.config.version(!r.config.xp(),r.config.slot()),r.origin,0));
        else ui.row(3,2,ui.low(1),"保存分享",false,()->ui.go(EXPORT));
        ui.bottom(3,0,"试摆全息",true,()->ui.attach(Mode.PREVIEW));
        ui.bottom(3,1,"现场勘查",false,()->{r.rangesVisible=true;ui.attach(Mode.DIAGNOSE);});
        ui.bottom(3,2,"开始施工",false,()->ui.attach(Mode.BUILD));
        ui.status(r.marked?"确认位置后开始施工":"试摆位置 · 请先核实原点与世界高度");
    }
    private void map() {
        var r=r();
        var b=r.plan.box;
        ui.sketch(14,55,ui.w-28,ui.low(1)-63,orbit,cut,overhead);
        ui.label("Y "+cut+"   /   "+(orbit+1),17,58,100,GREEN);
        ui.row(4,0,ui.low(1),"转视角",false,()->{orbit=(orbit+1)%4;ui.refresh();});
        ui.row(4,1,ui.low(1),"俯视",overhead,()->{overhead=!overhead;ui.refresh();});
        ui.row(4,2,ui.low(1),"切低一层",false,()->{cut--;ui.refresh();}).active=cut>b.min().y();
        ui.row(4,3,ui.low(1),"升高一层",false,()->{cut++;ui.refresh();}).active=cut<b.max().y();
        ui.bottom(3,0,"完整外观",false,()->{cut=b.max().y();ui.refresh();});
        ui.bottom(3,1,"分层投影",true,()->{
            r.view=r.view.mode(ProjectionView.Mode.BELOW,cut);
            ui.attach(Mode.PREVIEW);
        });
        ui.bottom(3,2,"返回图纸",false,()->ui.go(PLAN));
        ui.status("点击方块定位到施工步骤 · 本图为形状示意");
    }
    private void shift() {
        var r=r();
        ui.label("改变试摆原点   /   "+r.address(),ui.line(0)+3,GREEN);
        String[] dirs={"向西","向东","向北","向南","降低","升高"};
        int[][] offsets={{-1,0,0},{1,0,0},{0,0,-1},{0,0,1},{0,-1,0},{0,1,0}};
        for(int i=0;i<6;i++) {
            int[] a=offsets[i];
            ui.cell(3,i%3,1+i/3,dirs[i]+" "+delta,false,()->{
                Pos next=r.origin.plus(new Pos(a[0]*delta,a[1]*delta,a[2]*delta));
                if(!next.valid()) throw new IllegalArgumentException("位置越界");
                replace(r.config,next,0);
            });
        }
        ui.cell(2,0,3,"步长 "+delta+" 格",false,()->{delta=delta==1?4:delta==4?16:1;ui.refresh();});
        ui.cell(2,1,3,"以准星为原点",false,this::anchor);
        ui.paragraph("微调只移动图纸，不移动实际方块。开始施工后另存当前位置；旧位置仍可在记录中查找。",4,6,MUTED);
        ui.bottom(2,0,"返回图纸",false,()->ui.go(PLAN));
        ui.bottom(2,1,"试摆全息",true,()->ui.attach(Mode.PREVIEW));
    }

    private void style() {
        var r=r();
        Style s=r.config.style();
        ui.label("全图材质   /   "+s.palette().label,ui.line(0)+4,GREEN);
        for(Palette p:Palette.values())
            ui.cell(3,p.ordinal()%3,1+p.ordinal()/3,p.label,s.palette()==p,()->pose(s.paint(p)));
        ui.cell(3,0,3,"拼接 · "+s.repeat().label,false,()->{
            var axis=next(s.repeat()); pose(s.repeat(axis,axis==Repeat.NONE?1:2));
        });
        ui.cell(3,1,3,"减少一段",false,()->pose(s.repeat(s.repeat(),s.count()-1))).active=s.count()>1;
        ui.cell(3,2,3,"增加一段",false,()->pose(s.repeat(s.repeat(),s.count()+1))).active=s.repeat()!=Repeat.NONE && s.count()<8;
        ui.label("共 "+s.count()+" 段   /   "+r.summary(),ui.line(4)+4,WHITE);
        String advice="机件不换材质。拼接后逐台核对供电、村民与轨道接缝。";
        if(r.config.id().startsWith("art:")) {
            var art=Architecture.valueOf(r.plan.id.substring(4).toUpperCase(Locale.ROOT));
            advice="推荐 "+art.recommended.label+" · "+art.description;
        }
        ui.wrap(advice,12,ui.line(5),ui.w-24,ui.h-43,MUTED);
        ui.bottom(3,0,"重设",false,()->pose(Style.DEFAULT));
        ui.bottom(3,1,"查看图纸",false,()->ui.go(PLAN));
        ui.bottom(3,2,"试摆全息",true,()->ui.attach(Mode.PREVIEW));
        ui.status("横拼沿本地 X，纵拼沿 Z。并列留四格通道。");
    }
    private void roof() {
        var r=r();
        var s=r.config.shape();
        ui.label("含挑檐 "+s.size()+" · "+s.roof().title,ui.line(0)+4,GREEN);
        for(var shape:Architecture.Roof.values()) ui.cell(4,shape.ordinal(),1,shape.title,s.roof()==shape,
                ()->resize(shape,s.rx(),s.rz()));
        ui.cell(2,0,2,"宽度 − 2",false,()->resize(s.roof(),s.rx()-1,s.rz())).active=s.rx()>2;
        ui.cell(2,1,2,"宽度 + 2",false,()->resize(s.roof(),s.rx()+1,s.rz())).active=s.rx()<16;
        ui.cell(2,0,3,"进深 − 2",false,()->resize(s.roof(),s.rx(),s.rz()-1)).active=s.rz()>2;
        ui.cell(2,1,3,"进深 + 2",false,()->resize(s.roof(),s.rx(),s.rz()+1)).active=s.rz()<16;
        ui.paragraph("以檐口中心为原点，宽度和进深均可调 5–33 格。墙比屋面窄两格时，两边各挑出一格。",4,6,MUTED);
        ui.bottom(2,0,"查看图纸",true,()->ui.go(PLAN));
        ui.bottom(2,1,"微调高度",false,()->ui.go(POSITION));
    }
    private void resize(Architecture.Roof shape,int rx,int rz) throws IOException {
        replace(r().config.roof(new Architecture.Shape(shape,rx,rz)),r().origin,0);
    }

    private void zones() {
        var r=r(); var c=r.config;
        ui.cell(2,0,0,"额外间距 "+c.gap(),false,()->replace(c.campus((c.gap()+4)%12,c.reserve()),r.origin,0));
        ui.cell(2,1,0,"扩建预留 "+(c.reserve()?"开":"关"),c.reserve(),()->replace(c.campus(c.gap(),!c.reserve()),r.origin,0));
        var zones=r.plan.zones;
        ui.list(zones.size(),1,1,5,i->{
            var z=zones.get(i); var b=z.bounds();
            return (z.reserved()?"预留  ":"")+z.name()+"   /   "+b.size()+"   ·   "+b.min().display();
        },i->{
            var z=zones.get(i);
            if(!z.reserved()) for(int n=0;n<r.plan.steps.size();n++)
                if(r.plan.at(n).section().startsWith(z.name()+" / ")) { jump(n); ui.go(BUILD);return; }
            ui.info(z.name()+" · 从原点相对 "+z.bounds().min().display()+" 至 "+z.bounds().max().display());
        });
        ui.navigation("投影全区",()->{r.rangesVisible=true;ui.attach(Mode.PREVIEW);});
        ui.status("区域坐标相对原点，点击分区跳转");
    }
    private void view() {
        var r=r();
        var v=r.view;
        ui.cell(3,0,0,v.label(r.layer()),false,()->{r.view=v.mode(next(v.mode()),r.layer());r.sync();ui.refresh();});
        ui.cell(3,1,0,"降低一层",false,()->layer(-1));
        ui.cell(3,2,0,"升高一层",false,()->layer(1));
        ui.cell(3,0,1,"分解 "+r.explode+" 格",r.explode>0,()->{r.spread((r.explode+1)%3);ui.refresh();});
        ui.cell(3,1,1,"光照 · "+r.sky.label,false,()->{r.sky=next(r.sky);ui.refresh();});
        ui.cell(3,2,1,"浓度 "+(v.intensity()+1)+"/3",false,()->{r.view=v.intensity((v.intensity()+1)%3);r.sync();ui.refresh();});
        ui.cell(3,0,2,"朝向箭头",r.arrows,()->{r.arrows=!r.arrows;ui.refresh();});
        ui.cell(3,1,2,"功能范围",r.rangesVisible,()->{r.rangesVisible=!r.rangesVisible;ui.refresh();});
        ui.cell(3,2,2,"图例提示",v.labels(),()->{r.view=v.labels(!v.labels());r.sync();ui.refresh();});
        ui.cell(3,0,3,r.channel.label,r.channel!=MotionGuide.Channel.STILL,()->{r.channel=next(r.channel);ui.refresh();});
        boolean canPlay=r.lesson!=null || !r.motion.paths.isEmpty();
        ui.cell(3,1,3,r.playing && r.channel!=MotionGuide.Channel.STILL?"暂停演示":"播放演示",false,
                ()->{r.playback();ui.refresh();}).active=canPlay;
        ui.cell(3,2,3,"速度 "+(r.speed==0?"0.5":r.speed)+"×",false,()->{r.speed=(r.speed+1)%3;ui.refresh();});
        ui.cell(3,0,4,v.simple()?"简图":"原版材质",false,()->{r.view=v.simple(!v.simple());r.sync();ui.refresh();});
        ui.cell(3,1,4,"前进一拍",false,()->{
            if(r.channel==MotionGuide.Channel.STILL) r.channel=MotionGuide.Channel.ALL;
            r.playing=false;r.clock+=10;ui.refresh();
        }).active=canPlay;
        ui.cell(3,2,4,"材质拼接",false,()->ui.go(STYLE));
        ui.wrap(r.channel==MotionGuide.Channel.STILL?r.plan.name+" · "+r.summary():"教学示意 · "+r.phase(),
                12,ui.line(5)+3,ui.w-24,ui.h-44,GOLD);
        ui.bottom(3,0,"查看图纸",false,()->ui.go(PLAN));
        ui.bottom(3,1,"应用投影",true,()->ui.attach(Mode.PREVIEW));
        ui.bottom(3,2,"开始施工",false,()->ui.attach(Mode.BUILD));
        ui.status("试摆只看设计 · 施工和排障自动合回真实高度");
    }
    private void layer(int delta) {
        var r=r();
        int y=Math.clamp(r.layer()+delta,r.plan.box.min().y(),r.plan.box.max().y());
        r.view=r.view.mode(r.view.mode()==ProjectionView.Mode.BELOW?ProjectionView.Mode.BELOW:ProjectionView.Mode.SINGLE,y);
        r.sync(); ui.refresh();
    }

    private void build() {
        var r=r();
        var task=r.task();
        ui.label(r.stepCount()+"   /   "+task.section(),54,GREEN);
        ui.label(task.title()+"   ·   "+r.local(r.current()),69,GOLD);
        boolean placementLine=ui.h>=270 && !task.check();
        ui.wrap(r.tip(),12,84,ui.w-24,ui.low(3)-(placementLine?30:3),WHITE);
        if(placementLine) {
            var placement=r.coach.hint().isBlank()?WorkshopProbe.placement(task.state()):r.coach.hint();
            ui.wrap(placement,12,ui.low(3)-27,ui.w-24,ui.low(3)-4,MUTED);
        }
        ui.row(4,0,ui.low(3),"上一段",false,()->move(r.plan.section(r.index,-1))).active=r.index>0;
        ui.row(4,1,ui.low(3),"上一步",false,()->move(r.index-1)).active=r.index>0;
        ui.row(4,2,ui.low(3),"下一步",false,()->move(r.index+1)).active=r.index+1<r.plan.steps.size();
        ui.row(4,3,ui.low(3),"下一段",false,()->move(r.plan.section(r.index,1))).active=r.index+1<r.plan.steps.size();
        ui.row(4,0,ui.low(2),"跳转步骤",false,()->ui.go(STEPS));
        ui.row(4,1,ui.low(2),"施工助手",false,()->ui.go(TOOLS));
        ui.row(4,2,ui.low(2),"详细做法",false,()->ui.go(DETAIL));
        ui.row(4,3,ui.low(2),"加注释",false,()->ui.go(NOTES)).active=!task.air()&&!task.check();
        ui.row(2,0,ui.low(1),"可见格自动推进",r.auto,()->{r.auto=!r.auto;ui.refresh();});
        ui.row(2,1,ui.low(1),r.lesson==null?"材料清单":"课程实验",false,()->ui.go(r.lesson==null?BILL:LESSON));
        ui.bottom(3,0,"回到图纸",false,()->ui.go(PLAN));
        ui.bottom(3,1,r.marked?"继续施工":"开始施工",true,()->ui.attach(Mode.BUILD));
        ui.bottom(3,2,"原地复核",false,()->{r.audit.invalidate();ui.attach(Mode.BUILD);});
        ui.status(!r.coach.danger().isBlank()?r.coach.danger():r.index==r.plan.steps.size()-1?
                "末步 · 请先自行验收，施工中按 K 结束并返回主线":r.config.id().equals("capture")?
                "临时选区 · 另存并载入后才会保存进度":r.marked?r.reading.note():"选定施工位置后才会记录书签");
    }
    private void detail() {
        var r=r();
        var task=r.task();
        List<String> text=new ArrayList<>();
        text.add(task.section()+" · "+r.local(r.current()));
        if(!r.coach.danger().isBlank()) text.add("注意  "+r.coach.danger());
        if(!task.tip().isBlank()) text.add(task.tip());
        if(!task.check()) {
            text.add(WorkshopProbe.placement(task.state()));
            if(!r.coach.hint().isBlank()) text.add(r.coach.hint());
            if(!task.air()) text.add("状态  "+WorkshopBlocks.encode(task.state()));
        }
        if(!r.annotation().isBlank()) text.add("图纸注释  "+r.annotation());
        text.add("核对  "+r.reading.note());
        ui.reading(r.stepCount()+"  /  "+task.title(),text);
    }
    private void steps() {
        var r=r();
        ui.label("输入步骤编号 1 – "+r.plan.steps.size(),ui.line(0)+4,GREEN);
        ui.edit(ui.line(1),6,""+(r.index+1));
        ui.cell(2,0,2,"跳到此步",true,()->{
            if(!ui.input().matches("[0-9]{1,5}")) throw new IllegalArgumentException("请输入有效编号");
            int n=Integer.parseInt(ui.input());
            if(n<1 || n>r.plan.steps.size()) throw new IllegalArgumentException("步骤超出范围");
            jump(n-1); ui.go(BUILD);
        });
        ui.cell(2,1,2,"看剖面",false,()->ui.go(MAP));
        List<Integer> starts=new ArrayList<>();
        for(int i=0;i<r.plan.steps.size();i++) if(i==0 || !r.plan.at(i-1).section().equals(r.plan.at(i).section())) starts.add(i);
        ui.list(starts.size(),2,3,3,i->(starts.get(i)+1)+" "+r.plan.at(starts.get(i)).section(),
                i->{jump(starts.get(i));ui.go(BUILD);});
        ui.navigation("返回施工",()->ui.go(BUILD));
    }
    private void tools() {
        var r=r();
        ui.label("临时支点   /   已登记 "+r.scaffolds.size()+" 格",ui.line(0)+4,GREEN);
        ui.paragraph(r.coach.supports().isEmpty()?"工坊会在可见目标下寻找最多五格的临时立柱。紫色提示仅作参考，先确认下方牢固。":
                "紫框从下向上垫 "+r.coach.supports().size()+" 格。放置前先登记，施工结束后按相反顺序拆除。",1,3,WHITE);
        ui.cell(2,0,3,"登记垫块",false,()->{r.registerSupports();ui.note("已记录临时位置，放置和拆除都需手动完成");})
                .active=!r.coach.supports().isEmpty();
        ui.cell(2,1,3,"倒序拆除",false,()->ui.attach(Mode.CLEANUP)).active=!r.scaffolds.isEmpty();
        ui.cell(2,0,4,r.source.reorderable?(r.config.style().efficient()?"按材料折返":"按行扫描"):"保留原施工顺序",false,
                ()->{pose(r.config.style().order());ui.info("顺序已调整 · 从第一步复核");}).active=r.source.reorderable;
        ui.cell(2,1,4,"只看缺错",r.view.filter()==ProjectionView.Filter.DIFFERENCES,()->{
            r.view=r.view.filter(r.view.filter()==ProjectionView.Filter.DIFFERENCES?ProjectionView.Filter.PLAN:ProjectionView.Filter.DIFFERENCES);
            r.sync();ui.refresh();
        });
        ui.cell(2,0,5,"缺料自动提醒",r.autoSupply,()->{r.autoSupply=!r.autoSupply;ui.refresh();});
        ui.cell(2,1,5,"材料清单",false,()->ui.go(BILL));
        ui.status("缺料时追踪当前格用量 · 补齐返回，K 跳过");
        ui.bottom(2,0,"返回施工",false,()->ui.go(BUILD));
        ui.bottom(2,1,"应用施工",true,()->ui.attach(Mode.BUILD));
    }
    private void supplies() {
        var r=r();
        String scopeName=switch(scope) {case 0 -> "余下步骤"; case 1 -> "总预算"; default -> "本层 Y"+r.layer();};
        ui.cell(2,0,0,scopeName,false,()->{scope=(scope+1)%3;ui.part=0;ui.refresh();});
        ui.cell(2,1,0,"只看缺口",shortOnly,()->{shortOnly=!shortOnly;ui.part=0;ui.refresh();});
        List<Supply> list=scope==1?r.plan.supplies(0,null,PackList.read(ui.game().player.getInventory()),i->false):
                r.supply(scope==0?r.index:0,scope==2?r.layer():null);
        int total=list.stream().mapToInt(Supply::need).sum(), lack=list.stream().mapToInt(Supply::lack).sum();
        var rows=list.stream().filter(s->!shortOnly || s.lack()>0).toList();
        ui.label("共 "+total+" 件 · 缺 "+lack+"   /   需用 · 随身 · 缺口",ui.line(1)+4,GREEN);
        ui.list(rows.size(),1,2,4,i->{
            var s=rows.get(i);
            return s.name()+"   "+s.need()+"  ·  "+s.carried()+"  ·  "+s.lack();
        },i->{r.collecting=rows.get(i);ui.go(SUPPLY);});
        if(rows.isEmpty()) ui.paragraph("当前范围没有待补材料。施工前另核对工具、耗材、实体与容器内容。",2,5,MUTED);
        ui.navigation("施工步骤",()->ui.go(BUILD));
        ui.status("按放置次数估算 · 点击物品查看获取方法");
    }
    private void gather() {
        var r=r();
        var supply=r.collecting;
        if(supply==null) {ui.go(BILL);return;}
        int have=PackList.read(ui.game().player.getInventory()).getOrDefault(supply.key(),0);
        ui.label(supply.name()+"  ·  随身 "+have+"  /  需要 "+supply.need(),ui.line(0)+4,GREEN);
        ui.paragraph(SupplyHints.get(supply.item()),1,3,WHITE);
        ui.label("补给后返回第 "+(r.index+1)+" 步",ui.line(3)+4,GOLD);
        ui.paragraph("临时追踪只读取随身数量。液体按倒入次数估计。补齐自动返回，或按 K 回到原步骤。",4,6,MUTED);
        ui.bottom(3,0,"返回清单",false,()->ui.go(BILL));
        ui.bottom(3,1,"追踪补给",true,()->ui.attach(Mode.GATHER));
        ui.bottom(3,2,"恢复施工",false,()->ui.attach(Mode.BUILD));
    }
    private void problems() {
        var r=r();
        var model=r.real.projection();
        var counts=model.counts(r.view,r.index);
        ui.label("相符 "+counts.matching()+" · 缺 "+counts.missing()+" · 错 "+counts.wrong()+" · 未知 "+counts.unknown(),ui.line(0)+4,GREEN);
        var issues=r.audit.faults();
        String first=issues.isEmpty()?"先进入现场勘查，围绕结构移动，再按 G 查看结果。":
                issues.getFirst().label()+"  ·  "+issues.getFirst().fix();
        ui.paragraph(first,1,3,issues.isEmpty()?WHITE:GOLD);
        ui.cell(2,0,3,"场地分析",false,()->ui.go(REPORT));
        ui.cell(2,1,3,"定位差异 "+issues.size(),false,()->ui.go(ISSUES));
        ui.cell(2,0,4,"产量监测",false,()->ui.go(WATCH));
        ui.cell(2,1,4,"传送门配对",false,()->ui.go(PORTAL));
        String box=r.audit.recentBox();
        ui.wrap(box.isBlank()?"核对可见格、平台净空和线路；未知项需走近复核。":"上次看见 · "+box,
                12,ui.line(5)+1,ui.w-24,ui.h-44,MUTED);
        ui.bottom(3,0,"回到施工",false,()->ui.go(BUILD));
        ui.bottom(3,1,"现场勘查",true,()->{r.selected=null;r.rangesVisible=true;ui.attach(Mode.DIAGNOSE);});
        ui.bottom(3,2,"重新扫描",false,()->{r.audit.invalidate();ui.attach(Mode.DIAGNOSE);});
        ui.status("不读取墙后、未加载区块和未打开的容器");
    }
    private void faults() {
        var r=r(); var list=r.audit.faults();
        ui.label("现场差异 · 选择一项返回世界定位",ui.line(0)+4,GREEN);
        if(list.isEmpty()) ui.paragraph("目前没有可见差异。请走到十格内复核平台、线路和净空。未看见的部分不算通过。",1,5,MUTED);
        ui.list(list.size(),1,1,5,i->{
            var f=list.get(i);
            return (f.step()<0?"现场":"第 "+(f.step()+1)+" 步")+" · "+f.label()+" · "+r.local(f.pos());
        },i->{r.selected=list.get(i);ui.attach(Mode.DIAGNOSE);});
        ui.navigation("返回排障",()->ui.go(PROBLEM));
    }
    private void report() {
        var r=r();
        var lines=new ArrayList<String>();
        var b=r.plan.box;
        var abs=b.shift(r.origin);
        var world=ui.game().world;
        boolean fits=abs.min().y()>=world.getBottomY() && abs.max().y()<world.getTopY();
        lines.add(b.size()+" · "+(fits?"高度在限制内":"超出高度限制，请调整原点"));
        if(r.config.style().count()>1 && r.plan.circuits>0) lines.add("相邻元件可能串电或合箱，先按段隔离测试。");
        if(!r.plan.zones.isEmpty()) lines.add("模块已检查重叠，周围地形与额外红石仍需现场复核。");
        var coach=r.coach;
        if(!coach.danger().isBlank()) lines.add(coach.danger());
        lines.addAll(r.audit.tips());
        if(r.audit.tips().isEmpty()) lines.add("启动勘查，走近目标后按 G 查看动态读数。");
        var parts=new ArrayList<String>();
        for(var line:lines) {
            String tail=line;
            while(!tail.isEmpty()) {
                String piece=ui.game().textRenderer.trimToWidth(tail,ui.w-26);
                if(piece.isEmpty()) break;
                parts.add(piece); tail=tail.substring(piece.length());
            }
        }
        int per=(ui.h-99)/14;
        int n=Math.max(1,(parts.size()+per-1)/per);
        ui.part=Math.clamp(ui.part,0,n-1);
        for(int k=0;k<per && k+ui.part*per<parts.size();k++) ui.label(parts.get(ui.part*per+k),55+14*k,k==0?GREEN:WHITE);
        ui.bottom(3,0,"上页",false,()->{ui.part--;ui.refresh();}).active=ui.part>0;
        ui.bottom(3,1,"现场勘查",true,()->{r.rangesVisible=true;ui.attach(Mode.DIAGNOSE);});
        ui.bottom(3,2,"下页",false,()->{ui.part++;ui.refresh();}).active=ui.part+1<n;
        ui.status("第 "+(ui.part+1)+" / "+n+" 页 · 仅供现场复核");
    }
    private void monitorSettings() {
        var watch=work.watch;
        ui.label("预期每小时净增件数 · 设为 0 关闭对比",ui.line(0)+4,GREEN);
        ui.edit(ui.line(1),7,Integer.toString(watch.goal()));
        int[] rates=OutputWatch.TARGETS;
        for(int i=0;i<rates.length;i++) {
            int value=rates[i];
            ui.cell(6,i%6,2+i/6,""+value,watch.goal()==value,()->{watch.setGoal(value);ui.refresh();});
        }
        ui.cell(2,0,4,"只计主手同类",false,()->{watch.byHand(ui.game().player.getMainHandStack().getItem());ui.refresh();});
        ui.cell(2,1,4,"当前 "+watch.product(),false,()->{watch.nextProduct(1);ui.refresh();});
        ui.label("按物品种类统计，忽略耐久和命名。换品种会重置样本。",ui.line(5)+3,MUTED);
        ui.bottom(2,0,"返回读数",false,()->ui.go(WATCH));
        ui.bottom(2,1,"应用目标",true,()->{
            if(!ui.input().matches("[0-9]{1,7}")) throw new IllegalArgumentException("请输入 0 到 9999999 的整数");
            watch.setGoal(Integer.parseInt(ui.input()));
            ui.go(WATCH);
        });
        ui.status("手动输入或点选预设 · 更改目标保留样本");
    }
    private void production() {
        var watch=work.watch;
        var rate=watch.rate;
        boolean bound=watch.bound!=null;
        ui.cell(3,0,0,"品种 "+watch.product(),false,()->{watch.nextProduct(1);ui.refresh();});
        ui.cell(3,1,0,watch.goal()==0?"设置目标":"目标 "+watch.goal()+"/时",false,()->ui.go(TARGET));
        ui.cell(3,2,0,"重置样本",false,()->{watch.reset();ui.refresh();}).active=bound;
        ui.label((bound?"已绑定":"未绑定")+"  ·  "+(rate.count()<0?"待开箱":"库存 "+rate.count()+" · 净增 "+rate.net())
                +"  ·  "+RateMeter.duration(rate.sampled()),ui.line(1)+3,GREEN);
        ui.label(rate.speed()+(rate.ready() && watch.goal()>0?"  ·  目标达成 "+rate.percent(watch.goal())+"%":""),
                ui.line(2)+3,GOLD);
        ui.label("读数 "+rate.samples()+"  ·  增 "+rate.added()+"  ·  减 "+rate.removed()+"  ·  间断 "+rate.gaps(),
                ui.line(3)+3,WHITE);
        ui.paragraph(watch.advice(r()==null?"":r().plan.id),4,6,MUTED);
        ui.bottom(3,0,bound?"重新绑定":"绑定输出箱",true,()->{watch.bind(ui.game(),work.hit(ui.game()));ui.refresh();});
        ui.bottom(3,1,"结束监测",false,()->{watch.stop();ui.refresh();}).active=bound;
        ui.bottom(3,2,"刷新读数",false,ui::refresh);
        ui.status("目标手动设置 · 外部存取也会计入，换品种会重置");
    }
    private void portals() {
        var mc=ui.game(); var links=work.owner.links;
        if(mc.hasReducedDebugInfo()) {
            ui.paragraph("本服务器限制坐标信息，双端记录与换算停用。请手动验证往返路线。",0,3,GOLD);
            ui.bottom(1,0,"返回",false,ui::back); return;
        }
        boolean surface=mc.world.getRegistryKey()==World.OVERWORLD;
        ui.cell(2,0,0,"门组 "+(portalSlot+1)+" / 3",false,()->{portalSlot=(portalSlot+1)%3;ui.refresh();});
        ui.cell(2,1,0,"记录脚下这一端",true,()->{
            links.mark(portalSlot,surface,PlacementCoach.pos(mc.player.getBlockPos()));ui.refresh();
        }).active=surface || mc.world.getRegistryKey()==World.NETHER;
        for(int i=0;i<=1;i++) {
            var end=links.get(portalSlot,i==0);
            ui.label((i==0?"主世界   ":"下界   ")+(end==null?"等待记录":end.display()),ui.line(i+1)+4,WHITE);
        }
        ui.label(links.comparison(portalSlot,surface),ui.line(3)+4,GREEN);
        ui.paragraph("门口站稳再记录，两维度使用同一门组。主世界 X/Z 除 8 向下取整。候选点不证明一定配对，需双向通行核实。",4,6,MUTED);
        ui.bottom(2,0,"清除此组",false,()->{links.forget(portalSlot);ui.refresh();});
        ui.bottom(2,1,"返回",false,ui::back);
        ui.status("与原工程坐标工具共享本次连接的门组");
    }
}
