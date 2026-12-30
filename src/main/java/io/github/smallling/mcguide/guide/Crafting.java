package io.github.smallling.mcguide.guide;

import java.util.List;
import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.guide.Observation.Focus;
import static io.github.smallling.mcguide.guide.Step.Choice;

/** Turn a resource deficit into one concrete action. No player inventory is modified. */
final class Crafting {
    private final Observation s;
    private final Profile profile;
    private final Route route;
    private final String title;
    private final java.util.Set<Kind> resolving = java.util.EnumSet.noneOf(Kind.class);

    Crafting(Observation state, Profile profile, Route route, String title) {
        this.s = state;
        this.profile = profile;
        this.route = route;
        this.title = title;
    }

    Step make(Kind output) { return make(output, 1); }

    Step make(Kind output, int additional) {
        // A replacement recipe can indirectly require the very tool used to obtain its inputs.
        if (!resolving.add(output)) return unknown(output);
        try {
            return nextJob(output, additional);
        } finally {
            resolving.remove(output);
        }
    }

    private Step nextJob(Kind output, int additional) {
        boolean table = route.table || s.focus() == Focus.TABLE;
        boolean pastTable = profile.knows(Profile.Mark.TABLE) && !route.makeTable;
        List<Requirements.Job> jobs = new Requirements(s, table || pastTable || s.has(CRAFTING_TABLE))
                .plan(output, additional);
        if (jobs.isEmpty()) return unknown(output);
        var first = jobs.getFirst();
        Kind kind = first.kind();
        if (first.recipe() == null) {
            int missing = jobs.stream().filter(j -> j.kind() == kind).mapToInt(Requirements.Job::amount).sum();
            return gather(kind, missing, output);
        }
        Formula recipe = first.recipe();
        int times = first.amount();
        String station = recipe.table() ? "工作台" : "背包";
        String n = times * recipe.yield() == 1 ? "" : (times * recipe.yield()) + " 个";
        String why = "按当前配方，随身材料够做 " + times + " 次。";
        if (kind == ENDER_EYE || kind == BLAZE_POWDER && route.slots > 0) {
            int target = route.slots > 0 ? route.slots : route.searchEyes;
            int have = s.count(ENDER_EYE);
            why = (route.slots > 0 ? "还空着 " + target + " 格" : "这次准备 " + target + " 颗眼")
                    + "，已有 " + have + " 颗，还差 " + Math.max(0, target - have) + " 颗。";
        }
        String next = output == kind ? purpose(kind) : "接着准备" + output.label + "。";
        if (recipe.table() && !table) {
            if (s.has(CRAFTING_TABLE)) return step("table.place", "放下随身的工作台", "材料已齐",
                    "这份配方放不进背包的 2×2 合成格。", "找一块安全的平地放下工作台，再对准它。", "按图合成" + kind.label + "。")
                    .craft(recipe, times).with(Choice.LOOKUP);
            return step("table.find", "使用已有工作台合成" + kind.label, "材料已齐",
                    "你曾有工作台，当前看不到它。", "对准原来的工作台，或在下方选择再做一个。", next)
                    .craft(recipe, times).with(Choice.LOOKUP, Choice.NEW_TABLE);
        }
        String action = "用" + station + "合成" + (n.isEmpty() ? "" : " " + n) + kind.label;
        if (kind == PLANKS && recipe.needs(1).size() == 1 && recipe.cost(LOG) == 1)
            action = s.dimension() == Observation.Dimension.NETHER
                    ? "把 " + times + " 块菌柄或原木做成木板" : "把 " + times + " 块原木做成木板";
        if (kind == BLAZE_POWDER && recipe.needs(1).size() == 1 && recipe.cost(BLAZE_ROD) == 1)
            action = "把 " + times + " 根烈焰棒分解成烈焰粉";
        return step("craft." + kind.icon, action, "材料已齐", why,
                "按右图摆进" + station + "合成格，取出成品。" + (times > 1 ? "共做 " + times + " 次。" : ""),
                next).craft(recipe, times);
    }

    Step takeIron(int ready) {
        // A furnace may be opened long after the player has made a pickaxe.
        // Only the output slot tells us how many ingots this interaction will collect.
        return step("iron.take", "取出烧好的铁锭", "炉内铁锭 " + ready, "成品格里的铁锭还没有计入背包。",
                "确认是自己的材料后，点击右侧成品格取出铁锭。", "取出后按背包里的材料继续。");
    }

