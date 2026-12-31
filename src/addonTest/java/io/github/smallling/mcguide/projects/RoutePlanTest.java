package io.github.smallling.mcguide.projects;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.github.smallling.mcguide.projects.Blueprint.*;
import static io.github.smallling.mcguide.projects.Tile.*;
import static org.junit.jupiter.api.Assertions.*;

class RoutePlanTest {
    private final List<Project> catalog = Project.load();
    private Project project(String id) { return catalog.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow(); }
    private BuildPlan plan(String id) { return BuildPlan.create(project(id), false); }
    private Map<Pos, Tile> built(String id) {
        Map<Pos, Tile> tiles = new HashMap<>();
        for (var cell : plan(id).steps()) if (cell.tile() != CHECK) tiles.put(cell.at(), cell.tile());
        return tiles;
    }

    @Test void twoNewOptionalGroupsHaveSelfContainedReferences() {
        assertEquals(6, catalog.stream().filter(Project::village).count());
        assertEquals(6, catalog.stream().filter(Project::transport).count());
        for (var p : catalog) {
            assertEquals(p.transport(), TransitPlans.EXTRAS.containsKey(p.id()));
            assertEquals(p.village(), VillagePlans.EXTRAS.containsKey(p.id()));
            if (!p.transport() && !p.village()) continue;
            assertFalse(p.spawn() || p.smelter() || p.iron());
            assertTrue(p.faults().size() >= 3);
            var plan = plan(p.id());
            assertEquals(CHECK, plan.at(0).tile(), p.id());
            assertFalse(plan.materials(0).isEmpty());
            assertTrue(plan.steps().stream().noneMatch(c -> c.tile() == LAVA || c.tile() == WATER));
            assertTrue(plan.steps().stream().allMatch(c -> !c.section().title().contains("@")));
        }
    }

    @Test void negativeCoordinatesFloorAndNetherBoundsDoNotWrap() {
        assertEquals(new PortalLinks.Point(-1, -2), PortalLinks.convert(true, -1, -9));
        assertEquals(new PortalLinks.Point(-1, 0), PortalLinks.convert(true, -8, 7));
        assertEquals(new PortalLinks.Point(-8, 56), PortalLinks.convert(false, -1, 7));
        assertNull(PortalLinks.convert(false, 3_749_998, 0));
        assertNotNull(PortalLinks.convert(false, -3_749_998, 0));
        assertNull(PortalLinks.convert(true, 0, 29_999_984));
        for (boolean side : List.of(false, true)) {
            assertNull(PortalLinks.convert(side, Integer.MIN_VALUE, 0));
            assertNull(PortalLinks.convert(side, 0, Integer.MAX_VALUE));
        }
        for (int x = -128; x < 128; x++) {
            int n = PortalLinks.convert(true, x, 0).x();
            int back = PortalLinks.convert(false, n, 0).x();
            assertTrue(x >= back && x < back + 8);
        }
    }

    @Test void explicitPerConnectionPairsKeepHeightAndBothOffsets() {
        var pairs = new PortalLinks();
        assertFalse(pairs.recorded());
        pairs.mark(0, true, new Pos(-9, 74, 8));
        pairs.mark(1, true, new Pos(0, 60, 0));
        assertTrue(pairs.comparison(0, true).contains("X -2"));
        pairs.mark(0, false, new Pos(-1, 72, 1));
        assertTrue(pairs.comparison(0, true).contains("东1  下2"));
        assertTrue(pairs.comparison(0, false).contains("西1  上2"));
        pairs.forget(0);
        assertTrue(pairs.recorded());
        assertNull(pairs.get(0, true));
        assertNotNull(pairs.get(1, true));
        pairs.clear();
        assertFalse(pairs.recorded());
        assertNull(pairs.get(1, true));
    }

    @Test void noPortalInEndOrVillageInNether() {
        for (var p : catalog) if (p.village()) {
            assertFalse(Checks.site(p, false, true, true).isEmpty());
            assertFalse(Checks.site(p, false, false, false).isEmpty());
            assertTrue(Checks.site(p, true, false, false).isEmpty());
        }
        var portal = project("portal_hub");
        assertTrue(Checks.site(portal, false, true, true).isEmpty());
        assertFalse(Checks.site(portal, false, false, false).isEmpty());
        assertTrue(Checks.difficulty(project("cure_clinic"), true, true).contains("和平"));
        assertTrue(Checks.difficulty(project("librarian"), true, true).isEmpty());
        assertTrue(Checks.dimension(project("breeder"), false, true).contains("床"));
    }

