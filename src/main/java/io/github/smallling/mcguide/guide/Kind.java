package io.github.smallling.mcguide.guide;

/** Resources are counted separately from capabilities. Never sum both into a recipe. */
public enum Kind {
    LOG("原木", "oak_log"), PLANKS("木板", "oak_planks"), STICK("木棍"),
    CRAFTING_TABLE("工作台"), WOODEN_PICKAXE("木镐"), STONE_PICKAXE("石镐"),
    STONE("圆石类材料", "cobblestone"), FURNACE("熔炉"), BLAST_FURNACE("高炉"),
    FUEL("煤炭或木炭", "coal"), TORCH("火把"), RAW_IRON("粗铁"), IRON_INGOT("铁锭"),
    IRON_PICKAXE("铁镐"), SHIELD("盾牌"), IRON_CHESTPLATE("铁胸甲"),
    BUCKET("桶"), WATER_BUCKET("水桶"), LAVA_BUCKET("熔岩桶"),
    FOOD("食物", "bread"), WHEAT("小麦"), BREAD("面包"), BED("床", "white_bed"),

    // Actual mining ability, including modded tools. A gold pick cannot mine iron.
    MINE_STONE("采集石头", "wooden_pickaxe"), MINE_IRON("采集铁矿", "stone_pickaxe"),
    MINE_DIAMOND("采集钻石矿", "iron_pickaxe"), MINE_OBSIDIAN("采集黑曜石", "diamond_pickaxe"),
    BURNABLE_PLANKS("可燃木板", "oak_planks"),
    ARMOR("护甲", "iron_chestplate"), GOLD_ARMOR("金质护甲", "golden_boots"),
    DIAMOND("钻石"), DIAMOND_PICKAXE("钻石镐"), OBSIDIAN("黑曜石"),
    FLINT("燧石"), FLINT_AND_STEEL("打火石"), FIRE_CHARGE("火焰弹"),
    LEATHER("皮革"), SUGAR_CANE("甘蔗"), PAPER("纸"), BOOK("书"),
    LAPIS_LAZULI("青金石"), ENCHANTING_TABLE("附魔台"),
    BLAZE_ROD("烈焰棒"), BLAZE_POWDER("烈焰粉"), ENDER_PEARL("末影珍珠"),
    ENDER_EYE("末影之眼"), BOW("弓"), ARROW("箭"), ELYTRA("鞘翅"),
    CHEST("箱子"), STONE_HOE("石锄"), HOE("锄", "stone_hoe"), WHEAT_SEEDS("小麦种子"),
    EMERALD("绿宝石"), BOAT("船", "oak_boat"), BLOCKS("垫脚方块", "cobblestone");

    public final String label;
    public final String icon;

    Kind(String label) { this(label, null); }

    Kind(String label, String icon) {
        this.label = label;
        this.icon = icon == null ? name().toLowerCase(java.util.Locale.ROOT) : icon;
    }
}