    Step iron(int target) {
        int missing = Math.max(0, target - s.count(IRON_INGOT));
        String counter = count(IRON_INGOT, target);
        var furnace = s.furnace();
        if (furnace != null && furnace.iron() > 0) return takeIron(furnace.iron());
        if (missing == 0) return null;
        if (furnace != null && (!furnace.inputEmpty() && furnace.raw() == 0 || !furnace.outputEmpty()))
            return step("iron.occupied", "先检查炉内已有物品", counter, "这座炉子正在处理别的物品。",
                    "确认物品归属，等它完成或换一座空炉。", "空炉可以接收粗铁。");
        if (furnace != null && furnace.raw() > 0) {
            if (!s.canSmeltIron()) return unknown(IRON_INGOT);
            if (!furnace.burning() && furnace.fuelEmpty()) {
                if (!s.has(FUEL)) {
                    int amount = plankBatch(Math.min(furnace.raw(), missing));
                    if (amount == 0) return fuel();
                    return step("iron.fuel", "下格可放 " + planks(amount) + " 块可燃木板", counter,
                            "炉内有 " + furnace.raw() + " 块粗铁，还没点火。",
                            "有多余木板时可先烧 " + amount + " 块粗铁。诡异木板、绯红木板不能点火。",
                            "也可留着木板做工具，改用煤炭或木炭。");
                }
                return step("iron.fuel", "在下格放入煤炭或木炭", counter,
                        "上格有粗铁，下面缺燃料。", "先放一份燃料，观察火焰和进度。", "等右侧出现铁锭再取出。");
            }
            if (!furnace.burning())
                return step("iron.check", "检查炉子能否继续烧炼", counter,
                        "燃料格有物品但尚未点燃。", "核对燃料、配方与输出格空间。", "看到火焰后等待烧炼。");
            return step("iron.wait", "正在烧炼，等铁锭出炉", furnace.progress() + "%",
                    "正在处理输入格里的粗铁。", "等右边出现成品。关掉界面后需要重新打开才能确认进度。",
                    "取出铁锭后才计入合成材料。");
        }
        if (route.otherSmelt && furnace == null && s.has(RAW_IRON))
            return step("iron.recheck", "先检查炉子是否空闲", counter,
                    "刚才的炉子里有其他物品，关窗后看不到变化。", "打开炉子，确认输入格和成品格可用。也可以换一座空炉。",
                    "确认空闲后再放粗铁。").with(Choice.NEW_FURNACE);
        if (route.checkFurnace && furnace == null)
            return step("iron.recheck", "看看刚才的炉子", counter,
                    "炉内进度在关掉界面后不可见。", "重新打开检查输入、燃料和成品格，或换一座炉子。", "取出成品后继续。")
                    .with(Choice.NEW_FURNACE);
        if (!s.has(RAW_IRON)) {
            if (!s.has(MINE_IRON)) return make(STONE_PICKAXE);
            if (s.focus() == Focus.IRON_ORE && !s.holdingSuitableTool())
                return step("iron.swap", "先换上能采集铁矿的镐", counter, "当前手中工具不适合这块铁矿。",
                        "换石镐、铁镐或更好的适用工具，别用木镐或金镐。", "采集粗铁后烧炼。");
            return step("iron.mine", "采集粗铁，还需 " + missing + " 块", counter,
                    "可用铁锭还差 " + missing + " 块。", "带照明和食物，在山地或矿洞找铁矿，用石镐或更好的适用工具采集。",
                    "粗铁放进熔炉或高炉就能炼成铁锭。");
        }
        if (!s.canSmeltIron()) return unknown(IRON_INGOT);
        if (furnace == null && !route.furnace && s.focus() != Focus.FURNACE && s.focus() != Focus.BLAST_FURNACE) {
            int shortfall = missing - s.count(RAW_IRON);
            if (shortfall > 0) counter = "粗铁还差 " + shortfall + " 块";
            if (s.has(FURNACE) || s.has(BLAST_FURNACE))
                return step("iron.place", "放下熔炉或高炉", counter, "你带着可以烧炼粗铁的炉子。",
                        "在安全处放下炉子并打开，烟熏炉不适合炼铁。", "用燃料烧炼粗铁。");
            if (!route.makeFurnace)
                return step("iron.find", "使用已有炉子，或制作熔炉", counter,
                        "背包有粗铁，还不能确认附近的炉子。", "对准已有熔炉或高炉。没有炉子可选择下方的制作路线。",
                        "有了炉子就能烧炼粗铁。").with(Choice.FURNACE, Choice.NEW_FURNACE);
            return make(FURNACE);
        }
        int amount = Math.min(missing, s.count(RAW_IRON));
        String instruction = "上格放粗铁，检查下格的燃料和火焰。烧好后取右格。";
        if (furnace == null || !furnace.burning() && furnace.fuelEmpty()) {
            if (s.has(FUEL)) {
                amount = Math.min(amount, s.count(FUEL) * 1600 / s.ironFuelTicks());
                instruction = "上格放粗铁，下格放煤炭或木炭。烧好后取右格。";
            } else {
                amount = plankBatch(amount);
                instruction = "上格放粗铁。若有多余木板，下格可放 " + planks(amount)
                        + " 块可燃木板。也可用煤炭或木炭。";
            }
            if (amount == 0) return fuel();
        }
        return step("iron.load", "把 " + amount + " 块粗铁放进熔炉", counter,
                "还差 " + missing + " 块铁锭，手上有 " + s.count(RAW_IRON) + " 块粗铁。",
                instruction, "每块粗铁可烧成一块铁锭。");
    }

