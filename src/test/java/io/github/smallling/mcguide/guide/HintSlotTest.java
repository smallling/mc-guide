package io.github.smallling.mcguide.guide;

import org.junit.jupiter.api.Test;

import static io.github.smallling.mcguide.guide.Kind.*;
import static org.junit.jupiter.api.Assertions.*;

class HintSlotTest {
    private final HintSlot slot = new HintSlot();
    private final Scene s = new Scene();
    private final Stub stub = new Stub();

    private static final class Stub implements GuideOverlay {
        int samples, opened, stopped;
        boolean fail;
        public Step update(Observation o) {
            if (fail) throw new IllegalStateException("broken overlay");
            samples++;
            return Step.of("temporary", "临时任务", "试验", String.valueOf(o.count(IRON_INGOT)), "原因", "做法", "");
        }
        public void openDetails() { opened++; }
        public void detached() { stopped++; }
    }

    @Test void anAbsentOverlayDoesNotChangeOrPollThePlanner() {
        for (Kind kind : new Kind[]{LOG, STONE, IRON_INGOT, MINE_IRON, MINE_DIAMOND, SHIELD, BLAZE_ROD}) {
            Step regular = s.add(kind).update();
            slot.refresh(s.session);
            assertEquals(regular, slot.visible(s.session));
            assertFalse(slot.open(s.session));
        }
        assertEquals(0, stub.samples);
    }

    @Test void pauseRevealsTheUpdatedGoalAndDoesNotReserveItems() {
        s.session.select(Goal.MINING);
        s.add(MINE_IRON).update();
        assertTrue(slot.attach(stub, s.session));
        assertTrue(slot.open(s.session));
        assertEquals(1, stub.opened);
        s.add(MINE_DIAMOND, IRON_INGOT).update();
        slot.refresh(s.session);
        assertEquals("1", slot.visible(s.session).count());
        slot.detach();
        assertEquals(1, stub.stopped);
        assertEquals("done.MINING", slot.visible(s.session).id());
        assertEquals(Goal.MINING, s.profile.goal());
    }

    @Test void silenceEmergencyAndRecoveryTakePrecedenceEvenWithSuppressedAlerts() {
        s.add(MINE_IRON).update();
        s.profile.silent(true);
        slot.attach(stub, s.session);
        assertNull(slot.visible(s.session));
        s.profile.silent(false);
        s.session.tick(new Safety.Vitals(5, 20, 300, 300, false, true));
        slot.refresh(s.session);
        assertEquals("danger.fire", slot.visible(s.session).id());
        s.profile.alerts(false);
        assertNull(slot.visible(s.session));
        s.session.die();
        s.clear().update();
        slot.refresh(s.session);
        assertEquals("recover.choose", slot.visible(s.session).id());
        assertEquals(0, stub.samples);
        s.session.choose(Step.Choice.RESUME);
        slot.refresh(s.session);
        assertEquals("temporary", slot.visible(s.session).id());
        assertEquals(1, stub.samples);
    }

    @Test void overlayFailureReturnsToFreeExplorationAndDoesNotRetry() {
        s.session.select(Goal.FREE);
        s.update();
        assertTrue(slot.attach(stub, s.session));
        stub.fail = true;
        slot.refresh(s.session);
        slot.refresh(s.session);
        assertFalse(slot.owns(stub));
        assertEquals(1, stub.stopped);
        assertNull(slot.visible(s.session));
        assertEquals(Goal.FREE, s.profile.goal());
    }
}
