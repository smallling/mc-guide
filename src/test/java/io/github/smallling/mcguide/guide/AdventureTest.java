package io.github.smallling.mcguide.guide;

import org.junit.jupiter.api.Test;
import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.guide.Observation.*;
import static io.github.smallling.mcguide.guide.Step.Choice;
import static org.junit.jupiter.api.Assertions.*;

class AdventureTest {
    final Scene s = new Scene();

    @Test void readyPortalIsEnoughEvenWithoutDiamondTools() {
        s.session.select(Goal.NETHER);
        assertEquals("portal.choose", s.id());
        s.session.choose(Choice.PORTAL);
        assertEquals("portal.enter", s.id());
        s.dimension = Dimension.NETHER;
        assertEquals("done.NETHER", s.id());
    }

    @Test void waterCastAndLightFrame() {
        s.session.select(Goal.NETHER);
        s.add(WATER_BUCKET);
        s.update();
        s.session.choose(Choice.CAST);
        assertEquals("portal.cast", s.id());
        s.session.choose(Choice.FRAME);
        s.add(FLINT, IRON_INGOT);
        assertEquals("craft.flint_and_steel", s.id());
        s.add(FLINT_AND_STEEL);
        assertEquals("portal.light", s.id());
        s.focus = Focus.PORTAL;
        assertEquals("portal.enter", s.id());
    }

    @Test void strongholdScenarioFromRoadmap() {
        s.session.select(Goal.STRONGHOLD);
        s.session.slots(6);
        s.add(ENDER_EYE, 2).add(ENDER_PEARL, 4).add(BLAZE_ROD, 2);
        assertEquals("craft.blaze_powder", s.id());
        assertEquals(2, s.update().batches());
        s.clear().add(ENDER_EYE, 3).add(ENDER_PEARL, 4).add(BLAZE_POWDER, 4);
        assertEquals("craft.ender_eye", s.id());
        assertEquals(3, s.update().batches());
        s.add(ENDER_EYE, 3);
        s.session.tick(new Safety.Vitals(8, 20, 300, 300, false, false));
        s.session.tick(new Safety.Vitals(6, 20, 300, 300, false, false));
        s.session.tick(new Safety.Vitals(3, 20, 300, 300, false, false));
        assertEquals("danger.hurt", s.id());
        s.session.slots(4);
        s.tick(61);
        assertEquals("eyes.fill", s.id());
        assertTrue(s.update().action().contains("4"));
        s.session.choose(Choice.LIT);
        assertEquals("done.STRONGHOLD", s.id());
        s.session.select(Goal.DRAGON);
        assertEquals("end.prepare", s.id());
    }

    @Test void neverAssumeEveryFrameIsEmptyOrGuessNewCount() {
        s.focus = Focus.FILLED_FRAME;
        s.add(ENDER_EYE, 5);
        assertEquals("stronghold.room", s.id());
        s.session.slots(4);
        assertEquals("eyes.fill", s.id());
        s.clear().add(ENDER_EYE, 3);
        assertEquals("stronghold.room", s.id());
        s.session.slots(3);
        assertEquals("eyes.fill", s.id());
        s.focus = Focus.END_PORTAL;
        assertEquals("end.prepare", s.id());
        assertThrows(IllegalArgumentException.class, () -> s.session.slots(13));
    }

    @Test void powderAndPearlsCanBeFoundInAnyOrder() {
        s.session.select(Goal.STRONGHOLD);
        s.add(BLAZE_POWDER, 2);
        assertEquals("eyes.pearls", s.id());
        s.add(ENDER_PEARL);
        assertEquals("craft.ender_eye", s.id());
        s.clear().add(ENDER_PEARL);
        assertEquals("portal.choose", s.id());
        s.add(BLAZE_ROD);
        assertEquals("craft.blaze_powder", s.id());
        s.clear().add(ENDER_EYE);
        assertEquals("eyes.trace", s.id());
    }

    @Test void peacefulIsNotAReasonToFarmBlazes() {
        s.dimension = Dimension.NETHER;
        s.peaceful = true;
        assertEquals("nether.land", s.id());
        s.session.choose(Choice.READY);
        assertEquals("nether.peaceful", s.id());
        s.session.choose(Choice.RETURN);
        assertEquals("nether.return", s.id());
    }

    @Test void endToEndAutomaticRouteNeedsNoExtensions() {
        assertEquals("wood.log", s.id());
        s.add(MINE_IRON);
        assertEquals("iron.mine", s.id());
        s.add(MINE_DIAMOND, SHIELD);
        assertEquals("portal.choose", s.id());
        s.add(OBSIDIAN, 10);
        assertEquals("portal.build", s.id());
        s.focus = Focus.PORTAL;
        assertEquals("portal.enter", s.id());
        s.focus = Focus.NONE;
        s.dimension = Dimension.NETHER;
        assertEquals("nether.land", s.id());
        s.session.choose(Choice.READY);
        assertEquals("nether.fortress", s.id());
        s.session.choose(Choice.FORTRESS);
        assertEquals("nether.blaze", s.id());
        s.add(BLAZE_ROD, 6);
        assertEquals("nether.return", s.id());
        s.dimension = Dimension.OVERWORLD;
        assertEquals("craft.blaze_powder", s.id());
        s.clear().add(BLAZE_POWDER, 12);
        assertEquals("eyes.pearls", s.id());
        s.add(ENDER_PEARL, 12);
        assertEquals("craft.ender_eye", s.id());
        s.clear().add(ENDER_EYE, 12);
        assertEquals("eyes.trace", s.id());
        s.session.choose(Choice.STRONGHOLD);
        assertEquals("stronghold.room", s.id());
        s.session.slots(9);
        assertEquals("eyes.fill", s.id());
        s.session.choose(Choice.LIT);
        assertEquals("end.prepare", s.id());
        s.session.choose(Choice.READY);
        assertEquals("end.enter", s.id());
        s.dimension = Dimension.END;
        assertEquals("dragon.land", s.id());
        s.session.choose(Choice.READY);
        assertEquals("dragon.crystal", s.id());
        s.session.choose(Choice.NEXT);
        assertEquals("dragon.fight", s.id());
        s.session.choose(Choice.DRAGON);
        assertNull(s.update());
        s.dimension = Dimension.OVERWORLD;
        assertNull(s.update());
        assertTrue(s.profile.knows(Profile.Mark.DRAGON));
    }

    @Test void oldSaveWithEnteredNetherDoesNotRepeatWoodTutorial() {
        s.profile.mark(Profile.Mark.NETHER);
        assertNotEquals("wood.log", s.id());
    }

    @Test void retractingASlotEstimateDoesNotPretendThePortalIsStillOpen() {
        s.session.select(Goal.STRONGHOLD);
        s.update();
        s.session.slots(0);
        assertEquals("done.STRONGHOLD", s.id());
        s.session.slots(-1);
        assertEquals("stronghold.room", s.id());
        assertFalse(s.profile.knows(Profile.Mark.PORTAL_LIT));
    }

    @Test void avoidWrongMiningToolAndRespectKnownEnchantment() {
        s.focus = Focus.DIAMOND_ORE;
        s.add(MINE_DIAMOND);
        assertEquals("diamond.tool", s.id());
        s.session.select(Goal.DIAMOND);
        s.holdingSuitable = true;
        assertEquals("diamond.mine", s.id());
        s.session.select(Goal.ENCHANT);
        s.add(BOOK).add(DIAMOND, 2).add(OBSIDIAN, 3);
        assertEquals("enchant.obsidian", s.id());
        assertTrue(s.update().action().contains("1"));
    }
}
