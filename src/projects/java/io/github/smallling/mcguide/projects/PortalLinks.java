package io.github.smallling.mcguide.projects;

import java.util.Arrays;
import io.github.smallling.mcguide.projects.Blueprint.Pos;

/** Explicit observations in this connection only. A scaled block is a candidate, never proof of a link. */
final class PortalLinks {
    static final int EDGE = 29_999_984;
    private final Pos[] surface = new Pos[SiteBook.SITES];
    private final Pos[] nether = new Pos[SiteBook.SITES];
    private boolean recorded;

    record Point(int x, int z) {
        String display() { return "X " + x + "   Z " + z; }
    }

    static Point convert(boolean fromSurface, int x, int z) {
        if (!inside(x, z)) return null;
        if (fromSurface) return new Point(Math.floorDiv(x, 8), Math.floorDiv(z, 8));
        long a = 8L * x, b = 8L * z;
        return inside(a, b) ? new Point((int) a, (int) b) : null;
    }

    private static boolean inside(long x, long z) {
        return x >= -EDGE && x < EDGE && z >= -EDGE && z < EDGE;
    }

    boolean recorded() { return recorded; }
    void clear() {
        Arrays.fill(surface, null);
        Arrays.fill(nether, null);
        recorded = false;
    }

    void forget(int slot) {
        surface[slot] = nether[slot] = null;
        recorded = false;
        for (int i = 0; i < surface.length; i++)
            if (surface[i] != null || nether[i] != null) recorded = true;
    }

    void mark(int slot, boolean overworld, Pos pos) {
        if (pos == null || !pos.valid() || !inside(pos.x(), pos.z())) return;
        (overworld ? surface : nether)[slot] = pos;
        recorded = true;
    }

    Pos get(int slot, boolean overworld) { return (overworld ? surface : nether)[slot]; }

    String comparison(int slot, boolean fromSurface) {
        Pos source = get(slot, fromSurface), other = get(slot, !fromSurface);
        String name = fromSurface ? "下界" : "主世界";
        if (source == null) return "未记" + (fromSurface ? "主世界" : "下界") + "端";
        var point = convert(fromSurface, source.x(), source.z());
        if (point == null) return name + "候选点越界";
        if (other == null) return name + "候选   " + point.display() + "   Y 自选";
        String d = BuildRun.offset(other, point.x(), source.y(), point.z());
        return name + "实测相对候选   " + (d.isEmpty() ? "同格" : d);
    }

    // Count complete, uncut runs. A leftover span must be laid out separately at either end.
    record Span(int full, int tail) {
        static Span of(int blocks) {
            if (blocks < 0 || blocks > 2 * EDGE) throw new IllegalArgumentException("Invalid length");
            return new Span(blocks / 16, blocks % 16);
        }
    }
}
