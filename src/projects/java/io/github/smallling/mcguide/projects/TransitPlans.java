package io.github.smallling.mcguide.projects;

import java.util.Map;

import static io.github.smallling.mcguide.projects.Blueprint.Face.*;
import static io.github.smallling.mcguide.projects.Tile.*;

/** A line starts at its first floor block. Stations and junctions expose the same 3 x 3 mouths. */
final class TransitPlans {
    private TransitPlans() {}

    static final Map<String, String> EXTRAS = Map.of(
            "portal_hub", "每端各一套。带打火石、备用黑曜石、抗火药水和封口块。先留好退路，别拆旧门。",
            "rail_line", "另备矿车和施工平台。每段沿线前移 16 格，接缝不重叠，直段可双向行驶。",
            "rail_station", "另备矿车。先接好去路和终点再通车。自动折返用五个四档中继器，旁边按钮可手动发车。",
            "rail_switch", "另备矿车、两个出口路牌和临时挡块。先封住未完工出口，按实测方向标牌。",
            "ice_line", "另备船、精准采集工具和端头挡墙。每段用 48 块蓝冰，接好两端再试航。",
            "ice_junction", "另备船、两个路牌和端头挡墙。先接好支路，进站前停车，下船转向再放船。");

    static void build(BuildPlan.Builder b, String id) {
        switch (id) {
            case "portal_hub" -> portal(b);
            case "rail_line" -> line(b, false);
            case "rail_station" -> station(b);
            case "rail_switch" -> junction(b, false);
            case "ice_line" -> line(b, true);
            case "ice_junction" -> junction(b, true);
            default -> throw new IllegalArgumentException(id);
        }
    }

    private static void survey(BuildPlan.Builder b, String span) {
        b.begin("勘查与防护", "在站稳的地基上铺底，先堵漏，别直接向脚下挖。");
        b.check(0, 0, 0, "检查" + span, "先铺连续支撑，隔绝熔岩与恶魂。两端留退路，封住未接线路，施工时别发车。");
    }

    private static void portal(BuildPlan.Builder b) {
        b.origin("地基上方嵌门底第一块，第二块紧贴它的@东面。");
        survey(b, "两端落脚区");
        b.begin("双侧站台", "门底与地面齐平。只用普通黑曜石，四角用不可燃块。");
        for (int z = -3; z <= 3; z++) for (int x = -3; x <= 4; x++)
            b.put(x, 0, z, z == 0 && (x == 0 || x == 1) ? OBSIDIAN : WALL);
        b.begin("门框与净空", "门洞净宽两格、高三格。别把四角也算进十块黑曜石。");
        for (int y = 1; y <= 3; y++) {
            b.put(-1, y, 0, OBSIDIAN);
            b.put(2, y, 0, OBSIDIAN);
            for (int x = 0; x <= 1; x++) b.put(x, y, 0, AIR);
        }
        b.put(-1, 4, 0, WALL);
        b.put(0, 4, 0, OBSIDIAN);
        b.put(1, 4, 0, OBSIDIAN);
        b.put(2, 4, 0, WALL);
        b.begin("枢纽外壳", "两侧各留三格宽的通道接站厅。矿车和船在门外停靠，走路穿门。");
        for (int y = 1; y <= 4; y++) {
            b.floor(-3, 4, y, -3, -3, WALL);
            b.floor(-3, 4, y, 3, 3, WALL);
            for (int x : new int[]{-3, 4}) for (int z = -2; z <= 2; z++)
                b.put(x, y, z, y < 4 && Math.abs(z) <= 1 ? AIR : WALL);
        }
        for (int z = -3; z <= 3; z++) for (int x = -3; x <= 4; x++)
            b.put(x, 5, z, x == 0 && Math.abs(z) == 2 ? GLOWSTONE : WALL);
        b.begin("点火与回程", "在主世界和下界各复建一端。传送会停止追踪，重新按 B 看另一端。");
        b.check(0, 1, 0, "点燃门洞底边", "确认门前后各有两格落脚地。用打火石点门底顶面，看到完整紫色门面再继续。");
        b.check(0, 1, -1, "记录这端门口", "在门前站稳，打开坐标工具记下这端。核对 X/Z 和实际海拔，换算结果只是候选点。");
        b.check(0, 1, 1, "徒步双向验门", "带齐应急物资，先单人通过，记另一端并原路返回。再反向复测，串门先复核旧门和高度。");
    }