    @Test void portalHasTenBlocksAndSixClearCells() {
        var frame = built("portal_hub");
        assertEquals(10, plan("portal_hub").materials(0).get("黑曜石"));
        for (int x = -1; x <= 2; x++) for (int y = 0; y <= 4; y++) {
            boolean edge = x == -1 || x == 2, cap = y == 0 || y == 4;
            assertEquals(edge && cap ? WALL : edge || cap ? OBSIDIAN : AIR, frame.get(new Pos(x, y, 0)));
        }
    }

    @Test void repeatedSectionsKeepPowerPitchAndBoatClearance() {
        var rail = built("rail_line");
        var ice = built("ice_line");
        for (int i = 0; i < 16; i++) {
            assertEquals(i % 8 == 3 ? POWER : WALL, rail.get(new Pos(0, 0, i)));
            assertEquals(i % 8 == 3 ? BOOST : TRACK, rail.get(new Pos(0, 1, i)));
            for (int x = -1; x <= 1; x++) {
                assertEquals(BLUE_ICE, ice.get(new Pos(x, 0, i)));
                for (int y = 1; y <= 3; y++) assertEquals(AIR, ice.get(new Pos(x, y, i)));
            }
        }
        assertEquals(48, plan("ice_line").materials(0).get("蓝冰"));
        assertEquals(14, plan("rail_line").materials(0).get("铁轨"));
        assertEquals(new PortalLinks.Span(3, 15), PortalLinks.Span.of(63));
        assertEquals(new PortalLinks.Span(4, 0), PortalLinks.Span.of(64));
        assertThrows(IllegalArgumentException.class, () -> PortalLinks.Span.of(-1));
        assertThrows(IllegalArgumentException.class, () -> PortalLinks.Span.of(Integer.MAX_VALUE));
    }

    @Test void stationAndSwitchHaveSeparateControlAndPower() {
        var s = built("rail_station");
        assertEquals(STOP, s.get(new Pos(0, 1, 0)));
        assertEquals(WALL, s.get(new Pos(0, 1, -1)));
        assertEquals(DETECTOR, s.get(new Pos(0, 1, 4)));
        assertEquals(5, s.values().stream().filter(t -> t == DELAY).count());
        assertEquals(2, s.values().stream().filter(t -> t == WIRE).count());
        var turn = built("rail_switch");
        assertEquals(LEVER, turn.get(new Pos(0, 1, 1)));
        assertEquals(JUNCTION, turn.get(new Pos(0, 1, 0)));
        for (var face : Set.of(Face.NORTH, Face.EAST, Face.WEST)) {
            Pos at = new Pos(0, 1, 0);
            for (int i = 1; i <= 5; i++) {
                at = at.plus(face.offset);
                assertEquals(i == 4 ? BOOST : TRACK, turn.get(at), "Missing rail " + at);
            }
        }
    }

    @Test void predictedBrakeCannotAdvanceEvenAfterRepeatedProbes() {
        var book = new SiteBook(null, catalog);
        var station = project("rail_station");
        var site = book.get(station, 0);
        var plan = plan("rail_station");
        int stop = java.util.stream.IntStream.range(0, plan.length())
                .filter(i -> plan.at(i).tile() == STOP).findFirst().orElseThrow();
        site.construction = BuildMark.at(new Pos(0, 80, 0), 0, stop - 1, false);
        var run = new BuildRun(plan, site, book);
        for (int i = 0; i < 20; i++) {
            run.inspect(k -> k < stop ? BuildProbe.MATCH : BuildProbe.PENDING, true);
            assertEquals(stop, run.mark().index());
            assertFalse(run.reading.problem());
        }
        run.inspect(k -> new BuildProbe.Reading(BuildProbe.State.ADJUST, "停车轨应熄灭"), true);
        assertEquals(stop, run.mark().index());
        assertTrue(run.reading.problem());
        run.inspect(k -> k == stop ? BuildProbe.MATCH : BuildProbe.UNKNOWN, true);
        assertEquals(stop + 1, run.mark().index());
    }

    @Test void laterClearanceChecksNeverRemoveCompletedParts() {
        for (var project : catalog) if (project.transport() || project.village()) {
            var occupied = new HashMap<Pos, Tile>();
            for (var c : plan(project.id()).steps()) {
                if (c.tile() == CHECK) continue;
                var prior = occupied.put(c.at(), c.tile());
                assertTrue(prior == null || prior == AIR, () -> project.id() + " covered " + prior + " at " + c.at());
            }
        }
    }

