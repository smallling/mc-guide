package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.projects.Blueprint.Pos;

/** One explicit site. Only user choices are persistent. No transient observations survive a reload. */
final class Progress {
    int phase, checked, alternative, turns;
    boolean xp;
    Pos origin, far, exit;
    BuildMark construction;
    // Absent in older saves. Never serialize sampled blocks or a player's inventory.
    private ProjectionView view;
    ProjectionView view() { return view == null ? ProjectionView.DEFAULT : view; }
    void view(ProjectionView next) { view = next; }

    // Only an explicit choice in the trading hall writes this field. Older sites stay unassigned.
    private String[] counters;

    void assign(int bay, TradeGuide.Job job) {
        if (counters == null) counters = new String[3];
        counters[bay] = job == null ? null : job.block();
    }

    TradeGuide.Job job(int bay) {
        return counters == null ? null : TradeGuide.byBlock(counters[bay]);
    }

    private boolean validCounters(Project project) {
        if (counters == null) return true;
        if (!project.id().equals("trade_hall") || counters.length != 3) return false;
        for (String block : counters) if (block != null && TradeGuide.byBlock(block) == null) return false;
        return true;
    }

    boolean valid(Project project) {
        int limit = 1 << project.stages().size();
        return phase >= 0 && phase < project.stages().size() && turns >= 0 && turns < 4
                && checked >= 0 && checked < limit && alternative >= 0 && alternative < limit
                && (checked & alternative) == 0 && (origin == null || origin.valid())
                && (far == null || far.valid()) && (exit == null || exit.valid())
                && (view == null || view.valid()) && validCounters(project) && (construction == null || construction.valid(project));
    }

    boolean complete(Project project) { return count() == project.stages().size(); }
    int count() { return Integer.bitCount(checked | alternative); }
    boolean passed(int index) { return (checked & 1 << index) != 0; }
    boolean replaced(int index) { return (alternative & 1 << index) != 0; }
    void undo() { checked &= ~(1 << phase); alternative &= ~(1 << phase); }

    void confirm(Project project, boolean other) {
        undo();
        if (other) alternative |= 1 << phase;
        else checked |= 1 << phase;
        if (!complete(project)) {
            do phase = (phase + 1) % project.stages().size();
            while (passed(phase) || replaced(phase));
        }
    }

    void relocate(Pos anchor, int rotation) {
        if (!anchor.equals(origin) || turns != rotation) {
            phase = checked = alternative = 0;
            origin = anchor;
            turns = rotation;
            far = exit = null;
        }
    }
}