    private static void line(BuildPlan.Builder b, boolean ice) {
        b.origin("地基上方是首排路面中心，下一段原点向@南移 16 格。");
        survey(b, "整段净空");
        b.begin(ice ? "三宽冰面" : "路基与电源", ice
                ? "三列连成整面，边墙下用不可燃块。蓝冰两侧别铺会阻挡船的装饰。"
                : "每八格在中线嵌一块红石块，保持轨面同高。");
        for (int z = 0; z < 16; z++) for (int x = -2; x <= 2; x++)
            b.put(x, 0, z, ice && Math.abs(x) <= 1 ? BLUE_ICE : !ice && x == 0 && z % 8 == 3 ? POWER : WALL);
        b.begin("连续净空", "检查路面上三格，移开挡路的火把、悬挂物和流体。");
        for (int y = 1; y <= 3; y++) b.floor(-1, 1, y, 0, 15, AIR);
        if (!ice) {
            b.begin("直轨与加速", "沿@南铺平，不做斜坡。红石块正上方用动力铁轨，确认它已亮起。");
            for (int z = 0; z < 16; z++) b.put(0, 1, z, z % 8 == 3 ? BOOST : TRACK, SOUTH);
        }
        b.begin("防护隧道", "侧墙用抗爆实心块，灯嵌在顶板内。两端保持畅通，未接通前临时封口。");
        for (int y = 1; y <= 3; y++) for (int x : new int[]{-2, 2}) b.floor(x, x, y, 0, 15, WALL);
        for (int z = 0; z < 16; z++) for (int x = -2; x <= 2; x++)
            b.put(x, 4, z, x == 0 && z % 8 == 3 ? GLOWSTONE : WALL);
        b.begin("拼接验收", "相邻两段路面同高，核对侧墙接缝。");
        b.check(0, 1, 15, "接下一段", "以本段末排中线再向@南一格为新原点。施工前封住更远一端，接通后撤临时挡块。");
        b.check(0, 1, 0, ice ? "居中低速试航" : "两向试车", ice
                ? "正对@南放船，短按前进再松手。蓝冰会长距离滑行，远离断头路，分岔前提前下船收船。"
                : "从起点站发车，不在平轨上原地等启动。两向都试一次，核对每段两条动力铁轨常亮。");
    }

    private static void station(BuildPlan.Builder b) {
        b.origin("上一格是停车轨下的地板。@西侧站台，向@南 8 格接路。");
        survey(b, "折返区");
        b.begin("站台和道床", "按钮在车挡侧面，@东侧留给折返电路。在出站端嵌一块红石块。");
        for (int z = -2; z <= 7; z++) for (int x = -3; x <= 3; x++)
            b.put(x, 0, z, x == 0 && z == 6 ? POWER : WALL);
        b.put(0, 1, -1, WALL, null, "实心车挡必须紧挨停车轨，给静止矿车确定起步方向。");
        b.put(-1, 1, -1, BUTTON, WEST, "贴在车挡@西面，乘车后按它可手动发车。");
        b.begin("制动与检测", "探测铁轨离停车位四格。中间用普通铁轨，别让常亮轨给停车轨供电。");
        for (int z = 0; z <= 7; z++) {
            Tile tile = switch (z) { case 0 -> STOP; case 4 -> DETECTOR; case 6 -> BOOST; default -> TRACK; };
            b.put(0, 1, z, tile, SOUTH);
        }
        b.begin("自动折返线路", "每个中继器放好后右击三次。五个四档共延迟约两秒，两个拐角用红石粉。");
        b.put(1, 1, 4, DELAY, EAST);
        b.put(2, 1, 4, WIRE);
        for (int z = 3; z > 0; z--) b.put(2, 1, z, DELAY, NORTH);
        b.put(2, 1, 0, WIRE);
        b.put(1, 1, 0, DELAY, WEST);
        b.begin("站房与出口", "留出@西侧人行入口和@南侧轨道口。把照明嵌入屋顶，别压住红石粉。");
        for (int y = 1; y <= 3; y++) {
            b.floor(-3, 3, y, -2, -2, WALL);
            b.floor(3, 3, y, -1, 7, WALL);
            for (int z = -1; z <= 7; z++) b.put(-3, y, z, z >= 0 && z <= 1 && y <= 2 ? AIR : WALL);
            for (int x : new int[]{-2, 2}) b.put(x, y, 7, WALL);
            for (int z = 0; z <= 7; z++) if (y >= 2) b.put(0, y, z, AIR);
        }
        for (int z = -2; z <= 7; z++) for (int x = -3; x <= 3; x++)
            b.put(x, 4, z, x == -1 && (z == 1 || z == 6) ? GLOWSTONE : WALL);
        b.begin("接线与试车", "出口外一格接直线或另一座反向站。先布好终点再放车。");
        b.check(0, 1, 0, "按钮发车", "把车放在熄灭的停车轨上，坐稳后按车挡侧面按钮。车应朝@南离开，停车轨随后熄灭。");
        b.check(0, 1, 4, "到站自动再发", "从线路驶入，经过探测轨后先停、再自动发车。若只想手动，拆掉探测轨旁首个中继器并收车再上客。");
    }

