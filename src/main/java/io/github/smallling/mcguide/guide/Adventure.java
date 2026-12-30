package io.github.smallling.mcguide.guide;

import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.guide.Observation.Dimension;
import static io.github.smallling.mcguide.guide.Observation.Focus;
import static io.github.smallling.mcguide.guide.Profile.Mark;
import static io.github.smallling.mcguide.guide.Step.Choice;

/** Each route can be entered from an existing save or midway through a previous attempt. */
final class Adventure {
    private final Observation s;
    private final Route r;
    private final Profile p;
    private final Goal goal;
    private final Crafting craft;

    Adventure(Observation s, Profile p, Route r, Goal goal) {
        this.s = s;
        this.p = p;
        this.r = r;
        this.goal = goal;
        craft = new Crafting(s, p, r, goal.title);
    }

    Step suggest() {
        return switch (goal) {
            case GEAR -> equipment();
            case DIAMOND -> diamonds();
            case ENCHANT -> enchant();
            case NETHER -> s.dimension() == Dimension.NETHER ? Guide.done(goal, "已进入下界") : portal();
            case BLAZE -> blaze();
            case STRONGHOLD, DRAGON -> endRoute();
            default -> throw new IllegalArgumentException("Not an adventure goal " + goal);
        };
    }

    private Step step(String id, String action, String count, String why, String how, String next) {
        return Step.of(id, goal.title, action, count, why, how, next);
    }

    private Step equipment() {
        if (!s.has(ARMOR)) {
            if (!s.has(IRON_CHESTPLATE)) return craft.make(IRON_CHESTPLATE);
            return step("gear.wear", "先穿上铁胸甲", "", "胸甲在背包里。", "在物品栏把胸甲放进胸甲槽。", "再准备水桶。");
        }
        if (s.has(WATER_BUCKET)) return Guide.done(goal, "已有护甲和水桶");
        if (!s.has(BUCKET)) return craft.make(BUCKET);
        if (s.dimension() == Dimension.NETHER) return step("gear.return", "回主世界再取水", "",
                "下界不能像主世界一样放置普通水源。", "先安全回到返程门，别用水桶尝试落地避伤。", "回去后用空桶取水。");
        return step("gear.water", "用空桶对准水源取水", "", "随身已有空桶。",
                "站在岸边，对准静止水源使用桶。", "水桶可在主世界帮助控制熔岩。");
    }

    private Step diamonds() {
        if (s.has(DIAMOND) || s.has(MINE_OBSIDIAN)) return Guide.done(goal, "已获得钻石或更高采矿能力");
        if (s.focus() == Focus.DIAMOND_ORE && !s.holdingSuitableTool()) return Guide.diamondWarning(s);
        if (!s.overworld()) return step("diamond.overworld", "回主世界探洞", "",
                "此路线以主世界的钻石矿为目标。", "先确认返程路线，再准备照明和食物。", "在深层寻找裸露矿石。");
        if (!s.has(MINE_DIAMOND)) return craft.make(IRON_PICKAXE);
        if (s.focus() == Focus.DIAMOND_ORE) return step("diamond.mine", "确认周围安全再挖这块钻石矿", "",
                "手上工具适用。", "从侧面清出安全落脚处，检查矿石下方是否有熔岩。精准采集会掉落矿石本身。",
                "获得钻石后再选做工具或附魔台。");
        return step("diamond.explore", "带上照明和补给，探索深层矿洞", "",
                "你的工具已能采集钻石矿。", "在主世界深层的深板岩区域探索。沿途做返程标记，不向脚下直挖。",
                "看到矿石时会核对手中的工具。");
    }

