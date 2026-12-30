package io.github.smallling.mcguide.client;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/** Player-placed marks for this visit only. No world access or automatic point sampling. */
final class NetherTrail {
    static final int LIMIT = 64;

    record Point(int x, int y, int z) {
        String coordinates() { return "X " + x + "   Y " + y + "   Z " + z; }

        String relativeTo(Point here) {
            if (equals(here)) return "已在这一格";
            var text = new StringJoiner("  ·  ");
            axis(text, x - here.x, "西", "东");
            axis(text, z - here.z, "北", "南");
            axis(text, y - here.y, "低", "高");
            return text.toString();
        }

        private static void axis(StringJoiner text, int delta, String less, String more) {
            if (delta != 0) text.add((delta < 0 ? less : more) + " " + Math.abs(delta) + " 格");
        }
    }

    private final List<Point> points = new ArrayList<>();
    private int index = -1;

    int size() { return points.size(); }
    int number() { return index + 1; }
    Point current() { return index < 0 ? null : points.get(index); }
    boolean canAdd(Point here) {
        return points.size() < LIMIT && (points.isEmpty() || !points.getLast().equals(here));
    }

    void add(Point here) {
        if (!canAdd(here)) return;
        points.add(here);
        index = points.size() - 1;
    }

    void earlier() { if (index > 0) index--; }
    void later() { if (index + 1 < size()) index++; }

    void undo() {
        if (index >= 0 && index == points.size() - 1) {
            points.removeLast();
            index--;
        }
    }

    void clear() {
        points.clear();
        index = -1;
    }
}