    private static void junction(BuildPlan.Builder b, boolean ice) {
        b.origin("上一格为岔心地板。@北进，@西、@东出，三端各长 5 格。");
        survey(b, "三条出口");
        b.begin(ice ? "换向冰面" : "三臂路基", ice ? "三宽通道在中心扩为五格宽。中心仅供停船换向。" : "三臂各嵌一块红石块，岔心附近留普通路基。");
        for (int z = -5; z <= 3; z++) for (int x = -5; x <= 5; x++) {
            boolean lane = Math.abs(z) <= 1 || Math.abs(x) <= 1 && z < 0
                    || Math.abs(x) <= 2 && Math.abs(z) <= 2;
            boolean power = x == 0 && z == -4 || Math.abs(x) == 4 && z == 0;
            b.put(x, 0, z, ice && lane ? BLUE_ICE : !ice && power ? POWER : WALL);
        }
        b.begin("三向净空", "先检查整个站内，避免车船撞到落地装饰。");
        for (int y = 1; y <= 3; y++) b.floor(-4, 4, y, -4, 2, AIR);
        if (!ice) {
            b.begin("先铺三臂", "从三端向中心铺，留岔心最后装。距中心四格的动力铁轨要亮。");
            for (int i = 5; i > 0; i--) {
                Tile tile = i == 4 ? BOOST : TRACK;
                b.put(0, 1, -i, tile, SOUTH);
                b.put(-i, 1, 0, tile, EAST);
                b.put(i, 1, 0, tile, WEST);
            }
            b.begin("道岔控制", "岔心只用普通铁轨，紧邻一侧放落地拉杆。观察弯轨后再标记出口。");
            b.put(0, 1, 0, JUNCTION, NORTH);
            b.put(0, 1, 1, LEVER);
        }
        b.begin("防护与导口", "沿三个开口中心线向外接路。@南侧整面封闭，入口前标明站名。");
        for (int y = 1; y <= 3; y++) {
            b.floor(-5, 5, y, 3, 3, WALL);
            // The three centre cells at rail height already carry the ends of the three arms.
            for (int x = -5; x <= 5; x++) if (ice || y != 1 || x != 0)
                b.put(x, y, -5, Math.abs(x) <= 1 ? AIR : WALL);
            for (int x : new int[]{-5, 5}) for (int z = -4; z <= 2; z++)
                if (ice || y != 1 || z != 0) b.put(x, y, z, Math.abs(z) <= 1 ? AIR : WALL);
        }
        for (int z = -5; z <= 3; z++) for (int x = -5; x <= 5; x++)
            b.put(x, 4, z, Math.abs(x) == 3 && z == -1 ? GLOWSTONE : WALL);
        b.begin("分支验收", "在距中心六格处接下一段，三端路面齐平。");
        b.check(0, 1, 0, ice ? "靠站收船" : "切换两次", ice
                ? "进站前在封闭路段提前下船并收回船，步行到站心。别高速直接转弯或冲进门面。"
                : "对准弯轨读走向。扳动拉杆应分别接通@北至@东、@北至@西，按实际开关位置标牌。");
        for (int dx : new int[]{-5, 5})
            b.check(dx, 1, 0, dx < 0 ? "验收@西支线" : "验收@东支线", ice
                    ? "确认远端封闭。对正支线中心重新放船，低速驶过接缝，检查侧墙。"
                    : "先选路，再从@北驶入。确认到达这条支线，回程前保持同一路向，列车通过时不要扳动。");
    }
}