    private Step enchant() {
        if (s.focus() == Focus.ENCHANTING_TABLE || s.has(ENCHANTING_TABLE) || p.knows(Mark.ENCHANTED))
            return Guide.done(goal, "已有附魔台或完成过附魔").with(Choice.FINISH);
        Formula table = s.recipes().get(ENCHANTING_TABLE);
        if (table != null && table.needs(1).equals(java.util.Map.of(BOOK, 1, DIAMOND, 2, OBSIDIAN, 4))
                && s.has(BOOK) && s.count(DIAMOND) >= 2 && s.count(OBSIDIAN) < 4 && !s.has(MINE_OBSIDIAN))
            return step("enchant.obsidian", "还差 " + (4 - s.count(OBSIDIAN)) + " 块黑曜石",
                    "黑曜石 " + s.count(OBSIDIAN) + "/4", "采集黑曜石需要钻石镐或下界合金镐。",
                    "可先取得现成材料。若另做钻石镐，请保留附魔台需要的钻石。", "得到附魔台后准备经验和青金石。");
        return craft.make(ENCHANTING_TABLE);
    }

    private Step portal() {
        if (!s.overworld()) return step("portal.overworld", "先确认回主世界的路", "",
                "搭建普通下界传送门需要合适的维度。", "请先回主世界，或选择当前维度的其他目标。", "已有门时可直接出发。");
        if (s.focus() == Focus.PORTAL || r.portal) return step("portal.enter", "补好食物，记下门的位置再进入", "已有传送门",
                "你已经确认可用的下界门。", "备齐食物、垫脚方块和点火工具。金质护甲可降低普通猪灵主动攻击的风险。",
                "进入后先确认脚下和返程门。").with(Choice.SWAP);
        if (r.frame) {
            if (s.has(FLINT_AND_STEEL) || s.has(FIRE_CHARGE))
                return step("portal.light", "点燃门框内侧底部", "已确认门框", "普通黑曜石框已备好。",
                        "用打火石或火焰弹点燃框内底部。看到紫色传送门后再进入。", "点亮后确认传送门。")
                        .with(Choice.PORTAL, Choice.SWAP);
            return craft.make(FLINT_AND_STEEL).with(Choice.PORTAL, Choice.SWAP);
        }
        if (s.count(OBSIDIAN) >= 10 && !r.building)
            return step("portal.build", "用 10 块黑曜石搭一个门框", "黑曜石 10/10",
                    "最小门框四角可以留空。", "外框宽 4 高 5，内部净空宽 2 高 3。上下各 2 块，左右各 3 块。不能使用哭泣的黑曜石。",
                    "完成后确认门框，再点火。").with(Choice.FRAME, Choice.PORTAL);
        if (r.building)
            return step("portal.building", "继续搭门框，检查内部净空", "随身黑曜石 " + s.count(OBSIDIAN) + " 块",
                    "检测到你放下了黑曜石。", "门框外宽 4、高 5，内部留空宽 2、高 3。上下各 2 块，左右各 3 块，四角可留空。",
                    "检查完整后确认门框。材料不足可以再采黑曜石。").with(Choice.FRAME, Choice.MINE, Choice.PORTAL);
        if (r.cast) {
            if (!s.has(BUCKET) && !s.has(WATER_BUCKET) && !s.has(LAVA_BUCKET)) return craft.make(BUCKET);
            if (!s.has(WATER_BUCKET) && r.phase == 0)
                return step("portal.water", "先在安全地面准备水源", "", "水流接触熔岩源方块可生成黑曜石。",
                        "取水，把水流限制在模具内。只有一个桶时先放好水源，再用空桶取熔岩。", "确认有受控水流再开始浇筑。")
                        .with(Choice.NEXT, Choice.FRAME, Choice.SWAP);
            return step("portal.cast", "用水流把熔岩源逐格浇成门框", "内空 2×3",
                    "这种方法不需要先采下黑曜石。", "用非易燃方块做挡板，留好退路。逐格放熔岩源让水流接触，别把水源堵住。先做底边，再做两侧和顶边。",
                    "移走水流和挡板，再检查门框。").with(Choice.FRAME, Choice.PORTAL, Choice.SWAP);
        }
        if (r.checkObsidian)
            return step("portal.recheck", "先核对之前收集的黑曜石", "随身 " + s.count(OBSIDIAN) + "/10",
                    "之前凑齐过 10 块，当前随身数量不足。", "如果存起来了，先检查储物箱。也可以检查是否已搭好门框。",
                    "确实缺材料时，再选择开采或浇筑。").with(Choice.MINE, Choice.CAST, Choice.FRAME, Choice.PORTAL);
        if (r.mine || s.has(MINE_OBSIDIAN) && !p.knows(Mark.NETHER)) {
            if (!s.has(MINE_OBSIDIAN)) return craft.make(DIAMOND_PICKAXE).with(Choice.CAST, Choice.PORTAL);
            return step("portal.mine", "再采 " + (10 - s.count(OBSIDIAN)) + " 块黑曜石",
                    "黑曜石 " + s.count(OBSIDIAN) + "/10", "你有适合采集黑曜石的工具。",
                    "用钻石镐或下界合金镐开采。先清理周边熔岩，从侧面开采，不要站在目标上。",
                    "用普通黑曜石搭门框。").with(Choice.CAST, Choice.FRAME, Choice.PORTAL);
        }
        return step("portal.choose", "先确认有无可用的下界门", "",
                "无需把钻石镐当作必经步骤。", "已有门可以直接进入。只有完整门框就点火。也可以选浇筑，或采集普通黑曜石。",
                "选择下面最符合现场的方法。").with(Choice.PORTAL, Choice.FRAME, Choice.CAST, Choice.MINE);
    }

