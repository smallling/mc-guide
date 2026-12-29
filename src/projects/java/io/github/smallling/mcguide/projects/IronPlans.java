package io.github.smallling.mcguide.projects;

import static io.github.smallling.mcguide.projects.Blueprint.Face.*;
import static io.github.smallling.mcguide.projects.BuildPlan.Builder;
import static io.github.smallling.mcguide.projects.Tile.*;

/** The origin is three blocks below the central bed foot, level with the collection hoppers. */
final class IronPlans {
    private IronPlans() {}

    static void build(Builder b, boolean panic) {
        b.origin("对准底层地面上表面。中床床尾在正上方三格，箱子在@东偏@南侧。");
        b.begin("先隔离工地", "主世界。远离别的床、村民和铁傀儡，排除周围可生成面。四周预留安全通道。");
        b.check(0, 0, 0, "搭好外围护栏、脚手架和退路", panic
                ? "另备 3 名成年村民、1 只已命名成年僵尸和遮阳运输通道。和平难度会清掉僵尸。"
                : "另备 5 名成年村民。不要引入僵尸。日间交流不保证固定产量。");
        MobPlans.collection(b, -4, 4, 0, 2, false);
        if (panic) controls(b);
        b.begin("处理槽下沿", "用不可燃整块把漏斗上方围实。保证水、熔岩、村民和检修路互不相通。");
        for (int z = -5; z <= 1; z++) for (int x = -4; x <= 4; x++)
            if (!(panic && z == -4 && Math.abs(x) <= 2)) b.put(x, 2, z, WALL);
        outer(b, 2, panic);
        signs(b, 2);
        b.begin("村民区与槽壁", "在床旁留两格净高。@西边预留运输入口，另从@东侧隔着玻璃观察。");
        for (int y = 3; y <= 4; y++) {
            outer(b, y, panic);
            for (int z = -5; z <= 1; z++) for (int x = -4; x <= 4; x++) {
                if (z == -2 && x <= -3) continue;
                if (z == -2 && x >= 3) {
                    b.put(x, y, z, GLASS);
                    continue;
                }
                if (panic && z == -5 && x == 0) continue;
                if (panic && z == -4 && y == 4 && Math.abs(x) <= 2) continue;
                if (Math.abs(x) <= 2 && z >= -3 && z <= 0) continue;
                b.put(x, y, z, WALL);
            }
        }
        b.begin("隔离熔岩", "先围好检修护栏。从上方站在实心边缘逐格倒入。一次只对准指定格，切勿入槽。");
        b.check(0, 3, 2, "先确认 18 块下层告示牌都在", "下层密封、槽壁完整、周围无可燃建材。备好空桶和防火措施，先放一桶查漏，异常立即收回。");
        for (int z = 2; z <= 3; z++) for (int x = -4; x <= 4; x++)
            b.put(x, 3, z, LAVA, null, "从上方点下层告示牌顶面附近，必要时潜行。每格检查是源，别让流动熔岩代替。");
        signs(b, 4);
        b.check(0, 4, 2, "上层隔水完成后再接平台", "确认两排告示牌无缺口、熔岩没有外溢。后续水流不能接触熔岩。");
        if (panic) shutters(b);
        residents(b, panic);
        // A golem is 1.4 blocks wide. Spawn attempts at block centres next to a wall
        // can overlap that wall. Keep all three wall edges wet but unspawnable.
        b.begin("生成平台", "平台共 9×7。贴墙三边用玻璃，中央 7×6 留作生成面。两排告示牌上方留空。");
        for (int z = -5; z <= 1; z++) for (int i = -4; i <= 4; i++) {
            int x = (z & 1) == 0 ? -i : i;
            if (panic && x == 0 && z == -5) {
                b.put(x, 5, z, TINTED, null, "这格在僵尸正上方。用紫水晶碎片和玻璃合成遮光玻璃，不能用染色玻璃替代。");
            } else if (Math.abs(x) == 4 || z == -5) {
                b.put(x, 5, z, GLASS, null, "整块玻璃隔开围墙和生成面，避免铁傀儡贴墙生成。不要用玻璃板。");
            } else b.put(x, 5, z, WALL);
        }
        for (int y = 5; y <= 11; y++) {
            b.begin("平台围墙 · Y " + y, "围住平台和落口，内部保持完全净空。沿外侧搭，脚下使用独立脚手架。");
            outer(b, y, panic);
        }
        b.begin("水流与落口", "从后墙沿整行加水，水源比平台高一格。要把铁傀儡带进两格宽的落口。");
        b.floor(-4, 4, 6, -5, -5, WATER);
        b.check(0, 6, 1, "检查水流经过整个平台", "查逆流、干格、意外生成面和水岩接触。物品能通过不代表铁傀儡能通过。");
        if (panic) {
            b.begin("遮阳与僵尸", "按顺序检查遮挡、命名、隔离。夜间或全程遮阳运送。任何时候都不要让僵尸接触村民。");
            b.check(-6, 1, -2, "关掉拉杆，确认遮挡竖起", "五扇铁活板门都要挡住视线。若仍能互看，先封实，排查地下红石。");
            b.check(0, 3, -5, "从@北侧移入已命名的成年僵尸", "单独隔离在这一格，头顶有遮阳，别放幼年僵尸。确认不会跑出再封掉运输口。");
            b.put(0, 3, -6, WALL);
            b.put(0, 4, -6, WALL);
        }
        int n = panic ? 3 : 5;
        b.begin("村民入住", "从@西边逐人移入。远离其他村庄，确保每个人都能认领并走到自己的床。");
        for (int i = 1; i <= n; i++)
            b.check(i - 1 - n / 2, 3, -2, "移入第 " + i + " 位成年村民", "在共享区放人，撤去船和矿车，别堵床沿。人数要逐个核对。");
        b.put(-3, 3, -2, GLASS, null, "封住运输口下半部分。站在外面，别把自己关在里面。");
        b.put(-3, 4, -2, GLASS, null, "封好上半部分。可隔玻璃手动观察，准星自动记录需要无遮挡的视线。");
        b.begin("跨夜试产", "依次核对入睡、生成、输送和收集。每个结果都需要现场确认。");
        for (int i = 1; i <= n; i++)
            b.check(i - 1 - n / 2, 3, -1, "夜间核对第 " + i + " 张床", "观察这张床上确实有人躺下。村民不一定按运入的顺序认床。");
        if (panic) b.check(-6, 1, -2, "白天开拉杆，短时放开视线", "检查遮挡放平、村民能看见威胁但不受伤。夜间提前关回，确保能正常再睡。");
        else b.check(0, 3, -3, "白天观察五人相互靠近", "确认能自由会面、正常交流。钟只提供集合位置，不会直接生成铁傀儡。");
        b.check(0, 6, 2, "观察第一只铁傀儡通过落口", "若生成在别处，先检查周围平台和屋顶。若滞留，查逆流和落口净宽。");
        b.check(5, 0, 3, "检查出铁箱里的新增铁锭", "确认掉落没有被熔岩烧毁。若只看见处理过程，回查漏斗锁定和箱盖。");
        b.check(0, 3, -1, "下一晚逐人复核睡眠", panic ? "提前关拉杆恢复遮挡，再看三人入睡。白天开回。" : "确认五人能再次入睡，活动区无威胁。");
        b.check(5, 0, 3, "再观察一轮出铁", "保持区块处于模拟范围。确认有新铁傀儡、新增铁锭，附近没有滞留的铁傀儡，再考虑扩建。");
    }

