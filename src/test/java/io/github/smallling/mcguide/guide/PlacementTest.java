package io.github.smallling.mcguide.guide;

import java.util.Optional;
import org.junit.jupiter.api.Test;

import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.guide.Step.Choice;
import static org.junit.jupiter.api.Assertions.*;

final class PlacementTest {
    private final Scene s = new Scene();

    private String changes(int obsidian, int eyes) {
        s.session.update(s.state(), Optional.empty(), new GuideSession.Placements(obsidian, eyes));
        return s.session.detail().id();
    }

    private String launch() {
        s.session.update(s.state(), Optional.empty(), new GuideSession.Placements(0, 0, true));
        return s.session.detail().id();
    }

    @Test void storingAndRetrievingSixteenEyesChecksBeforeRecommendingReplacement() {
        s.profile.mark(Profile.Mark.NETHER);
        s.add(ENDER_EYE, 16);
        s.update();
        for (int i = 1; i < 16; i++) s.session.choose(Choice.MORE);
        assertEquals("eyes.trace", s.id());
        s.clear().add(MINE_DIAMOND);
        assertEquals("eyes.recheck", s.id());
        assertEquals("随身 0/16", s.session.detail().count());
        assertTrue(s.session.detail().choices().contains(Choice.RESUPPLY));
        s.add(ENDER_EYE, 10);
        assertEquals("eyes.recheck", s.id());
        assertEquals("随身 10/16", s.session.detail().count());
        s.add(ENDER_EYE, 6);
        assertEquals("eyes.trace", s.id());
        assertFalse(s.session.route().checkEyes);
    }

    @Test void choosingToReplaceLostEyesOnlyRequestsTheShortfall() {
        s.profile.mark(Profile.Mark.NETHER);
        s.add(ENDER_EYE, 3);
        s.update();
        s.session.choose(Choice.MORE);
        s.session.choose(Choice.MORE);
        s.clear().add(ENDER_EYE, BLAZE_POWDER, ENDER_PEARL);
        assertEquals("eyes.recheck", s.id());
        s.session.choose(Choice.RESUPPLY);
        assertEquals("eyes.pearls", s.id());
        assertEquals("珍珠 1/2", s.session.detail().count());
    }

    @Test void resupplyFromTheLastSearchEyeCanLeadBackToPortalConstruction() {
        s.add(ENDER_EYE);
        assertEquals("eyes.trace", s.id());
        s.clear().add(OBSIDIAN, 11);
        assertEquals("eyes.recheck", s.id());
        s.session.choose(Choice.RESUPPLY);
        assertEquals("portal.build", s.id());
        s.clear().add(OBSIDIAN, 10);
        assertEquals("portal.building", changes(1, 0));
    }

    @Test void unconfirmedLossOfTheOnlyEyeIsNeitherALaunchNorAReasonToRestart() {
        s.add(ENDER_EYE);
        assertEquals("eyes.trace", s.id());
        s.clear();
        assertEquals("eyes.recheck", s.id());
        s.session.slots(2);
        assertFalse(s.session.route().checkEyes);
        assertNotEquals("eyes.recheck", s.id());
    }

    @Test void recheckNeverCrossesDeathDimensionOrAnExplicitGoalSwitch() {
        for (int next = 0; next < 3; next++) {
            Scene world = new Scene();
            world.add(ENDER_EYE);
            assertEquals("eyes.trace", world.id());
            assertEquals("eyes.recheck", world.clear().id());
            switch (next) {
                case 0 -> world.session.die();
                case 1 -> world.session.changeDimension();
                case 2 -> world.session.select(Goal.HOME);
            }
            assertFalse(world.session.route().checkEyes);
            assertNotEquals("eyes.recheck", world.id());
        }
    }

    @Test void throwingOneOfFourteenEyesKeepsTheSearchActiveUntilThePlayerReplans() {
        s.profile.mark(Profile.Mark.NETHER);
        s.add(ENDER_EYE, 14).add(ENDER_PEARL);
        s.update();
        for (int i = 1; i < 14; i++) s.session.choose(Choice.MORE);
        assertEquals("eyes.trace", s.id());
        s.clear().add(ENDER_EYE, 13).add(ENDER_PEARL);
        assertEquals("eyes.follow", launch());
        s.tick(200);
        assertEquals("eyes.follow", s.id());
        assertEquals(14, s.session.route().targetEyes());
        s.session.choose(Choice.RESUPPLY);
        assertEquals("eyes.powder", s.id());
    }

    @Test void lastEyeCanDropAndBeRecoveredButTheHintDoesNotAssumeItSurvived() {
        s.session.select(Goal.STRONGHOLD);
        s.add(ENDER_EYE);
        s.update();
        s.clear();
        assertEquals("eyes.follow", launch());
        s.tick(90);
        s.add(ENDER_EYE);
        assertEquals("eyes.follow", s.id());
        s.clear();
        assertEquals("eyes.follow", launch());
        s.tick(161);
        assertNotEquals("eyes.follow", s.id());
    }

    @Test void inventoryChangesAloneAreNotSearchOrFrameEvidence() {
        s.add(ENDER_EYE, 2);
        s.update();
        s.session.choose(Choice.MORE);
        s.clear().add(ENDER_EYE);
        assertNotEquals("eyes.follow", s.id());
        s.session.slots(1);
        s.clear();
        assertEquals("stronghold.room", launch());
        assertFalse(s.profile.knows(Profile.Mark.PORTAL_LIT));
    }

