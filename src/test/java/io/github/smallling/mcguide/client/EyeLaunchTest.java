package io.github.smallling.mcguide.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class EyeLaunchTest {
    private final EyeLaunch launch = new EyeLaunch();

    @Test void slowStrongholdLookupAndEitherPacketOrder() {
        launch.use(1);
        assertFalse(launch.sample(200, 0, 0));
        launch.spawn(300);
        assertTrue(launch.sample(310, 1, 0));
        assertFalse(launch.sample(320, 1, 0));

        launch.use(321);
        assertFalse(launch.sample(400, 1, 0));
        launch.spawn(401);
        assertTrue(launch.sample(410, 0, 0));
    }

    @Test void missingUseLatePacketsAndInsertsCannotStartSearch() {
        launch.spawn(4);
        assertFalse(launch.sample(10, 1, 0));
        launch.use(11);
        launch.spawn(612);
        assertFalse(launch.sample(620, 1, 0));
        launch.use(630);
        launch.spawn(640);
        assertFalse(launch.sample(670, 1, 0));
        launch.use(700);
        launch.spawn(710);
        assertFalse(launch.sample(720, 1, 1));
        assertFalse(launch.sample(725, 1, 0));
        launch.use(800);
        launch.clear();
        launch.spawn(805);
        assertFalse(launch.sample(810, 1, 0));
    }
}
