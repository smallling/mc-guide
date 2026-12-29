package io.github.smallling.mcguide.guide;

import org.junit.jupiter.api.Test;
import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.guide.Observation.*;
import static io.github.smallling.mcguide.guide.Step.Choice;
import static org.junit.jupiter.api.Assertions.*;

class LifeGoalsTest {
    final Scene s = new Scene();

    @Test void homeDoesNotForgetPortalOrDemandDragonFight() {
        s.session.select(Goal.DRAGON);
        s.session.slots(0);
        assertEquals("end.prepare", s.id());
        s.session.select(Goal.HOME);
        assertEquals("home.site", s.id());
        s.session.choose(Choice.BASE);
        assertEquals("done.HOME", s.id());
        s.session.select(Goal.DRAGON);
        assertEquals("end.prepare", s.id());
    }

    @Test void farmlandNeedsNoHoeAndRipeWheatIsReady() {
        s.session.select(Goal.FARM);
        assertEquals("farm.seeds", s.id());
        s.add(WHEAT_SEEDS);
        s.focus = Focus.FARMLAND;
        assertEquals("farm.sow", s.id());
        s.focus = Focus.DIRT;
        s.add(HOE);
        assertEquals("farm.till", s.id());
        s.focus = Focus.WHEAT;
        assertEquals("farm.grow", s.id());
        s.focus = Focus.RIPE_WHEAT;
        assertEquals("farm.harvest", s.id());
        s.session.choose(Choice.FINISH);
        assertEquals(Goal.FREE, s.profile.goal());
        assertTrue(s.profile.knows(Profile.Mark.FARMED));
        assertNull(s.update());
    }

    @Test void buildingUsesPlayerConfirmation() {
        s.session.select(Goal.BUILD);
        assertEquals("build.plan", s.id());
        s.session.choose(Choice.NEXT);
        assertEquals("build.walls", s.id());
        s.session.choose(Choice.NEXT);
        assertEquals("build.roof", s.id());
        s.session.choose(Choice.NEXT);
        assertEquals("build.finish", s.id());
        assertFalse(s.profile.knows(Profile.Mark.BUILT));
        s.session.choose(Choice.FINISH);
        assertTrue(s.profile.knows(Profile.Mark.BUILT));
        assertNull(s.update());
    }

    @Test void tradeUsesVisibleInformationOnly() {
        s.session.select(Goal.TRADE);
        assertEquals("trade.find", s.id());
        s.focus = Focus.VILLAGER;
        assertEquals("trade.earn", s.id());
        s.add(EMERALD);
        assertEquals("trade.offer", s.id());
        s.profile.mark(Profile.Mark.TRADED);
        assertEquals("done.TRADE", s.id());
    }

    @Test void exploringAndEndCityAreVoluntary() {
        s.profile.mark(Profile.Mark.DRAGON);
        assertNull(s.update());
        s.session.select(Goal.EXPLORE);
        assertEquals("explore.route", s.id());
        s.session.choose(Choice.NEXT);
        assertEquals("explore.food", s.id());
        s.add(FOOD);
        assertEquals("explore.trip", s.id());
        s.session.select(Goal.END_CITY);
        assertEquals("city.enter", s.id());
        s.dimension = Dimension.END;
        assertEquals("city.gateway", s.id());
        s.session.choose(Choice.NEXT);
        assertEquals("city.search", s.id());
        s.add(ELYTRA);
        assertEquals("done.END_CITY", s.id());
    }

    @Test void everyGoalHasAPurposeInSurvival() {
        for (Goal goal : Goal.values()) {
            Scene scene = new Scene();
            scene.session.select(goal);
            if (goal == Goal.FREE) assertNull(scene.update());
            else assertNotNull(scene.update(), () -> "No guidance for " + goal);
        }
    }
}
