package io.github.smallling.mcguide.guide;

import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.guide.Observation.Dimension;
import static io.github.smallling.mcguide.guide.Observation.Focus;
import static io.github.smallling.mcguide.guide.Profile.Mark;
import static io.github.smallling.mcguide.guide.Step.Choice;

/** Opt-in everyday activities. Only the player decides when a building or a farm is finished. */
final class LifeGoals {
    private final Observation s;
    private final Profile p;
    private final Route r;
    private final Goal goal;
    private final Crafting craft;

    LifeGoals(Observation s, Profile p, Route r) {
        this.s = s;
        this.p = p;
        this.r = r;
        goal = p.goal();
        craft = new Crafting(s, p, r, goal.title);
    }

    Step suggest() {
        if (!s.overworld() && goal != Goal.END_CITY && goal != Goal.BUILD && goal != Goal.EXPLORE)
            return step("life.return", "先确认回主世界的路线", "这条生活路线按主世界环境设计。",
                    "安全返回后手册会接着判断。也可先选择当前维度的探索或建设目标。", "你的目标会保留。");
        return switch (goal) {
            case HOME -> home();
            case FARM -> farm();
            case BUILD -> build();
            case TRADE -> trade();
            case EXPLORE -> explore();
            case END_CITY -> endCity();
            default -> throw new IllegalArgumentException("Not a life goal " + goal);
        };
    }

    private Step step(String id, String action, String why, String how, String after) {
        return Step.of(id, goal.title, action, "", why, how, after);
    }

    private Step home() {
        if (p.knows(Mark.BASE)) return Guide.done(goal, "已确认安家地点");
        if (r.phase == 0) return step("home.site", "选一块靠近水和树木的平地", "先留出生活与通行空间。",
                "观察地形和返程路线。有了落脚处就点下一步。已有基地可直接确认。", "先照明，再摆基础设施。")
                .with(Choice.NEXT, Choice.BASE);
        if (r.phase == 1 && !s.has(TORCH)) return craft.make(TORCH).with(Choice.SKIP, Choice.BASE);
        if (r.phase <= 1) return step("home.light", "照亮入口和室内地面", "减少夜间室内出现敌对生物的机会。",
                "在入口和暗角放火把，封住危险的通道。", "摆放工作台和储物箱。").with(Choice.NEXT, Choice.BASE);
        if (r.phase == 2 && !s.has(CRAFTING_TABLE) && !r.table && !p.knows(Mark.TABLE))
            return craft.make(CRAFTING_TABLE).with(Choice.SKIP, Choice.BASE);
        if (r.phase == 2) return step("home.table", "在常用位置放好工作台", "方便在基地直接合成。",
                "预留操作空间。已经放好就继续。", "再准备储物空间。").with(Choice.NEXT, Choice.BASE);
        if (r.phase == 3 && !s.has(CHEST) && s.focus() != Focus.CHEST)
            return craft.make(CHEST).with(Choice.SKIP, Choice.BASE);
        return step("home.confirm", "检查储物、照明和出入口", "只有你能决定基地是否已经够用。",
                "箱子上方要能打开，重要物资分开存放。需要时在安全处安置床。", "确认后可以自由选择种田或建筑。")
                .with(Choice.BASE);
    }

    private Step farm() {
        if (s.focus() == Focus.RIPE_WHEAT) return step("farm.harvest", "收割成熟的小麦，再补种", "准星处的小麦已经成熟。",
                "打掉成熟小麦，捡起掉落物。用种子在原来的耕地上补种。", "三份小麦可以合成面包。").with(Choice.FINISH);
        if (s.focus() == Focus.WHEAT) return step("farm.grow", "让这株小麦继续生长", "准星处的小麦还没成熟。",
                "保留附近水源和足够的光照，不要踩踏耕地。也可以先耕下一格。", "成熟后再收割。").with(Choice.FINISH);
        if (!s.has(WHEAT_SEEDS)) return step("farm.seeds", "打掉短草或高草，收集小麦种子", "随身没有小麦种子。",
                "在草地寻找草丛。种子有概率掉落，也可从现有农田收集。", "带种子到水边准备播种。").with(Choice.FINISH);
        if (s.focus() == Focus.FARMLAND) return step("farm.sow", "拿种子对准这格耕地播种", "这里已是耕地，无需再用锄头。",
                "确认上方留空，手持小麦种子按使用键。", "保持光照，等待成熟。").with(Choice.FINISH);
        if (!s.has(HOE) && !s.has(STONE_HOE)) return craft.make(STONE_HOE);
        if (s.focus() == Focus.DIRT) return step("farm.till", "确认靠近水源后，用锄头耕地", "你带着种子和锄头，准星对着泥土或草方块。",
                "选择同高度水源水平 4 格以内、上方留空的地块。对上表面使用锄头。", "泥土变成耕地就能播种。")
                .with(Choice.FINISH);
        return step("farm.water", "在水边找一块泥土或草方块", "已有种子与锄头。",
                "靠近水源，对准需要耕种的方块。手册只根据眼前地块给建议。", "已有耕地可以直接播种。")
                .with(Choice.FINISH);
    }

