package io.github.smallling.mcguide.projects;

import java.util.Locale;

/** Version-specific checks only. Never infer quotas, drop rates, sleep memories or hidden blocks. */
final class Checks {
    private Checks() {}

    static String distance(boolean spawner, double near, Double far, Double exit, boolean shared) {
        if (spawner) return near >= 16 ? "靠近普通刷怪笼，站到 16 格内" : "在默认激活距离内，观察笼子";
        String issue = towerRangeIssue(near, far, exit);
        if (!issue.isEmpty()) return issue;
        return shared ? "你的站位合适，确认队友也离平台超过 24 格" : "你与标记点的距离合适，再查光照";
    }

    private static String towerRangeIssue(double near, Double far, Double exit) {
        if (near <= 24 || far != null && far <= 24) return "远离平台，最近点要超过 24 格";
        if (near > 128 || far != null && far > 128) return "靠近平台，最远点别超过 128 格";
        if (exit != null && exit > 128) return "收尾区太远，调整站位";
        if (far != null && far < near) return "远端比最近点近，请按当前站位重标";
        if (far == null || exit == null) return "再核对最远点和收尾区";
        return "";
    }

    // Only a comparison the player can try. We cannot diagnose a spider from distance alone.
    static String towerTrial(Project project, boolean xp, Double near, Double far, Double exit) {
        if (!project.id().equals("natural") || xp || near == null || !towerRangeIssue(near, far, exit).isEmpty())
            return "";
        return near <= 32 ? "若蜘蛛贴墙，试退到距平台 32 格外，再测一个昼夜"
                : "远处的怪可能消失。冲水间隔相同，各测一个昼夜。";
    }

    static String format(Double number) {
        if (number == null) return "未标记";
        // One decimal place alone would show 24.0 on both sides of the spawn exclusion radius.
        long rounded = Math.round(number * 10);
        if (rounded == 160 || rounded == 240 || rounded == 320 || rounded == 1280) {
            long edge = rounded / 10;
            if (number < edge) return "略小于 " + edge + " 格";
            if (number > edge) return "略大于 " + edge + " 格";
        }
        return String.format(Locale.ROOT, "%.1f 格", number);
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

    // A mixed-drop chest can run out of slots long before every stack fills up.
    static String storage(int slots, int used, boolean partialStack) {
        if ((slots != 27 && slots != 54) || used < slots - 3 || used > slots) return "";
        String count = "当前箱子 " + used + "/" + slots + " 格 · ";
        if (used < slots) return count + "还剩 " + (slots - used) + " 个空格，留意积压";
        return count + (partialStack ? "无空格，部分同类仍可叠放" : "全部叠满，先腾出空格");
    }

    static String dimension(Project p, boolean overworld, boolean ultrawarm) {
        if (!overworld && p.home()) return p.id().equals("cottage")
                ? "请回主世界建屋，异维度使用床有危险" : "本组建筑按主世界的地形和环境设计";
        if (!overworld && p.village())
            return p.id().equals("breeder") ? "请回主世界施工，异维度使用床有危险" : "这套村民工程按主世界设计";
        if (!overworld && p.iron()) return "请回主世界施工，异维度使用床有危险";
        if (!overworld && p.spawn()) return "此刷怪方案需要主世界环境";
        if (ultrawarm && (p.id().equals("cane") || p.id().equals("wheat")))
            return "此处水会蒸发，请换到能放水的维度";
        return "";
    }

    static String site(Project p, boolean overworld, boolean nether, boolean ultrawarm) {
        if (p.id().equals("portal_hub") && !overworld && !nether) return "地狱门只能在主世界与下界之间启用";
        return dimension(p, overworld, ultrawarm);
    }

    static String difficulty(Project p, boolean peaceful, boolean overworld) {
        String dimension = dimension(p, overworld, false);
        if (!dimension.isEmpty()) return dimension;
        if (!peaceful || !p.hostile()) return "";
        if (p.clinic()) return "和平会移除僵尸村民，请勿接入患者";
        return p.id().equals("panic") ? "和平会移除僵尸，可选交流型" : "和平难度不能试产这些敌对生物";
    }
}
