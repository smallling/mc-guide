package io.github.smallling.mcguide.projects;

import static io.github.smallling.mcguide.projects.Blueprint.Face.*;
import static io.github.smallling.mcguide.projects.BuildPlan.Builder;
import static io.github.smallling.mcguide.projects.Tile.*;

/** Single-deck, manually flushed towers and a separate, cage-relative XP room. */
final class MobPlans {
    private MobPlans() {}

    static void collection(Builder b, int left, int right, int y, int z, boolean xp) {
        if (xp) {
            b.begin("补刀站台", "站台地面比漏斗低一格。向@南铺两排玻璃，外侧另留安全退路和护栏。");
            b.floor(left, right, y - 1, z + 3, z + 4, GLASS);
        }
        b.begin("先测收集层", "从箱子向回搭，潜行点相邻容器的侧面。通道留在@南侧，脚下先搭防坠工作台。");
        b.put(right + 1, y, z + 1, CHEST, null, "在终点放箱子，朝检修通道开盖。别让实心块封住箱盖。");
        for (int x = right; x >= left; x--) b.put(x, y, z + 1, HOPPER, EAST);
        for (int x = left; x <= right; x++) b.put(x, y, z, HOPPER, SOUTH);
        b.check(left, y, z, "最远端漏斗丢 1 件圆石", "回到箱子等传输完成，确认多了 1 件。卡住就从末端查漏斗嘴和红石锁。");
        b.begin(xp ? "收尾缝与箱盖" : "底圈与箱盖", xp
                ? "面向落点只开下半格缝，顶上继续封。站在外侧护墙后，别把头伸进缝里。"
                : "围住整个落点，防止幸存的怪靠近。箱盖上方改用玻璃。");
        for (int x = left - 1; x <= right + 1; x++) {
            b.put(x, y + 1, z - 1, WALL);
            b.put(x, y + 1, z + 2, xp && x >= left && x <= right ? TOP_SLAB : WALL);
        }
        for (int side : new int[]{left - 1, right + 1}) {
            b.put(side, y + 1, z, WALL);
            b.put(side, y + 1, z + 1, side == right + 1 ? GLASS : WALL);
        }
        if (xp) b.check((left + right) / 2, y, z + 3, "站到护墙外侧的第一排玻璃上",
                "面朝@北潜行，准星瞄准漏斗上方的脚部。站台与漏斗同高会看不到缝。不要拆掉头顶护墙。");
        b.check(right + 1, y, z + 1, "开箱复核，留出检修路", "从外侧开箱。确认围挡无缺口、底部工作面有照明、退路和防坠栏，再继续向上。");
    }

    private static void lip(Builder b, int left, int right, int y) {
        b.begin("落口挡水", "两排告示牌都贴在墙侧，不要插在地上，也不要含水。中间不铺地板。");
        for (int x = left; x <= right; x++) b.put(x, y, 3, SIGN, SOUTH);
        for (int x = right; x >= left; x--) b.put(x, y, 4, SIGN, NORTH);
    }

    private static boolean rib(boolean creeper, int x) { return creeper && x % 3 == 2; }