    private int availablePowder() {
        Formula recipe = s.recipes().get(BLAZE_POWDER);
        if (recipe == null || !recipe.needs(1).equals(java.util.Map.of(BLAZE_ROD, 1))) return s.count(BLAZE_POWDER);
        return s.count(BLAZE_POWDER) + s.count(BLAZE_ROD) * recipe.yield();
    }

    private Step blaze() {
        int target = Math.max(0, (r.slots >= 0 ? r.slots : r.powderTarget) - s.count(ENDER_EYE));
        int available = availablePowder();
        if (goal == Goal.BLAZE && available >= target)
            return Guide.done(goal, "按当前目标，烈焰材料已够用").with(Choice.MORE, Choice.LESS);
        if (s.dimension() != Dimension.NETHER) return portal();
        int intendedEyes = r.searchEyes > 1 ? r.searchEyes : Math.min(16, r.powderTarget);
        int goalPearls = Math.max(0, intendedEyes - s.count(ENDER_EYE));
        int pearls = s.count(ENDER_PEARL);
        boolean offer = goal != Goal.BLAZE && !r.returnNow && !s.peaceful() && pearls < goalPearls;
        if (!r.ready && !r.fortress && !r.returnNow) {
            Step land = step("nether.land", "在安全处记下返程门的位置", "",
                    "刚进入下界，先确保能回去。", "跨熔岩前先给桥加侧墙和顶盖，防止被击退落入熔岩。"
                            + (s.has(GOLD_ARMOR) ? "已有金甲，仍要避开猪灵蛮兵。" : "有条件可穿一件金甲。")
                            + "不要用床或依赖放水。", r.freshFortress
                            ? "已抵达下界要塞，准备好后先找掩体。" : "准备好后再寻找下界要塞。");
            // A player may have deliberately left their powder in the Overworld.
            return offer && r.searchEyes > 1 ? land.with(Choice.READY, Choice.FORTRESS, Choice.PEARLS, Choice.RETURN)
                    : land.with(Choice.READY, Choice.FORTRESS, Choice.RETURN);
        }
        if (available >= target || r.returnNow || r.pearlTrip) {
            if (offer && r.pearlTrip) {
                int left = goalPearls - pearls;
                return step("nether.pearls",
                        s.warpedForest() ? "找平地搭顶棚，再收 " + left + " 颗珍珠"
                                : "留意诡异森林，还差 " + left + " 颗珍珠",
                        (s.warpedForest() ? "诡异森林 " : "珍珠 ") + pearls + "/" + goalPearls,
                        s.warpedForest() ? "脚下是诡异森林。先观察附近有没有末影人，随时可以返程。"
                                : "诡异森林里较容易遇到末影人。别处遇到也能收集，随时可以返程。",
                        "选远离熔岩的平地，搭至少 3×3 的实心顶棚，下面净高两格。站在中央，一次只引一只，注意身后。",
                        "数量已扣除已有的眼。回主世界后再合成、投出末影之眼。").with(Choice.RETURN);
            }
            if (r.pearlTrip)
                return step("nether.return", "沿标记回到传送门", "珍珠 " + pearls + "/" + goalPearls,
                        pearls >= goalPearls ? "已达到选定的珍珠备料量。"
                                : r.returnNow ? "你选择提前返程，回去后可继续准备珍珠。"
                                : "和平难度下无法继续猎取末影人。",
                        "进门前先甩开追兵，敌对生物也能穿过门。回去核对随身和存放的烈焰粉。", "在主世界核对末影之眼的缺口。");
            Step back = step("nether.return", "沿标记回到传送门", "可用烈焰粉 " + available,
                    available >= target ? "现有材料可覆盖你设定的准备量。" : "你选择先返回主世界。",
                    "按标记原路返回，进门前先甩开追兵，敌对生物也能穿过门。末影之眼应在主世界使用。", offer
                            ? "也可顺路收珍珠。选中后，寻路备料目标为 " + intendedEyes + " 颗眼。"
                            : "再按随身物品补齐末影之眼。");
            return offer ? back.with(Choice.PEARLS) : back;
        }
        if (s.peaceful()) return step("nether.peaceful", "先确认烈焰材料的其他来源", "和平难度",
                "和平难度下不能靠击杀烈焰人取得烈焰棒。", "检查已有物资或其他玩家提供的材料。手册不会替你改难度。",
                "可先返回主世界或切换目标。").with(Choice.RETURN);
        if (!r.fortress && !r.freshFortress) return step("nether.fortress",
                p.knows(Mark.FORTRESS) ? "确认是否已到下界要塞" : "寻找深色下界砖桥廊",
                "烈焰粉 " + available + "/" + target,
                "烈焰人通常在下界要塞内出现。", "每段路留标记，绕过熔岩海。过桥先清怪、补护栏。找深色下界砖桥廊，别把堡垒遗迹当成要塞。",
                "找到要塞后先建立有遮挡的退路。").with(Choice.FORTRESS, Choice.RETURN);
        Formula recipe = s.recipes().get(BLAZE_POWDER);
        if (recipe == null || !recipe.needs(1).equals(java.util.Map.of(BLAZE_ROD, 1))) return craft.unknown(BLAZE_POWDER);
        int rods = recipe.batches(target - available);
        return step("nether.blaze", "利用掩体收集烈焰棒，还需 " + rods + " 根", "随身可制粉 " + available + "/" + target,
                "计算随身烈焰粉和棒，不含箱内存货。最终以门框空槽为准。", "用不燃方块封住头顶和两侧，留一条有护栏的退路。躲过齐射再出击，留意凋灵骷髅。烈焰棒不一定掉落。",
                "多出的烈焰棒可以留作酿造。").with(Choice.LESS, Choice.MORE, Choice.RETURN);
    }

