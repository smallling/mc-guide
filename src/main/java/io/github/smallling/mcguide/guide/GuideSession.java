package io.github.smallling.mcguide.guide;

import java.util.Optional;
import static io.github.smallling.mcguide.guide.Step.Choice;
import static io.github.smallling.mcguide.guide.Profile.Mark;

/** One session per connection. All mutation happens on the client thread. */
public final class GuideSession {
    private final Profile profile;
    private final Route route = new Route();
    private final Safety safety = new Safety();
    private Observation last;
    private Observation beforeDeath;
    private boolean dead, recovering, reclaim, refitting;
    private String deathPlace = "";
    private Step alert, normal;
    private long tick, since, snoozeUntil;
    private String snoozed = "";
    private boolean skipped;

    public GuideSession(Profile profile) { this.profile = profile; }
    public Profile profile() { return profile; }
    public Observation state() { return last; }
    public Route route() { return route; }
    public boolean dangerous() { return alert != null; }
    public boolean interrupted() { return dead || alert != null || recovering || refitting; }
    public boolean idle() { return normal != null && tick - since >= 1800; }
    public long snoozeSeconds() { return Math.max(0, (snoozeUntil - tick + 19) / 20); }

    public void tick(Safety.Vitals vitals) {
        tick++;
        if (snoozeUntil == tick) {
            since = tick;
            snoozed = "";
            snoozeUntil = 0;
        }
        alert = safety.tick(vitals, tick);
    }

    public void die() {
        if (!dead) beforeDeath = last;
        dead = true;
        alert = normal = null;
        safety.reset();
        recovering = reclaim = refitting = false;
        route.leaveArea();
    }

    public void leaveArea() { route.leaveArea(); }

    public void changeDimension() {
        route.changeDimension();
        last = null;
        alert = normal = null;
        safety.reset();
        skipped = false;
    }

    public void update(Observation now, Optional<String> lastDeath) {
        if (last != null && last.dimension() != now.dimension()) changeDimension();
        if (dead) {
            dead = false;
            recovering = profile.goal() != Goal.FREE && beforeDeath != null && (now.occupiedSlots() < beforeDeath.occupiedSlots()
                    || beforeDeath.has(Kind.MINE_DIAMOND) && !now.has(Kind.MINE_DIAMOND));
            deathPlace = lastDeath.orElse("");
            beforeDeath = null;
        }
        if (now.time() < 11000 && last != null && last.time() >= 11000) route.settled = false;
        if (now.focus() == Observation.Focus.TABLE) {
            route.table = true;
            route.makeTable = false;
        }
        if (now.furnace() != null || now.focus() == Observation.Focus.FURNACE ||
                now.focus() == Observation.Focus.BLAST_FURNACE) {
            route.furnace = true;
            route.makeFurnace = false;
        }
        if (now.furnace() != null)
            route.checkFurnace = now.furnace().raw() > 0 || now.furnace().iron() > 0;
        if (last != null && now.count(Kind.IRON_INGOT) > last.count(Kind.IRON_INGOT)
                && now.furnace() == null) route.checkFurnace = false;
        if (now.focus() == Observation.Focus.PORTAL && now.overworld()) route.portal = true;
        if (now.focus() == Observation.Focus.FRAME || now.focus() == Observation.Focus.FILLED_FRAME)
            route.stronghold = true;
        // Losing an eye could mean placement, dropping or storage. It is not proof of filling a frame.
        if (last != null && route.slots > 0 && now.count(Kind.ENDER_EYE) < last.count(Kind.ENDER_EYE))
            route.slots = -1;
        if (now.focus() == Observation.Focus.END_PORTAL && now.overworld()) route.slots = 0;
        // A detour ends as soon as its purpose is met. Never pin automatic mode to a completed goal.
        if (route.alternate.equals("mining") && now.has(Kind.SHIELD)
                || route.alternate.equals("shield") && now.has(Kind.MINE_DIAMOND)
                || route.alternate.equals("fuel") && now.has(Kind.FUEL)) route.alternate = "";
        profile.observe(now);
        last = now;
        recalculate(false);
    }

    private void recalculate(boolean force) {
        if (last == null) return;
        if (refitting && last.has(Kind.MINE_DIAMOND)) refitting = false;
        Step next = refitting ? Guide.suggestFor(last, profile, route, Goal.MINING)
                : Guide.suggest(last, profile, route);
        if (refitting && next != null) {
            var choices = new java.util.ArrayList<>(next.choices());
            choices.add(Choice.RESUME);
            next = next.with(choices.toArray(Choice[]::new)).as(Step.Tone.RECOVERY);
        }
        if (next != null && next.id().equals("night.shelter") && normal != null
                && !normal.id().equals(next.id()) && tick - since < 80 && !force) return;
        if (normal == null || next == null || !normal.id().equals(next.id())) {
            since = tick;
            skipped = false;
        }
        if (next == null || !next.id().equals(snoozed)) { snoozed = ""; snoozeUntil = 0; }
        if (normal != null && next != null && !normal.count().equals(next.count())) since = tick;
        normal = next;
    }

