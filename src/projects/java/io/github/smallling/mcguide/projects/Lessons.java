package io.github.smallling.mcguide.projects;

import java.util.List;
import java.util.Locale;

import static io.github.smallling.mcguide.projects.Draft.*;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;

/** Each lesson has a real construction, a small predictive exercise, a repair question
 * and a manual test. Predictions never substitute for observations in a player's world. */
enum Lessons {
    WIRE(1,"信号走多远","", "首格粉强度 15，每多一格减 1。开 A，比较第 15 与 16 格。",
            "末端不亮，且前十五格正常", "中间加中继器|再延长一格粉|加厚地基",0,
            "先关 A，在第 12 格换入向灯输出的中继器，验证末灯可点亮。"),
    NOT(1,"火把反相","", "火把默认供电。给它所附着的实心块强充能，火把熄灭。",
            "开 A 后灯一直亮", "换玻璃支撑|把火把贴到受电块上|再接一盏灯",1,
            "先等灯熄灭，再反复拨动拉杆两次。不要快速连续触发火把。"),
    REPEAT(2,"中继与延时","repeater","中继器只沿箭头把输入恢复为 15。右击循环 1–4 红石刻。",
            "插入元件后仍全暗", "改成四档|换成石台阶|核对中继器输出端",2,
            "从一档调到四档比较启动延迟，再恢复一档。"),
    COMPARE(2,"比较与减法","", "后端读 A，侧面读 B。减法模式输出 max(0, A−B)。比较模式在 A≥B 时透传。",
            "A 与 B 都为 15 却仍亮", "点亮前端小火把|把侧线拆掉|换漏斗",0,
            "两个开关同时打开。右击比较器切换两种模式，观察相等输入的不同结果。"),
    OBSERVE(2,"侦测与脉冲","", "脸看开关方块状态，背面红点短暂供电。开启和关闭都会产生一枚脉冲。",
            "拉杆变动没有脉冲", "把红点对准拉杆|让脸对准拉杆|改成长按按钮",1,
            "每次只扳一次，停一秒。亮和灭两个边沿都应闪灯。"),
    PUSH(3,"活塞的推与拉","", "普通活塞只能推，黏性活塞还能拉。一条直线最多移动 12 个可推方块。",
            "整排都推不动", "放入黑曜石|检查第 13 格和不可推块|再加一台后推",1,
            "等稳定后关闭 A，比较两排收回后的羊毛位置，手动复位普通活塞前的羊毛。"),
    SLIME(3,"黏液与蜂蜜","", "两种材料都能带动相邻可动块，彼此不粘。用釉陶隔开地面。",
            "两条滑轨串动", "把两侧都换黏液|改用普通石地板|交替用蜂蜜和黏液",2,
            "单独开 A 再开 B，确认两色滑块可独立前进和复位。"),
    GATE(4,"或门与隔离","", "两路单向中继汇流，任一输入为 1 则输出 1。中继器隔开回灌。",
            "开 A 连 B 的输入线也亮", "让两边中继只向中心输出|在中心加火把|把两端粉直接连接",0,
            "依次测 00、10、01、11。输出应为 0、1、1、1，未选输入保持暗。"),
    CLOCK(4,"可停漏斗时钟","clock","A 与 B 是两把锁，双开停机。物品在双漏斗间搬运，比较器控制红石块换位。",
            "红石块不换边", "去掉所有物品|检查嘴对嘴和双锁|两边都加电",1,
            "先用 4 件计两次往返，再换 8 件。双锁停机后再动线。"),
    SORT(5,"堆叠物品分类","sorter","过滤层为 41+1+1+1+1。A 表示新到一件，B 表示来料不匹配。",
            "填充物也流失", "装满 64 个目标物|关闭比较器|核对 41+4 和火把锁",2,
            "先投一个目标物，再投异物。核对下箱、旁路和过滤层剩余数量。"),
    CRAFT(5,"自动压块","crafter","A 表示八格已填，B 再投入一件。九格刚满才输出脉冲，合成一次消耗九锭。",
            "只放八锭就触发", "查禁用格和读数线长度|把配方换成铁粒|减少一格粉",0,
            "先投 8 个，再投第 9 个。检查产物与复位，然后连续慢投两组。"),
    DOOR(6,"双列大门","piston","A 开时两边火把灭，活塞缩回。关闭 A，四块门板应同时封住 2×2 通道。",
            "上排门板没有同步", "去掉上方方块|检查火把上方传电块|加水缓冲",1,
            "先站侧边试开关，再检查四块门板都缩回后通行。"),
    FLY(6,"单向飞行机","", "后推前拉交替。先放不可移动的止挡，在空旷隔离区试短航程；禁在他人领地启动。",
            "装完后黏在脚手架", "在下方铺石头|加长机身到 13 格|移走接触黏液的临时方块",2,
            "确认前方止挡和无人区。拆去临时支架，更新后端侦测面一次，观察到止挡前停车。"),
    BIT(7,"一位存储器","", "两只投掷器互指，只放一件物品。按 A 写 1，按 B 清零，松手后读数保持。",
            "按 B 后读数还在", "只留一件且两口互指|把两只都装满|换发射器",0,
            "左边放一件物品。依次按 A、A、B、B，每次等一秒，验证 1、1、0、0。"),
    ADD(7,"二进制半加器","", "两位相加。和位 S = A 异或 B，进位 C = A 与 B。用或门减去进位实现异或。",
            "11 时和位和进位都亮", "把两灯相连|将末端比较器切为减法|把侧线断开",1,
            "按 00、01、10、11 测四次，读进位与和位，期望 00、01、01、10。等线路稳定再读。");

