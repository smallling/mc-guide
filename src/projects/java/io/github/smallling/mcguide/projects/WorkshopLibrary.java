package io.github.smallling.mcguide.projects;

import java.io.IOException;
import java.util.*;

import static io.github.smallling.mcguide.client.GuideUi.*;
import static io.github.smallling.mcguide.projects.WorkshopBook.Config;
import static io.github.smallling.mcguide.projects.WorkshopRun.Mode;
import static io.github.smallling.mcguide.projects.WorkshopScreen.Page.*;

/** Browse and learn. Nothing attaches to the game HUD until the player chooses a mode. */
final class WorkshopLibrary {
    private final WorkshopScreen ui;
    private final Workshop work;
    private int group,level=1;
    private boolean groups=true;
    private String selectedGroup;
    private int answer=-1;
    private List<String> names=List.of();
    private int help;

    WorkshopLibrary(WorkshopScreen ui) { this.ui=ui; work=ui.work; }

    void build(WorkshopScreen.Page page) {
        switch(page) {
            case HOME -> home();
            case CLASSIC -> classic();
            case GROUPS -> {
                ui.label("选一种风格，或单独设计屋顶、室内与绿化。",ui.line(0)+4,GREEN);
                ui.list(Architecture.GROUPS.size(),3,1,3,i-> {
                    var g=Architecture.GROUPS.get(i);
                    return g+" · "+Architecture.in(g).size();
                },i->{ group=i; ui.go(HOMES); });
                ui.paragraph("选图后可换材质、拼接或查看剖面。点缩略图中的方块可跳到对应步骤。",4,6,MUTED);
                ui.bottom(2,0,"屋顶生成器",false,()->{work.select(Config.of(Architecture.ROOF.id()));ui.go(ROOF);});
                ui.bottom(2,1,"室内与花园",false,()->{group=Architecture.GROUPS.size()-1;ui.go(HOMES);});
                ui.status("29 座建筑 · 7 种构件");
            }
            case HOMES -> {
                var g=Architecture.GROUPS.get(group);
                var plans=Architecture.in(g);
                ui.label(g+"   /   "+plans.size()+" 张逐格图纸",ui.line(0)+4,GREEN);
                ui.list(plans.size(),2,1,4,i->plans.get(i).title,
                        i->{work.select(Config.of(plans.get(i).id())); ui.go(PLAN);});
                ui.label("选图后可预览轮廓、分层和室内动线。",ui.line(5)+4,MUTED);
                ui.bottom(2,0,"上一风格",false,()->{ group=Math.floorMod(group-1,Architecture.GROUPS.size());ui.refresh(); });
                ui.bottom(2,1,"下一风格",false,()->{ group=(group+1)%Architecture.GROUPS.size();ui.refresh(); });
            }
            case BASES -> {
                ui.label("选择产线 · 包含接口、检修通道和扩建用地",ui.line(0)+4,GREEN);
                ui.list(District.values().length,1,1,5,i->District.values()[i].title,
                        i->{work.select(Config.of(District.values()[i].id()));ui.go(PLAN);});
                ui.status("主世界产线与下界港分开定位");
                ui.bottom(2,0,"测产量",false,()->ui.go(WATCH));
                ui.bottom(2,1,"传送门配对",false,()->ui.go(PORTAL));
            }
            case COURSES -> {
                ui.label("15 个实验   /   排错 "+work.book.repaired.size()+" · 实操 "+work.book.practiced.size(),ui.line(0)+4,GREEN);
                ui.list(Lessons.LEVELS.size(),2,1,4,i->"第 "+(i+1)+" 级  "+Lessons.LEVELS.get(i),
                        i->{level=i+1;ui.go(TOPICS);});
                ui.label("每课均含图纸、输入试验、排错题与现场验收。",ui.line(5)+3,MUTED);
                ui.bottom(2,0,"从第一课开始",true,()->lesson(Lessons.WIRE));
                ui.bottom(2,1,"下一项练习",false,()->{
                    for(var l:Lessons.values()) if(!work.book.practiced.contains(l.name()) || !work.book.repaired.contains(l.name())) {
                        lesson(l); return;
                    }
                    ui.info("所有练习已记录，可以自由复习");
                });
                ui.status(work.book.status()+" · 进度不影响生存目标");
            }
            case TOPICS -> {
                var lessons=Arrays.stream(Lessons.values()).filter(l -> l.level==level).toList();
                ui.label("第 "+level+" 级  /  "+Lessons.LEVELS.get(level-1),ui.line(0)+4,GREEN);
                ui.list(lessons.size(),1,1,3,i->{
                    var l=lessons.get(i);
                    return l.title+(work.book.repaired.contains(l.name())?"  ·  已排错":"")+
                            (work.book.practiced.contains(l.name())?"  ·  已实操":"");
                },i->lesson(lessons.get(i)));
                ui.paragraph("先预测信号，再把图纸投到空地。按实操目标测试后，回来标记本课。",4,6,MUTED);
                ui.bottom(2,0,"上一级",false,()->{level--;ui.refresh();}).active=level>1;
                ui.bottom(2,1,"下一级",false,()->{level++;ui.refresh();}).active=level<7;
            }
            case LESSON -> experiment();
            case QUIZ -> quiz();
            case FILES -> files();
            case IMPORT -> {
                ui.label("本地图纸   /   "+names.size()+" 份",ui.line(0)+4,GREEN);
                if(names.isEmpty()) ui.paragraph("把 .litematic 或 .schem 放入 config/mcguide-projects/blueprints，返回本页刷新。",1,5,WHITE);
                ui.list(names.size(),1,1,5,names::get,i->{work.select(Config.of("file:"+names.get(i)));ui.go(PLAN);});
                ui.navigation("刷新",()->{names=work.files.list();ui.refresh();});
            }
            case EXPORT -> {
                var r=ui.run();
                ui.label("另存为 · 同名文件自动编号",ui.line(0)+3,GREEN);
                ui.edit(ui.line(1),40,r.plan.name);
                ui.paragraph("导出当前材质、镜像与拼接后的成品图，附 "+r.notes.size()+" 条方块注释。只分享本地文件，不上传。",2,4,WHITE);
                ui.paragraph("不含箱内物品、告示牌文字、命令、实体或施工记录。临时支撑和机器调试步骤不会写入成品图。",4,6,MUTED);
                ui.bottom(2,0,"保存 .schem",true,()->save(false));
                ui.bottom(2,1,"保存 .litematic",false,()->save(true));
                ui.status("config/mcguide-projects/blueprints");
            }
            case NOTES -> {
                var r=ui.run();
                ui.label("第 "+(r.index+1)+" 步   /   "+r.task().title(),ui.line(0)+4,GREEN);
                ui.edit(ui.line(1),120,r.annotation());
                ui.paragraph("给这一格写施工提示，留空可移除。工坊载入分享文件时会显示原作者的纯文字注释。",2,4,WHITE);
                ui.paragraph("每张图最多 128 条。图纸交给他人前请检查注释，不要写私人信息。",4,6,MUTED);
                ui.bottom(2,0,"保存注释",true,()->{r.annotate(ui.input());ui.back();});
                ui.bottom(2,1,"保存并分享",false,()->{r.annotate(ui.input());ui.go(EXPORT);});
            }
            case HISTORY -> {
                ui.label("最近施工 · "+work.book.status(),ui.line(0)+4,GREEN);
                var entries=work.book.recent;
                if(entries.isEmpty()) ui.paragraph("开始施工后，工坊会保存原点、朝向与步骤。试摆和排障不会覆盖施工进度。",1,5,WHITE);
                ui.list(entries.size(),1,1,5,i->{
                    var r=entries.get(i);
                    return (r.accepted()?"已自验 · ":"")+r.name()+" · "+(r.index()+1)+"/"+r.size()+(ui.game().hasReducedDebugInfo()?"":" · "+r.origin().display());
                },i->{work.resume(entries.get(i));ui.go(BUILD);});
                ui.navigation("回到主页",()->ui.goRoot(HOME));
            }
            case HELP -> help();
            default -> throw new IllegalStateException();
        }
    }

