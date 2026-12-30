package io.github.smallling.mcguide.client;

import org.junit.jupiter.api.Test;

import static io.github.smallling.mcguide.client.NetherTrail.Point;
import static org.junit.jupiter.api.Assertions.*;

class NetherTrailTest {
    final NetherTrail trail = new NetherTrail();
    final Point door = new Point(26, 72, 24);
    final Point bend = new Point(-418, 59, -457);

    @Test void reportsOffsetsEvenAcrossNegativeCoordinates() {
        assertEquals("东 444 格  ·  南 481 格  ·  高 13 格", door.relativeTo(bend));
        assertEquals("西 444 格  ·  北 481 格  ·  低 13 格", bend.relativeTo(door));
        assertEquals("已在这一格", door.relativeTo(door));
        assertEquals("北 1 格", door.relativeTo(new Point(26, 72, 25)));
        assertEquals("X -418   Y 59   Z -457", bend.coordinates());
    }

    @Test void browsingDoesNotEraseNewerMarksOrRepeatTheLast() {
        trail.add(door);
        trail.add(bend);
        trail.earlier();
        trail.earlier();
        trail.undo();
        trail.add(bend);
        assertEquals(2, trail.size());
        assertEquals(door, trail.current());
        trail.later();
        trail.later();
        assertEquals(bend, trail.current());
        trail.undo();
        assertEquals(1, trail.number());
        assertEquals(door, trail.current());
        trail.undo();
        trail.undo();
        assertNull(trail.current());
        assertEquals(0, trail.number());
    }

    @Test void fullListProtectsTheEntranceAndResetLeavesNoCoordinate() {
        trail.add(door);
        for (int i = 1; i < NetherTrail.LIMIT; i++) trail.add(new Point(i, 12, -4));
        assertFalse(trail.canAdd(bend));
        trail.add(bend);
        for (int i = 0; i < NetherTrail.LIMIT; i++) trail.earlier();
        assertEquals(door, trail.current());
        assertEquals(NetherTrail.LIMIT, trail.size());
        trail.clear();
        trail.later();
        assertNull(trail.current());
        assertTrue(trail.canAdd(bend));
    }
}
