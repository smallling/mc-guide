package io.github.smallling.mcguide.guide;

import java.util.Optional;
import static io.github.smallling.mcguide.guide.Step.Choice;
import static io.github.smallling.mcguide.guide.Profile.Mark;

/** One session per connection. All mutation happens on the client thread. */
public final class GuideSession {
    /** Confirmed local interactions since the last inventory sample. */
    public record Placements(int obsidian, int eyes, boolean launchedEye) {
        public Placements(int obsidian, int eyes) { this(obsidian, eyes, false); }
        public static final Placements NONE = new Placements(0, 0);
    }

    private final Profile profile;
    private final Route route = new Route();
    private final Safety safety = new Safety();
    private Observation last;
    private Observation beforeDeath;
    private boolean dead, recovering, reclaim, refitting;
    private boolean fireBeforeDeath, recoveryFire;
    // Session only. A second loss on the way back should not erase the first location.
    private String deathPlace = "", earlierPlace = "";
    private Step alert, normal;
    private long tick, since, snoozeUntil;
    private String snoozed = "";
    private boolean skipped;
    private boolean observedOverworldBeforeFortress;
    private long eyeRecoveryUntil;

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
        if (route.nightCooldown > 0) route.nightCooldown--;
        if (snoozeUntil == tick) {
            since = tick;
            snoozed = "";
            snoozeUntil = 0;
        }
        alert = safety.tick(vitals, tick);
    }

    public void die() {
        if (!dead) {
            beforeDeath = last;
            // The final live tick can warn about fire, but cannot identify the cause of death.
            fireBeforeDeath = safety.wasBurning();
        }
        dead = true;
        alert = normal = null;
        safety.reset();
        route.leaveArea();
        route.leaveBuildSite();
        route.followingEye = route.checkEyes = route.checkObsidian = false;
        route.nightCooldown = 0;
    }

    private void finishRecovery() {
        recovering = reclaim = refitting = recoveryFire = false;
        deathPlace = earlierPlace = "";
    }

    /** Clear both text entries without changing the player's recovery decision. */
    public void forgetDeathLocations() {
        if (deathPlace.isBlank() && earlierPlace.isBlank()) return;
        deathPlace = earlierPlace = "";
        if (refitting) recalculate(true);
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
        update(now, lastDeath, Placements.NONE);
    }

    public void update(Observation now, Optional<String> lastDeath, Placements placed) {
        if (last != null && last.dimension() != now.dimension()) changeDimension();
        // A first sync on a loaded save says nothing about the player's current location.
        // A new advancement after an Overworld visit can arrive on the first Nether tick.
        if (now.overworld()) observedOverworldBeforeFortress = !profile.knows(Mark.FORTRESS);
        if (observedOverworldBeforeFortress && now.dimension() == Observation.Dimension.NETHER
                && profile.knows(Mark.FORTRESS)) {
            route.freshFortress = true;
            observedOverworldBeforeFortress = false;
        }
        if (dead) {
            dead = false;
            // Empty-handed and keep-inventory deaths leave an unfinished recovery intact.
            if (profile.goal() == Goal.FREE) finishRecovery();
            else if (beforeDeath != null && (now.occupiedSlots() < beforeDeath.occupiedSlots()
                    || beforeDeath.has(Kind.MINE_DIAMOND) && !now.has(Kind.MINE_DIAMOND))) {
                String location = lastDeath.orElse("");
                if (!deathPlace.isBlank() && !deathPlace.equals(location)) earlierPlace = deathPlace;
                if (earlierPlace.equals(location)) earlierPlace = "";
                deathPlace = location;
                recoveryFire = fireBeforeDeath;
                recovering = true;
                reclaim = refitting = false;
            }
            beforeDeath = null;
        }
        if (now.time() < 11000 && last != null && last.time() >= 11000) route.settled = false;
        // A shaft open to the sky can alternate between exposed and sheltered on every cut.
        // Resume the route as soon as covered. Only a repeat automatic dusk tip is delayed.
        if (!now.overworld() || now.time() < 11000 || now.time() > 13000) route.nightCooldown = 0;
        else if (!now.outside() && last != null && last.outside() && profile.goal() == Goal.AUTO
                && normal != null && normal.id().equals("night.shelter")) route.nightCooldown = 40 * 20;
        if (now.focus() == Observation.Focus.TABLE) {
            route.table = true;
            route.makeTable = false;
        }
        if (now.furnace() != null || now.focus() == Observation.Focus.FURNACE ||
                now.focus() == Observation.Focus.BLAST_FURNACE) {
            route.furnace = true;
            route.makeFurnace = false;
        }
        if (now.furnace() != null) {
            var furnace = now.furnace();
            route.checkFurnace = furnace.raw() > 0 || furnace.iron() > 0;
            // A closed UI cannot tell us if a meal has finished cooking or been removed.
            route.otherSmelt = !route.checkFurnace && (!furnace.inputEmpty() || !furnace.outputEmpty());
        }
        if (last != null && now.count(Kind.IRON_INGOT) > last.count(Kind.IRON_INGOT)
                && now.furnace() == null) route.checkFurnace = false;
        if (last != null && now.overworld() && normal != null && normal.id().equals("portal.build")
                && placed.obsidian() > 0 && last.count(Kind.OBSIDIAN) >= 10
                && last.count(Kind.OBSIDIAN) - now.count(Kind.OBSIDIAN) == placed.obsidian())
            route.building = true;
        // Do not assume which container, teammate or drop received the blocks.
        if (now.count(Kind.OBSIDIAN) >= 10 || route.building) route.checkObsidian = false;
        else if (last != null && last.count(Kind.OBSIDIAN) >= 10 && now.overworld()
                && normal != null && normal.id().equals("portal.build")) route.checkObsidian = true;
        if (now.focus() == Observation.Focus.PORTAL && now.overworld()) {
            route.portal = true;
            route.building = false;
        }
        if (now.focus() == Observation.Focus.FRAME || now.focus() == Observation.Focus.FILLED_FRAME)
            route.stronghold = true;
        // An advancement arriving during a search is different from loading an old save.
        if (last != null && now.overworld() && normal != null && route.phase == 0
                && (normal.id().equals("eyes.follow") || normal.id().equals("eyes.trace"))
                && profile.knows(Mark.STRONGHOLD)) route.stronghold = true;
        // The inventory decrement and spawn packet can land in adjacent samples.
        if (last != null && placed.launchedEye() && now.overworld() && route.slots < 0) {
            route.followingEye = true;
            eyeRecoveryUntil = tick + 160;
        }
        if (route.stronghold || tick >= eyeRecoveryUntil && !now.has(Kind.ENDER_EYE)) route.followingEye = false;
        // Losing a previously complete search stack can mean storage or a hand-off.
        // Only a confirmed launch should lead to following an eye.
        if (route.stronghold || route.slots >= 0 || route.followingEye
                || now.count(Kind.ENDER_EYE) >= route.searchEyes) route.checkEyes = false;
        else if (normal != null && normal.id().equals("eyes.trace") && last != null
                && now.overworld() && last.count(Kind.ENDER_EYE) >= route.searchEyes)
            route.checkEyes = true;
        if (last != null && route.slots > 0) {
            int spent = last.count(Kind.ENDER_EYE) - now.count(Kind.ENDER_EYE);
            if (spent > 0) {
                // A lost or stored item is not evidence. Even the last confirmed insert
                // cannot prove that the player counted correctly or the portal opened.
                route.verifyPortal = spent == placed.eyes() && spent == route.slots;
                route.slots = spent == placed.eyes() && spent < route.slots ? route.slots - spent : -1;
                if (route.slots > 0) route.powderTarget = route.slots;
            }
        }
        if (now.focus() == Observation.Focus.END_PORTAL && now.overworld()) {
            route.slots = 0;
            route.verifyPortal = false;
        }
        // Offer the exit on this trip only. A later visit may be for an End city.
        if (now.dimension() == Observation.Dimension.END && !profile.knows(Mark.DRAGON))
            route.dragonAttempt = true;
        // Re-entering after death warrants a landing check, but not another crystal
        // tutorial unless a crystal is actually seen or the player changes goals.
        if (now.dimension() == Observation.Dimension.END && now.focus() == Observation.Focus.CRYSTAL)
            route.crystalsHandled = false;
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
        if (refitting && last.has(Kind.MINE_DIAMOND)) finishRecovery();
        Step next = refitting ? Guide.suggestFor(last, profile, route, Goal.MINING)
                : Guide.suggest(last, profile, route);
        if (next != null && (next.id().equals("craft.ender_eye") || next.id().equals("craft.blaze_powder")
                || next.id().equals("eyes.trace") || next.id().equals("eyes.fill"))) route.restock = false;
        // Normal advice, not a permanent alert. Do not override a recovery decision,
        // a selected goal, a verified exit or the player's choice to explore freely.
        if (!refitting && !recovering && profile.goal() == Goal.AUTO && !profile.knows(Mark.DRAGON)
                && !last.peaceful() && safety.lowHealth()) {
            next = Guide.lowHealth(last, next, safety.criticalHealth());
        }
        if (refitting && next != null) {
            var choices = new java.util.ArrayList<>(next.choices());
            if (!deathPlace.isBlank() || !earlierPlace.isBlank()) choices.add(Choice.RECLAIM);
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
            String place = deathPlace.isBlank() ? "死亡位置未确认" : "死亡地点 " + deathPlace;
            if (!earlierPlace.isBlank()) place += "。较早一次在" + earlierPlace;
            String risk = recoveryFire ? "此前着火" : "";
            if (reclaim) return Step.of("recover.travel", "取回物品",
                    recoveryFire ? "先检查上方和脚下的火源" : "确认路线后再出发", risk,
                    place, recoveryFire
                            ? "备好食物和不燃方块。先隔断流来的熔岩，物品可能已烧毁。"
                            : "带上食物和装备，过桥先清怪、补护栏。掉落物可能已经消失，确认安全再靠近。",
                    "取回后选择接续目标。").with(Choice.RESUME, Choice.REFIT).as(Step.Tone.RECOVERY);
            return Step.of("recover.choose", "重生恢复", "取回物品，还是就地补给？", risk,
                    "重生后随身物资变少了。", place + (recoveryFire
                            ? "。这次倒下前仍在燃烧，物品可能已烧毁。危险时先补给。"
                            : "。不能确定物品是否仍在，请先评估路线。"),
                    "过去达成的里程碑仍然保留。").with(Choice.RECLAIM, Choice.REFIT, Choice.RESUME)
                    .as(Step.Tone.RECOVERY);
        }
        return normal;
    }

    public Step visible() {
        if (profile.silent()) return null;
        Step step = detail();
        if (step == null || step.tone() == Step.Tone.ALERT || step.tone() == Step.Tone.RECOVERY) return step;
        boolean awaitingExit = route.dragonAttempt && step.id().equals("done.DRAGON");
        if (skipped || tick < snoozeUntil || !awaitingExit && step.tone() == Step.Tone.DONE && tick - since > 60)
            return null;
        if (profile.goal() == Goal.AUTO && step.id().equals("wood.log")
                && tick - since > 240 && !profile.knows(Mark.STARTED)) return null;
        if (idle() && tick - since > 1900) return null;
        return step;
    }

    public void select(Goal goal) {
        profile.select(goal);
        route.changeGoal();
        finishRecovery();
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
        route.followingEye = route.checkEyes = false;
        route.verifyPortal = false;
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
                route.furnace = route.checkFurnace = route.otherSmelt = false;
                route.makeFurnace = true;
            }
            case RECLAIM -> {
                if (recovering || refitting) {
                    recovering = reclaim = true;
                    refitting = false;
                }
            }
            case REFIT -> { recovering = reclaim = false; refitting = true; }
            case RESUME -> finishRecovery();
            case PORTAL -> { route.portal = true; route.building = false; }
            case FRAME -> { route.frame = true; route.building = false; }
            case CAST -> { route.cast = true; route.building = route.mine = false; }
            case MINE -> { route.mine = true; route.checkObsidian = route.building = route.cast = false; }
            case FORTRESS -> { profile.mark(Mark.FORTRESS); route.fortress = true; }
            case STRONGHOLD -> {
                profile.mark(Mark.STRONGHOLD);
                route.stronghold = true;
                route.checkEyes = false;
            }
            case SLOTS -> { return; } // UI opens a numeric choice
            case LIT -> slots(0);
            case DRAGON -> profile.mark(Mark.DRAGON);
            case READY -> route.ready = true;
            case RETURN -> route.returnNow = true;
            case RESTOCK -> route.restock = true;
            case RESUPPLY -> route.checkEyes = route.followingEye = false;
            case PEARLS -> {
                route.ready = true;
                route.pearlTrip = true;
                if (route.searchEyes == 1) route.searchEyes = Math.min(16, route.powderTarget);
            }
            case MORE, LESS -> {
                int change = choice == Choice.MORE ? 1 : -1;
                if ((last != null && last.dimension() == Observation.Dimension.NETHER) || profile.goal() == Goal.BLAZE)
                    route.powderTarget = Math.clamp(route.powderTarget + change, 1, 32);
                else {
                    route.searchEyes = Math.clamp(route.searchEyes + change, 1, 16);
                    if (last != null && last.count(Kind.ENDER_EYE) >= route.searchEyes) route.checkEyes = false;
                }
            }
            case FIND -> {
                route.verifyPortal = route.stronghold = false;
                route.slots = -1;
                route.phase = 1;
            }
            case SWAP -> route.checkObsidian = route.building = route.cast = route.mine = route.portal = route.frame = false;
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
            case NEXT, SKIP -> {
                if (choice == Choice.NEXT && normal != null && normal.id().equals("dragon.crystal"))
                    route.crystalsHandled = true;
                else route.phase++;
            }
        }
        resetPrompt();
    }
}