    private void home() {
        var r=ui.run();
        ui.label(r==null?"选一份图纸开始。浏览不会改变生存目标。":
                r.plan.name+"   /   "+r.plan.solids+" 块   ·   "+r.stepCount(),ui.line(0)+4,GREEN);
        ui.cell(2,0,1,"原有工程 · 36 图",false,()->{groups=true;ui.go(CLASSIC);});
        ui.cell(2,1,1,"建筑与构件 · 36 图",false,()->ui.go(GROUPS));
        ui.cell(2,0,2,"基地规划",false,()->ui.go(BASES));
        ui.cell(2,1,2,"红石学院",false,()->ui.go(COURSES));
        ui.cell(2,0,3,"本地图纸",false,()->ui.go(FILES));
        ui.cell(2,1,3,"施工记录",false,()->ui.go(HISTORY));
        if(r==null) ui.paragraph("对准地面顶面按 J。选择图纸后先试摆，再开始施工。G 查看当前步骤，K 确认。",4,6,MUTED);
        else {
            ui.cell(3,0,4,"看剖面",false,()->ui.go(MAP));
            ui.cell(3,1,4,"试摆全息",false,()->ui.attach(Mode.PREVIEW));
            ui.cell(3,2,4,"继续施工",true,()->ui.go(BUILD));
            ui.label(r.summary(),ui.line(5)+4,MUTED);
        }
        ui.bottom(3,0,"产量监测",false,()->ui.go(WATCH));
        ui.bottom(3,1,"传送门配对",false,()->ui.go(PORTAL));
        if(work.live!=null) ui.bottom(3,2,"当前任务",true,()->{work.draft=work.live;ui.go(BUILD);});
        else ui.bottom(3,2,"工程手册",false,()->work.owner.open(work.owner.tracking));
        ui.status(work.book.status()+"  ·  "+(work.live==null?"未启用工坊追踪":work.live.mode.label+"中"));
    }

