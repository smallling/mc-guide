package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.guide.Step;
import net.minecraft.client.MinecraftClient;

import java.util.function.IntFunction;

import static io.github.smallling.mcguide.projects.Blueprint.*;
import static io.github.smallling.mcguide.projects.BuildProbe.*;

/** One player-selected, resumable cursor. A matched cell never validates a manual trial or a whole farm. */
final class BuildRun {
    final BuildPlan plan;
    private final Progress site;
    private final SiteBook book;
    private int saved;
    Reading reading = UNKNOWN;

    BuildRun(BuildPlan plan, Progress site, SiteBook book) {
        this.plan = plan;
        this.site = site;
        this.book = book;
        saved = mark().index();
    }

    BuildMark mark() { return site.construction; }
    BuildPlan.Cell cell() { return plan.at(mark().index()); }
    Pos position() { return cell().position(mark().origin(), mark().turns()); }
    Face face() { return cell().direction(mark().turns()); }

    void save() {
        if (mark().index() != saved) {
            book.save();
            saved = mark().index();
        }
    }

    // Keep work bounded even when a large, already-built floor comes into view.
    void inspect(IntFunction<Reading> probe, boolean advancing) {
        int start = mark().index();
        int i = start;
        while (true) {
            reading = probe.apply(i);
            if (!advancing || reading.state() != State.FIT || plan.at(i).tile() == Tile.CHECK
                    || i - start >= 4 || i + 1 >= plan.length()) break;
            i++;
        }
        if (i != start) site.construction = mark().move(i);
        if (i - saved >= 8 || plan.at(i).tile() == Tile.CHECK) save();
    }

    static String offset(Pos at, int x, int y, int z) {
        var parts = new java.util.StringJoiner("  ");
        if (at.x() != x) parts.add((at.x() > x ? "东" : "西") + Math.abs(at.x() - x));
        if (at.z() != z) parts.add((at.z() > z ? "南" : "北") + Math.abs(at.z() - z));
        if (at.y() != y) parts.add((at.y() > y ? "上" : "下") + Math.abs(at.y() - y));
        return parts.toString();
    }

    Step update(MinecraftClient mc, Project project, String restriction) {
        int turns = mark().turns();
        inspect(i -> {
            var c = plan.at(i);
            return BuildProbe.inspect(mc, c, c.position(mark().origin(), turns), turns);
        }, mc.currentScreen == null);
        var c = cell();
        var pos = position();
        String count = (mark().index() + 1) + "/" + plan.length();
        String title = c.title(turns);
        String target = mc.hasReducedDebugInfo() ? "相对 " + c.at().turn(turns).display() : pos.display();
        String help = c.how(turns);
        String action;
        if (c.tile() == Tile.CHECK) {
            action = title + " · 详情确认";
            if (!restriction.isEmpty()) help = restriction + "。" + help;
        } else if (reading.state() == State.PENDING) action = "等待同步 · " + target;
        else if (reading.state() == State.ADJUST) action = reading.note() + " · " + target;
        else if (reading.state() == State.BLOCKED) action = "核对占用 · " + title + "  " + target;
        else if (reading.state() == State.HIDDEN) action = "换视角 · " + title + "  " + target;
        else action = title + "  " + target;
        String heading = c.section().title();
        if (reading.state() == State.FAR) {
            var feet = mc.player.getBlockPos();
            heading = offset(pos, feet.getX(), feet.getY(), feet.getZ());
        }
        return Step.of("work." + project.id() + ".block." + mark().index(), heading,
                action, count, title, help, "目标 " + target + " · " + reading.note());
    }
}
