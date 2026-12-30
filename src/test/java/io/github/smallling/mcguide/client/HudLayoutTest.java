package io.github.smallling.mcguide.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HudLayoutTest {
    @Test void keepsPunctuationAndPairedQuotesWithTheText() {
        assertEquals(5, GuideUi.wrapEnd("一次只引一只，注意身后。", 6));
        assertEquals(2, GuideUi.wrapEnd("选择「返程」", 3));
        assertEquals(4, GuideUi.wrapEnd("选择「返程」。", 6));
        assertEquals(1, GuideUi.wrapEnd("下界  ，小心", 2));
        assertEquals(1, GuideUi.wrapEnd("字，", 1));
        assertEquals(2, GuideUi.wrapEnd("字。", 2));
    }

    @Test void punctuationReflowPreservesSupplementaryCharacters() {
        assertEquals(1, GuideUi.wrapEnd("甲𠮷，乙", 3));
        assertEquals(2, GuideUi.wrapEnd("𠮷，乙", 2));
        assertEquals(0, GuideUi.wrapEnd("𠮷，乙", 0));
    }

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