    private void classic() {
        if(groups) {
            var categories=work.owner.catalog.stream().map(Project::group).distinct().toList();
            ui.label("按类别浏览 · 继承原有分段与试机步骤",ui.line(0)+4,GREEN);
            ui.list(categories.size(),2,1,5,categories::get,i->{selectedGroup=categories.get(i);groups=false;ui.part=0;ui.refresh();});
            ui.navigation("返回",ui::back);
        } else {
            var projects=work.owner.catalog.stream().filter(p->p.group().equals(selectedGroup)).toList();
            ui.label(selectedGroup+"  /  35 个工程，刷怪塔可切补刀版",ui.line(0)+4,GREEN);
            ui.list(projects.size(),2,1,5,i->projects.get(i).name(),i->{
                var project=projects.get(i);
                var site=work.owner.book.get(project,0);
                if(site.construction!=null) {
                    var m=site.construction;
                    work.classic(project,0,m.xp(),m.origin(),m.turns(),m.index());
                } else work.classic(project,0,site.xp,null,0,0);
                ui.go(PLAN);
            });
            ui.navigation("切换类别",()->{groups=true;ui.part=0;ui.refresh();});
        }
    }
    private void lesson(Lessons l) throws IOException {
        level=l.level;
        work.select(Config.of(l.id()));
        answer=-1;
        ui.go(LESSON);
    }

    private void experiment() {
        var r=ui.run();
        var l=r.lesson;
        ui.label("第 "+l.level+" 级   /   "+l.title,ui.line(0)+3,GREEN);
        ui.paragraph(l.lesson,1,3,WHITE);
        ui.cell(4,0,3,l==Lessons.BIT?"A 写入":"A  "+(r.inputA?"开":"关"),r.inputA,
                ()->{r.input(l==Lessons.BIT || !r.inputA,r.inputB,false);ui.refresh();});
        if(l.two() || l==Lessons.BIT) ui.cell(4,1,3,l==Lessons.BIT?"B 清零":"B  "+(r.inputB?"开":"关"),r.inputB,()->{
            if(l==Lessons.BIT) r.input(false,false,false);
            else r.input(r.inputA,!r.inputB,false);
            ui.refresh();
        });
        else ui.cell(4,1,3,"重置",false,()->{r.input(false,false,true);ui.refresh();});
        ui.cell(4,2,3,"下一拍",false,()->{r.clock+=10;ui.refresh();});
        ui.cell(4,3,3,"自动循环",r.cycle,()->{boolean start=!r.cycle;r.input(false,false,true);r.cycle=start;ui.refresh();});
        ui.label("预测   /   "+r.phase(),ui.line(4)+4,GOLD);
        boolean done=work.book.practiced.contains(l.name());
        ui.cell(2,0,5,"看实操目标",false,()->ui.go(QUIZ));
        ui.cell(2,1,5,done?"已记录实操":"我已实操通过",done,()->{
            if(done) work.book.practiced.remove(l.name()); else work.book.practiced.add(l.name());
            work.book.save(); ui.refresh();
        });
        ui.bottom(3,0,"排错挑战",false,()->{answer=-1;ui.go(QUIZ);});
        ui.bottom(3,1,"原理演示",true,()->{r.channel=MotionGuide.Channel.ALL;r.playing=true;ui.attach(Mode.PREVIEW);});
        ui.bottom(3,2,"动手搭建",false,()->ui.go(PLAN));
        ui.status("输入只改变教学预测，实操进度由本人记录");
    }
    private void quiz() {
        var l=ui.run().lesson;
        ui.paragraph("实操  /  "+l.practice,0,2,GREEN);
        ui.label("排错  /  "+l.fault,ui.line(2)+4,GOLD);
        for(int i=0;i<3;i++) {
            int index=i;
            ui.cell(1,0,i+3,(char)('A'+i)+"   "+l.choices.get(i),answer==i,()->{
                answer=index;
                if(index==l.answer) { work.book.repaired.add(l.name()); work.book.save(); }
                ui.refresh();
            });
        }
        ui.status(answer<0?"选出最直接的修复动作":answer==l.answer?"回答正确 · 试着在断电状态下复现和修复":"再看一次原理，复查信号和支撑");
        ui.bottom(2,0,"回看原理",false,()->ui.go(LESSON));
        ui.bottom(2,1,"下一课",true,()->lesson(Lessons.values()[(l.ordinal()+1)%Lessons.values().length])).active=answer==l.answer;
    }