    @Test void firstArrivalDuringSearchGoesStraightToLookingForTheRoom() {
        s.add(ENDER_EYE, 3);
        s.update();
        s.clear().add(ENDER_EYE, 2);
        assertEquals("eyes.follow", launch());
        s.profile.mark(Profile.Mark.STRONGHOLD);
        assertEquals("stronghold.room", s.id());
        assertEquals(-1, s.session.route().slots());
        s.session.choose(Choice.FIND);
        assertEquals("eyes.trace", s.id());
        assertEquals("eyes.trace", s.id());
    }

    @Test void pastStrongholdMilestoneDoesNotMeanStandingInTheRoom() {
        s.profile.mark(Profile.Mark.STRONGHOLD);
        s.add(ENDER_EYE, 13);
        assertEquals("stronghold.known", s.id());
        s.session.choose(Choice.FIND);
        assertEquals("eyes.trace", s.id());
        s.clear().add(ENDER_EYE, 12);
        assertEquals("eyes.follow", launch());
        assertEquals("eyes.follow", s.id());
    }

    @Test void buildingDoesNotSendThePlayerMiningAfterEveryBlock() {
        s.add(OBSIDIAN, 10);
        assertEquals("portal.build", s.id());
        s.clear().add(OBSIDIAN, 8);
        assertEquals("portal.building", changes(2, 0));
        s.clear();
        assertEquals("portal.building", changes(8, 0));
        assertEquals("portal.building", s.id());
        s.add(FLINT_AND_STEEL);
        s.session.choose(Choice.FRAME);
        assertEquals("portal.light", s.id());
    }

    @Test void buildingStartsOnTheFirstVerifiedPlacementEvenWithExtraObsidian() {
        s.add(OBSIDIAN, 11);
        assertEquals("portal.build", s.id());
        s.clear().add(OBSIDIAN, 10);
        assertEquals("portal.building", changes(1, 0));
        assertEquals("随身黑曜石 10 块", s.update().count());
        s.add(OBSIDIAN, 5);
        assertEquals("portal.building", s.id());
        s.session.route().leaveBuildSite();
        assertEquals("portal.build", s.id());
    }

    @Test void aBorrowedStackDoesNotStartANewMiningRouteWhenReturned() {
        s.add(OBSIDIAN, 11);
        assertEquals("portal.build", s.id());
        s.clear();
        assertEquals("portal.recheck", s.id());
        s.session.choose(Choice.CAST);
        assertEquals("portal.cast", s.add(WATER_BUCKET).id());
        s.session.changeDimension();
        assertNotEquals("portal.recheck", s.id());
    }

    @Test void losingAFullSupplyOfObsidianIsNotEvidenceOfPlacementOrStorage() {
        s.session.select(Goal.NETHER);
        s.add(MINE_OBSIDIAN).add(OBSIDIAN, 11);
        assertEquals("portal.build", s.id());
        s.clear().add(MINE_OBSIDIAN);
        assertEquals("portal.recheck", s.id());
        assertEquals("随身 0/10", s.update().count());
        s.add(OBSIDIAN, 6);
        assertEquals("随身 6/10", s.update().count());
        s.session.choose(Choice.MINE);
        assertEquals("portal.mine", s.id());
        s.add(OBSIDIAN, 5);
        assertEquals("portal.build", s.id());
        s.clear().add(MINE_OBSIDIAN);
        assertEquals("portal.recheck", s.id());
        s.add(OBSIDIAN, 11);
        assertEquals("portal.build", s.id());
        s.clear().add(MINE_OBSIDIAN).add(OBSIDIAN, 10);
        assertEquals("portal.building", changes(1, 0));
    }

    @Test void dropsDoNotStartConstructionAndLeavingTheSiteEndsIt() {
        s.session.select(Goal.NETHER);
        s.add(MINE_OBSIDIAN).add(OBSIDIAN, 10);
        assertEquals("portal.build", s.id());
        s.clear().add(MINE_OBSIDIAN).add(OBSIDIAN, 8);
        assertNotEquals("portal.building", changes(1, 0));
        s.add(OBSIDIAN, 2);
        assertEquals("portal.build", s.id());
        s.clear().add(MINE_OBSIDIAN);
        assertEquals("portal.building", changes(10, 0));
        s.session.route().leaveBuildSite();
        assertNotEquals("portal.building", s.id());
    }

    @Test void verifiedInsertsReduceTheCountWithoutDeclaringThePortalOpen() {
        s.session.slots(12);
        s.add(ENDER_EYE, 13);
        assertEquals("eyes.fill", s.id());
        for (int n = 12; n > 1; n--) {
            s.clear().add(ENDER_EYE, n);
            assertEquals("eyes.fill", changes(0, 1));
            assertEquals(n - 1, s.session.route().slots());
        }
        s.clear().add(ENDER_EYE);
        assertEquals("eyes.verify", changes(0, 1));
        assertFalse(s.profile.knows(Profile.Mark.PORTAL_LIT));
        assertEquals("eyes.verify", s.id());
        s.focus = Observation.Focus.END_PORTAL;
        assertEquals("end.prepare", s.id());
    }

    @Test void mixedLossInvalidatesRatherThanSilentlyFillingSlots() {
        s.session.slots(4);
        s.add(ENDER_EYE, 4);
        assertEquals("eyes.fill", s.id());
        s.clear().add(ENDER_EYE);
        assertEquals("stronghold.room", changes(0, 2));
        assertEquals(-1, s.session.route().slots());
        s.session.slots(1);
        s.clear();
        assertEquals("eyes.verify", changes(0, 1));
        s.session.slots(2);
        assertNotEquals("eyes.verify", s.id());
        assertEquals(2, s.session.route().slots());
    }
}
