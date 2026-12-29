package io.github.smallling.mcguide.projects;

import java.util.Locale;

/** Version-specific checks only. Never infer quotas, drop rates, sleep memories or hidden blocks. */
final class Checks {
    private Checks() {}

    static String distance(boolean spawner, double near, Double far, Double exit) {
        if (spawner) return near >= 16 ? "靠近普通刷怪笼，站到 16 格内" : "在默认激活距离内，观察笼子";
        if (near <= 24 || far != null && far <= 24) return "远离平台，最近点要超过 24 格";
        if (near > 128 || far != null && far > 128) return "靠近平台，最远点别超过 128 格";
        if (exit != null && exit > 128) return "收尾区太远，调整站位";
        if (far == null || exit == null) return "再核对最远点和收尾区";
        return "标记点距离合适，再查光照和生成";
    }

    static String format(Double number) {
        return number == null ? "未标记" : String.format(Locale.ROOT, "%.1f 格", number);
    }

    static int signalFor64(int total, int slots) {
        if (total < 0 || slots < 1 || total > slots * 64) throw new IllegalArgumentException("Invalid fullness");
        return total == 0 ? 0 : 1 + total * 14 / (slots * 64);
    }

    static String crafter(int disabled, int withIron, int other) {
        if (disabled > 0) return "启用 " + disabled + " 个禁用格，再补齐铁锭";
        if (other > 0) return "移走非铁锭物品，再补足九格";
        if (withIron < 9) return "还需填 " + (9 - withIron) + " 格铁锭";
        return "九格都有铁锭，按图试做并核对输出箱";
    }

    static String dimension(Project p, boolean overworld, boolean ultrawarm) {
        if (!overworld && p.iron()) return "请回主世界施工，异维度使用床有危险";
        if (!overworld && p.spawn()) return "此刷怪方案需要主世界环境";
        if (ultrawarm && (p.id().equals("cane") || p.id().equals("wheat")))
            return "此处水会蒸发，请换到能放水的维度";
        return "";
    }

    static String difficulty(Project p, boolean peaceful, boolean overworld) {
        String dimension = dimension(p, overworld, false);
        if (!dimension.isEmpty()) return dimension;
        if (!peaceful || !p.hostile()) return "";
        return p.id().equals("panic") ? "和平会移除僵尸，可选交流型" : "和平难度不能试产这些敌对生物";
    }
}
