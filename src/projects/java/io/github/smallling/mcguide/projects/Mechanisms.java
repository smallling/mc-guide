package io.github.smallling.mcguide.projects;

import static io.github.smallling.mcguide.projects.Blueprint.Face.*;
import static io.github.smallling.mcguide.projects.BuildPlan.Builder;
import static io.github.smallling.mcguide.projects.Tile.*;

/** Compact buildable circuits. The older laboratory diagrams remain a separate debugging aid. */
final class Mechanisms {
    private Mechanisms() {}

    static void build(Builder b, String id) {
        switch (id) {
            case "smelter" -> furnace(b);
            case "lamp" -> lamp(b);
            case "doors" -> doors(b);
            case "repeater" -> repeater(b);
            case "piston" -> piston(b);
            case "clock" -> clock(b);
            case "cane" -> cane(b);
            case "wheat" -> wheat(b);
            case "dropper" -> dropper(b);
            case "sorter" -> sorter(b);
            case "alarm" -> alarm(b);
            case "crafter" -> crafter(b);
            default -> throw new IllegalArgumentException("No build instructions for " + id);
        }
    }

    private static void furnace(Builder b) {
        b.origin("对准成品箱，或它下方地面的上表面。");
        b.begin("输出与炉体", "从下向上搭，潜行点击容器。");
        var plan = Blueprint.load();
        for (var piece : plan.steps()) {
            if (piece.key().equals("fuel")) b.begin("燃料与原料", "燃料接侧面，原料从顶部进。");
            var at = piece.offset(0);
            var tile = switch (piece.block()) {
                case "minecraft:hopper" -> HOPPER;
                case "minecraft:chest" -> CHEST;
                default -> FURNACE;
            };
            b.add(at.x(), at.y(), at.z(), tile, piece.face(0), "放" + piece.name(),
                    piece.label() + (tile == CHEST ? "。" : "。潜行放置，避免打开容器。"));
        }
        b.begin("试烧", "所有漏斗解除红石锁定。");
        b.check(1, 3, 0, "侧箱放 1 份煤", "看燃料是否进入熔炉下方的燃料槽。");
        b.check(0, 4, 0, "顶箱放 1 块粗铁", "检查原料进入上槽，火焰亮起。");
        b.check(0, 0, 0, "核对成品箱的铁锭", "等一炉烧完。确认箱内多了 1 块铁锭。");
    }

    private static void lamp(Builder b) {
        b.begin("灯与光照", "选露天位置。可在侧面临时装拉杆试亮，之后拆除。");
        b.put(0, 0, 0, LIGHT);
        b.put(0, 1, 0, DAY, null, "贴在灯顶。右键切换为蓝色的反转模式，别在上面盖屋顶。");
        b.check(0, 0, 0, "核对夜亮昼灭", "晴天检查正午与午夜。上方挡光也会改变探测器读数。");
    }

    private static void doors(Builder b) {
        b.begin("门廊地基", "门在正中，两侧各留三格给触发线路。");
        b.floor(0, 1, 0, -3, 3, STONE);
        b.begin("双扇铁门", "站在@北侧朝@南。轴在两边，打开后中间是两格通道。");
        b.put(0, 1, 0, DOOR_RIGHT, SOUTH, "朝@南放在@西格，靠@西边点击，让轴在外侧。");
        b.put(0, 2, 0, DOOR_TOP, SOUTH);
        b.put(1, 1, 0, DOOR_LEFT, SOUTH, "朝@南放在@东格，靠@东边点击，轴与另一扇相反。");
        b.put(1, 2, 0, DOOR_TOP, SOUTH);
        for (int sign : new int[]{-1, 1}) {
            b.begin(sign < 0 ? "入口触发" : "出口触发", "两格粉横向相连，各接一个向门输出的中继器。先保持默认一档。");
            for (int x = 0; x <= 1; x++) b.put(x, 1, sign, REPEATER, sign < 0 ? SOUTH : NORTH);
            for (int x = 0; x <= 1; x++) b.put(x, 1, sign * 2, WIRE);
            for (int x = 0; x <= 1; x++) b.put(x, 1, sign * 3, PLATE);
        }
        b.check(0, 1, 0, "两边各走一遍", "分别踩每一块板，两扇门应一起打开，移开后复位。怪也能踩压板，别依赖它防怪。");
    }

