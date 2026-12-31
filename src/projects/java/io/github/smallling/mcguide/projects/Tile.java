package io.github.smallling.mcguide.projects;

/** Parts name their *functional* direction. E.g. the output of a repeater, not its block-state input. */
enum Tile {
    CHECK("", "", "现场确认"),
    AIR("air", "", "保留空气"),
    STONE("stone", "实心建材", "放不透光实心块"),
    GLASS("glass", "玻璃", "放玻璃"),
    TINTED("tinted_glass", "遮光玻璃", "放遮光玻璃"),
    SLAB("stone_slab", "石台阶", "放下半砖"),
    TOP_SLAB("stone_slab", "石台阶", "放上半砖"),
    WALL("stone_bricks", "实心建材", "放不可燃实心块"),
    DIRT("dirt", "泥土", "放泥土"),
    CHEST("chest", "箱子", "放箱子"),
    HOPPER("hopper", "漏斗", "放漏斗", "出口朝"),
    FURNACE("furnace", "熔炉", "放熔炉", "正面朝"),
    WATER("water", "水源放置", "放一格水源"),
    LAVA("lava", "熔岩源放置", "放一格熔岩源"),
    SIGN("oak_wall_sign", "墙上告示牌", "贴告示牌", "字面朝"),
    SHUTTER("iron_trapdoor", "铁活板门", "下半格装铁活板门", "竖起朝"),
    TRAPDOOR("oak_trapdoor", "木活板门", "上半格平放活板门"),
    CARPET("gray_carpet", "地毯", "放地毯"),
    BED("red_bed", "床", "放床尾", "床头朝"),
    HEAD("red_bed", "", "核对自动生成的床头", "朝"),
    BELL("bell", "钟", "落地放一口钟"),
    TORCH("torch", "火把", "放施工火把"),
    LIGHT("redstone_lamp", "红石灯", "放红石灯"),
    DAY("daylight_detector", "阳光探测器", "装探测器并切反转"),
    WIRE("redstone_wire", "红石粉", "铺红石粉"),
    REPEATER("repeater", "中继器", "放中继器", "输出朝"),
    COMPARE("comparator", "比较器", "放比较器", "输出朝"),
    SUBTRACT("comparator", "比较器", "比较器切减法", "输出朝"),
    POWER("redstone_block", "红石块", "放红石块"),
    RED_TORCH("redstone_torch", "红石火把", "放直立红石火把"),
    FIRE("redstone_wall_torch", "红石火把", "贴红石火把", "朝"),
    LEVER("lever", "拉杆", "放落地拉杆"),
    BUTTON("stone_button", "石按钮", "贴石按钮", "朝"),
    FLOOR_BUTTON("stone_button", "石按钮", "地面放石按钮"),
    PLATE("stone_pressure_plate", "石质压力板", "放石质压力板"),
    DOOR_LEFT("iron_door", "铁门", "铁门轴在左", "朝"),
    DOOR_RIGHT("iron_door", "铁门", "铁门轴在右", "朝"),
    DOOR_TOP("iron_door", "", "核对铁门上半扇", "朝"),
    PISTON("piston", "活塞", "放普通活塞", "推向"),
    STICKY("sticky_piston", "黏性活塞", "放黏性活塞", "推向"),
    OBSERVER("observer", "侦测器", "放侦测器", "观察面朝"),
    DISPENSER("dispenser", "发射器", "放发射器", "口朝"),
    DROPPER("dropper", "投掷器", "放投掷器", "口朝"),
    CRAFTER("crafter", "合成器", "放合成器", "出料朝"),
    FARMLAND("farmland", "", "用锄头耕地"),
    WHEAT("wheat", "小麦种子", "播小麦种子"),
    RAIL("rail", "铁轨", "放普通铁轨"),
    CANE("sugar_cane", "甘蔗", "种甘蔗"),
    OBSIDIAN("obsidian", "黑曜石", "放普通黑曜石"),
    BLUE_ICE("blue_ice", "蓝冰", "铺蓝冰"),
    GLOWSTONE("glowstone", "荧石", "嵌入荧石"),
    TRACK("rail", "铁轨", "铺直轨", "沿"),
    BOOST("powered_rail", "动力铁轨", "铺常亮动力铁轨", "沿"),
    STOP("powered_rail", "动力铁轨", "铺制动动力铁轨", "沿"),
    DETECTOR("detector_rail", "探测铁轨", "铺探测铁轨", "沿"),
    JUNCTION("rail", "铁轨", "最后铺岔心", "干线来向"),
    DELAY("repeater", "中继器", "中继器调到四档", "输出朝"),
    GATE("oak_fence_gate", "橡木栅栏门", "关闭栅栏门", "通道向"),
    JOB("cartography_table", "职业方块（任选）", "放选定的职业方块"),
    FLETCHING("fletching_table", "制箭台", "放制箭台"),
    COMPOSTER("composter", "堆肥桶", "放堆肥桶"),
    STONECUTTER("stonecutter", "切石机", "放切石机"),
    LECTERN("lectern", "讲台", "放空讲台", "书面朝"),
    CARTOGRAPHY("cartography_table", "制图台", "放制图台"),
    BREWING("brewing_stand", "酿造台", "放酿造台"),
    BLAST("blast_furnace", "高炉", "放高炉"),
    SMITHING("smithing_table", "锻造台", "放锻造台"),
    GRINDSTONE("grindstone", "砂轮", "地面放砂轮"),
    LOOM("loom", "织布机", "放织布机"),
    BARREL("barrel", "木桶", "放木桶"),
    SMOKER("smoker", "烟熏炉", "放烟熏炉"),
    CAULDRON("cauldron", "炼药锅", "放空炼药锅");