    @Test void professionsAndCounterWindows() {
        assertEquals(13, TradeGuide.JOBS.size());
        assertEquals(13, TradeGuide.JOBS.stream().map(TradeGuide.Job::id).distinct().count());
        assertEquals(13, TradeGuide.JOBS.stream().map(TradeGuide.Job::block).distinct().count());
        assertNull(TradeGuide.byBlock("crafting_table"));
        assertEquals("图书管理员", TradeGuide.byBlock("lectern").name());
        assertEquals("librarian", TradeGuide.JOBS.get(TradeGuide.index("librarian")).id());
        for (String id : List.of("trade_hall", "librarian", "emerald_exchange")) {
            var booths = built(id);
            for (int x = 0; x <= (id.equals("librarian") ? 0 : 4); x += 2) {
                assertEquals(GATE, booths.get(new Pos(x, 1, -1)));
                assertEquals(TRAPDOOR, booths.get(new Pos(x, 2, 1)));
                assertEquals(AIR, booths.get(new Pos(x, 1, 0)));
                assertTrue(Set.of(FLETCHING, JOB, LECTERN, COMPOSTER, STONECUTTER).contains(booths.get(new Pos(x, 1, 1))));
            }
        }
    }

    @Test void nurseryKeepsTwoBlocksOfHeadroom() {
        var tiles = built("breeder");
        assertEquals(4, plan("breeder").materials(0).get("床"));
        assertEquals(2, plan("breeder").materials(0).get("投掷器"));
        assertEquals(4, plan("breeder").materials(0).get("比较器"));
        assertEquals(20, plan("breeder").materials(0).get("红石粉"));
        for (int side : new int[]{-1, 1}) {
            assertEquals(DROPPER, tiles.get(new Pos(side * 2, 2, 4)));
            assertEquals(TRAPDOOR, tiles.get(new Pos(side * 2, 2, 3)));
            assertEquals(SUBTRACT, tiles.get(new Pos(side * 2, 2, 7)));
        }
        for (var e : tiles.entrySet()) if (e.getValue() == BED || e.getValue() == HEAD) {
            for (int y = 2; y <= 3; y++)
                assertEquals(AIR, tiles.get(new Pos(e.getKey().x(), y, e.getKey().z())));
        }
    }

    @Test void allThirteenPersonalizedCountersKeepTheSamePositionsAndCursor(@TempDir Path dir) {
        var file = dir.resolve("sites.json");
        var catalogued = project("trade_hall");
        var book = new SiteBook(file, catalog);
        var site = book.get(catalogued, 0);
        var generic = plan("trade_hall");
        site.construction = BuildMark.at(new Pos(-6, 70, 15), 2, 53, false);
        for (var job : TradeGuide.JOBS) {
            assertEquals(job.station(), job.tile().material);
            site.assign(1, job);
            var tailored = BuildPlan.create(catalogued, false, site);
            assertEquals(generic.length(), tailored.length());
            assertEquals(1, tailored.materials(0).get(job.station()));
            assertEquals(2, tailored.materials(0).get(JOB.material));
            for (int k = 0; k < tailored.length(); k++) {
                var cell = tailored.at(k);
                var before = generic.at(k);
                assertEquals(before.at(), cell.at());
                if (before.tile() == JOB && before.at().x() == 2) {
                    assertEquals(job.tile(), cell.tile());
                    assertTrue(cell.title(0).contains(job.station()));
                } else assertEquals(before.tile(), cell.tile());
            }
        }
        assertFalse(site.valid(project("librarian")));
        site.assign(0, TradeGuide.byBlock("lectern"));
        site.assign(1, null);
        site.assign(2, TradeGuide.byBlock("stonecutter"));
        book.save();
        var reloaded = new SiteBook(file, catalog);
        var restored = reloaded.get(catalogued, 0);
        assertEquals(53, restored.construction.index());
        assertEquals(LECTERN, restored.job(0).tile());
        assertNull(restored.job(1));
        assertEquals(STONECUTTER, restored.job(2).tile());
        assertNull(reloaded.get(catalogued, 1).job(0));
    }

    @Test void existingSitesSurviveAddingTheNewCatalog(@TempDir Path dir) {
        var path = dir.resolve("book.json");
        var old = catalog.stream().filter(p -> !p.village() && !p.transport()).toList();
        var oldBook = new SiteBook(path, old);
        var mark = BuildMark.at(new Pos(30, 64, -80), 3, 151, true);
        oldBook.get(project("natural"), 2).construction = mark;
        oldBook.save();
        var expanded = new SiteBook(path, catalog);
        assertEquals(mark, expanded.get(project("natural"), 2).construction);
        for (var p : catalog) if (p.village() || p.transport())
            expanded.get(p, 1).construction = BuildMark.at(new Pos(-24, 64, 6), 1, plan(p.id()).length() - 1, false);
        expanded.save();
        var reloaded = new SiteBook(path, catalog);
        assertEquals(mark, reloaded.get(project("natural"), 2).construction);
        for (var p : catalog) if (p.village() || p.transport()) {
            assertNull(reloaded.get(p, 2).construction);
            assertEquals(plan(p.id()).length() - 1, reloaded.get(p, 1).construction.index());
        }
    }
}