    private Step endRoute() {
        if (p.knows(Mark.DRAGON) && s.dimension() == Dimension.END && goal == Goal.DRAGON)
            return step("done.DRAGON", "确认中央传送门已开启再返回", "已击败龙",
                    "已记录击败末影龙。", "收好物品，避开残留龙息。确认中央基岩池内出现传送门再踏入，别走进虚空。",
                    "返回后可自由探索，也可以主动选择末地城。").as(Step.Tone.DONE);
        if (p.knows(Mark.DRAGON)) return Guide.done(goal, "已击败末影龙，主线完成");
        if (s.dimension() == Dimension.END) return goal == Goal.STRONGHOLD
                ? Guide.done(goal, "已经进入末地") : dragon();
        if (s.dimension() == Dimension.NETHER) return blaze();
        if (!s.overworld()) return portal();
        if (p.knows(Mark.PORTAL_LIT) || r.slots == 0 || s.focus() == Focus.END_PORTAL) {
            if (goal == Goal.STRONGHOLD) return Guide.done(goal, "已确认末地传送门开启").with(Choice.SLOTS);
            if (!r.ready) return step("end.prepare", "入场前检查装备和返程打算", "传送门已开",
                    "穿过传送门后无法直接原路返回。", "在主世界安全处用床设置重生点。备好护甲、食物、武器和搭桥方块。"
                            + (s.has(BOW) && s.has(ARROW) ? "检查弓的耐久和箭的余量。" : "建议带弓和箭远射水晶。")
                            + (s.has(WATER_BUCKET) ? "把水桶放到快捷栏。" : "带一桶水防摔。"),
                    "准备好后再决定是否入场。")
                    .with(Choice.READY, Choice.SLOTS, Choice.DRAGON);
            return step("end.enter", "确认落脚准备后踏入末地门", "",
                    "已确认入场准备。", "携带重要物品前评估风险。进场后先停在黑曜石平台上观察。", "确认落脚点，再去主岛。")
                    .with(Choice.SLOTS, Choice.DRAGON);
        }
        if (r.verifyPortal) return step("eyes.verify", "在外侧检查末地传送门是否开启", "已填完登记的空槽",
                "刚刚填完了你登记的数量。", "站在门框外侧看向中央的星空状门面，别直接跳入。若未开启，请重新数空槽。",
                "看向开启的门面，或手动确认。").with(Choice.LIT, Choice.SLOTS);
        if (r.stronghold && r.slots < 0) return step("stronghold.room", "找到传送门房间，数空着的门框", "空槽待确认",
                "尚未掌握完整的门框信息。", "沿石砖走廊留下标记。注意蠹虫和熔岩，数清没有眼睛的门框，已填的不算。",
                "只补已确认的空槽。").with(Choice.SLOTS, Choice.LIT, Choice.FIND);
        if (p.knows(Mark.STRONGHOLD) && !r.stronghold && r.phase == 0)
            return step("stronghold.known", "按已知路线返回要塞", "", "你曾到过要塞。",
                    "沿之前的标记前往。若已找不到入口，可重新用末影之眼定位。", "确认实际空槽后再计算材料。")
                    .with(Choice.STRONGHOLD, Choice.SLOTS, Choice.FIND, Choice.LIT);
        if (r.followingEye && r.slots < 0) return step("eyes.follow", "沿末影之眼飞行的方向前进",
                "随身 " + s.count(ENDER_EYE) + " 颗", "寻路时会暂时消耗一颗眼，先观察它的落点。",
                "记下方向，安全时捡回掉落的眼。走远一些再投。方向反转或向下时，在附近挖阶梯下行，别直挖脚下。",
                "到要塞后确认门框空槽。如果眼破碎了，可以选择重新备料。")
                .with(Choice.STRONGHOLD, Choice.SLOTS, Choice.RESUPPLY);
        int target = r.slots >= 0 ? r.slots : r.searchEyes;
        int missing = Math.max(0, target - s.count(ENDER_EYE));
        if (missing > 0 && r.checkEyes && r.slots < 0)
            return step("eyes.recheck", "先核对之前备好的末影之眼", "随身 " + s.count(ENDER_EYE) + "/" + target,
                    "刚才已备齐寻路用的眼，现在随身少了 " + missing + " 颗。",
                    "先检查地面、存放点或队友背包。无法从随身数量判断去向，别急着重新收集珍珠。",
                    "取回后继续寻路。确实缺少时，选「重新备料」只补缺口。")
                    .with(Choice.RESUPPLY, Choice.STRONGHOLD, Choice.SLOTS, Choice.LESS);
        if (missing > 0) return prepareEyes(missing);
        if (r.slots >= 0) return step("eyes.fill", "将末影之眼放入剩余 " + r.slots + " 个空槽",
                "已有 " + s.count(ENDER_EYE) + " 颗", "随身数量已够，只按你确认的空槽计算。",
                "站在框外，对准空的门框逐个使用。每填一格核对数量，队友帮忙后请更新空槽。", "见到星空状入口后确认已开启。")
                .with(Choice.LIT, Choice.SLOTS);
        return step("eyes.trace", "在主世界开阔处使用末影之眼", "随身 " + s.count(ENDER_EYE) + " 颗",
                "眼睛会朝附近要塞方向飞，使用后可能破碎。", "沿飞行方向走一段再投，尽量捡回落下的眼睛。方向反转或向下时，沿阶梯下挖，别直挖脚下。",
                "找到要塞后再按实际空槽备料。").with(Choice.STRONGHOLD, Choice.SLOTS, Choice.MORE, Choice.LESS);
    }