    static void deck(Builder b, boolean creeper, boolean xp) {
        int deck = xp ? 20 : 30;
        b.origin("对准底层地面上表面。原点往@南三格是首个漏斗，@北侧留八格接线。");
        b.begin("选址与防坠", "主世界非和平，避开出生点和其他玩家。先测站位，预留外部楼梯和护栏。");
        b.check(0, 0, 0, xp ? "确认采用手动补刀层" : "确认采用掉落物层", xp
                ? "试用约 20 格落差，部分怪会幸存。留独立等候点，离生成面超 24 格。隔缝收尾也要防爆防箭。"
                : "试用约 30 格落差，摔死通常没有玩家经验。留出退路，不能假定每只怪都摔死。");
        collection(b, 0, 15, 0, 3, xp);
        for (int y = 2; y < deck; y++) {
            b.begin("落井 · 第 " + y + " 圈", "只筑外圈。中间两排保持畅通。沿外侧脚手架上升，每圈检查四角和脚下。");
            b.rim(-1, 16, y, 2, 5, WALL);
        }
        b.begin("平台与井口", "不透光整块围住两排落口。先搭外圈，再向里铺，别封住井。");
        b.rim(-1, 16, deck, -5, 5, WALL);
        b.floor(0, 15, deck, -4, 2, WALL);
        lip(b, 0, 15, deck);
        b.begin("两格净空与后墙", "侧墙和落口背墙封实。先用临时光源照明，井口加临时防坠栏，撤出时一并拆走。");
        for (int y = deck + 1; y <= deck + 2; y++) {
            for (int z = -5; z <= 4; z++) {
                b.put(-1, y, z, WALL);
                b.put(16, y, z, WALL);
            }
            b.floor(-1, 16, y, 5, 5, WALL);
        }
        b.begin("向内装发射器", "还没有封顶。从平台内面朝@北，点地面放置。发射器正面小孔朝向你，先不装水。");
        for (int x = 0; x <= 15; x++) if (!rib(creeper, x)) {
            b.put(x, deck + 1, -5, DISPENSER, SOUTH);
            b.put(x, deck + 2, -5, WALL, null, "封住发射器上方。外侧留出空间，之后从外面装水桶。");
        }
        b.check(0, deck + 1, -4, "在水口前留出向上的退路", "后面会留出一整排天窗口。借临时脚手架向上撤离，不要从落井离开。分道后，每条都要能单独退出。");
        if (creeper) {
            b.begin("隔成窄道", "每两列加一道隔墙，避免蜘蛛有连续三格宽的空间。最边上一条只有一格宽。");
            for (int x = 2; x <= 15; x += 3)
                for (int y = deck + 1; y <= deck + 2; y++) b.floor(x, x, y, -5, 2, WALL);
        }
        b.begin("遮光顶板", "使用不透光整块。在发射器前一排留天窗，保证能从上方进出。");
        b.floor(-1, 16, deck + 3, -5, -5, WALL);
        b.floor(-1, 16, deck + 3, -3, 5, WALL);
        if (creeper) {
            b.begin("压低净高", "贴顶板下面，合起后占上半格。沿窄道潜行，从井口往进水端退出。留心防坠。");
            for (int x = 0; x <= 15; x++) if (!rib(true, x))
                for (int z = 2; z >= -3; z--) b.put(x, deck + 2, z, TRAPDOOR);
        }
        b.check(0, deck + 3, -4, "撤施工灯，从天窗撤出", "逐道检查干燥和落口。拆除临时脚手架，人员全部退出。此方案用水冲，无需猫。");
        if (creeper) {
            b.begin("补天窗下的限高板", "从顶上点发射器上方方块靠天窗一侧的上半部，确保活板门平放在上半格。");
            for (int x = 0; x <= 15; x++) if (!rib(true, x)) b.put(x, deck + 2, -4, TRAPDOOR);
        }
        b.begin("封天窗", "确认所有人都已撤出。沿边缘补齐最后一排不透光方块，别留天空光。");
        b.floor(-1, 16, deck + 3, -4, -4, WALL);
        b.begin("顶面防生成", "只铺下半砖，别把两片叠成整块。照亮外围操作区。");
        b.floor(-1, 16, deck + 4, -5, 5, SLAB);
        b.begin("水源控制台", "外侧地面支撑粉和中继器。连接中间的按钮，每次按下给所有发射器一个脉冲。");
        b.floor(0, 15, deck, -7, -6, STONE);
        b.put(7, deck, -8, STONE);
        b.put(7, deck + 1, -8, FLOOR_BUTTON);
        b.floor(0, 15, deck + 1, -7, -7, WIRE);
        for (int x = 0; x <= 15; x++) {
            if (rib(creeper, x)) continue;
            b.begin("冲水口 · 第 " + (x + 1) + " 列", "人在外侧，开口朝向生成面。只装一桶水，别装成投掷器。");
            b.check(x, deck + 1, -5, "在这台内放 1 桶水", "从外侧打开，核对只有一个装水的桶。先别按按钮。");
            b.put(x, deck + 1, -6, REPEATER, SOUTH);
        }
        b.begin("单层试产", "测试按钮通断、干燥复位和实际产物。试通过后再扩层。");
        b.check(7, deck + 1, -8, "按一下放水，等约 8 秒再按", "看每个发射器先变空桶、再收到水。水要流到落口且不灌进落井。缺一列就查中继器或水桶。");
        b.check(7, deck + 1, 0, "离开平台等生成，再回来冲水", "最近点超过 24 格，最远点和落点在 128 格内且处于模拟范围。来回太久怪会消失。可把按钮延到等候点。");
        if (xp) b.check(7, 0, 6, "潜行瞄脚，用剑隔缝收尾", "等怪靠近这侧再出手，检查能否吸到经验。遇到苦力怕先退到掩体，别在缺口处硬扛。");
        b.check(16, 0, 4, xp ? "检查新增经验和掉落" : "先看落点，再核对新增掉落", creeper
                ? "确认实际刷出苦力怕，冲到落点，箱内新增火药。出现其他怪先查漏装活板门、宽空地和外部光源。"
                : "分别记录生成、冲下、收尾和入箱。没产物先查难度、方块光是否为零、天空漏光和附近洞穴。");
    }