    private static void repeater(Builder b) {
        b.begin("直线地基", "留一条 20 格长的直线，先铺平支撑面。");
        b.floor(0, 19, 0, 0, 0, STONE);
        b.begin("测试信号衰减", "先铺满 18 格线。红石源最多把一段红石粉点亮 15 格。");
        b.put(0, 1, 0, LEVER);
        b.floor(1, 18, 1, 0, 0, WIRE);
        b.put(19, 1, 0, LIGHT);
        b.check(19, 1, 0, "拉下拉杆，检查末端仍暗", "看最后几格的信号强度。确认后断电，准备替换第 14 格线。");
        b.begin("插入中继器", "输出端朝末端灯，先用一档。较长的线路可分段重复。");
        b.add(14, 1, 0, AIR, null, "移除这格红石粉", "仅移除标记处的粉，保留下方支撑块。");
        b.put(14, 1, 0, REPEATER, EAST);
        b.check(19, 1, 0, "再拉一次，灯应亮起", "确认开关能控制灯，再试调延迟，最后调回一档。");
    }

    private static void piston(Builder b) {
        b.origin("对准基坑底面。通道地板比原点高 2 格，拉杆在@南面。");
        b.begin("下层地基", "先挖好浅坑。中间门洞对准横向第 4、5 格。");
        b.floor(0, 7, 0, 0, 2, STONE);
        b.floor(0, 7, 1, 0, 1, STONE);
        b.put(0, 1, 2, STONE);
        b.put(7, 1, 2, STONE);
        b.begin("埋线与抬升", "两端的线各爬高一格。台阶内侧上方留空，避免切断红石粉。");
        b.floor(1, 6, 1, 2, 2, WIRE);
        for (int x : new int[]{0, 7}) {
            b.put(x, 2, 2, WIRE);
            b.put(x, 2, 1, REPEATER, NORTH);
        }
        b.begin("门槛与开关", "两端实心块承接中继器输出。中间拉杆透过支撑块给地下红石粉供电。");
        b.floor(0, 7, 2, 0, 0, STONE);
        b.floor(1, 6, 2, 1, 1, STONE);
        b.floor(2, 5, 2, 2, 2, STONE);
        b.put(3, 3, 2, LEVER);
        b.check(3, 3, 2, "拉杆打开，核对两端都亮", "确认两只中继器同步亮起。保持通电，让稍后放的火把熄灭。");
        b.begin("两组门扇", "把两列黏性活塞朝向中间，贴上可移动实心门板。门洞中间不要放方块。");
        for (int y = 3; y <= 4; y++) {
            b.put(1, y, 0, STICKY, EAST);
            b.put(6, y, 0, STICKY, WEST);
            b.put(2, y, 0, STONE);
            b.put(5, y, 0, STONE);
        }
        b.begin("反相与遮挡", "火把放在中继器供电的方块顶面。上方实心块给上排活塞供电。");
        for (int x : new int[]{0, 7}) {
            b.put(x, 3, 0, RED_TORCH);
            b.put(x, 4, 0, STONE);
        }
        for (int y = 3; y <= 4; y++) for (int x : new int[]{1, 2, 5, 6})
            b.put(x, y, 1, STONE, null, "在门板两侧做遮挡，别封住中间 2×2 通道。");
        b.check(3, 3, 2, "关拉杆合门，再打开", "断电时两侧火把亮，四块门板补齐门洞。通电时应全部拉回。检修口留在背面。");
    }

