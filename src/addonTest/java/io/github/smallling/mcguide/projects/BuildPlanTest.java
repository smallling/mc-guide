package io.github.smallling.mcguide.projects;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.github.smallling.mcguide.projects.Blueprint.*;
import static io.github.smallling.mcguide.projects.Tile.*;
import static org.junit.jupiter.api.Assertions.*;

class BuildPlanTest {
    private final List<Project> catalog = Project.load();
    private final Pos ground = new Pos(-48, 70, 123);

    private Project project(String id) { return catalog.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow(); }
    private BuildPlan plan(String id) { return BuildPlan.create(project(id), false); }

    @Test void clickTheOppositeFaceOnAnEarlierBlockInAllFourRotations() {
        var b = new BuildPlan.Builder("support_test");
        b.begin("演练", "保留原有说明。");
        b.put(0, 0, 0, STONE);
        b.put(1, 0, 0, WALL);
        b.put(1, 1, 0, GLASS);
        b.put(1, 2, 0, CHEST);
        b.put(1, 3, 0, STONE);
        b.check(0, 0, 0, "验收", "核对");
        var plan = b.finish();
        assertTrue(plan.at(0).how(0).startsWith("点下方地基顶面"));
        var faces = List.of("西侧方块的东面", "北侧方块的南面", "东侧方块的西面", "南侧方块的北面");
        for (int r = 0; r < 4; r++) {
            assertTrue(plan.at(1).how(r).contains(faces.get(r)));
            assertTrue(plan.at(2).how(r).contains("下方方块的顶面"));
            assertTrue(plan.at(3).how(r).contains("保留原有说明"));
            assertTrue(plan.at(4).how(r).contains("潜行"));
        }
    }

    @Test void neitherDismantledBlocksNorManualChecksAreClickTargets() {
        var b = new BuildPlan.Builder("support_test");
        b.begin("演练", "原段落");
        b.put(1, 2, 1, STONE);
        b.put(1, 2, 1, AIR);
        b.check(0, 1, 1, "检查", "仅供人工确认");
        b.put(0, 2, 1, STONE);
        b.put(0, 1, 1, GLASS, null, "从下往上");
        b.check(1, 0, 1, "验收", "核对");
        var plan = b.finish();
        assertEquals("仅供人工确认", plan.at(2).how(1));
        assertTrue(plan.at(3).how(1).contains("只拆垫块"));
        assertTrue(plan.at(4).how(1).startsWith("点上方方块的底面"));
        assertTrue(plan.at(4).how(1).endsWith("从下往上"));
    }

    @Test void scaffoldBesideTheRailAndWaterInTheCaneFarm() {
        var cane = plan("cane");
        for (var pos : List.of(new Pos(2, 2, 0), new Pos(3, 3, 0))) {
            var step = result(cane).get(pos);
            assertTrue(step.how(0).contains("北侧相邻格临时垫块"), step.how(0));
            assertTrue(step.how(1).contains("点它的西面"), step.how(1));
            assertTrue(step.how(3).contains("拆垫块"));
        }
        assertTrue(result(plan("natural")).get(new Pos(-1, 1, 2)).how(2).contains("先在下方垫块"));
        assertTrue(result(plan("panic")).get(new Pos(-5, 1, 1)).how(0).contains("先在下方垫块"));
    }

    @Test void warnBeforeRecommendingBedsOrWaterInTheWrongDimension() {
        for (String id : List.of("panic", "social")) {
            assertTrue(Checks.dimension(project(id), false, false).contains("床"));
            assertTrue(Checks.difficulty(project(id), false, false).contains("床"));
        }
        for (String id : List.of("natural", "creeper", "spawner"))
            assertTrue(Checks.dimension(project(id), false, true).contains("主世界"));
        for (String id : List.of("cane", "wheat")) {
            assertTrue(Checks.dimension(project(id), false, true).contains("蒸发"));
            assertTrue(Checks.dimension(project(id), false, false).isEmpty());
        }
        for (Project p : catalog) assertTrue(Checks.dimension(p, true, false).isEmpty());
        assertTrue(Checks.dimension(project("sorter"), false, true).isEmpty());
    }

