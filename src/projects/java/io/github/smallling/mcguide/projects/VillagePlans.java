package io.github.smallling.mcguide.projects;

import java.util.Map;

import static io.github.smallling.mcguide.projects.Blueprint.Face.*;
import static io.github.smallling.mcguide.projects.Tile.*;

/** Housing, transport and trading remain independent. Never infer entity state from a finished shell. */
final class VillagePlans {
    private VillagePlans() {}

    static final Map<String, String> EXTRAS = Map.of(
            "breeder", "两名成年村民、试投用圆石和接送车。两侧投掷器各备 6 个面包起步，确保允许村民拾取食物。",
            "villager_transport", "另备一辆普通矿车、临时隔断和安全接站区。先用空车试跑，禁止带人直接冲断轨。",
            "trade_hall", "三个独立工位，各选一块职业方块和一名可就业的成年人。可混搭，先看职业表。另备首单材料。",
            "emerald_exchange", "三名未交易的成年村民，带木棍、当季作物和黏土球。先核实实际收购项，再批量备货。",
            "librarian", "一名未交易的成年村民、斧、绿宝石和普通书。实验性交易再平衡会改变附魔书来源。",
            "cure_clinic", "优先救治现成的成年僵尸村民。备喷溅型虚弱药水、普通金苹果、遮阳运输工具和备用隔断。");

    static void build(BuildPlan.Builder b, String id, Progress site) {
        switch (id) {
            case "breeder" -> breeder(b);
            case "villager_transport" -> transport(b);
            case "trade_hall" -> {
                Tile[] choices = {JOB, JOB, JOB};
                for (int i = 0; i < choices.length; i++) {
                    if (site != null && site.job(i) != null) choices[i] = site.job(i).tile();
                }
                booths(b, choices);
            }
            case "emerald_exchange" -> booths(b, FLETCHING, COMPOSTER, STONECUTTER);
            case "librarian" -> booths(b, LECTERN);
            case "cure_clinic" -> clinic(b);
            default -> throw new IllegalArgumentException(id);
        }
    }

    private static void start(BuildPlan.Builder b, String text) {
        b.begin("安全选址", "主世界平整地基，施工前照亮周围，隔开袭击与敌对生物。");
        b.check(0, 0, 0, "先保护村民", text);
    }

    private static void breeder(BuildPlan.Builder b) {
        b.origin("上一格是房间中心地板。床头向@北，@南留双门缓冲间接村民。");
        start(b, "避开旧村认领的床和刷铁机。为四床留足空间，先造围护再送入两名成年人。");
        b.begin("家庭房地板", "主屋七乘七，门外另铺三乘二的缓冲间。");
        b.floor(-3, 3, 0, -3, 3, WALL);
        b.floor(-1, 1, 0, 4, 5, WALL);
        b.begin("四张可达床", "床尾在过道旁。床头自动生成，每张床只消耗一次材料，床上两格保持为空气。");
        for (int x : new int[]{-2, -1, 1, 2}) {
            b.put(x, 1, -1, BED, NORTH);
            b.put(x, 1, -2, HEAD, NORTH);
            for (int y = 2; y <= 3; y++) for (int z = -2; z <= -1; z++) b.put(x, y, z, AIR);
        }
        b.begin("封墙与双门", "双门之间只开一道，别让幼年村民溜出。栅栏门上面留一格通行。");
        for (int y = 1; y <= 3; y++) {
            b.floor(-3, 3, y, -3, -3, WALL);
            for (int x : new int[]{-3, 3}) b.floor(x, x, y, -2, 2, y == 2 ? GLASS : WALL);
            for (int x = -3; x <= 3; x++) {
                if ((x != 0 || y == 3) && !(y == 2 && Math.abs(x) == 2)) b.put(x, y, 3, WALL);
                if (Math.abs(x) == 1) b.floor(x, x, y, 4, 5, WALL);
            }
            for (int z : new int[]{3, 5}) {
                if (y == 1) b.put(0, 1, z, GATE, SOUTH);
                if (y == 2) b.put(0, 2, z, AIR);
            }
            if (y == 3) b.put(0, 3, 5, WALL);
        }
        b.begin("照明与封顶", "灯与天花板齐平，床上不要挂灯。屋外另行照亮。");
        roof(b, -3, 3, -3, 3, 4);
        b.floor(-1, 1, 4, 4, 5, WALL);
        for (int side : new int[]{-1, 1}) {
            int x = side * 2;
            b.begin(side < 0 ? "一号投食口" : "二号投食口", "两个投食器对称分布在门外。用实心块垫高电路，中央双门不要接电。");
            for (int y = 0; y <= 1; y++) b.floor(Math.min(x, side * 5), Math.max(x, side * 5), y, 4, 8, WALL);
            b.put(x, 2, 4, DROPPER, NORTH, "站在室内朝@南点基座顶面。小孔朝@北、正对预留的窗口。");
            b.put(x, 2, 3, TRAPDOOR, null, "从室内点窗洞顶板底面，上半格水平合上，让食物通过、挡住幼年村民。");
            Mechanisms.dropperFeedback(b, x, 2, 4, side);
            b.check(x, 2, 4, "试投并检查空仓停机", "从外面给这侧投掷器装三件圆石。应自动全部喷进室内，随后停止闪烁。收回试料。");
        }
        b.begin("入住与喂食", "玩家分批装料，电路自动投空后停止。出生与接送要到现场确认。");
        b.check(0, 1, 4, "分批接两位成年人", "先关内门再开外门。两位村民进入后关好两门，入夜观察他们能否走到各自的床。");
        b.check(0, 1, 0, "双路自动投食", "白天给两侧各装 6 个面包。每人至少要吃到 3 个。观察两人拾取，不均匀时分批补喂。");
        b.check(0, 1, -1, "看见幼年村民", "核实多出一名幼年村民。等其长大，走双门接到运输线，确认空床重新可用再补食。");
    }

