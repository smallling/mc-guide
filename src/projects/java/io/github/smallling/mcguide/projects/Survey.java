package io.github.smallling.mcguide.projects;

import java.util.Collections;
import java.util.List;

/** Only a visible, missing component counts as a confirmed shortage. Unseen cells stay unknown. */
record Survey(Blueprint plan, List<Status> cells) {
    enum Status {
        UNKNOWN("未确认"), EMPTY("待放置"), BLOCKED("有占用"), FACING("要转向"), LOCKED("已上锁"), FIT("已对齐");
        final String label;
        Status(String label) { this.label = label; }
        boolean adjust() { return this == FACING || this == LOCKED; }
    }
    record Stock(int chests, int hoppers, int furnaces, int iron, int planks, int stone) {}
    record Line(int installed, int adjust, int unknown, int have, int make) {}
    record Bill(Line chests, Line hoppers, Line furnaces, int iron, int planks, int stone) {
        boolean supplied() { return chests.make + hoppers.make + furnaces.make == 0; }
        String next() {
            if (iron > 0) return "补 " + iron + " 块铁锭";
            if (planks > 0) return "补 " + planks + " 块木板";
            if (stone > 0) return "补 " + stone + " 块圆石";
            if (chests.make > 0) return "制作 " + chests.make + " 个箱子（含漏斗用）";
            if (hoppers.make > 0) return "制作 " + hoppers.make + " 个漏斗";
            if (furnaces.make > 0) return "制作熔炉";
            return "已知缺口已补齐，回工地核对";
        }
    }

    Survey {
        cells = List.copyOf(cells);
        if (cells.size() != plan.steps().size()) throw new IllegalArgumentException("Invalid survey");
    }

    static Survey uniform(Blueprint plan, Status state) {
        return new Survey(plan, Collections.nCopies(plan.steps().size(), state));
    }

    int fit() { return Collections.frequency(cells, Status.FIT); }
    int unknown() { return Collections.frequency(cells, Status.UNKNOWN); }
    int next() {
        // A misdirected hopper must never lead to a request for another hopper.
        for (int i = 0; i < cells.size(); i++) if (cells.get(i).adjust()) return i;
        for (int i = 0; i < cells.size(); i++) if (cells.get(i) == Status.EMPTY || cells.get(i) == Status.BLOCKED) return i;
        return cells.indexOf(Status.UNKNOWN);
    }

    private Line line(String id, int have, int extra) {
        int placed = 0, adjust = 0, unknown = 0, need = extra;
        for (int i = 0; i < cells.size(); i++) {
            if (!plan.steps().get(i).block().equals("minecraft:" + id)) continue;
            switch (cells.get(i)) {
                case UNKNOWN -> unknown++;
                case FACING, LOCKED -> adjust++;
                case FIT -> placed++;
                case EMPTY, BLOCKED -> need++;
            }
        }
        return new Line(placed, adjust, unknown, have, Math.max(0, need - have));
    }

    Bill bill(Stock stock) {
        Line hoppers = line("hopper", stock.hoppers, 0);
        Line chests = line("chest", stock.chests, hoppers.make);
        Line furnaces = line("furnace", stock.furnaces, 0);
        return new Bill(chests, hoppers, furnaces, Math.max(0, 5 * hoppers.make - stock.iron),
                Math.max(0, 8 * chests.make - stock.planks), Math.max(0, 8 * furnaces.make - stock.stone));
    }
}
