package io.github.smallling.mcguide.guide;

import java.util.EnumSet;

/** Per player and save. Historical knowledge must never be treated as current inventory. */
public final class Profile {
    public enum Mark {
        STARTED, TABLE, STONE_TOOLS, IRON_TOOLS, SHIELD, BASE, NETHER, FORTRESS,
        STRONGHOLD, PORTAL_LIT, END, DRAGON, TRADED, ENCHANTED, FARMED, BUILT, EXPLORED
    }
    public enum Corner {
        TOP_LEFT("左上"), TOP_RIGHT("右上"), BOTTOM_LEFT("左下"), BOTTOM_RIGHT("右下");
        public final String label;
        Corner(String label) { this.label = label; }
    }

    private final EnumSet<Mark> marks = EnumSet.noneOf(Mark.class);
    private Goal goal = Goal.AUTO;
    private Corner corner = Corner.TOP_LEFT;
    private boolean silent;
    private boolean alerts = true;
    private boolean spoilers = true;
    private long revision;

    public boolean knows(Mark mark) { return marks.contains(mark); }
    public EnumSet<Mark> marks() { return marks.clone(); }
    public Goal goal() { return goal; }
    public boolean silent() { return silent; }
    public boolean alerts() { return alerts; }
    public boolean spoilers() { return spoilers; }
    public Corner corner() { return corner; }
    public long revision() { return revision; }

    public void mark(Mark mark) { if (marks.add(mark)) revision++; }
    public void forget(Mark mark) { if (marks.remove(mark)) revision++; }
    public void select(Goal goal) { this.goal = java.util.Objects.requireNonNull(goal); revision++; }
    public void silent(boolean value) { silent = value; revision++; }
    public void alerts(boolean value) { alerts = value; revision++; }
    public void spoilers(boolean value) { spoilers = value; revision++; }
    public void corner(Corner value) { corner = java.util.Objects.requireNonNull(value); revision++; }

    public void observe(Observation s) {
        if (!s.inventoryEmpty()) mark(Mark.STARTED);
        if (s.has(Kind.CRAFTING_TABLE) || s.focus() == Observation.Focus.TABLE) mark(Mark.TABLE);
        if (s.has(Kind.MINE_IRON)) mark(Mark.STONE_TOOLS);
        if (s.has(Kind.MINE_DIAMOND)) mark(Mark.IRON_TOOLS);
        if (s.has(Kind.SHIELD)) mark(Mark.SHIELD);
        if (s.dimension() == Observation.Dimension.NETHER) mark(Mark.NETHER);
        if (s.dimension() == Observation.Dimension.END) mark(Mark.END);
        if (s.focus() == Observation.Focus.FRAME || s.focus() == Observation.Focus.FILLED_FRAME)
            mark(Mark.STRONGHOLD);
        if (s.overworld() && s.focus() == Observation.Focus.END_PORTAL) mark(Mark.PORTAL_LIT);
    }
}