    private Step prepareEyes(int missing) {
        Formula eyes = s.recipes().get(ENDER_EYE);
        if (eyes == null || !eyes.needs(1).equals(java.util.Map.of(ENDER_PEARL, 1, BLAZE_POWDER, 1)))
            return craft.unknown(ENDER_EYE);
        int batches = eyes.batches(missing);
        int powder = batches - s.count(BLAZE_POWDER);
        int pearls = batches - s.count(ENDER_PEARL);
        if (powder <= 0 && pearls <= 0) return adjust(craft.make(ENDER_EYE, missing));
        if (powder > 0 && availablePowder() >= batches)
            return adjust(craft.make(BLAZE_POWDER, powder));
        if (pearls > 0 && (availablePowder() >= batches || p.knows(Mark.NETHER) || s.has(BLAZE_ROD)))
            return adjust(step("eyes.pearls", "再收集 " + pearls + " 颗末影珍珠",
                    "珍珠 " + s.count(ENDER_PEARL) + "/" + batches, "目前的备料目标还差末影珍珠。",
                    "查看专家级牧师的交易，未必有珍珠。也可用金锭与成年普通猪灵以物易物。"
                            + (s.peaceful() ? "和平难度下别等末影人生成。"
                            : "打末影人前，在平地搭 5×5 顶棚，下方留两格高。站中间，提防其他怪物。"),
                    "珍珠和烈焰粉可以合成末影之眼。"));
        if (powder > 0) {
            if (!p.knows(Mark.NETHER) || r.restock) return portal();
            int available = availablePowder();
            Step check = step("eyes.powder", "先核对存放的烈焰棒和烈焰粉", "随身可制粉 " + available + "/" + batches,
                    "珍珠已够，随身的烈焰材料还差 " + (batches - available) + " 份粉。",
                    "先从存放点取出材料。这里只计算随身的棒和粉，不读取箱子。确实不够时再去下界补给。",
                    "备齐烈焰粉后合成末影之眼。");
            return r.slots >= 0 ? check.with(Choice.RESTOCK, Choice.SLOTS, Choice.LIT)
                    : check.with(Choice.RESTOCK, Choice.MORE, Choice.LESS, Choice.SLOTS);
        }
        return adjust(craft.make(ENDER_EYE, missing));
    }