    /** Detail remains available when the user has only hidden the overlay. */
    public Step detail() {
        if (dead || last == null) return null;
        if (alert != null) return profile.alerts() ? alert : null;
        if (profile.goal() == Goal.FREE) return null;
        if (recovering) {
            String place = deathPlace.isBlank() ? "死亡位置未确认" : deathPlace;
            if (reclaim) return Step.of("recover.travel", "取回物品", "确认路线后再出发", "",
                    place, "先准备食物和必要装备。掉落物可能已经消失，确认安全再靠近。",
                    "取回后选择接续目标。").with(Choice.RESUME, Choice.REFIT).as(Step.Tone.RECOVERY);
            return Step.of("recover.choose", "重生恢复", "取回物品，还是就地补给？", "",
                    "重生后随身物资变少了。", place + "。不能确定物品是否仍在，请先评估路线。",
                    "过去达成的里程碑仍然保留。").with(Choice.RECLAIM, Choice.REFIT, Choice.RESUME)
                    .as(Step.Tone.RECOVERY);
        }
        return normal;
    }

    public Step visible() {
        if (profile.silent()) return null;
        Step step = detail();
        if (step == null || step.tone() == Step.Tone.ALERT || step.tone() == Step.Tone.RECOVERY) return step;
        if (skipped || tick < snoozeUntil || step.tone() == Step.Tone.DONE && tick - since > 60) return null;
        if (profile.goal() == Goal.AUTO && step.id().equals("wood.log")
                && tick - since > 240 && !profile.knows(Mark.STARTED)) return null;
        if (idle() && tick - since > 1900) return null;
        return step;
    }

    public void select(Goal goal) {
        profile.select(goal);
        route.changeGoal();
        recovering = reclaim = refitting = false;
        resetPrompt();
    }

    public void snooze() {
        if (normal == null) return;
        snoozed = normal.id();
        snoozeUntil = tick + 6000;
        since = tick;
    }

    public void resetPrompt() {
        snoozed = "";
        snoozeUntil = 0;
        skipped = false;
        since = tick;
        recalculate(true);
    }

    public boolean alternate() {
        if (normal == null || alert != null || recovering) return false;
        if (normal.id().equals("fuel")) route.alternate = "fuel";
        else if (normal.id().equals("fuel.charcoal")) route.alternate = "";
        else if (profile.goal() == Goal.AUTO && normal.title().equals("准备下矿")
                && !last.has(Kind.SHIELD)) route.alternate = "mining";
        else if (profile.goal() == Goal.AUTO && normal.title().equals(Goal.SHIELD.title)
                && !last.has(Kind.MINE_DIAMOND)) route.alternate = "shield";
        else { skipped = true; return false; }
        resetPrompt();
        return true;
    }

    public void slots(int n) {
        if (n < -1 || n > 12) throw new IllegalArgumentException("Invalid slot count");
        route.slots = n;
        if (n >= 0) {
            profile.mark(Mark.STRONGHOLD);
            route.stronghold = true;
        }
        if (n == 0) profile.mark(Mark.PORTAL_LIT);
        else profile.forget(Mark.PORTAL_LIT);
        if (n > 0) {
            // A dimension switch clears the observed site, but retain the player's chosen supply target.
            route.powderTarget = n;
        }
        resetPrompt();
    }

    public void choose(Choice choice) {
        switch (choice) {
            case BASE -> { profile.mark(Mark.BASE); route.settled = true; }
            case SAFE_NIGHT -> route.settled = true;
            case LOOKUP -> route.table = true;
            case FURNACE -> route.furnace = true;
            case NEW_TABLE -> { route.table = false; route.makeTable = true; }
            case NEW_FURNACE -> {
                route.furnace = route.checkFurnace = false;
                route.makeFurnace = true;
            }
            case RECLAIM -> reclaim = true;
            case REFIT -> { recovering = reclaim = false; refitting = true; }
            case RESUME -> recovering = reclaim = refitting = false;
            case PORTAL -> route.portal = true;
            case FRAME -> route.frame = true;
            case CAST -> { route.cast = true; route.mine = false; }
            case MINE -> { route.mine = true; route.cast = false; }
            case FORTRESS -> { profile.mark(Mark.FORTRESS); route.fortress = true; }
            case STRONGHOLD -> { profile.mark(Mark.STRONGHOLD); route.stronghold = true; }
            case SLOTS -> { return; } // UI opens a numeric choice
            case LIT -> slots(0);
            case DRAGON -> profile.mark(Mark.DRAGON);
            case READY -> route.ready = true;
            case RETURN -> route.returnNow = true;
            case MORE, LESS -> {
                int change = choice == Choice.MORE ? 1 : -1;
                if ((last != null && last.dimension() == Observation.Dimension.NETHER) || profile.goal() == Goal.BLAZE)
                    route.powderTarget = Math.clamp(route.powderTarget + change, 1, 32);
                else route.searchEyes = Math.clamp(route.searchEyes + change, 1, 16);
            }
            case FIND -> {
                route.stronghold = false;
                route.slots = -1;
                route.phase = 1;
            }
            case SWAP -> route.cast = route.mine = route.portal = route.frame = false;
            case FINISH -> {
                switch (profile.goal()) {
                    case FARM -> profile.mark(Mark.FARMED);
                    case TRADE -> profile.mark(Mark.TRADED);
                    case BUILD -> profile.mark(Mark.BUILT);
                    case EXPLORE -> profile.mark(Mark.EXPLORED);
                    default -> { }
                }
                select(Goal.FREE);
                return;
            }
            case NEXT, SKIP -> route.phase++;
        }
        resetPrompt();
    }
}