    private static void clock(Builder b) {
        b.begin("支撑与漏斗", "先借临时方块摆第一只，再拆掉临时方块。两只漏斗的尖嘴要互相对准。");
        b.floor(0, 5, 0, -1, 0, STONE);
        b.add(3, 1, 0, STONE, null, "临时垫一个实心块", "下一步潜行点这个垫块的@西面。");
        b.put(2, 1, 0, HOPPER, EAST);
        b.add(3, 1, 0, AIR, null, "拆掉临时垫块", "保留旁边的漏斗，别拆底座。");
        b.put(3, 1, 0, HOPPER, WEST, "潜行点第一只漏斗的@东面。");
        b.begin("双向读数", "比较器的双火把端靠漏斗，输出端顶住实心块。粉要保持十字形。");
        b.put(1, 1, 0, COMPARE, WEST);
        b.put(4, 1, 0, COMPARE, EAST);
        for (int x : new int[]{0, 5}) {
            b.put(x, 1, 0, STONE);
            b.put(x, 2, 0, WIRE, null, "单独一格红石粉保持十字形。若成了点状，空手右键切回。");
        }
        b.begin("活塞与停机", "两只黏性活塞朝内。中间只放一块红石块，另一格留给它移动。");
        b.put(1, 2, 0, STICKY, EAST, "站在@东边漏斗的@北侧一格，朝@西。潜行点@西边比较器顶面靠@北的边缘。");
        b.put(4, 2, 0, STICKY, WEST, "站在@西边漏斗的@北侧一格，朝@东。潜行点@东边比较器顶面靠@北的边缘。");
        b.put(2, 2, 0, AIR);
        b.put(3, 2, 0, POWER);
        b.put(2, 1, -1, LEVER, null, "装在地面，贴近第一只漏斗，保持关闭。");
        b.put(3, 1, -1, LEVER, null, "贴近第二只漏斗。两只都通电才能保证完全停机。");
        b.check(2, 1, 0, "第一只漏斗放 4 块圆石", "分别看两边读数，红石块应来回换位。增加物品可拉长周期。");
        b.check(2, 1, -1, "双锁停机，再同时解除", "依次打开两个拉杆，等物品数稳定。依次关掉，观察红石块至少往返两次。");
    }

    private static void cane(Builder b) {
        b.begin("根部回收", "漏斗矿车从泥土上方吸取掉落物。另备 1 辆漏斗矿车，别给下方漏斗通电。");
        b.put(3, 0, 0, CHEST);
        b.put(2, 0, 0, HOPPER, EAST);
        for (int z : new int[]{-1, 1}) {
            b.put(2, 0, z, STONE);
            b.put(2, 1, z, STONE);
        }
        b.put(2, 1, 0, RAIL, null, "潜行点漏斗上面放一段直轨，轨道两端用方块限位。");
        b.put(1, 1, 0, STONE);
        b.put(3, 1, 0, GLASS, null, "箱盖上用玻璃，避免堵住开箱。");
        b.check(2, 1, 0, "在轨道上放 1 辆漏斗矿车", "矿车要停在漏斗正上方。投入一件物品，等下方箱子收到再封顶。");
        b.begin("水与根", "水源要和泥土同高且相邻。封住三边后再倒水。");
        b.put(2, 2, 0, DIRT);
        b.put(3, 2, -1, GLASS);
        b.put(3, 2, 1, GLASS);
        b.put(4, 2, 0, GLASS);
        b.put(3, 2, 0, WATER);
        b.put(2, 3, 0, CANE);
        b.begin("上切下留", "活塞对准第二节，观察面盯第三节。侦测器背面红点靠线。");
        b.floor(0, 1, 2, 0, 0, STONE);
        b.floor(0, 1, 3, 0, 0, STONE);
        b.put(0, 4, 0, STONE);
        b.put(1, 4, 0, PISTON, EAST);
        b.put(1, 5, 0, OBSERVER, EAST);
        b.put(0, 5, 0, WIRE, null, "铺在实心块顶，紧贴侦测器红点。");
        b.begin("挡料玻璃", "三面封到第三节，顶上留出手动测试的入口。");
        for (int y = 3; y <= 5; y++) {
            b.put(2, y, -1, GLASS);
            b.put(3, y, 0, GLASS);
            b.put(2, y, 1, GLASS);
        }
        b.check(2, 5, 0, "从顶部补到第三节", "另备 2 根甘蔗，逐节向上补种，或等自然生长。活塞应瞬间伸缩，根部还在。");
        b.check(3, 0, 0, "核对甘蔗进入底箱", "等矿车和漏斗传完。若漏料，查矿车是否歪出根部、正面玻璃是否齐全。");
    }