    private int plankBatch(int requested) {
        return Math.min(requested, s.count(BURNABLE_PLANKS) * 300 / s.ironFuelTicks());
    }

    private int planks(int amount) {
        return Math.ceilDiv(amount * s.ironFuelTicks(), 300);
    }

    Step fuel() {
        if (route.alternate.equals("fuel"))
            return step("fuel.charcoal", "用普通熔炉烧木炭", "替代路线",
                    "缺少煤炭时也能用原木烧木炭。", "上格放可燃原木，下格用多余木板点火。高炉不能烧木炭。",
                    "木炭可作燃料或制作火把。");
        return step("fuel", "准备煤炭或木炭", "检查煤炭或木炭", "随身的煤炭或木炭不够。",
                "用镐采集煤矿，或在普通熔炉中把可燃原木烧成木炭。已有炉内燃料可直接打开检查。",
                "原版一份煤炭或木炭可烧炼 8 块粗铁。");
    }

    private Step gather(Kind item, int missing, Kind output) {
        int total = s.count(item) + missing;
        String material = item == LOG && s.dimension() == Observation.Dimension.NETHER ? "木料" : item.label;
        String count = material + " " + s.count(item) + "/" + total;
        String why = "准备" + output.label + "还差 " + missing + " 份" + material + "。";
        String next = "继续准备" + output.label + "。";
        return switch (item) {
            case LOG -> {
                Step log = step("wood.log", "先收集 " + missing + " 块原木", count, why,
                        "靠近树干，按住挖掘键，捡起掉落的原木。背包合成格可以直接把原木做成木板。", next);
                yield profile.goal() == Goal.AUTO && !profile.knows(Profile.Mark.IRON_TOOLS)
                        && !profile.knows(Profile.Mark.BASE) ? log.with(Choice.BASE) : log;
            }
            case STONE -> !s.has(MINE_STONE) ? make(WOODEN_PICKAXE) :
                    step("stone.gather", "用镐采集 " + missing + " 块圆石", count, why,
                            "挖裸露的石头，不要向脚下直挖。圆石、深板岩圆石和黑石都能用于常见石制工具。", next);
            case IRON_INGOT -> iron(total);
            case FUEL -> fuel();
            case DIAMOND -> !s.has(MINE_DIAMOND) ? make(IRON_PICKAXE)
                    : step("diamond.gather", "采集钻石，还差 " + missing + " 颗", count, why,
                    "在主世界深层探洞，先照明、检查熔岩，再用铁镐或更好的适用工具采集。", next);
            case OBSIDIAN -> step("obsidian.gather", "补齐 " + missing + " 块黑曜石", count, why,
                    "用钻石镐或下界合金镐开采，先检查下方熔岩。没有合适的镐可寻找现成材料。", next);
            case SUGAR_CANE -> step("cane.gather", "沿水边收集甘蔗", count, why,
                    "在水边找甘蔗，留下最下方一节便于再生。", next);
            case LEATHER -> step("leather.gather", "准备皮革", count, why, "可从牛获得，或用兔子皮合成。", next);
            case FLINT -> step("flint.gather", "挖掘沙砾获取燧石", count, why, "在安全处开挖沙砾，掉落燧石有概率。", next);
            default -> step("gather." + item.icon, "准备" + item.label, count, why,
                    "检查随身材料，或在当前世界的配方书中查找可用来源。", next);
        };
    }

    Step unknown(Kind output) {
        return step("recipe.check." + output.icon, "在配方书里确认" + output.label, "配方待确认",
                "暂时无法核实当前世界的完整配方。", "打开背包或工作台的配方书，查看本世界的材料与摆法。", "取得成品后会重新判断。");
    }

    private static String purpose(Kind kind) {
        return switch (kind) {
            case IRON_PICKAXE -> "铁镐可采集钻石矿石。";
            case SHIELD -> "装备在副手，按使用键格挡正面攻击。";
            case STONE_PICKAXE -> "石镐可以采集铁矿。";
            case FURNACE -> "熔炉可以烧炼粗铁、烹饪及制作木炭。";
            case ENDER_EYE -> "末影之眼能指向要塞，也能填入末地门框。";
            default -> "取得成品后，按背包里的材料继续。";
        };
    }

    private String count(Kind k, int target) { return k.label + " " + s.count(k) + "/" + target; }
    private Step step(String id, String action, String count, String why, String how, String next) {
        return Step.of(id, title, action, count, why, how, next);
    }
}
