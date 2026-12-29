package io.github.smallling.mcguide.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HudLayoutTest {
    @Test void leavesRoomForDragonBarAtTheCampaignResolution() {
        assertEquals(22, HudLayout.belowBossBars(8, 169, 450, 280, 9, 1));
        assertEquals(41, HudLayout.belowBossBars(8, 169, 450, 280, 9, 2));
        assertEquals(62, HudLayout.belowBossBars(62, 169, 450, 280, 9, 1));
    }

    @Test void stopsAtTheVanillaLimitAndRespectsWideScreens() {
        assertEquals(8, HudLayout.belowBossBars(8, 169, 450, 280, 9, 0));
        assertEquals(8, HudLayout.belowBossBars(8, 169, 900, 280, 9, 3));
        assertEquals(79, HudLayout.belowBossBars(8, 280, 450, 240, 9, 100));
    }
}