    @Test void distantWorkUsesCompassAxesFromThePlayersFeet() {
        assertEquals("东11  北27  上6", BuildRun.offset(ground, -59, 64, 150));
        assertEquals("西4  南7  下2", BuildRun.offset(ground, -44, 72, 116));
        assertEquals("下18", BuildRun.offset(ground, -48, 88, 123));
    }

    private static Map<Pos, BuildPlan.Cell> result(BuildPlan plan) {
        var finalCells = new HashMap<Pos, BuildPlan.Cell>();
        for (var c : plan.steps()) if (c.tile() != CHECK) finalCells.put(c.at(), c);
        return finalCells;
    }

    private static long count(BuildPlan p, Tile tile) {
        return p.steps().stream().filter(c -> c.tile() == tile).count();
    }

    @Test void everyProjectSupportsAllFourHeadingsAndSectionNavigation() {
        assertEquals(17, catalog.size());
        for (var p : catalog) {
            var plan = BuildPlan.create(p, false);
            assertFalse(plan.extras().isBlank());
            assertEquals(CHECK, plan.steps().getLast().tile());
            assertTrue(count(plan, CHECK) > 0 && count(plan, CHECK) < plan.length());
            assertEquals(-1, plan.section(0, -1));
            int previous = -1;
            for (int i = 0; i >= 0; i = plan.section(i, 1)) {
                assertEquals(previous, plan.section(i, -1));
                previous = i;
            }
            assertEquals(-1, plan.section(plan.length() - 1, 1));
            for (int r = 0; r < 4; r++) {
                assertTrue(plan.fits(ground, r, -64, 320));
                assertFalse(BuildPlan.rotate(plan.anchor(), r).contains("@"));
                for (var c : plan.steps()) {
                    var at = c.position(ground, r);
                    assertEquals(c.at(), new Pos(at.x() - ground.x(), at.y() - ground.y(), at.z() - ground.z()).turn(-r));
                    if (c.tile().directional()) assertNotNull(c.direction(r));
                    if (c.facing() != null) assertEquals(c.facing().offset.turn(r), c.direction(r).offset);
                    assertFalse(c.title(r).contains("@") || c.how(r).contains("@"));
                    assertFalse(c.how(r).isBlank() || c.tile().glyph().isEmpty());
                }
            }
        }
        assertEquals("东西 · 东南西北", BuildPlan.rotate("东西 · @北@东@南@西", 1));
    }

    @Test void noStructureOverwritesAnEarlierBlockExceptDeliberateOperations() {
        for (Project p : catalog) {
            var plan = BuildPlan.create(p, false);
            var occupied = new HashMap<Pos, Tile>();
            for (var c : plan.steps()) {
                if (c.tile() == CHECK) continue;
                var was = occupied.put(c.at(), c.tile());
                if (was == null || was == AIR || c.tile() == AIR) continue;
                assertTrue(was == DIRT && c.tile() == FARMLAND, () -> p.id() + " " + c.at() + " " + was + " -> " + c.tile());
            }
        }
    }

    @Test void noMachineCanRequireBuildingOutsideWorldHeight() {
        assertFalse(plan("natural").fits(new Pos(0, 286, 0), 0, -64, 320));
        assertTrue(plan("natural").fits(new Pos(0, 285, 0), 1, -64, 320));
        assertFalse(plan("spawner").fits(new Pos(0, -57, 0), 1, -64, 320));
        assertTrue(plan("spawner").fits(new Pos(0, -56, 0), 2, -64, 320));
        assertFalse(plan("repeater").fits(new Pos(29999998, 70, 0), 0, -64, 320));
        assertFalse(plan("spawner").fits(null, 1, -64, 320));
    }