    private static void controls(Builder b) {
        b.begin("地下视线开关", "从@西侧拉杆向里接线，五只中继器并排向@北。关杆时红石火把亮，遮挡竖起。");
        b.floor(-2, 2, 0, -3, -3, WALL);
        b.floor(-6, 2, 0, -2, -2, WALL);
        b.floor(-2, 2, 1, -4, -4, WALL);
        for (int x = -2; x <= 2; x++) b.put(x, 1, -3, REPEATER, NORTH);
        b.floor(-5, 2, 1, -2, -2, WIRE);
        b.put(-6, 1, -2, LEVER);
        b.floor(-2, 2, 2, -4, -4, RED_TORCH);
        b.check(-6, 1, -2, "开关拉杆，五支火把同步反转", "关拉杆，五支火把全亮后再盖地板。留出外部拉杆位置，别碰断线路。");
    }

    private static void shutters(Builder b) {
        b.begin("可控遮挡", "站在村民一侧，朝@北点低墙顶面。只用下半格铁活板门，通电后竖起。低墙一直保留。");
        for (int x = -2; x <= 2; x++) b.put(x, 4, -4, SHUTTER, SOUTH);
        b.check(-6, 1, -2, "开杆放平，关杆竖起", "从两侧观察。放平时眼睛高度畅通，竖起时完全遮挡。试完保持关杆。");
    }

    private static void residents(Builder b, boolean panic) {
        b.begin("床与活动区", "从床尾望向床头。先把两格都腾空，床头会自动生成。留出相通的走道。");
        int radius = panic ? 1 : 2;
        for (int x = -radius; x <= radius; x++) {
            b.put(x, 3, 0, BED, NORTH);
            b.put(x, 3, -1, HEAD, NORTH);
        }
        if (!panic) b.put(0, 3, -3, BELL);
        b.put(-2, 3, -3, TORCH);
        b.put(2, 3, -3, TORCH);
        b.check(-4, 3, -2, "检查运输入口与净空", "暂留@西侧两格高通道。床旁无障碍，确认遮挡和照明后退出。盖好屋顶再接人。");
    }

    private static void outer(Builder b, int y, boolean panic) {
        for (int x = -5; x <= 5; x++) {
            boolean opening = y == 3 || y == 4;
            if (!(opening && panic && x == 0)) b.put(x, y, -6, WALL);
            b.put(x, y, 4, WALL);
        }
        for (int z = -5; z <= 3; z++) {
            boolean gate = (y == 3 || y == 4) && z == -2;
            if (!gate) b.put(-5, y, z, WALL);
            b.put(5, y, z, gate ? GLASS : WALL);
        }
    }

    private static void signs(Builder b, int y) {
        b.begin(y == 2 ? "下层隔岩" : "上层隔水", "从上方潜行点墙的内侧，确保牌贴在墙上，每个位置都不能漏。");
        for (int x = -4; x <= 4; x++) b.put(x, y, 2, SIGN, SOUTH);
        for (int x = 4; x >= -4; x--) b.put(x, y, 3, SIGN, NORTH);
    }
}