    static void spawner(Builder b) {
        b.origin("准星直接指向普通僵尸或骷髅刷怪笼。笼子是原点，始终保留。");
        b.begin("保护原笼", "只适用于普通僵尸、骷髅刷怪笼。提前排查洞穴、岩浆和积水，保留安全退路。");
        b.check(0, 0, 0, "核对笼内模型，先照亮四周", "不适用试炼刷怪笼、洞穴蜘蛛或自定义规则。四周放临时灯，千万别挖笼子。");
        b.put(0, 1, 0, TORCH, null, "潜行点笼子顶放火把，施工期间也要保持周边照明。");
        b.check(0, -7, 4, "另挖带退路的底部通道", "从侧面分层下挖。收尾区在笼子下七格、向@南六格处。严禁垂直挖脚下。");
        collection(b, -4, 4, -7, 3, true);
        for (int y = -5; y <= -4; y++) {
            b.begin("收尾井 · Y " + y, "两排落道清空，井壁无缺口。只在最下层留半格缝。");
            b.rim(-5, 5, y, 2, 5, WALL);
            b.floor(-4, 4, y, 3, 4, AIR);
        }
        b.begin("落点净空", "检查漏斗上方和整条落道。只清空标记处，保留底圈围挡。");
        b.floor(-4, 4, -6, 3, 4, AIR);
        b.begin("生成室底面", "从笼子向下三格。留两排完整落口，底面其余部分用整块铺平。");
        b.rim(-5, 5, -3, -5, 5, WALL);
        b.floor(-4, 4, -3, -4, 2, WALL);
        lip(b, -4, 4, -3);
        b.begin("顶板", "笼子上三格做不透光顶板，挖掘时防砂砾塌落和渗水。");
        b.floor(-5, 5, 3, -5, 5, WALL);
        for (int y = 2; y >= -2; y--) {
            b.begin("生成室 · Y " + y, "封墙后逐行清空，保留中央笼子和顶上火把。施工照明移到标记外。@西边暂留出口。");
            for (int x = -5; x <= 5; x++) {
                b.put(x, y, -5, WALL);
                b.put(x, y, 5, WALL);
            }
            for (int z = -4; z <= 4; z++) {
                if (z != 0 || y < 0 || y > 1) b.put(-5, y, z, WALL);
                b.put(5, y, z, WALL);
                for (int x = -4; x <= 4; x++)
                    if (x != 0 || z != 0 || y < 0 || y > 1) b.put(x, y, z, AIR);
            }
        }
        b.begin("水流与封口", "沿后墙排一整行水源，把怪推向两排落道。能从预留口安全撤出后再撤灯。");
        b.floor(-4, 4, -2, -4, -4, WATER);
        b.check(0, -2, 2, "从四角丢测试物", "确认物品到达下方箱子。清除残余施工灯，留笼顶火把到最后。提前站在@西侧出口。");
        b.add(0, 1, 0, AIR, null, "只移走笼顶火把", "从安全侧伸手移除，鼠标不要长按。保留笼子，马上撤离。");
        b.put(-5, 0, 0, WALL);
        b.put(-5, 1, 0, WALL);
        b.check(0, -7, 6, "在护墙外确认笼子激活", "站位离笼心小于 16 格，实际有怪沿水进入井底。若不刷，查难度、方块光、笼旁滞留。");
        b.check(5, -7, 4, "隔缝收尾，核对经验和掉落", "只打脚部，保持退路，防幼年怪和骷髅。护墙有缺口先封好。确认经验可达且有产物进箱。");
    }
}