    @Test void sortAndSmeltUseRealOutputsAndTransientBlocksStayInTheBill() {
        var p = plan("smelter");
        assertEquals(Map.of("箱子", 3, "漏斗", 3, "熔炉", 1), p.materials(0));
        assertEquals(Map.of(), p.materials(7));
        assertEquals(Map.of("箱子", 1), p.materials(6));
        assertEquals(18, plan("repeater").materials(0).get("红石粉"));
        assertEquals(2, plan("doors").materials(0).get("铁门"));
        assertEquals(2, count(plan("dropper"), REPEATER));
        assertEquals(1, count(plan("dropper"), SUBTRACT));
        assertEquals(4, count(plan("sorter"), HOPPER));
        assertEquals(1, count(plan("cane"), RAIL));
        assertEquals(4, count(plan("wheat"), WHEAT));
        assertEquals(5, count(plan("social"), BED));
        assertEquals(5, plan("social").materials(0).get("床"));
        assertEquals(3, plan("panic").materials(0).get("床"));
        assertEquals(5, count(plan("panic"), SHUTTER));
        // Leave a clear approach until the horizontal output has been placed.
        for (String id : List.of("dropper", "crafter")) {
            var parts = plan(id).steps().stream().map(BuildPlan.Cell::tile).toList();
            assertTrue(parts.indexOf(id.equals("dropper") ? DROPPER : CRAFTER) < parts.indexOf(CHEST));
        }
    }

    @Test void longDropsShortDropsAndTheCageUseIndependentGeometry() {
        var xp = BuildPlan.create(project("natural"), true);
        assertEquals(20, xp.max().y() - 4);
        assertEquals(16, count(xp, TOP_SLAB));
        assertEquals(GLASS, result(xp).get(new Pos(0, -1, 6)).tile());
        assertEquals(GLASS, result(plan("spawner")).get(new Pos(0, -8, 6)).tile());
        assertEquals(30, plan("natural").max().y() - 4);
        assertEquals(0, count(plan("natural"), TOP_SLAB));
        assertEquals(16, count(plan("natural"), DISPENSER));
        var low = plan("creeper");
        assertEquals(11, count(low, DISPENSER));
        assertEquals(11 * 7, count(low, TRAPDOOR));
        assertEquals(0, count(low, CARPET));
        var cage = result(plan("spawner"));
        assertFalse(cage.containsKey(new Pos(0, 0, 0)));
        assertEquals(AIR, cage.get(new Pos(0, 1, 0)).tile());
        assertEquals(9, count(plan("spawner"), TOP_SLAB));
    }

    @Test void chuteSignsAndCollectorsStayConnectedAfterRotation() {
        for (var id : List.of("panic", "social", "natural", "creeper", "spawner")) {
            var plan = plan(id);
            var occupied = result(plan);
            for (var c : occupied.values()) {
                if (c.tile() == SIGN) {
                    Pos attachment = c.at().plus(c.facing().turn(2).offset);
                    assertEquals(WALL, occupied.get(attachment).tile(), id + " " + c.at());
                }
                if (c.tile() != HOPPER) continue;
                for (int r = 0; r < 4; r++) {
                    var next = c;
                    int length = 0;
                    while (next.tile() == HOPPER) {
                        assertTrue(++length < 20, "collector loop");
                        var outlet = next.position(ground, r).plus(next.direction(r).offset);
                        next = occupied.get(next.at().plus(next.facing().offset));
                        assertEquals(outlet, next.position(ground, r));
                    }
                    assertEquals(CHEST, next.tile());
                }
            }
        }
    }

    @Test void ironDeckExcludesWallContactsAndKeepsTheZombieInShade() {
        for (var id : List.of("panic", "social")) {
            boolean panic = id.equals("panic");
            var plan = plan(id);
            var surface = result(plan);
            for (int x = -4; x <= 4; x++) for (int z = -5; z <= 1; z++) {
                Tile expected = Math.abs(x) == 4 || z == -5 ? GLASS : WALL;
                if (panic && x == 0 && z == -5) expected = TINTED;
                var cell = surface.get(new Pos(x, 5, z));
                assertEquals(expected, cell.tile(), cell.at().toString());
            }
            assertEquals(panic ? 1 : 0, plan.materials(0).getOrDefault("遮光玻璃", 0));
        }
    }

