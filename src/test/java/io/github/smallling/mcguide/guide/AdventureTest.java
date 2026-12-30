package io.github.smallling.mcguide.guide;

import org.junit.jupiter.api.Test;
import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.guide.Observation.*;
import static io.github.smallling.mcguide.guide.Step.Choice;
import static org.junit.jupiter.api.Assertions.*;

class AdventureTest {
    final Scene s = new Scene();

    @Test void returningForPearlsDoesNotRequireCarryingThePowderAgain() {
        s.session.select(Goal.DRAGON);
        s.add(BLAZE_POWDER, 14);
        s.update();
        for (int i = 1; i < 14; i++) s.session.choose(Choice.MORE);
        s.clear().add(ENDER_PEARL, 3);
        s.dimension = Dimension.NETHER;
        assertEquals("nether.land", s.id());
        assertTrue(s.update().choices().contains(Choice.PEARLS));
        s.session.choose(Choice.PEARLS);
        assertTrue(s.update().action().contains("11"));
        s.add(ENDER_PEARL, 11);
        assertEquals("nether.return", s.id());
        assertTrue(s.update().why().contains("珍珠"));
        s.dimension = Dimension.OVERWORLD;
        s.add(MINE_OBSIDIAN);
        assertEquals("eyes.powder", s.id());
        assertTrue(s.update().count().contains("0/14"));
        s.add(BLAZE_POWDER, 14);
        assertEquals("craft.ender_eye", s.id());
        assertEquals(14, s.update().batches());
    }

    @Test void checkingStorageUsesTheActualFrameDeficitAndCanLeadBackToAnExistingPortal() {
        s.profile.mark(Profile.Mark.NETHER);
        s.session.slots(8);
        s.add(ENDER_EYE, 2).add(ENDER_PEARL, 6).add(BLAZE_ROD).add(BLAZE_POWDER).add(MINE_OBSIDIAN);
        assertEquals("eyes.powder", s.id());
        assertTrue(s.update().count().contains("3/6"));
        assertTrue(s.update().choices().containsAll(java.util.List.of(Choice.RESTOCK, Choice.SLOTS)));
        s.session.choose(Choice.RESTOCK);
        assertEquals("portal.choose", s.id());
        s.session.choose(Choice.PORTAL);
        assertEquals("portal.enter", s.id());
        s.dimension = Dimension.NETHER;
        assertEquals("nether.land", s.id());
        s.dimension = Dimension.OVERWORLD;
        s.update();
        s.session.slots(8);
        assertEquals("eyes.powder", s.id());
        s.add(BLAZE_POWDER, 3);
        assertEquals("craft.blaze_powder", s.id());
    }

    @Test void collectingPearlsOnTheWayBackIsOptionalAndUsesRealCounts() {
        s.dimension = Dimension.NETHER;
        s.add(BLAZE_ROD, 5).add(ENDER_EYE, 2).add(ENDER_PEARL, 3);
        assertEquals("nether.land", s.id());
        s.session.choose(Choice.READY);
        assertEquals("nether.return", s.id());
        assertTrue(s.update().choices().contains(Choice.PEARLS));
        s.session.choose(Choice.PEARLS);
        assertEquals("nether.pearls", s.id());
        assertTrue(s.update().action().contains("7"));
        s.add(ENDER_PEARL, 7);
        assertEquals("nether.return", s.id());
        assertFalse(s.update().choices().contains(Choice.PEARLS));
        s.dimension = Dimension.OVERWORLD;
        assertEquals("craft.blaze_powder", s.id());
        assertEquals(5, s.update().batches());
    }

    @Test void walkingIntoTheForestRevivesAnIdlePearlHintWithoutCancellingSnooze() {
        s.dimension = Dimension.NETHER;
        s.add(BLAZE_POWDER, 12).add(ENDER_PEARL, 3);
        s.update();
        s.session.choose(Choice.READY);
        s.session.choose(Choice.PEARLS);
        assertEquals("珍珠 3/12", s.update().count());
        assertTrue(s.update().action().contains("留意诡异森林"));
        s.tick(1950);
        assertNull(s.update());
        s.warpedForest = true;
        Step forest = s.update();
        assertEquals("nether.pearls", forest.id());
        assertEquals("诡异森林 3/12", forest.count());
        assertTrue(forest.action().contains("搭顶棚"));
        assertTrue(forest.action().contains("9 颗"));
        assertTrue(forest.choices().contains(Choice.RETURN));
        s.session.snooze();
        s.warpedForest = false;
        assertNull(s.update());
        assertEquals("珍珠 3/12", s.session.detail().count());
        s.warpedForest = true;
        assertNull(s.update());
        s.add(ENDER_PEARL, 9);
        assertEquals("nether.return", s.id());
    }

    @Test void forestAloneNeverStartsAnOptionalHunt() {
        s.dimension = Dimension.NETHER;
        s.warpedForest = true;
        s.add(BLAZE_ROD, 6);
        assertEquals("nether.land", s.id());
        s.session.choose(Choice.READY);
        assertEquals("nether.return", s.id());
        s.session.choose(Choice.PEARLS);
        s.peaceful = true;
        assertEquals("nether.return", s.id());
    }

