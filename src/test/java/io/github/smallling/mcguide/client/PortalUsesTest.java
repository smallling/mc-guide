package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.GuideSession;
import io.github.smallling.mcguide.guide.Kind;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

final class PortalUsesTest {
    private final EyeLaunch launch = new EyeLaunch();
    private final PortalUses uses = new PortalUses(launch);
    private final Map<BlockPos, Kind> world = new HashMap<>();
    private final BlockPos a = new BlockPos(2, 80, -3), b = a.east();

    private Optional<GuideSession.Placements> sample(int tick, int stones, int eyes) {
        return uses.sample(tick, stones, eyes, pos -> true, (pos, kind) -> world.get(pos) == kind);
    }

    @Test void delayedEyeSpawnDoesNotTemporarilyRecommendReplacingTheEye() {
        launch.use(30);
        assertTrue(sample(31, 0, 1).isEmpty());
        assertTrue(uses.retrying());
        assertTrue(sample(43, 0, 1).isEmpty());
        launch.spawn(50);
        assertTrue(uses.retrying());
        assertTrue(sample(51, 0, 1).orElseThrow().launchedEye());
        assertFalse(uses.retrying());
        assertFalse(sample(52, 0, 0).orElseThrow().launchedEye());
    }

    @Test void unresolvedThrowExpiresAndAWholeStackLossCannotConfirmALaunch() {
        launch.use(30);
        assertTrue(sample(31, 0, 1).isEmpty());
        assertFalse(sample(52, 0, 1).orElseThrow().launchedEye());
        assertFalse(uses.retrying());
        launch.use(70);
        launch.spawn(71);
        assertFalse(sample(72, 0, 16).orElseThrow().launchedEye());
        assertFalse(uses.retrying());
    }

    @Test void inventoryFirstKeepsThePreviousSnapshotUntilTheBlockArrives() {
        uses.expect(a, Kind.ENDER_EYE, 10);
        assertTrue(sample(11, 0, 1).isEmpty());
        assertTrue(uses.retrying());
        world.put(a, Kind.ENDER_EYE);
        assertEquals(1, sample(12, 0, 1).orElseThrow().eyes());
        assertFalse(uses.retrying());
        assertEquals(0, sample(13, 0, 1).orElseThrow().eyes());
    }

    @Test void blockFirstWaitsForTheInventoryAndDuplicateClicksOnlyCountOnce() {
        uses.expect(a, Kind.ENDER_EYE, 0);
        uses.expect(a, Kind.ENDER_EYE, 1);
        world.put(a, Kind.ENDER_EYE);
        assertEquals(0, sample(3, 0, 0).orElseThrow().eyes());
        assertEquals(1, sample(11, 0, 1).orElseThrow().eyes());
        assertEquals(0, sample(15, 0, 1).orElseThrow().eyes());
    }

    @Test void twoDifferentSlotsCanFinishOnDifferentTicks() {
        uses.expect(a, Kind.ENDER_EYE, 0);
        uses.expect(b, Kind.ENDER_EYE, 1);
        world.put(a, Kind.ENDER_EYE);
        assertTrue(sample(3, 0, 2).isEmpty());
        world.put(b, Kind.ENDER_EYE);
        assertEquals(2, sample(8, 0, 2).orElseThrow().eyes());
    }

    @Test void timeoutDoesNotInventAnInsertOrAssociateLateChangesWithAnotherLoss() {
        uses.expect(a, Kind.ENDER_EYE, 0);
        assertTrue(sample(3, 0, 1).isEmpty());
        assertTrue(sample(12, 0, 1).isEmpty());
        assertEquals(0, sample(13, 0, 1).orElseThrow().eyes());
        assertFalse(uses.retrying());
        world.put(a, Kind.ENDER_EYE);
        assertEquals(0, sample(14, 0, 1).orElseThrow().eyes());
    }

    @Test void missingChunkAndWorldChangeDiscardUnfinishedEvidence() {
        uses.expect(a, Kind.ENDER_EYE, 1);
        assertTrue(sample(2, 0, 1).isEmpty());
        assertEquals(0, uses.sample(3, 0, 1, p -> false, (p, k) -> true).orElseThrow().eyes());
        assertFalse(uses.retrying());
        uses.expect(a, Kind.ENDER_EYE, 5);
        assertTrue(sample(6, 0, 1).isEmpty());
        uses.clear();
        world.put(a, Kind.ENDER_EYE);
        assertFalse(uses.retrying());
        assertEquals(0, sample(7, 0, 1).orElseThrow().eyes());
    }

    @Test void neverDelayUnrelatedLossOrForgetAnObsidianPlacement() {
        uses.expect(a, Kind.OBSIDIAN, 1);
        assertEquals(0, sample(2, 0, 1).orElseThrow().eyes());
        assertTrue(sample(3, 1, 0).isEmpty());
        world.put(a, Kind.OBSIDIAN);
        assertEquals(1, sample(4, 1, 0).orElseThrow().obsidian());
        uses.expect(b, Kind.ENDER_EYE, 5);
        world.put(b, Kind.ENDER_EYE);
        assertEquals(1, sample(8, 0, 2).orElseThrow().eyes());
    }

    @Test void doNotDiscardTheSecondClickWhenOnlyTheFirstHasBeenAcknowledged() {
        uses.expect(a, Kind.ENDER_EYE, 1);
        uses.expect(b, Kind.ENDER_EYE, 6);
        world.put(a, Kind.ENDER_EYE);
        assertEquals(1, sample(8, 0, 1).orElseThrow().eyes());
        world.put(b, Kind.ENDER_EYE);
        assertEquals(1, sample(18, 0, 1).orElseThrow().eyes());
    }

    @Test void bothFrameUpdatesMayArriveBeforeTheSecondInventoryReply() {
        uses.expect(a, Kind.ENDER_EYE, 1);
        uses.expect(b, Kind.ENDER_EYE, 6);
        world.put(a, Kind.ENDER_EYE);
        world.put(b, Kind.ENDER_EYE);
        assertTrue(sample(7, 0, 1).isEmpty());
        assertEquals(2, sample(8, 0, 2).orElseThrow().eyes());
        assertFalse(uses.retrying());
    }
}