    private static void wheat(Builder b) {
        b.begin("田埂与灌溉", "短田前端放水，后端收集。先装独立灌溉水，保证四块田都能变深。");
        b.floor(0, 7, 0, -2, 1, STONE);
        b.floor(0, 6, 1, -1, -1, STONE);
        b.floor(0, 6, 1, 1, 1, STONE);
        b.floor(0, 1, 1, 0, 0, STONE);
        b.floor(2, 5, 1, 0, 0, DIRT);
        b.put(3, 1, -2, STONE);
        b.add(3, 1, -1, AIR, null, "挖掉这格田埂", "只挖紧靠泥土的这一格，侧面三格要有围挡。");
        b.put(3, 1, -1, WATER);
        b.begin("收集与水口", "发射器前第一格留空，用来放水和收水。围住两侧和末端。");
        b.put(7, 1, 0, CHEST);
        b.put(6, 1, 0, HOPPER, EAST);
        for (int side : new int[]{-1, 1}) b.floor(1, 6, 2, side, side, GLASS);
        b.put(7, 2, 0, GLASS);
        b.put(0, 2, 0, DISPENSER, EAST);
        b.put(0, 2, -1, BUTTON, NORTH);
        b.check(0, 2, 0, "发射器只放 1 桶水", "按一下，看水流经过整条田到漏斗。再按一次，确认水退干净。");
        b.begin("耕地与播种", "备好锄头和四粒种子，每块地锄好就种。避免在耕地上跳跃。");
        for (int x = 2; x <= 5; x++) {
            b.put(x, 1, 0, FARMLAND);
            b.put(x, 2, 0, WHEAT);
        }
        b.check(0, 2, -1, "等四株变黄后再按一次", "冲走成熟小麦和种子，等水到达尽头、掉落物入漏斗。再按一次收水。");
        b.check(7, 1, 0, "核对收成并补种", "确认箱内有小麦和种子。漏收先看尽头围挡、漏斗嘴和田面高度。每轮仍需手动补种。");
    }

    private static void dropper(Builder b) {
        b.begin("出口与手动试投", "投掷器口朝箱子，别拿成发射器。先给一次按钮脉冲。");
        b.floor(-3, 1, 0, 0, 4, STONE);
        b.put(0, 1, 0, DROPPER, EAST, "先站在@东边两三格外，朝@西点地面。小孔朝向你，别让出料口向上。");
        b.put(1, 1, 0, CHEST, null, "把箱子贴到投掷器的小孔前，确认上方可以开盖。");
        b.put(0, 1, -1, BUTTON, NORTH);
        b.check(0, 1, 0, "放 1 件圆石，按一次按钮", "先确认圆石进入接收箱，清空箱子。之后无需再按按钮。");
        dropperFeedback(b, 0, 1, 0, -1);
        b.check(0, 1, 0, "投入 3 件圆石，别按按钮", "看减法比较器和回送中继器交替亮灭。只投一次就停，先查减法模式、侧线和回路长度。");
        b.check(1, 1, 0, "确认收到 3 件且自动停机", "清空投掷器后，回路应完全熄灭。满箱会堵塞，先留出空间。");
    }

    /** Read a dropper and pulse until empty. Mirror the return wire for a pair of independent feeders. */
    static void dropperFeedback(Builder b, int x, int y, int z, int side) {
        b.begin("读数与反馈", "第一个比较器读取库存。中继器把弱信号放大，第二个比较器必须切减法。");
        b.put(x, y, z + 1, COMPARE, SOUTH);
        b.put(x, y, z + 2, REPEATER, SOUTH);
        b.put(x, y, z + 3, SUBTRACT, SOUTH, "右键让前端小火把亮起。输出绕回侧面，形成高低交替。");
        b.put(x, y, z + 4, WIRE);
        b.put(x + side, y, z + 4, WIRE);
        b.put(x + side, y, z + 3, WIRE);
        b.begin("脉冲回送", "线路多走几格，弱脉冲衰减为零。最后一个中继器对准投掷器。");
        b.put(x + 2 * side, y, z + 4, WIRE);
        for (int i = 4; i >= 0; i--) b.put(x + 3 * side, y, z + i, WIRE);
        b.put(x + 2 * side, y, z, WIRE);
        b.put(x + side, y, z, REPEATER, side < 0 ? EAST : WEST);
    }