    @Test void lavaNeverSharesACellOrAHorizontalEdgeWithWaterOrABed() {
        for (var id : List.of("panic", "social")) {
            var plan = plan(id);
            var structure = result(plan);
            assertEquals(18, count(plan, LAVA));
            assertEquals(36, count(plan, SIGN));
            assertEquals(9, count(plan, WATER));
            for (var c : structure.values()) if (c.tile() == LAVA) {
                for (var side : List.of(Face.NORTH, Face.SOUTH, Face.WEST, Face.EAST))
                    assertTrue(Set.of(WALL, LAVA).contains(structure.get(c.at().plus(side.offset)).tile()));
                for (int dy : new int[]{-1, 1}) assertEquals(SIGN, structure.get(c.at().plus(new Pos(0, dy, 0))).tile());
            }
        }
    }

    @Test void bookmarkPersistsAloneAndDoesNotAffectStageOrMeasurement(@TempDir Path dir) {
        var file = dir.resolve("sites.json");
        var p = project("natural");
        var book = new SiteBook(file, catalog);
        var site = book.get(p, 1);
        site.origin = ground;
        site.phase = 2;
        site.checked = 1;
        site.construction = BuildMark.at(ground.plus(new Pos(0, -10, 3)), 3, 20, true);
        book.save();
        var loaded = new SiteBook(file, catalog);
        var second = loaded.get(p, 1);
        assertEquals(site.construction, second.construction);
        assertEquals(2, second.phase);
        assertEquals(1, second.count());
        assertEquals(ground, second.origin);
        assertNull(loaded.get(p, 0).construction);
        assertNull(loaded.get(project("creeper"), 1).construction);
        assertFalse(new BuildMark(17, ground, 1, 0, true).valid(p));
        assertFalse(BuildMark.at(ground, 1, 0, true).valid(project("creeper")));
        assertFalse(BuildMark.at(ground, 1, plan("natural").length(), false).valid(p));
        assertFalse(BuildMark.at(ground, 4, 1, false).valid(p));
        assertFalse(BuildMark.at(null, 0, 1, false).valid(p));
    }

    @Test void earlierV1FilesLoadAndFutureBlueprintDataIsPreserved(@TempDir Path dir) throws Exception {
        var file = dir.resolve("sites.json");
        String before = "{\"version\":1,\"sites\":{\"lamp.0\":{\"checked\":1}}}";
        Files.writeString(file, before);
        var p = project("lamp");
        var old = new SiteBook(file, catalog);
        assertTrue(old.get(p, 0).passed(0));
        assertNull(old.get(p, 0).construction);
        String future = before.replace("\"checked\":1", "\"checked\":1,\"construction\":{\"revision\":100}");
        Files.writeString(file, future);
        var invalid = new SiteBook(file, catalog);
        invalid.get(p, 0).construction = BuildMark.at(ground, 0, 0, false);
        invalid.save();
        assertEquals(future, Files.readString(file));
    }

    @Test void automaticAdvanceIsBoundedPausesBehindWallsAndNeverPassesAManualCheck() {
        var book = new SiteBook(null, catalog);
        var p = project("smelter");
        var site = book.get(p, 0);
        site.construction = BuildMark.at(ground, 1, 0, false);
        var run = new BuildRun(plan("smelter"), site, book);
        run.inspect(i -> BuildProbe.MATCH, false);
        assertEquals(0, run.mark().index());
        run.inspect(i -> i < 2 ? BuildProbe.MATCH : BuildProbe.UNKNOWN, true);
        assertEquals(2, run.mark().index());
        run.inspect(i -> BuildProbe.MATCH, true);
        assertEquals(6, run.mark().index());
        run.inspect(i -> BuildProbe.MATCH, true);
        assertEquals(7, run.mark().index());
        run.inspect(i -> BuildProbe.MATCH, true);
        assertEquals(7, run.mark().index());
        assertEquals(0, site.count());
        assertFalse(site.complete(p));
    }
}
