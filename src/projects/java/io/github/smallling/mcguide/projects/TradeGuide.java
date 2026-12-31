package io.github.smallling.mcguide.projects;

import java.util.List;

/** Examples across tiers in normal Java 1.21.1. Exact offers, prices and stock come from the open window. */
final class TradeGuide {
    private TradeGuide() {}

    record Job(String id, String name, String block, String station, String buys, String sells, String tip) {
        Tile tile() {
            for (var part : Tile.values()) if (part != Tile.JOB && part.block.equals(block)) return part;
            throw new IllegalArgumentException("Missing workstation " + block);
        }
    }

    static final List<Job> JOBS = List.of(
            new Job("fletcher", "制箭师", "fletching_table", "制箭台", "木棍、燧石、线", "箭、弓、弩",
                    "先查木棍收购。砍树制木棍，试卖一单，留些木材做工具。"),
            new Job("farmer", "农民", "composter", "堆肥桶", "小麦、胡萝卜、马铃薯、南瓜", "面包、金胡萝卜",
                    "根据现有收购项种田。先留补种和繁殖余量，南瓜、西瓜可等升级再卖。"),
            new Job("mason", "石匠", "stonecutter", "切石机", "黏土球、石头、花岗岩", "红砖、陶瓦、石英块",
                    "初期先试黏土球。石头和圆石不同，开采后可按需要烧制。"),
            new Job("librarian", "图书管理员", "lectern", "讲台", "纸、书、墨囊", "附魔书、书架、命名牌",
                    "未成交可在工作时重放讲台选书。实验性再平衡下，经验修补改走沼泽型大师。"),
            new Job("armorer", "盔甲匠", "blast_furnace", "高炉", "煤炭、铁锭、熔岩桶", "铁甲、锁链甲、附魔钻石甲",
                    "确认收购铁锭再调配刷铁机产出，升级后看能补哪些护甲部位。"),
            new Job("toolsmith", "工具匠", "smithing_table", "锻造台", "煤炭、铁锭、燧石", "镐、斧、锹等工具",
                    "先买实用工具升级，再核对高阶附魔与材料，别为冲级耗尽家底。"),
            new Job("weaponsmith", "武器匠", "grindstone", "砂轮", "煤炭、铁锭、燧石", "剑、斧",
                    "先比较铁质武器与高级报价。砂轮也是工位，别随手拆走。"),
            new Job("cleric", "牧师", "brewing_stand", "酿造台", "腐肉、金锭、兔子脚", "红石粉、青金石、末影珍珠",
                    "可先卖腐肉。升级后检查是否有珍珠报价，别把它当作确定的主线来源。"),
            new Job("cartographer", "制图师", "cartography_table", "制图台", "纸、玻璃板、指南针", "空地图、探险家地图、旗帜",
                    "先用甘蔗做纸。购买地图前确认附加物品，可能还需指南针。"),
            new Job("shepherd", "牧羊人", "loom", "织布机", "指定颜色羊毛、染料", "剪刀、地毯、床",
                    "先看颜色再剪羊毛，保留羊群。后续根据染料报价安排花田。"),
            new Job("fisherman", "渔夫", "barrel", "木桶", "线、煤炭、生鱼", "营火、熟鱼、附魔钓鱼竿",
                    "普通储物木桶也可能被认领。把候工区的备用木桶换成箱子。"),
            new Job("butcher", "屠夫", "smoker", "烟熏炉", "生肉、煤炭、甜浆果", "熟肉、兔肉煲",
                    "留好繁殖种群，再按实际收购的生肉种类安排供应。"),
            new Job("leatherworker", "皮匠", "cauldron", "炼药锅", "皮革、燧石、兔子皮", "皮革装备、鞍",
                    "扣除做书所需的皮革再卖，鞍要等高等级报价。"));

    static Job byBlock(String block) {
        for (Job job : JOBS) if (job.block.equals(block)) return job;
        return null;
    }

    static int index(String project) {
        return project.equals("librarian") ? 3 : 0;
    }
}