    private static void sorter(Builder b) {
        b.origin("对准底部转运漏斗下方地面。成品箱在@南侧，留空间打开。");
        b.begin("转运与锁", "先搭下层，锁只对准中间漏斗。底部转运漏斗要能把物品推入成品箱。");
        b.put(0, 0, 1, CHEST);
        b.put(0, 0, 0, HOPPER, SOUTH);
        b.put(0, 1, 0, HOPPER, DOWN);
        b.floor(0, 4, 1, 2, 2, STONE);
        b.put(0, 1, 1, FIRE, NORTH, "贴在实心支撑块的@北面，火把紧挨中间漏斗。");
        b.begin("强度三解锁", "过滤漏斗嘴朝比较器，不要朝下。比较器后面恰好三格粉，再进中继器。");
        b.floor(1, 4, 1, 0, 0, STONE);
        b.put(4, 1, 1, STONE);
        b.add(1, 2, 0, STONE, null, "放临时支点", "下一步潜行点它的@西面来装过滤漏斗。");
        b.put(0, 2, 0, HOPPER, EAST);
        b.add(1, 2, 0, AIR, null, "移除临时支点", "保留过滤漏斗。嘴朝向即将放置的比较器。");
        b.put(1, 2, 0, COMPARE, EAST);
        b.floor(2, 4, 2, 0, 0, WIRE);
        b.put(4, 2, 1, REPEATER, SOUTH);
        for (int x = 4; x >= 0; x--) b.put(x, 2, 2, WIRE);
        b.begin("过滤与旁路", "只用可堆叠 64 个的物品。填充物改名后不能再混进输入流。");
        b.check(0, 2, 0, "先放 4 个改名填充物", "打开过滤漏斗，在第 2 到 5 槽各放 1 个改名木棍。第 1 槽先空着。");
        b.check(0, 2, 0, "第 1 槽放 41 个铁锭", "静止时比较器强度为 2，火把亮。再加 1 锭短暂升到 3，等它回到 41。");
        b.put(0, 3, 1, CHEST, null, "旁路箱要能开盖，箱子上方留空。");
        b.put(0, 3, 0, HOPPER, SOUTH);
        b.check(0, 3, 0, "上层分别试铁锭和圆石", "核对铁锭进入下箱，圆石去上层旁路箱。若抢先流走，改用间隔送料并逐件复测。");
        b.check(0, 0, 1, "核对库存与堵塞保护", "确认过滤层仍是 41 加 4。先用少量测试物模拟满箱，疏通后再接主仓。");
    }

    private static void alarm(Builder b) {
        b.begin("主读数", "第一个比较器从箱子读取 0 到 15。第二个保持比较模式。");
        b.floor(0, 3, 0, -2, 0, STONE);
        b.put(0, 1, 0, CHEST);
        b.put(1, 1, 0, COMPARE, EAST);
        b.put(2, 1, 0, COMPARE, EAST);
        b.put(3, 1, 0, LIGHT);
        b.begin("满箱基准", "红石块通过一格粉从侧面给第二只比较器 15 强度的基准。");
        b.put(2, 1, -2, POWER);
        b.put(2, 1, -1, WIRE);
        b.check(0, 1, 0, "核对空箱和半箱都不亮", "可用不可堆叠工具逐格填充。不要把相邻普通箱并成大箱。");
        b.check(3, 1, 0, "装满每格，取走一件", "真正满箱才应亮灯。拿走一件稍等，灯应熄灭。常亮先查第二只比较器有没有误切减法。");
    }

    private static void crafter(Builder b) {
        b.begin("手动压块", "先测试空白九宫格，禁止禁用任何一格。出料面贴箱子，格子朝上。");
        b.floor(-1, 2, 0, 0, 10, STONE);
        b.put(1, 1, 0, CRAFTER, EAST, "先站在@东边两三格外，朝@西点地面。出料面朝向你，九宫格在顶面。");
        b.put(2, 1, 0, CHEST, null, "在合成器出料面前放箱子。先从外侧开盖，确认有空间收料。");
        b.put(1, 1, -1, BUTTON, NORTH);
        b.check(1, 1, 0, "九格各放 1 锭，只按一次", "取出接收箱里的 1 个铁块，确认合成器清空。测试后按钮不要再按。");
        b.begin("满九触发", "比较器读已占用格和禁用格之和。铺足九格线，第九格仅在读数达 9 时有电。");
        b.put(1, 1, 1, COMPARE, SOUTH);
        for (int z = 2; z <= 10; z++) b.put(1, 1, z, WIRE);
        b.put(0, 1, 10, REPEATER, WEST);
        b.begin("独立回路", "平行返回线和读数线之间空一列。最后一只中继器只向合成器输出。");
        for (int z = 10; z >= 0; z--) b.put(-1, 1, z, WIRE);
        b.put(0, 1, 0, REPEATER, EAST);
        b.put(1, 2, 0, HOPPER, DOWN, "潜行点合成器上方。只进铁锭，别混入其他配方。");
        b.put(1, 3, 0, CHEST);
        b.check(1, 3, 0, "先投 8 锭，等全部进格", "确认末端粉没有亮。若提前启动，查禁用格和混料。");
        b.check(2, 1, 0, "再投 1 锭，核对铁块", "应自动产出 1 个铁块，线路随即熄灭。可再慢投 9 锭复测，避免满格堆料后信号不复位。");
    }
}
