package io.github.smallling.mcguide.guide;

public enum Goal {
    AUTO("自动建议", "跟随背包、环境和最近进度，推荐一件现在能做的事。"),
    MINING("优先下矿", "从手头的材料出发，获得能挖钻石的镐。"),
    SHIELD("备好盾牌", "优先为盾牌保留 1 块铁锭和所需木板。"),
    SHELTER("安稳过夜", "选择落脚处、准备照明。只在主世界建议用床。"),
    FOOD("准备食物", "寻找可用食物，或者把成熟小麦做成面包。"),
    GEAR("防护与水桶", "准备护甲和水桶，方便探洞和应对高差。"),
    DIAMOND("钻石与探洞", "确认工具能采集，再安全地探索矿洞。"),
    ENCHANT("制作附魔台", "准备书、钻石与黑曜石，已有附魔台可直接使用。"),
    NETHER("前往下界", "可以用现成的门、采集黑曜石或浇筑门框。"),
    BLAZE("收集烈焰棒", "在下界准备返程和补给，优先利用已有烈焰粉。"),
    STRONGHOLD("开启末地门", "准备末影之眼、寻找要塞，按已确认的空槽补齐。"),
    DRAGON("挑战末影龙", "从现有进度接入，准备进入末地并挑战末影龙。"),
    HOME("安家", "寻找落脚处，准备基础设施。规模由你决定。"),
    FARM("种植小麦", "准备锄头、种子，耕地、播种和收割。"),
    BUILD("修建小屋", "从选址到封顶，自己决定建筑风格和大小。"),
    TRADE("村民交易", "找到村庄，核对当前村民的实际交易条件。"),
    EXPLORE("远行探索", "准备补给，记录返程路线，在地表寻找新地点。"),
    END_CITY("探索末地城", "完成龙战后，规划外岛探索与安全返程。"),
    FREE("自由探索", "停止普通推荐，允许的安全提醒仍会显示。");

    public final String title;
    public final String description;

    Goal(String title, String description) {
        this.title = title;
        this.description = description;
    }
}
