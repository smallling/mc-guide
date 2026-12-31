package io.github.smallling.mcguide.projects;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.BuildProbe.State;

/** One live construction. Only the drawing and explicit survey targets are indexed, never the world. */
final class Projection {
    static final int RANGE = 64;
    static final int PROBES = 28;
    private static final int MAX_AGE = 40;
    private static final int VISITS = 512;
    private static final Pos[] SIDES = {new Pos(-1,0,0), new Pos(1,0,0), new Pos(0,-1,0),
            new Pos(0,1,0), new Pos(0,0,-1), new Pos(0,0,1)};

    interface Probe {
        BuildProbe.Reading read(int step, Pos pos);
    }

    /** Rotate the artwork about the middle of the anchor, not the corner of the grid. */
    record Part(float x, float y, float z, float x1, float y1, float z1, int color, int surface) {
        static Part turn(int[] box, int turns) {
            int x=box[1], z=box[3], w=box[4], d=box[6];
            for (int r=0;r<turns;r++) {
                int u=x, v=w;
                x=16-z-d; z=u; w=d; d=v;
            }
            return new Part(x/16f,box[2]/16f,z/16f,(x+w)/16f,(box[2]+box[5])/16f,(z+d)/16f,box[7],box[8]);
        }
        boolean full() { return x1-x==1 && y1-y==1 && z1-z==1; }
    }

    enum Ink { HIDE, PLAN, MISSING, ERROR }

    static final class Cell {
        final int step;
        final Pos offset, pos;
        final boolean air, multiple;
        final BuildProbe.Detail allowed;
        private boolean soil;
        final List<Part> parts = new ArrayList<>(1);
        final Cell[] next = new Cell[6];
        boolean solid;
        private int sampled = -MAX_AGE;
        private BuildProbe.Reading reading = BuildProbe.UNKNOWN;

        Cell(BuildPlan plan, BuildMark mark, int step, boolean multiple) {
            this.step = step;
            var c = plan.at(step);
            offset = c.at().turn(mark.turns());
            pos = mark.origin().plus(offset);
            air = c.tile() == Tile.AIR;
            this.multiple = multiple;
            // Some clearance instructions deliberately precede running water or a lit portal.
            // The active instruction still verifies air, only the end-state drawing accepts these.
            var at=c.at();
            if (air && plan.id().equals("spawner") && at.y()==-2 && Math.abs(at.x())<=4 && at.z()>=-3 && at.z()<=3)
                allowed=BuildProbe.Detail.FLOW;
            else if (air && plan.id().equals("portal_hub") && at.z()==0 && at.x()>=0 && at.x()<=1
                    && at.y()>=1 && at.y()<=3) allowed=BuildProbe.Detail.PORTAL;
            else allowed=BuildProbe.Detail.NORMAL;
        }

        double distanceSquared(double x, double y, double z) {
            double dx = pos.x()+.5-x, dy = pos.y()+.5-y, dz = pos.z()+.5-z;
            return dx*dx + dy*dy + dz*dz;
        }

        void set(int tick, int cursor, BuildProbe.Reading result) {
            // A scaffold due for removal, or soil not yet hoed, is not a mistake.
            soil = result.detail()==BuildProbe.Detail.TILL;
            if (allowed!=BuildProbe.Detail.NORMAL && result.detail()==allowed) reading=BuildProbe.MATCH;
            else reading = multiple && cursor < step && result.problem() ? BuildProbe.UNKNOWN : result;
            sampled = tick;
        }
    }

    record Counts(int matching, int missing, int wrong, int unknown, int firstError) {}

    final Pos origin;
    final Cell[] cells;
    private final Cell[] byStep;
    private final HashMap<Integer,Cell> soilBases = new HashMap<>();
    private final HashMap<Pos,Cell> byPosition = new HashMap<>();
    private int scan, tick;
    private double previousX = Double.POSITIVE_INFINITY, previousY, previousZ;
    private double eyeX, eyeY, eyeZ;
    private int selected;
    private ProjectionView view = ProjectionView.DEFAULT;
    final BuildPlan plan;
    final int turns;

