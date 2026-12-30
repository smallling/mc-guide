package io.github.smallling.mcguide.guide;

import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.guide.Observation.Dimension;
import static io.github.smallling.mcguide.guide.Observation.Focus;
import static io.github.smallling.mcguide.guide.Profile.Mark;
import static io.github.smallling.mcguide.guide.Step.Choice;

/** Stateless routing. Returning null means the best advice is silence. */
public final class Guide {
    private Guide() {}

    public static Step suggest(Observation s, Profile p, Route route) {
        return suggestFor(s, p, route, p.goal());
    }

    /** Recovery can be chosen at the death site, after crossing back through the portal. */
    static Step refit(Observation s, Profile p, Route route) {
        Step step = suggestFor(s, p, route, Goal.MINING);
        if (s.dimension() != Dimension.NETHER && s.dimension() != Dimension.END) return step;
        // Preserve actionable recipes, synchronized furnace contents and visible ores.
        if (step.id().equals("iron.mine") && s.focus() == Focus.IRON_ORE) return step;
        boolean fuel = step.id().equals("fuel") || step.id().equals("fuel.charcoal");
        if (!fuel && !step.id().equals("wood.log") && !step.id().equals("stone.gather")
                && !step.id().equals("iron.mine")) return step;
        if (s.dimension() == Dimension.END)
            return Step.of("recover.end", "末地补给", "先找掩体，检查随身和暂存物资", "",
                    "末地没有普通树林和铁矿脉。", "避开龙息和虚空，别直视末影人。检查能安全到达的补给箱，或向队友求助。",
                    "返回传送门激活后才能从那里回家。不要在末地使用床。");
        if (step.id().equals("wood.log"))
            return Step.of("recover.stems", "下界补给", "用绯红菌柄或诡异菌柄做木板", step.count(),
                    step.why(), "先在安全处查看暂存箱。附近有巨型菌时，可采集菌柄做木板和工具。下界木板不能当燃料。",
                    "附近没有材料时，沿标记回传送门补给。");
        if (step.id().equals("stone.gather"))
            return Step.of("recover.blackstone", "下界补给", "用木镐或更好的镐采集黑石", step.count(),
                    step.why(), "黑石可做石镐。开挖前先看脚下和侧面的熔岩，玄武岩不能代替黑石。",
                    "缺铁时沿标记回主世界补给。");
        return Step.of("recover.return", "下界补给", "检查暂存箱，缺料就沿标记返程", step.count(),
                fuel ? "下界木板不能当燃料，菌柄也不能烧成木炭。" : "下界通常找不到铁矿脉。",
                "先检查带来的补给，核对每个岔路。过桥前清怪、补护栏，不要向下跳。",
                "回到主世界后继续按背包里的材料补给。");
    }