    static final List<String> LEVELS=List.of("入门与反相","中继、比较、侦测","活塞与黏性","逻辑、脉冲与时钟",
            "分类与自动化","门与飞行机","记忆与计算");
    final int level, answer;
    final String title, project, lesson, fault, practice;
    final List<String> choices;
    Lessons(int level,String title,String project,String lesson,String fault,String options,int answer,String practice) {
        this.level=level; this.title=title; this.project=project; this.lesson=lesson;
        this.fault=fault; this.choices=List.of(options.split("\\|")); this.answer=answer; this.practice=practice;
    }
    String id() { return "lesson:"+name().toLowerCase(Locale.ROOT); }
    boolean two() {
        return switch(this) {
            case COMPARE,SLIME,GATE,CLOCK,SORT,CRAFT,ADD -> true;
            default -> false;
        };
    }
    String output(boolean a,boolean b,int phase) {
        int n=(a?1:0)+(b?1:0);
        return switch (this) {
            case WIRE -> a?"第 15 格 1 · 第 16 格 0":"全线 0";
            case NOT -> a?"火把灭 · 灯灭":"火把亮 · 灯亮";
            case REPEAT -> a?"中继输出 15 · 末灯亮":"输出 0";
            case COMPARE -> "减法 "+(a&&!b?15:0)+" · 比较 "+(a?15:0);
            case OBSERVE -> phase<1?"变化沿 · 输出短脉冲":"稳定后归零";
            case PUSH -> a?"两排推出":"普通留下 · 黏性拉回";
            case SLIME -> "黏液 "+(a?"伸":"收")+" · 蜂蜜 "+(b?"伸":"收");
            case GATE -> "或门灯 "+(n>0?1:0)+" · 与门对照 "+(n==2?1:0);
            case CLOCK -> a&&b?"双锁 · 停机":a||b?"单锁 · 会偏向一侧":phase<2?"向右转移":"向左转移";
            case SORT -> !a?"强度 2 · 锁住":b?"异物走旁路":"强度 3 → 2 · 取走一件";
            case CRAFT -> n==2?"满九格 · 输出 1 铁块":"占用 "+((a?8:0)+(b?1:0))+"/9";
            case DOOR -> a?"火把灭 · 开门":"火把亮 · 合门";
            case FLY -> !a?"待触发":switch (phase) {
                case 0 -> "后推"; case 1 -> "前端收到更新"; case 2 -> "向后伸杠"; default -> "拉回后半部";
            };
            case BIT -> a?"保持 Q = 1":"保持 Q = 0";
            case ADD -> "C "+n/2+" · S "+n%2+" · 二进制 "+n/2+n%2;
        };
    }

