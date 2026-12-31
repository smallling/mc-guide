package io.github.smallling.mcguide.guide;

/** Evaluated every client tick even when ordinary inventory evaluation is throttled. */
public final class Safety {
    public enum Ailment { NONE, POISON, WITHER }

    public record Vitals(float health, float maxHealth, int air, int maxAir, boolean submerged,
                         boolean burning, boolean dragonBreath, boolean inLava, Ailment ailment) {
        public Vitals(float health, float maxHealth, int air, int maxAir, boolean submerged, boolean burning,
                      boolean dragonBreath, boolean inLava) {
            this(health, maxHealth, air, maxAir, submerged, burning, dragonBreath, inLava, Ailment.NONE);
        }
        public Vitals(float health, float maxHealth, int air, int maxAir, boolean submerged, boolean burning,
                      boolean dragonBreath) {
            this(health, maxHealth, air, maxAir, submerged, burning, dragonBreath, false);
        }
        public Vitals(float health, float maxHealth, int air, int maxAir, boolean submerged, boolean burning) {
            this(health, maxHealth, air, maxAir, submerged, burning, false);
        }
    }
    private static final Step BREATH = warning("breath", "先离开紫色龙息，再补给", "附近有末影龙留下的紫雾",
            "留意脚下，向没有紫雾的安全地面移动。不要停在雾里吃东西或举盾。");
    private static final Step AIR = warning("air", "先找能呼吸的地方", "氧气正在降低",
            "沿安全路线浮出水面或回到空气处，避免在水下停留。");
    private static final Step LAVA = Step.of("danger.lava", "先保安全", "按住跳跃上浮，游向能上岸的低处", "",
            "身体正在接触熔岩。", "能用抗火药水就尽快用。按住跳跃并朝安全边缘移动，留意头顶障碍。下界不能靠放水脱险。",
            "上岸后先离开边缘，仍在燃烧时尽快灭火。").as(Step.Tone.ALERT);
    private static final Step FIRE = warning("fire", "离开火源，到掩体后灭火", "正在燃烧",
            "先离开火焰或熔岩，躲开下一轮攻击。主世界可在安全的浅水里灭火。下界别依赖放水，退到有顶盖的掩体后及时进食。");
    private static final Step HURT = warning("hurt", "先脱险，找掩体", "生命值偏低且刚刚受伤",
            "拉开与危险的距离，先找安全退路，再处理合成和补给。");
    private static final Step POISON = effect("poison", "中毒了，先到掩体后躲避攻击", "中毒期间还会掉血",
            "躲到实心方块后，避开下一击。安全后可喝蜂蜜瓶解毒，或等效果结束再恢复。");
    private static final Step WITHER = effect("wither", "凋零会致命，先脱离战斗", "凋零期间会持续掉血",
            "先躲到掩体后，尽快回血。牛奶能解除凋零，也会清除抗火等有益效果。");

    private Vitals last;
    private long lastHit = -1000;
    private boolean airDanger, hurtDanger;
    private Step warning;
    private int clearTicks;

    public Step tick(Vitals now, long tick) {
        if (!now.submerged() || now.air() > now.maxAir() * .5) airDanger = false;
        else if (last != null && now.air() <= now.maxAir() * .2 && now.air() < last.air()) airDanger = true;
        if (last != null && now.health() < last.health()) {
            // Slow ranged attacks can be more than three seconds apart. A fresh hit at
            // critical health should interrupt crafting even without another recent hit.
            if (now.health() <= now.maxHealth() * .15f
                    || now.health() <= now.maxHealth() * .3f
                    && (tick - lastHit <= 60 || last.health() - now.health() >= now.maxHealth() * .3f)) {
                hurtDanger = true;
            }
            lastHit = tick;
        }
        if (now.health() > now.maxHealth() * .3f || tick - lastHit > 60) hurtDanger = false;
        last = now;
        Step next = airDanger ? AIR : now.inLava() ? LAVA : now.dragonBreath() ? BREATH
                : now.burning() ? FIRE : now.ailment() == Ailment.WITHER ? WITHER
                : now.ailment() == Ailment.POISON ? POISON : hurtDanger ? HURT : null;
        if (next != null) {
            warning = next;
            clearTicks = 0;
        } else if (warning == LAVA || warning == POISON || warning == WITHER
                || warning != null && ++clearTicks >= 60) {
            // Once clear of the fluid, jumping may push a player off a narrow ledge.
            // Likewise do not recommend consuming a remedy for an expired effect.
            warning = null;
        }
        return warning;
    }

    enum DropRisk {
        UNKNOWN("", "不能确定物品是否仍在，请先评估路线。", "确认路线后再出发",
                "带上食物和装备，过桥先清怪、补护栏。掉落物可能已经消失，确认安全再靠近。"),
        FIRE("此前着火", "这次倒下前仍在燃烧，物品可能已烧毁。危险时先补给。", "先检查上方和脚下的火源",
                "带上食物和盾牌，用不燃方块搭掩体。躲开攻击、扑灭地火再靠近，物品可能已烧毁。"),
        LAVA("此前接触熔岩", "倒下前接触过熔岩，物品可能已烧毁。别直接跳下去。", "停在岸边，先找安全的退路",
                "用不燃方块补路和护栏，遇到流动的熔岩先隔断。物品可能已烧毁，别冒险下潜。");

        final String label, warning, action, how;

        DropRisk(String label, String warning, String action, String how) {
            this.label = label;
            this.warning = warning;
            this.action = action;
            this.how = how;
        }
    }

    // Only the last live sample counts. A warning can outlast contact with its source.
    DropRisk dropRisk() {
        if (last == null) return DropRisk.UNKNOWN;
        if (last.inLava()) return DropRisk.LAVA;
        return last.burning() ? DropRisk.FIRE : DropRisk.UNKNOWN;
    }

    boolean needsRecovery(boolean inEnd) {
        // Leave more time to heal before the next breath or launch. The urgent
        // injury warning has separate thresholds and still requires damage.
        return last != null && last.health() > 0 && last.health() <= last.maxHealth() * (inEnd ? .5f : .3f);
    }

    boolean criticalHealth() {
        return last != null && last.health() > 0 && last.health() <= last.maxHealth() * .15f;
    }

    public void reset() {
        warning = null;
        last = null;
        lastHit = -1000;
        airDanger = hurtDanger = false;
        clearTicks = 0;
    }

    private static Step effect(String id, String action, String reason, String how) {
        return Step.of("danger." + id, "先保安全", action, "", reason, how,
                "效果解除后，确认周围安全再继续。").as(Step.Tone.ALERT);
    }

    private static Step warning(String id, String action, String reason, String how) {
        return Step.of("danger." + id, "先保安全", action, "", reason, how,
                "安全持续 3 秒后，根据最新状态接着走。").as(Step.Tone.ALERT);
    }
}