    private Step adjust(Step step) {
        return r.slots >= 0 ? step.with(Choice.SLOTS, Choice.LIT) :
                step.with(Choice.MORE, Choice.LESS, Choice.STRONGHOLD, Choice.SLOTS);
    }

    private Step dragon() {
        if (!r.ready) return step("dragon.land", "先检查落脚点与虚空边缘", "末地",
                "初始平台与主岛可能隔开。", "远离边缘。平台上方若是末地石，先在脚下垫高，向上挖通。需要搭桥时潜行并留足方块。别直视末影人，别用床。",
                "到达安全位置后观察末影龙。").with(Choice.READY, Choice.DRAGON);
        if (!r.crystalsHandled || s.focus() == Focus.CRYSTAL)
            return step("dragon.crystal", "观察哪些末地水晶在为龙回血", "",
                    "连线的水晶能为龙回血，近距离引爆很危险。",
                    "用弓远射外露水晶。铁笼挡箭时，先在塔旁铺水防摔。错开射击方向搭高，用镐拆一列铁栏杆。退回地面，拉开距离瞄准缺口再射。",
                    "确认水晶处理完再专注攻击末影龙。").with(Choice.NEXT, Choice.DRAGON);
        return step("dragon.fight", "避开龙息，等龙落在中央时攻击", "",
                "紫色龙息区域会持续造成伤害。", "移出紫雾再进食。龙在空中时可用弓，停在中央时避开两翼，近战攻击头部。起飞时立刻远离，别站在翼下吃东西。可提前铺水防摔。",
                "击败后可从中央传送门返回主世界。").with(Choice.DRAGON);
    }
}