    private void files() {
        var c=work.capture;
        var mc=ui.game();
        ui.label("瞄准角落方块按 J，分两次记录选区",ui.line(0)+4,GREEN);
        boolean show=!mc.hasReducedDebugInfo();
        ui.cell(2,0,1,c.a==null?"记录角 A":"重选 A · 已记",false,()->{c.mark(mc,work.hit(mc),true);ui.refresh();}).active=show;
        ui.cell(2,1,1,c.b==null?"记录角 B":"重选 B · 已记",false,()->{c.mark(mc,work.hit(mc),false);ui.refresh();}).active=show;
        ui.label(c.box==null?"原版方块 · 选区至多 32768 格":c.box.size()+"  ·  "+c.progress(),ui.line(2)+4,WHITE);
        ui.cell(2,0,3,c.running?"继续采集":c.complete()?"重新采集":"开始采集",true,()->{c.begin();mc.setScreen(null);}).active=c.box!=null&&show;
        ui.cell(2,1,3,c.complete()?"载入选区":"仅载入已见部分",false,()->{
            work.useCapture(!c.complete()); ui.go(PLAN);
        }).active=show && c.size()>0;
        ui.paragraph(!show?"服务器限制调试信息，框选停用。":CornerCapture.local(mc)?
                "仅采集已加载选区。回游戏等待采集，再按 J 查看。最多 8190 个方块。":"联机只采集可见格。沿选区绕行，遵守服务器规则，先取得建筑所有者同意。",4,6,MUTED);
        ui.bottom(3,0,"载入文件",false,()->{names=work.files.list();ui.go(IMPORT);});
        ui.bottom(3,1,"另存当前图",false,()->ui.go(EXPORT)).active=ui.run()!=null;
        ui.bottom(3,2,"重选两角",false,()->{c.clear();ui.refresh();});
        ui.status(c.message.isBlank()?"config/mcguide-projects/blueprints":c.message);
    }

    private void save(boolean lite) throws IOException {
        var r=ui.run();
        String file=work.files.write(r.plan,ui.input(),r.notes,lite);
        ui.info("已保存 "+file+" · 可在本地图纸重新载入");
    }
    private void help() {
        String[][] sections={
                {"开始建造","J 打开，G 详情，K 复核，H 显隐，方括号切层。可以在控制设置中改键。","对准地面顶面记原点，试摆检查空间，再开始施工。暂停后恢复生存目标。"},
                {"图纸与投影","材质预览用当前资源包。日夜光照只估计图内光源。姿态箭头标推向、出口与侦测面。","分解图和教学线路只用于观察。开工前会合回坐标。镜像机器后逐台试机。"},
                {"颜色与现场证据","绿框站位、蓝框点击，紫框临时支撑。支撑需要玩家登记与手动拆除。","查错只看十格内可见部分。红框错放、金框缺块。走动复核，未见处保持未知。"},
                {"图纸交换","把 .litematic 或 .schem 放入 config/mcguide-projects/blueprints。文件需为 1.21.1 可识别的原版方块。","只导出成品与手写注释。容器、实体、空气、依赖顺序和调试步骤应另行核对。"},
                {"产量与诊断","绑定后打开同一格箱子。隔一段时间再开，或保持界面打开。速率为两次库存净变化折算。","测量时不要存取。多人放入、漏斗抽走、服务器卡顿都会影响结果，目标值自行设置。"}
        };
        var s=sections[help];
        ui.label((help+1)+" / "+sections.length+"   "+s[0],ui.line(0)+4,GREEN);
        ui.paragraph(s[1],1,3,WHITE);
        ui.paragraph(s[2],3,6,MUTED);
        ui.bottom(3,0,"上一页",false,()->{help--;ui.refresh();}).active=help>0;
        ui.bottom(3,1,"返回",false,ui::back);
        ui.bottom(3,2,"下一页",false,()->{help++;ui.refresh();}).active=help<sections.length-1;
    }
}
