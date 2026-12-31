package io.github.smallling.mcguide.projects;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static io.github.smallling.mcguide.projects.Blueprint.*;
import static io.github.smallling.mcguide.projects.Survey.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectTest {
    private final Blueprint plan = Blueprint.load();
    private final List<Project> catalog = Project.load();
    private final Stock empty = new Stock(0, 0, 0, 0, 0, 0);

    private Project project(String id) { return catalog.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow(); }

    @Test void allPlansAreCompleteAndEachCheckpointCanBeRevisited() {
        assertEquals(35, catalog.size());
        assertEquals(6, catalog.stream().map(Project::group).distinct().count());
        for (var group : catalog.stream().map(Project::group).distinct().toList())
            assertTrue(catalog.stream().filter(p -> p.group().equals(group)).count() <= 6);
        for (var p : catalog) {
            assertTrue(p.faults().size() <= 6);
            var data = new Progress();
            for (int i = 0; i < p.stages().size(); i++) {
                data.confirm(p, i == 0);
                assertTrue(data.valid(p));
            }
            assertTrue(data.complete(p));
            assertTrue(data.replaced(0));
            data.undo();
            assertFalse(data.complete(p));
            data.confirm(p, false);
            assertTrue(data.complete(p));
        }
    }

    @Test void clockwiseRotationRetainsEveryConnection() {
        for (int turn = 0; turn < 4; turn++) {
            for (Piece p : plan.steps()) {
                assertEquals(p.offset(0), p.offset(turn).turn(4 - turn));
                if (p.feeds() == null) continue;
                Piece target = plan.steps().stream().filter(t -> t.key().equals(p.feeds())).findFirst().orElseThrow();
                assertEquals(target.offset(turn), p.offset(turn).plus(p.face(turn).offset));
                if (!p.key().equals("fuel")) assertEquals(Face.DOWN, p.face(turn));
            }
        }
        assertEquals(Face.WEST, plan.steps().getFirst().face(1));
        assertEquals(Face.NORTH, plan.steps().get(3).face(1));
    }

    @Test void eachRedstoneDeviceHasAnInspectableReference() {
        var layouts = Layouts.load();
        assertEquals(11, layouts.examples().size());
        int layers = 0;
        for (var p : catalog) {
            if (p.spawn() || p.iron() || p.smelter() || p.transport() || p.village() || p.home()) continue;
            var lab = layouts.get(p);
            assertEquals(p.id(), lab.id());
            layers += lab.layers().size();
        }
        assertEquals(22, layers);
    }

    @Test void countChestsConsumedByHoppersAndReserveEachItemOnce() {
        var ground = Survey.uniform(plan, Status.EMPTY);
        var all = ground.bill(empty);
        assertEquals(6, all.chests().make());
        assertEquals(3, all.hoppers().make());
        assertEquals(15, all.iron());
        assertEquals(48, all.planks());
        assertEquals(8, all.stone());
        var partial = ground.bill(new Stock(2, 1, 1, 8, 0, 0));
        assertEquals(2, partial.iron());
        assertEquals(24, partial.planks());
        assertEquals(0, partial.stone());
        assertTrue(ground.bill(new Stock(3, 3, 1, 0, 0, 0)).supplied());
    }

    @Test void wrongDirectionAndLockedHoppersAreNeverCountedAsMissing() {
        var statuses = new ArrayList<>(Survey.uniform(plan, Status.FIT).cells());
        statuses.set(3, Status.FACING);
        statuses.set(5, Status.LOCKED);
        statuses.set(6, Status.UNKNOWN);
        var view = new Survey(plan, statuses);
        assertEquals(3, view.next());
        assertEquals(4, view.fit());
        assertEquals(2, view.bill(empty).hoppers().adjust());
        assertEquals(0, view.bill(empty).hoppers().make());
        assertEquals(1, view.bill(empty).chests().unknown());
        assertEquals(0, view.bill(empty).planks());
        assertEquals(0, view.bill(empty).iron());
    }

    @Test void spawnersAndNaturalSpawnsGiveOppositeAdviceAtTwentyBlocks() {
        assertTrue(Checks.distance(true, 20, null, null, false).startsWith("靠近"));
        assertTrue(Checks.distance(false, 20, null, null, false).startsWith("远离"));
        assertTrue(Checks.distance(false, 24, null, null, false).startsWith("远离"));
        assertTrue(Checks.distance(false, 25, 129d, null, false).startsWith("靠近"));
        assertTrue(Checks.distance(false, 25, 60d, 130d, false).contains("收尾区太远"));
        assertEquals(13, new Pos(0, 0, 0).distance(3.5, 5, 12.5, 1), 0.001);
    }

    @Test void rangeDisplayKeepsEachSideOfARoundedBoundaryDistinct() {
        assertEquals("未标记", Checks.format(null));
        assertEquals("26.3 格", Checks.format(26.32));
        for (int edge : new int[]{16, 24, 32, 128}) {
            assertEquals("略小于 " + edge + " 格", Checks.format(edge - .01));
            assertEquals(edge + ".0 格", Checks.format((double) edge));
            assertEquals("略大于 " + edge + " 格", Checks.format(edge + .01));
        }
        assertTrue(Checks.distance(true, 15.99, null, null, false).contains("激活距离内"));
        assertTrue(Checks.distance(true, 16, null, null, false).startsWith("靠近"));
        assertTrue(Checks.distance(false, 24.01, 128d, 128d, false).contains("合适"));
        assertTrue(Checks.distance(false, 24.01, 128.01, 128d, false).startsWith("靠近"));
    }

    @Test void sharedWorldPromptsForATeammateCheckWithoutClaimingToKnowTheirPosition() {
        assertTrue(Checks.distance(false, 26, 42d, 50d, true).contains("确认队友"));
        assertFalse(Checks.distance(false, 26, 42d, 50d, false).contains("队友"));
        assertFalse(Checks.distance(false, 26, null, 50d, true).contains("队友"));
        assertFalse(Checks.distance(false, 26, 42d, 132d, true).contains("队友"));
        assertFalse(Checks.distance(true, 12, null, null, true).contains("队友"));
    }

    @Test void naturalDropsOfferAComparisonOnlyAfterAllThreeMarkersAreInRange() {
        Project natural = project("natural");
        assertTrue(Checks.towerTrial(natural, false, 26d, 42d, 60d).contains("若蜘蛛"));
        assertTrue(Checks.towerTrial(natural, false, 32d, 42d, 60d).contains("32 格外"));
        assertTrue(Checks.towerTrial(natural, false, 32.01, 42d, 60d).contains("可能消失"));
        assertTrue(Checks.distance(false, 44, 42d, 60d, false).contains("重标"));
        assertEquals("", Checks.towerTrial(natural, false, 44d, 42d, 60d));
        assertEquals("", Checks.towerTrial(natural, false, null, 42d, 60d));
        assertEquals("", Checks.towerTrial(natural, false, 26d, null, 60d));
        assertEquals("", Checks.towerTrial(natural, false, 26d, 42d, null));
        assertEquals("", Checks.towerTrial(natural, false, 24d, 42d, 60d));
        assertEquals("", Checks.towerTrial(natural, false, 26d, 129d, 60d));
        assertEquals("", Checks.towerTrial(natural, false, 26d, 42d, 129d));
        assertEquals("", Checks.towerTrial(natural, true, 26d, 42d, 60d));
        for (String id : List.of("spawner", "creeper", "panic", "social"))
            assertEquals("", Checks.towerTrial(project(id), false, 26d, 42d, 60d));
    }

    @Test void hostileOptionsWarnInPeacefulAndLeaveTheSocialFarmAvailable() {
        assertTrue(Checks.difficulty(project("panic"), true, true).contains("交流型"));
        assertTrue(Checks.difficulty(project("social"), true, true).isEmpty());
        assertFalse(Checks.difficulty(project("natural"), false, false).isEmpty());
        assertTrue(Checks.difficulty(project("spawner"), false, true).isEmpty());
    }

    @Test void mixedDropsMayStillStackAfterTheLastEmptySlotIsTaken() {
        for (int size : List.of(27, 54)) {
            assertEquals("", Checks.storage(size, size - 4, false));
            assertTrue(Checks.storage(size, size - 3, true).contains("还剩 3 个空格"));
            assertTrue(Checks.storage(size, size - 1, false).contains("还剩 1 个空格"));
            assertTrue(Checks.storage(size, size, true).contains("部分同类仍可叠放"));
            assertTrue(Checks.storage(size, size, false).contains("全部叠满"));
            assertEquals("", Checks.storage(size, size + 1, true));
        }
        assertEquals("", Checks.storage(9, 9, true));
    }

    @Test void itemFilterTransitionAndCrafterDisabledSlot() {
        assertEquals(2, Checks.signalFor64(45, 5));
        assertEquals(3, Checks.signalFor64(46, 5));
        assertEquals(2, Checks.signalFor64(45, 5));
        assertEquals(15, Checks.signalFor64(27 * 64, 27));
        assertEquals(14, Checks.signalFor64(27 * 64 - 1, 27));
        assertTrue(Checks.crafter(1, 8, 0).contains("禁用"));
        assertTrue(Checks.crafter(0, 8, 1).contains("移走"));
        assertTrue(Checks.crafter(0, 9, 0).contains("试做"));
    }

    @Test void visibleSleepIsDeduplicatedAgesOutAndDoesNotLeakAcrossGroups() {
        var sleep = new SleepLog();
        Pos origin = new Pos(2, 64, 8);
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        assertEquals(0, sleep.sample(null, 20, first));
        assertEquals(1, sleep.sample(origin, 25, first));
        assertEquals(1, sleep.sample(origin, 50, first));
        assertEquals(2, sleep.sample(origin, 70, second));
        assertTrue(SleepLog.status(2, 3).contains("1 人未确认"));
        assertEquals(2, sleep.sample(origin, 24049, null));
        assertEquals(1, sleep.sample(origin, 24050, null));
        assertEquals(0, sleep.sample(new Pos(22, 64, 8), 24051, null));
        assertEquals(1, sleep.sample(origin, 25000, second));
        assertEquals(0, sleep.sample(origin, 10, null));
    }

    @Test void sitesAreIsolatedAndAnUnknownFormatIsNeverOverwritten(@TempDir Path dir) throws Exception {
        UUID user = UUID.randomUUID();
        var file = SiteBook.file(dir, user, dir, "overworld");
        assertNotEquals(file, SiteBook.file(dir, user, dir, "nether"));
        assertNotEquals(file, SiteBook.file(dir, UUID.randomUUID(), dir, "overworld"));
        assertNotEquals(file, SiteBook.file(dir, user, dir.resolve("copy"), "overworld"));
        var p = project("smelter");
        var book = new SiteBook(file, catalog);
        var saved = book.get(p, 1);
        saved.relocate(new Pos(9, 64, -5), 2);
        saved.confirm(p, false);
        book.save();
        var reload = new SiteBook(file, catalog);
        assertEquals(0, reload.get(p, 0).count());
        assertEquals(1, reload.get(p, 1).count());
        assertEquals(2, reload.get(p, 1).turns);
        assertEquals(saved.origin, reload.get(p, 1).origin);
        Files.writeString(file, "corrupt");
        var invalid = new SiteBook(file, catalog);
        assertTrue(invalid.status().contains("异常"));
        invalid.get(p, 1).confirm(p, false);
        invalid.save();
        assertEquals("corrupt", Files.readString(file));
    }
}