    static Step suggestFor(Observation s, Profile p, Route route, Goal goal) {
        if (goal == Goal.FREE) return null;
        if (goal == Goal.AUTO) {
            if (p.knows(Mark.DRAGON))
                return route.dragonAttempt && s.dimension() == Dimension.END
                        ? new Adventure(s, p, route, Goal.DRAGON).suggest() : null;
            if (s.overworld() && s.naturalDay() && s.time() >= 11000 && s.time() <= 13000
                    && !s.peaceful() && s.outside() && route.nightCooldown == 0 && !route.settled && !p.knows(Mark.BASE)
                    && !p.knows(Mark.NETHER) && s.focus() != Focus.BED) return night(s);
            if (s.food() <= 6 && !s.peaceful()) return food(s, p, route, true);
            if (s.focus() == Focus.DIAMOND_ORE && !s.holdingSuitableTool()) return diamondWarning(s);
            if (s.furnace() != null && s.furnace().iron() > 0)
                return new Crafting(s, p, route, "收取铁锭").takeIron(s.furnace().iron());
            goal = automatic(s, p, route);
            if (goal == null) return null;
            if (goal == Goal.MINING && route.alternate.equals("mining")) goal = Goal.SHIELD;
            else if (goal == Goal.SHIELD && route.alternate.equals("shield")) goal = Goal.MINING;
        }
        var craft = new Crafting(s, p, route, goal == Goal.MINING ? "准备下矿" : goal.title);
        return switch (goal) {
            case MINING -> {
                if (s.has(MINE_DIAMOND)) yield done(goal, "已有适合采集钻石的镐");
                if (!s.recipes().containsKey(IRON_PICKAXE)) yield craft.unknown(IRON_PICKAXE);
                int iron = pickCost(s);
                if (s.count(IRON_INGOT) >= iron) yield craft.make(IRON_PICKAXE);
                if (s.has(RAW_IRON) || s.furnace() != null || route.checkFurnace || s.has(MINE_IRON))
                    yield craft.iron(iron);
                Formula stone = s.recipes().get(STONE_PICKAXE);
                if (stone == null) yield craft.unknown(STONE_PICKAXE);
                if (!s.has(MINE_STONE) && s.count(STONE) < stone.cost(STONE)) yield craft.make(WOODEN_PICKAXE);
                yield craft.make(STONE_PICKAXE);
            }
            case SHIELD -> {
                if (s.has(Kind.SHIELD)) yield done(goal, "盾牌已就绪");
                Formula shield = s.recipes().get(Kind.SHIELD);
                if (shield == null) yield craft.unknown(Kind.SHIELD);
                if (s.count(IRON_INGOT) < shield.cost(IRON_INGOT)
                        && (s.has(RAW_IRON) || s.furnace() != null || route.checkFurnace))
                    yield craft.iron(shield.cost(IRON_INGOT));
                yield craft.make(Kind.SHIELD);
            }
            case SHELTER -> p.knows(Mark.BASE) || route.settled ? done(goal, "落脚处已确认") : night(s);
            case FOOD -> food(s, p, route, false);
            case GEAR, DIAMOND, ENCHANT, NETHER, BLAZE, STRONGHOLD, DRAGON ->
                    new Adventure(s, p, route, goal).suggest();
            case HOME, FARM, BUILD, TRADE, EXPLORE, END_CITY -> new LifeGoals(s, p, route).suggest();
            case AUTO, FREE -> null;
        };
    }

    private static int pickCost(Observation s) {
        Formula recipe = s.recipes().get(IRON_PICKAXE);
        return recipe == null ? 0 : recipe.cost(IRON_INGOT);
    }

    private static Goal automatic(Observation s, Profile p, Route route) {
        if (s.dimension() == Dimension.END || s.dimension() == Dimension.NETHER) return Goal.DRAGON;
        if (!s.overworld()) return null;
        if (s.has(ENDER_EYE) || s.has(BLAZE_POWDER) || s.has(BLAZE_ROD)
                || p.knows(Mark.STRONGHOLD) || p.knows(Mark.PORTAL_LIT) || p.knows(Mark.END)
                || p.knows(Mark.NETHER) || route.stronghold || route.portal || route.frame || route.building
                || route.checkObsidian || route.checkEyes || route.followingEye
                || s.focus() == Focus.PORTAL || s.count(OBSIDIAN) >= 10) return Goal.DRAGON;
        if (s.has(MINE_DIAMOND) || p.knows(Mark.IRON_TOOLS)) {
            if (!s.has(Kind.SHIELD) && !p.knows(Mark.SHIELD) && !p.knows(Mark.NETHER)
                    && (s.has(MINE_DIAMOND) || s.has(IRON_INGOT))) return Goal.SHIELD;
            return s.has(MINE_DIAMOND) || s.has(Kind.SHIELD) ? Goal.NETHER : null;
        }
        if (p.knows(Mark.NETHER) || p.knows(Mark.END) || p.knows(Mark.BASE)
                || (p.knows(Mark.STONE_TOOLS) && !s.has(MINE_IRON) && !s.has(RAW_IRON)
                && s.count(IRON_INGOT) < pickCost(s))) return null;
        Formula shield = s.recipes().get(Kind.SHIELD);
        if (!s.has(Kind.SHIELD) && shield != null && s.count(IRON_INGOT) > 0
                && s.count(IRON_INGOT) < pickCost(s) && !s.has(RAW_IRON)
                && shield.needs(1).entrySet().stream().allMatch(e -> s.count(e.getKey()) >= e.getValue())
                && s.furnace() == null && !p.knows(Mark.SHIELD))
            return Goal.SHIELD;
        return Goal.MINING;
    }