    Projection(BuildPlan plan, BuildMark mark) {
        this.plan = plan;
        origin = mark.origin();
        turns = mark.turns();
        var last = PlanModel.lastSteps(plan);
        var earlier = new java.util.HashSet<Pos>();
        byStep = new Cell[plan.length()];
        cells = new Cell[last.size()];
        int n = 0;
        for (int i=0;i<plan.length();i++) {
            var c = plan.at(i);
            if (c.tile()==Tile.CHECK) continue;
            if (last.get(c.at()) != i) { earlier.add(c.at()); continue; }
            var cell = new Cell(plan, mark, i, earlier.contains(c.at()));
            byStep[i] = cells[n++] = cell;
            byPosition.put(cell.pos, cell);
        }
        for (int i=0;i<plan.length();i++) {
            var c=plan.at(i);
            if (c.tile()==Tile.DIRT && plan.at(last.get(c.at())).tile()==Tile.FARMLAND)
                soilBases.put(i,byStep[last.get(c.at())]);
        }
        for (int[] box : PlanModel.build(plan, last)) {
            var part = Part.turn(box, mark.turns());
            Cell cell = byStep[box[0]];
            cell.parts.add(part);
            cell.solid |= part.full();
        }
        for (var cell : cells) {
            for (int d=0;d<6;d++) {
                var neighbor = byPosition.get(cell.pos.plus(SIDES[d]));
                if (neighbor != null && neighbor.solid) cell.next[d] = neighbor;
            }
        }
    }

    Cell at(Pos pos) { return byPosition.get(pos); }

    int height() { return selected; }
    ProjectionView view() { return view; }

    void select(ProjectionView settings, int cursor) {
        view = settings;
        selected = settings.height(plan, cursor);
    }

    boolean includes(int y) { return view.includes(y, selected); }

    void invalidate() { tick += MAX_AGE; }

    // Cost is independent of FPS. Skip distant/other-layer cells before any world call.
    int sample(double x, double y, double z, int cursor, Probe probe) {
        return sample(x,y,z,cursor,null,probe);
    }

    int sample(double x, double y, double z, int cursor, Cell aim, Probe probe) {
        tick++;
        eyeX=x; eyeY=y; eyeZ=z;
        double dx=x-previousX, dy=y-previousY, dz=z-previousZ;
        if (dx*dx+dy*dy+dz*dz>2.25) {
            invalidate();
            previousX=x; previousY=y; previousZ=z;
        }
        int probes=0;
        Cell focus = byStep[cursor];
        if (focus!=null && includes(focus.offset.y()) && focus.distanceSquared(x,y,z)<=100) {
            focus.set(tick, cursor, probe.read(cursor, focus.pos));
            probes++;
        }
        if (aim!=null && aim!=focus && includes(aim.offset.y()) && aim.distanceSquared(x,y,z)<=100) {
            aim.set(tick, cursor, probe.read(aim.step, aim.pos));
            probes++;
        }
        for (int i=0, limit=Math.min(cells.length,VISITS); i<limit && probes<PROBES; i++) {
            var cell=cells[scan];
            if (++scan==cells.length) scan=0;
            if (cell==focus || !includes(cell.offset.y()) || cell.distanceSquared(x,y,z)>100
                    || tick-cell.sampled < 3) continue;
            cell.set(tick, cursor, probe.read(cell.step, cell.pos));
            probes++;
        }
        return probes;
    }

    private boolean recent(Cell cell) {
        return tick-cell.sampled < MAX_AGE && cell.distanceSquared(eyeX,eyeY,eyeZ)<=100;
    }

    BuildProbe.Reading reading(Cell cell) {
        return recent(cell) ? cell.reading : BuildProbe.UNKNOWN;
    }

    boolean matched(int i) {
        if (byStep[i]!=null) return reading(byStep[i]).state()==State.FIT;
        var tilled=soilBases.get(i);
        return tilled!=null && recent(tilled) && (tilled.reading.state()==State.FIT || tilled.soil);
    }

    Ink ink(Cell cell) {
        if (!includes(cell.offset.y())) return Ink.HIDE;
        var result = reading(cell);
        if (result.problem()) return Ink.ERROR;
        if (cell.air || view.filter()==ProjectionView.Filter.ERRORS) return Ink.HIDE;
        if (result.state()==State.EMPTY) return Ink.MISSING;
        if (result.state()==State.FIT || view.filter()==ProjectionView.Filter.DIFFERENCES) return Ink.HIDE;
        return Ink.PLAN;
    }

    Counts counts(ProjectionView settings, int cursor) {
        int y=settings.height(plan,cursor), fit=0, missing=0, wrong=0, unknown=0, first=-1;
        for (Cell cell:cells) {
            if (!settings.includes(cell.offset.y(),y)) continue;
            var read=reading(cell);
            if (read.problem()) {
                wrong++;
                if (first<0) first=cell.step;
            } else if (!cell.air) {
                if (read.state()==State.EMPTY) missing++;
                else if (read.state()==State.FIT) fit++;
                else unknown++;
            }
        }
        return new Counts(fit,missing,wrong,unknown,first);
    }
}