    WorkshopPlan design(List<Project> projects) {
        if (!project.isEmpty()) {
            Project source=projects.stream().filter(p -> p.id().equals(project)).findFirst().orElseThrow();
            var base=WorkshopPlan.classic(source,BuildPlan.create(source,false));
            return new WorkshopPlan(id(),title,lesson,base.steps,false);
        }
        Draft d=new Draft();
        d.phase("实验台","先搭地面，接好输出，最后再开输入。每次只改一个条件。");
        switch (this) {
            case WIRE -> {
                d.floor(0,0,17,0,0,MASON);
                lever(d,0,1,0);
                d.fill(1,1,0,16,1,0,"redstone_wire");
                lamp(d,17,0);
            }
            case NOT -> {
                d.floor(0,0,2,0,0,MASON);
                d.put(0,1,0,MASON); lever(d,0,2,0);
                d.put(1,1,0,"redstone_wall_torch[facing=east]"); lamp(d,2,0);
            }
            case COMPARE -> {
                d.floor(0,0,3,2,0,MASON);
                lever(d,0,1,0); repeat(d,1,0,"west");
                d.put(2,1,0,"comparator[facing=west,mode=subtract]");
                lever(d,2,1,2); repeat(d,2,1,"south");
                lamp(d,3,0);
            }
            case OBSERVE -> {
                d.floor(0,0,2,0,0,MASON);
                lever(d,0,1,0); d.put(1,1,0,"observer[facing=west]"); lamp(d,2,0);
            }
            case PUSH,SLIME -> {
                int dz=this==PUSH?2:1;
                d.floor(-1,0,4,dz,0,"white_glazed_terracotta");
                for(int z:new int[]{0,dz}) {
                    d.put(1,1,z,(z==0 && this==PUSH?"piston":"sticky_piston")+"[facing=east]");
                    d.put(2,1,z,this==PUSH?"yellow_wool":z==0?"slime_block":"honey_block");
                    d.put(3,1,z,"air");
                    if(this==SLIME) lever(d,0,1,z);
                    else { repeat(d,0,z,"west"); d.put(-1,1,z,"redstone_wire"); }
                }
                if(this==PUSH) lever(d,-1,1,1);
            }
            case GATE -> {
                d.floor(-3,0,3,2,0,MASON);
                for(int s:new int[]{-1,1}) {
                    lever(d,3*s,1,0); repeat(d,2*s,0,s<0?"west":"east");
                }
                d.fill(-1,1,0,1,1,0,"redstone_wire"); repeat(d,0,1,"north"); lamp(d,0,2);
            }
            case BIT -> {
                d.floor(-1,0,3,1,0,MASON);
                d.put(0,1,0,"dropper[facing=east]"); d.put(1,1,0,"dropper[facing=west]");
                d.put(-1,1,0,"stone_button[face=floor,facing=west]");
                d.put(1,1,1,"stone_button[face=floor,facing=south]");
                d.put(2,1,0,"comparator[facing=west]"); lamp(d,3,0);
            }
            case ADD -> adder(d);
            case FLY -> engine(d);
            default -> throw new IllegalStateException();
        }
        d.check(0,1,0,"动手验证",practice);
        return d.finish(id(),title,lesson,false);
    }

    private static void lever(Draft d,int x,int y,int z) { d.put(x,y,z,"lever[face=floor]"); }
    private static void repeat(Draft d,int x,int z,String input) { d.put(x,1,z,"repeater[facing="+input+"]"); }
    private static void lamp(Draft d,int x,int z) { d.put(x,1,z,"redstone_lamp"); }

    private static void adder(Draft d) {
        d.floor(-4,-6,7,3,0,"smooth_stone");
        d.phase("输入和反相支路","两端拉杆为 A 和 B。各给一块实心块充能，背面贴火把。");
        for (int x:new int[]{-4,4}) {
            d.put(x,1,0,MASON); lever(d,x,2,0);
            d.put(x,1,-1,"redstone_wall_torch[facing=north]");
        }
        d.phase("进位 C","两路反相信号汇合再取反，仅在双输入为 1 时点亮。");
        d.fill(-4,1,-2,4,1,-2,"redstone_wire");
        repeat(d,0,-3,"south"); d.put(0,1,-4,MASON);
        d.put(0,1,-5,"redstone_wall_torch[facing=north]"); lamp(d,0,-6);
        d.phase("进位回送","远端回线与输入粉之间留一格，转弯处不要断开。");
        d.fill(1,1,-5,7,1,-5,"redstone_wire");
        d.fill(7,1,-4,7,1,2,"redstone_wire");
        repeat(d,7,-1,"north"); d.fill(2,1,2,6,1,2,"redstone_wire"); repeat(d,1,2,"east");
        d.phase("和位 S","或门输出送到后端。右击比较器打开减法，侧面用进位抵消双高。");
        repeat(d,-3,0,"west"); repeat(d,3,0,"east"); d.fill(-2,1,0,2,1,0,"redstone_wire");
        repeat(d,0,1,"north"); d.put(0,1,2,"comparator[facing=north,mode=subtract]"); lamp(d,0,3);
    }
    private static void engine(Draft d) {
        d.phase("停车挡块","先放止挡。在空中远离其他结构，机体上下左右至少空一格。");
        d.put(9,2,0,"obsidian");
        d.phase("后推组件","平视放普通活塞，活塞向前。下方隔离地板用釉陶，勿用普通石块。");
        d.floor(-1,-1,9,2,0,"white_glazed_terracotta");
        d.put(0,2,0,"piston[facing=east]");
        d.fill(-1,2,1,0,2,1,"slime_block");
        d.phase("前拉组件","黏性活塞反向拉，前后两组黏液错开。末端先放侦测器再补后端。");
        d.put(1,2,1,"sticky_piston[facing=west]"); d.fill(1,2,0,2,2,0,"slime_block");
        d.put(2,2,1,"observer[facing=east]"); d.put(-1,2,0,"observer[facing=west]");
    }
}
