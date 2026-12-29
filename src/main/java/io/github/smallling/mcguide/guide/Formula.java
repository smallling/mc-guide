package io.github.smallling.mcguide.guide;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** A checked 1–3 by 1–3 recipe. Null cells represent empty slots in a shaped recipe. */
public record Formula(Kind output, int yield, int width, List<Kind> cells) {
    public Formula {
        if (output == null || yield < 1 || width < 1 || width > 3 || cells.isEmpty()
                || cells.size() % width != 0 || cells.size() > width * 3
                || cells.stream().allMatch(k -> k == null)) {
            throw new IllegalArgumentException("Invalid recipe for " + output);
        }
        cells = Collections.unmodifiableList(new java.util.ArrayList<>(cells));
    }

    public int height() { return cells.size() / width; }
    public boolean table() { return width > 2 || height() > 2; }
    public int cost(Kind ingredient) { return Collections.frequency(cells, ingredient); }

    public int batches(int missing) {
        return Math.ceilDiv(Math.max(missing, 0), yield);
    }

    public Map<Kind, Integer> needs(int batches) {
        var result = new EnumMap<Kind, Integer>(Kind.class);
        for (Kind cell : cells) {
            if (cell != null) result.merge(cell, batches, Integer::sum);
        }
        return result;
    }
}