    static Step done(Goal goal, String message) {
        return Step.of("done." + goal.name(), goal.title, message, "完成",
                "当前目标已经满足。", "可继续自由游玩，或主动选择下一个目标。", "选择自动建议可继续规划。")
                .as(Step.Tone.DONE);
    }

    static Step diamondWarning(Observation s) {
        return Step.of("diamond.tool", "采集钻石",
                s.has(MINE_DIAMOND) ? "换上铁镐或更好的适用工具" : "先保留这块钻石矿石", "检查工具",
                "当前手中的工具不能正确采集这块矿石。",
                "使用铁镐、钻石镐或下界合金镐。先查看脚下和四周是否有熔岩。", "换好工具后再开采。");
    }

    private static Step night(Observation s) {
        if (!s.overworld()) return Step.of("night.dimension", "安全落脚", "找有遮蔽的安全位置", "注意维度",
                "这里不适用主世界的过夜办法。", "封好危险入口，留出安全退路。不要在下界或末地使用床。", "确认位置安全再继续。")
                .with(Choice.SAFE_NIGHT);
        boolean bed = s.has(BED) || s.focus() == Focus.BED;
        return Step.of("night.shelter", "准备过夜", bed ? "在安全处安置床，入夜后休息" : "天黑前先找安全落脚处",
                bed ? "已有床" : "准备照明", "主世界夜间可能出现敌对生物。",
                bed ? "确认附近没有怪物，给床边留出安全空间。只有允许睡眠时再使用。"
                    : "利用地形搭临时庇护所，封好入口并照亮内部。没有煤炭可用普通熔炉烧木炭。",
                "确认今晚已安顿就能回到原路线。").with(Choice.SAFE_NIGHT, Choice.BASE);
    }

    static Step lowHealth(Observation s, Step step, boolean critical) {
        return switch (step == null ? "" : step.id()) {
            case "nether.blaze", "nether.pearls", "eyes.pearls", "dragon.crystal", "dragon.fight" -> {
                Step advice = s.food() < 18 ? replenish(s)
                        : Step.of("combat.recover", "恢复生命", "留在掩体内，先恢复生命", "生命值偏低",
                                "接下来的行动有战斗风险。", "先脱离火源和攻击范围。原版默认饥饿值达到 18 可以自然恢复。"
                                        + "如果生命值没有回升，请检查补给和服务器规则。",
                                "恢复后再行动。原来的目标和备料数量仍然保留。");
                yield advice.with(step.choices().toArray(Step.Choice[]::new));
            }
            default -> critical && s.food() < 18 ? replenish(s) : step;
        };
    }

    static Step replenish(Observation s) {
        boolean ready = s.has(FOOD);
        return Step.of("food.recover", "恢复生命", ready ? "到掩体里进食" : "先找掩体和食物",
                "饥饿 " + s.food() + "/20", "生命值偏低，饥饿值不足 18。",
                ready ? "离开战斗后，选中食物并按住使用键。" : "先利用身边的补给。可烤熟肉类或用三份小麦做面包。",
                "原版默认饥饿值达到 18 才能自然回血。确认生命恢复后再出发。");
    }

    private static Step food(Observation s, Profile p, Route route, boolean urgent) {
        if (s.has(FOOD)) {
            if (!urgent) return done(Goal.FOOD, "随身已有食物");
            return Step.of("food.eat", "补充体力", "先到安全处吃点东西", "饥饿 " + s.food() + "/20",
                    "饥饿值较低，影响移动与恢复。", "离开战斗后，选用常规食物，按住使用键。", "恢复后继续原来的目标。");
        }
        if (s.count(WHEAT) >= 3) return new Crafting(s, p, route, "准备食物").make(BREAD);
        return Step.of("food.find", "准备食物", "寻找可用食物", "饥饿 " + s.food() + "/20",
                "随身没有识别到的常规食物。", "可收集成熟作物，或使用炉子烤熟肉类。小麦可用来制作面包。", "带一份补给再出发。");
    }
}
