package io.github.smallling.mcguide.guide;

import java.util.List;
import java.util.Objects;

/** The same recommendation drives the HUD and the detail view. */
public record Step(String id, String title, String action, String count, String why, String how,
                   String next, Formula recipe, int batches, List<Choice> choices, Tone tone) {
    public enum Tone { NORMAL, ALERT, RECOVERY, DONE }
    public enum Choice {
        BASE("已有基地"), SAFE_NIGHT("今晚已安顿"), LOOKUP("我有工作台"), FURNACE("我有炉子"),
        NEW_TABLE("再做工作台"), NEW_FURNACE("另做熔炉"), RECLAIM("取回物品"), REFIT("就地补给"),
        RESUME("接续目标"), PORTAL("已有下界门"), FRAME("已有门框"), CAST("用水浇筑"),
        MINE("采黑曜石"), FORTRESS("找到下界要塞"), STRONGHOLD("找到要塞"),
        SLOTS("登记空槽"), LIT("末地门已开"), DRAGON("已击败龙"), READY("已准备好"),
        RETURN("准备返程"), PEARLS("顺路收珍珠"), RESTOCK("去下界补给"), RESUPPLY("重新备料"),
        MORE("增加目标量"), LESS("减少目标量"), FINISH("已完成"),
        NEXT("下一步"), SKIP("略过此步"), FIND("重新定位"), SWAP("重新选路");

        public final String label;
        Choice(String label) { this.label = label; }
    }

    public Step {
        if (id.isBlank() || title.isBlank() || action.isBlank() || why.isBlank() || how.isBlank())
            throw new IllegalArgumentException("Incomplete step " + id);
        Objects.requireNonNull(next);
        Objects.requireNonNull(count);
        choices = List.copyOf(choices);
    }

    public static Step of(String id, String title, String action, String count, String why, String how, String next) {
        return new Step(id, title, action, count, why, how, next, null, 0, List.of(), Tone.NORMAL);
    }

    public Step with(Choice... choices) {
        return new Step(id, title, action, count, why, how, next, recipe, batches, List.of(choices), tone);
    }

    public Step craft(Formula formula, int times) {
        return new Step(id, title, action, count, why, how, next, formula, times, choices, tone);
    }

    public Step as(Tone tone) {
        return new Step(id, title, action, count, why, how, next, recipe, batches, choices, tone);
    }

    public String materialLine(Bag bag) {
        if (recipe == null) return "";
        StringBuilder out = new StringBuilder();
        recipe.needs(batches).forEach((item, n) -> {
            if (!out.isEmpty()) out.append("  ");
            out.append(item.label).append(" ").append(bag.count(item)).append("/").append(n);
        });
        return out.toString();
    }
}