    @Test void returningWithStoredPowderReportsThePearlsActuallyAcquired() {
        s.profile.mark(Profile.Mark.NETHER);
        s.dimension = Dimension.NETHER;
        s.add(BLAZE_ROD, 6);
        s.update();
        s.session.choose(Choice.READY);
        s.session.choose(Choice.PEARLS);
        s.clear().add(ENDER_PEARL, 3);
        assertEquals("nether.pearls", s.id());
        s.session.choose(Choice.RETURN);
        Step returning = s.update();
        assertEquals("nether.return", returning.id());
        assertEquals("珍珠 3/12", returning.count());
        assertTrue(returning.why().contains("提前返程"));
        assertFalse(returning.choices().contains(Choice.PEARLS));
        s.add(ENDER_PEARL, 9);
        assertTrue(s.update().why().contains("已达到"));
        s.session.changeDimension();
        s.dimension = Dimension.OVERWORLD;
        assertEquals("eyes.powder", s.id());
        s.dimension = Dimension.NETHER;
        s.session.changeDimension();
        assertEquals("nether.land", s.id());
        s.session.choose(Choice.RETURN);
        assertEquals("可用烈焰粉 0", s.update().count());
    }

    @Test void returningEarlyAlwaysStopsTheDetour() {
        s.dimension = Dimension.NETHER;
        s.add(BLAZE_POWDER, 14);
        s.update();
        s.session.choose(Choice.READY);
        s.session.choose(Choice.PEARLS);
        assertEquals("nether.pearls", s.id());
        s.session.choose(Choice.RETURN);
        assertEquals("nether.return", s.id());
        assertFalse(s.update().choices().contains(Choice.PEARLS));
    }

    @Test void spawningInsideAFortressStillChecksTheExitButDoesNotSendYouBack() {
        s.update();
        s.session.changeDimension();
        s.dimension = Dimension.NETHER;
        s.profile.mark(Profile.Mark.FORTRESS);
        assertEquals("nether.land", s.id());
        assertTrue(s.update().next().contains("掩体"));
        s.session.choose(Choice.READY);
        assertEquals("nether.blaze", s.id());
        s.dimension = Dimension.OVERWORLD;
        s.update();
        s.dimension = Dimension.NETHER;
        assertEquals("nether.land", s.id());
        s.session.choose(Choice.READY);
        assertEquals("nether.fortress", s.id());
    }

    @Test void fortressUnlockedOnTheWayAdvancesWithoutAManualConfirmation() {
        s.update();
        s.dimension = Dimension.NETHER;
        s.update();
        s.session.choose(Choice.READY);
        assertEquals("nether.fortress", s.id());
        s.profile.mark(Profile.Mark.FORTRESS);
        assertEquals("nether.blaze", s.id());
    }

    @Test void joiningAnOldNetherSaveDoesNotAssumeThePlayerIsStillAtTheFortress() {
        s.dimension = Dimension.NETHER;
        s.profile.mark(Profile.Mark.FORTRESS);
        assertEquals("nether.land", s.id());
        s.session.choose(Choice.READY);
        assertEquals("nether.fortress", s.id());
    }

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

    @Test void pearlSourcesAccountForDifficultyAndUncertainTrades() {
        s.session.select(Goal.STRONGHOLD);
        s.add(BLAZE_POWDER, 2);
        Step hunt = s.update();
        assertEquals("eyes.pearls", hunt.id());
        assertTrue(hunt.how().contains("专家级牧师"));
        assertTrue(hunt.how().contains("未必"));
        assertTrue(hunt.how().contains("两格高"));
        s.peaceful = true;
        Step peaceful = s.update();
        assertEquals(hunt.id(), peaceful.id());
        assertFalse(peaceful.how().contains("打末影人"));
        assertTrue(peaceful.how().contains("成年普通猪灵"));
        assertTrue(peaceful.how().contains("和平难度"));
        s.add(ENDER_PEARL);
        assertEquals("craft.ender_eye", s.id());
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
        assertEquals("done.DRAGON", s.id());
        s.dimension = Dimension.OVERWORLD;
        assertNull(s.update());
        assertTrue(s.profile.knows(Profile.Mark.DRAGON));
    }

    @Test void afterRetrievingGearCheckTheLandingButRememberAnExplicitCrystalConfirmation() {
        s.dimension = Dimension.END;
        s.add(MINE_DIAMOND, SHIELD);
        assertEquals("dragon.land", s.id());
        s.session.choose(Choice.READY);
        assertEquals("dragon.crystal", s.id());
        s.session.choose(Choice.NEXT);
        assertEquals("dragon.fight", s.id());
        s.session.die();
        s.dimension = Dimension.OVERWORLD;
        s.clear();
        assertEquals("recover.choose", s.id());
        s.session.choose(Choice.RECLAIM);
        s.dimension = Dimension.END;
        s.add(MINE_DIAMOND, SHIELD);
        assertEquals("recover.travel", s.id());
        s.session.choose(Choice.RESUME);
        assertEquals("dragon.land", s.id());
        s.session.choose(Choice.READY);
        assertEquals("dragon.fight", s.id());
        s.focus = Focus.CRYSTAL;
        assertEquals("dragon.crystal", s.id());
        s.focus = Focus.NONE;
        assertEquals("dragon.crystal", s.id());
        s.session.choose(Choice.NEXT);
        assertEquals("dragon.fight", s.id());
        s.session.select(Goal.DRAGON);
        s.session.choose(Choice.READY);
        assertEquals("dragon.crystal", s.id());
        assertFalse(s.profile.knows(Profile.Mark.DRAGON));
    }

    @Test void freshKillKeepsExitGuidanceThroughTheAnimationButNotOnALaterVisit() {
        s.dimension = Dimension.END;
        assertEquals("dragon.land", s.id());
        s.profile.mark(Profile.Mark.DRAGON);
        assertEquals("done.DRAGON", s.id());
        for (int t = 0; t < 240; t++) s.session.tick(new Safety.Vitals(20, 20, 300, 300, false, false));
        assertTrue(s.session.visible().action().contains("中央传送门"));
        s.dimension = Dimension.OVERWORLD;
        assertNull(s.update());
        s.dimension = Dimension.END;
        assertNull(s.update());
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