    private Step build() {
        return switch (r.phase) {
            case 0 -> step("build.plan", "用方块标出小屋的四个角", "先确认占地，避免搭到一半才发现空间不足。",
                    "可从外框 5×5 的小屋开始。先决定门朝哪边，按地形调整大小。", "沿边填好地基，留出门洞。")
                    .with(Choice.NEXT, Choice.FINISH);
            case 1 -> step("build.walls", "沿地基立墙，留出门窗", "基础轮廓已经确认。",
                    "围墙时预留至少两格高的门洞。选用适合当地环境的材料，靠近火源时避开木材。", "再从安全位置搭屋顶。")
                    .with(Choice.NEXT, Choice.FINISH);
            case 2 -> step("build.roof", "从内侧搭屋顶并保留退路", "封顶前确认屋内净空。",
                    "用临时台阶分段施工，避免在边缘跳跃。封好容易掉落的洞口。", "最后检查照明和出入口。")
                    .with(Choice.NEXT, Choice.FINISH);
            default -> step("build.finish", "检查照明、门和屋顶", "手册不会猜测整栋建筑的完成度。",
                    "从门口走一遍，确认房间没有危险暗角，门能从内外打开。", "确认完成后可继续自由探索。")
                    .with(Choice.FINISH);
        };
    }

    private Step trade() {
        if (p.knows(Mark.TRADED)) return Guide.done(goal, "已有村民交易记录");
        if (s.focus() != Focus.VILLAGER) return step("trade.find", "在地表寻找村庄和成年村民",
                "需要找到实际交易对象才能核对报价。", "留意道路和房屋，记下回家方向。先保障村民安全。", "对准村民再查看职业。")
                .with(Choice.FINISH);
        if (!s.has(EMERALD)) return step("trade.earn", "打开交易界面，找能换绿宝石的物品",
                "手中没有绿宝石，各村民的报价不同。", "查看左侧要求与右侧产物，按实际报价准备物资。幼年、无业或傻子村民不能交易。",
                "交易成功后核对获得的物品。").with(Choice.FINISH);
        return step("trade.offer", "对照实际报价挑选一笔交易", "随身已有绿宝石。",
                "核对价格、数量和剩余次数。缺货时可以等村民回到可用工作站补货。", "确认产物符合需要后再交易。").with(Choice.FINISH);
    }

    private Step explore() {
        if (r.phase == 0) return step("explore.route", "先记下出发点和返程方向",
                "探索中可能跨越不同地形。", "用容易辨认的标记记录路线。准备食物、照明和垫脚方块，跨水域可带船。", "沿同一方向分段探索。")
                .with(Choice.NEXT, Choice.FINISH);
        if (!s.has(FOOD) && !s.peaceful() && s.overworld() && r.phase == 1)
            return step("explore.food", "出发前补好食物", "尚未看到常规食物。",
                    "检查已有储物箱或准备面包。带好补给后再出发。", "用沿路标记分段前行。").with(Choice.SKIP, Choice.FINISH);
        return step("explore.trip", "沿途标记岔路和返程点", "长途探索最容易丢失回程方向。",
                "优先选择安全视野。在主世界可以留意村庄和特殊地貌。耐久或补给不足时先返回。", "随时可以确认结束探索。")
                .with(Choice.FINISH);
    }

    private Step endCity() {
        if (s.has(ELYTRA)) return Guide.done(goal, "已获得鞘翅");
        if (s.dimension() != Dimension.END) return step("city.enter", "确认已有安全的末地入口",
                "末地城位于末地外岛。", "先确认龙战情况，准备食物、方块、末影珍珠和防摔措施。可在目标页切换到通关路线。", "进入末地后寻找折跃门。")
                .with(Choice.FINISH);
        if (!p.knows(Mark.DRAGON) && r.phase == 0) return step("city.safety", "先确认主岛和外岛通路是否安全",
                "没有可靠的龙战完成记录。", "队友可能已完成龙战。确认有安全通路后继续，仍在战斗可先切换目标。", "从主岛折跃门前往外岛。")
                .with(Choice.NEXT, Choice.DRAGON);
        if (r.phase < (p.knows(Mark.DRAGON) ? 1 : 2)) return step("city.gateway", "确认外岛折跃门和安全落点",
                "折跃门常出现在主岛边缘附近。", "先搭好安全平台并标记返程位置。有把握时从近处向折跃门投珍珠，不要朝虚空盲投。", "到达外岛后再开始寻找末地城。")
                .with(Choice.NEXT, Choice.FINISH);
        return step("city.search", "在外岛寻找紫色塔楼和末地船",
                "并非每座末地城都有船。", "跨岛时确认落点，留意潜影贝的漂浮攻击，预备安全下降措施。鞘翅在末地船内。", "标记折跃门，带物资安全返回。")
                .with(Choice.FINISH);
    }
}