    final String block, material, action;
    private final String arrow;

    Tile(String block, String material, String action) { this(block, material, action, ""); }
    Tile(String block, String material, String action, String arrow) {
        this.block = block;
        this.material = material;
        this.action = action;
        this.arrow = arrow;
    }

    boolean directional() { return !arrow.isEmpty(); }
    String arrow() { return directional() ? arrow : "朝"; }
    boolean inverted() { return this == REPEATER || this == DELAY || this == COMPARE || this == SUBTRACT; }
    boolean track() { return this == TRACK || this == BOOST || this == STOP || this == DETECTOR || this == JUNCTION; }

    String glyph() {
        return switch (this) {
            case CHECK -> "验";
            case AIR -> "空";
            case STONE, WALL -> "■";
            case GLASS, TINTED -> "◇";
            case SLAB, TOP_SLAB -> "半";
            case WATER -> "水";
            case LAVA -> "岩";
            case SIGN -> "牌";
            case WIRE -> "线";
            case HOPPER -> "漏";
            case CHEST -> "箱";
            case SHUTTER, TRAPDOOR, DOOR_LEFT, DOOR_RIGHT, DOOR_TOP -> "门";
            case BED, HEAD -> "床";
            case STICKY, PISTON -> "塞";
            case FIRE, RED_TORCH, TORCH -> "火";
            case COMPARE, SUBTRACT -> "比";
            case DAY -> "光";
            case LIGHT -> "灯";
            case POWER -> "源";
            case FARMLAND -> "田";
            case WHEAT -> "麦";
            case DIRT -> "土";
            case BUTTON, FLOOR_BUTTON -> "钮";
            case CRAFTER -> "合";
            case OBSIDIAN -> "黑";
            case BLUE_ICE -> "冰";
            case TRACK -> "轨";
            case BOOST -> "动";
            case STOP -> "停";
            case DETECTOR -> "探";
            case JUNCTION -> "岔";
            case DELAY -> "延";
            case GATE -> "门";
            case JOB -> "职";
            default -> material.substring(0, 1);
        };
    }
}