    private static void transport(BuildPlan.Builder b) {
        b.origin("上一格是发车轨下的地板。沿@南运送 12 格，接车口在@东侧。");
        start(b, "先在两端接封闭院落，沿线不留悬崖和水坑。只接成年人，一次一车。");
        b.begin("运输线地基", "起终点动力轨下用普通实心块，只给途中两处供电。");
        for (int z = -2; z <= 13; z++) for (int x = -2; x <= 2; x++)
            b.put(x, 0, z, x == 0 && (z == 3 || z == 8) ? POWER : WALL);
        b.begin("车挡与装车位", "两端车挡紧挨停车轨。起点按按钮推动空车，在第二格拦入候车的村民。");
        b.put(0, 1, -1, WALL);
        b.put(0, 1, 12, WALL);
        b.put(-1, 1, -1, BUTTON, WEST);
        for (int z = 0; z < 12; z++) {
            b.put(0, 1, z, z == 0 || z == 11 ? STOP : z == 3 || z == 8 ? BOOST : TRACK, SOUTH);
            b.put(0, 2, z, AIR);
            b.put(0, 3, z, AIR);
        }
        b.begin("沿线保护", "起点和终点各留一道侧门，通向先前封好的院落。门外另留拆车空间。");
        for (int y = 1; y <= 3; y++) {
            for (int z : new int[]{-2, 13}) b.floor(-2, 2, y, z, z, WALL);
            for (int x : new int[]{-2, 2}) for (int z = -1; z <= 12; z++) {
                if (x == 2 && (z == 1 || z == 11) && y < 3) {
                    if (y == 1) b.put(x, y, z, GATE, EAST);
                    else b.put(x, y, z, AIR);
                } else b.put(x, y, z, y == 2 ? GLASS : WALL);
            }
        }
        b.begin("遮阳与试车", "用不透光顶，留三格高的通道，先查全线有无死角。");
        roof(b, -2, 2, -2, 13, 4);
        b.check(0, 1, 11, "空车到站制动", "检查收车端动力轨不亮。从起点发一辆空车，能停在这端且不会回弹才接人。");
        b.check(0, 1, 1, "单人装车", "开侧门引一人到轨道上，关门，用临时挡板限位。让空车从起点碰到他，确认上车后撤挡板。");
        b.check(1, 1, 11, "隔离后下车", "先封住来路和出口外侧，再从侧面只瞄准车底拆车。确认村民安全走进接站院，关好侧门。");
    }

    private static void booths(BuildPlan.Builder b, Tile... jobs) {
        int last = (jobs.length - 1) * 2;
        b.origin("上一格为首间脚下地板。@北进人，@南交易，下一组向@东移 " + (last + 3) + " 格。");
        start(b, "把其他闲置工位移远，先造空隔间。只送成年、未交易且能就业的村民，每次只开放一个工位。");
        b.begin("摊位与交易走道", "单格摊位间用整墙隔开，前面留两格宽人行道，后门接封闭候工区。");
        b.floor(-1, last + 1, 0, -1, 3, WALL);
        b.begin("独立隔间", "隔板延伸到工作台两侧。后门先关闭，确保上方可走人。");
        for (int y = 1; y <= 2; y++) {
            for (int x = -1; x <= last + 1; x += 2)
                b.floor(x, x, y, -1, 1, y == 1 ? WALL : GLASS);
            for (int x = 0; x <= last; x += 2) {
                if (y == 1) b.put(x, y, -1, GATE, SOUTH);
                else b.put(x, y, -1, AIR);
                b.put(x, y, 0, AIR);
            }
        }
        b.begin("遮阳顶与防跑窗", "先封顶再装窗。上沿活板门让玩家能隔窗交易，换台时成年人也过不来。");
        roof(b, -1, last + 1, -1, 3, 3);
        for (int x = 0; x <= last; x += 2)
            b.put(x, 2, 1, TRAPDOOR, null, "从走道点顶板底面，保持上半格水平关闭，别接红石。");
        for (int i = 0; i < jobs.length; i++) {
            int x = 2 * i;
            var job = jobs[i];
            b.begin("第 " + (i + 1) + " 个工位", "只在这个隔间有人后放职业方块。等当事人认领，再布置下一间。");
            b.check(x, 1, -1, "后门送入一人", "确认前窗合上，从@北面送入一位未交易成年人，关好背门。观察本人，不能只看工作台粒子。");
            b.put(x, 1, 1, job, job == LECTERN ? SOUTH : null, switch (job) {
                case JOB -> "按职业表选一块职业方块。柜台只验证种类，实际职业与归属由你核对。";
                case COMPOSTER -> "给农民放空堆肥桶，查看他实际收购的作物。";
                case FLETCHING -> "给制箭师放制箭台，先看是否收木棍。";
                case STONECUTTER -> "给石匠放切石机，先看是否收黏土球。";
                case LECTERN -> "保持讲台空置。未成交前可以在工作时间拆放重选，不要先交易其他商品。";
                default -> "从走道点下方实心块顶面，核对本人是否成为" + TradeGuide.byBlock(job.block).name() + "。";
            });
            // The hall keeps the same cursor and section indices when a bay changes profession.
            if (jobs.length == 1 && job == LECTERN)
                b.check(x, 1, 1, "看清附魔书再锁定", "普通规则下先看新手报价，悬停确认经验修补。启用交易再平衡时改查沼泽型大师路线。");
            b.check(x, 1, 0, "核实本人和报价", "看职业服装与交易界面是否相符，确认你要保留这组报价后再成交一次。首单会锁定职业和交易。");
        }
        b.begin("实际补货", "每天最多两次补货。要在工作时间靠近自己认领的工位，Java 版交易补货不要求床。");
        b.check(0, 1, 1, "核验补货再扩建", "留一个已售罄的常用报价，保持区块运转，工作时间后重新打开。红叉消失再复制下一排。");
    }

    private static void clinic(BuildPlan.Builder b) {
        b.origin("上一格为救治舱地板。@南侧开窗，@北侧进人，@东舱备用。");
        start(b, "优先收治已有的成年僵尸村民。和平会移除它。主动转化仅限困难，普通有一半死亡风险，简单不会转化。");
        b.begin("隔离地面", "远离铁傀儡和交易厅。后方另接封闭、全遮阳的运输道，操作区留退路。");
        b.floor(-1, 3, 0, -1, 3, WALL);
        b.begin("双舱与玻璃隔断", "中间上下两块隔断先保持完整。后门接密闭通道，禁止幼年僵尸入舱。");
        for (int y = 1; y <= 2; y++) {
            for (int x : new int[]{-1, 3}) b.floor(x, x, y, -1, 1, WALL);
            b.put(1, y, -1, WALL);
            b.put(1, y, 0, GLASS);
            for (int x : new int[]{0, 2}) {
                if (y == 1) b.put(x, y, -1, GATE, SOUTH);
                else b.put(x, y, -1, AIR);
                b.put(x, y, 0, AIR);
            }
        }
        b.floor(0, 2, 1, 1, 1, WALL);
        b.begin("防晒顶与操作孔", "明亮处也要不透光顶。操作窗仅留上方小孔，别贴窗站立。");
        roof(b, -1, 3, -1, 3, 3);
        for (int x = 0; x <= 2; x++)
            b.put(x, 2, 1, TRAPDOOR, null, "点上方顶板底面，合上活板门。瞄准孔下沿操作，保持距离。");
        b.begin("救治与可选转化", "已有僵尸村民就保留中隔断，跳过主动转化。不要引入第二只敌对生物。");
        b.check(0, 1, 0, "安置成年患者", "从遮阳后门送入成年僵尸村民并锁门。若做主动转化，先读排错与难度说明，别用珍贵村民冒险。");
        b.check(1, 2, 0, "确认与普通僵尸隔开", "仅困难可选转化。两舱封好后撤中隔断让僵尸攻击，转化后先除去普通僵尸并恢复隔断，再救治。");
        b.check(0, 2, 0, "喷溅虚弱", "远离窗口，穿过窗口投掷喷溅型虚弱药水。确认命中的是僵尸村民且有灰色粒子。");
        b.check(0, 2, 0, "使用普通金苹果", "拿普通金苹果对准它使用，看到抖动和红色粒子后退开。不要给自己吃。");
        b.check(0, 1, -1, "复查隔离再转运", "区块保持运转约 3 至 5 分钟，亲眼看到恢复后再开门。送回原工位看实际折扣，别靠重复治疗叠价。");
    }

    private static void roof(BuildPlan.Builder b, int left, int right, int back, int front, int y) {
        for (int z = back; z <= front; z++)
            for (int x = left; x <= right; x++) b.put(x, y, z, x == 0 && z % 6 == 0 ? GLOWSTONE : WALL);
    }
}
