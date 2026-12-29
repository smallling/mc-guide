package io.github.smallling.mcguide.guide;

import org.junit.jupiter.api.Test;
import java.util.Optional;

import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.guide.Step.Choice;
import static org.junit.jupiter.api.Assertions.*;

class SessionTest {
    final Scene s = new Scene();
    final GuideSession session = s.session;

    @Test void dragonBreathInterruptsAtFullHealthAndClearsOnSafetyOrDimensionChange() {
        s.dimension = Observation.Dimension.END;
        assertEquals("dragon.land", s.id());
        var near = new Safety.Vitals(20, 20, 300, 300, false, false, true);
        session.tick(near);
        assertEquals("danger.breath", session.visible().id());
        s.tick(59);
        assertEquals("danger.breath", session.visible().id());
        s.tick(1);
        assertEquals("dragon.land", s.id());
        session.tick(near);
        assertEquals("danger.breath", session.visible().id());
        session.changeDimension();
        assertNull(session.visible());
        assertEquals("dragon.land", s.id());
    }

    @Test void dangerInterruptsAndRestoresUsingLatestBag() {
        s.session.select(Goal.MINING);
        s.add(MINE_IRON);
        assertEquals("iron.mine", s.id());
        session.tick(new Safety.Vitals(20, 20, 61, 300, true, false));
        session.tick(new Safety.Vitals(20, 20, 60, 300, true, false));
        assertEquals("danger.air", session.visible().id());
        s.add(MINE_DIAMOND);
        assertEquals("danger.air", s.id());
        s.tick(59);
        assertEquals("danger.air", session.visible().id());
        s.tick(1);
        assertEquals("done.MINING", session.visible().id());
    }

    @Test void belowThresholdAloneIsNotConsecutiveDamage() {
        s.update();
        session.tick(new Safety.Vitals(6, 20, 300, 300, false, false));
        assertFalse(session.dangerous());
        session.tick(new Safety.Vitals(5, 20, 300, 300, false, false));
        assertFalse(session.dangerous());
        session.tick(new Safety.Vitals(4, 20, 300, 300, false, false));
        assertEquals("danger.hurt", session.visible().id());
        s.profile.alerts(false);
        assertNull(session.visible());
        s.tick(125);
        assertFalse(session.dangerous());
    }

    @Test void silenceHidesEvenFireAndFreeStillAllowsDanger() {
        s.update();
        session.select(Goal.FREE);
        assertNull(session.visible());
        session.tick(new Safety.Vitals(14, 20, 300, 300, false, true));
        assertEquals("danger.fire", session.visible().id());
        s.profile.silent(true);
        assertNull(session.visible());
        s.tick(125);
        s.profile.silent(false);
        assertNull(session.visible());
    }

    @Test void bothDeathRulesAndHistory() {
        s.add(MINE_IRON, MINE_DIAMOND, FOOD, SHIELD);
        s.session.select(Goal.MINING);
        s.update();
        session.die();
        assertNull(session.visible());
        assertEquals("done.MINING", s.id());
        session.die();
        s.clear();
        session.update(s.state(), Optional.of("主世界 12 64 0"));
        assertEquals("recover.choose", session.visible().id());
        assertTrue(session.visible().how().contains("12 64 0"));
        session.choose(Choice.RECLAIM);
        assertEquals("recover.travel", session.visible().id());
        session.choose(Choice.RESUME);
        assertTrue(s.profile.knows(Profile.Mark.IRON_TOOLS));
        assertEquals(Goal.MINING, s.profile.goal());
        assertEquals("wood.log", session.visible().id());
    }

    @Test void dimensionClearsLocationAndKeepsIntent() {
        session.select(Goal.MINING);
        s.add(IRON_INGOT, 3).add(STICK, 2);
        s.focus = Observation.Focus.TABLE;
        assertEquals("craft.iron_pickaxe", s.id());
        s.dimension = Observation.Dimension.NETHER;
        s.focus = Observation.Focus.NONE;
        assertEquals("table.find", s.id());
        assertEquals(Goal.MINING, s.profile.goal());
    }

    @Test void snoozeUsesActiveTicksAndResetsForNewAction() {
        s.add(MINE_IRON);
        assertEquals("iron.mine", s.id());
        session.snooze();
        s.tick(5999);
        assertNull(session.visible());
        s.tick(1);
        assertEquals("iron.mine", session.visible().id());
        session.snooze();
        s.add(RAW_IRON);
        assertEquals("iron.find", s.id());
    }

    @Test void alternateFuelAndNoEarlyRepeatedCoaching() {
        assertEquals("wood.log", s.id());
        s.tick(251);
        assertNull(s.update());
        s.add(MINE_IRON, RAW_IRON);
        s.focus = Observation.Focus.FURNACE;
        assertEquals("fuel", s.id());
        assertTrue(session.alternate());
        assertEquals("fuel.charcoal", s.id());
    }

    @Test void impossibleToolRecipeCannotLoop() {
        s.recipe(WOODEN_PICKAXE, 1, 1, STONE);
        s.add(PLANKS, 20).add(STICK, 10);
        s.focus = Observation.Focus.TABLE;
        assertEquals("recipe.check.wooden_pickaxe", s.id());
    }

    @Test void replacementRecipeChangesGatheringBeforeThePlayerStartsMining() {
        s.recipe(IRON_PICKAXE, 1, 1, IRON_INGOT);
        s.add(IRON_INGOT).add(PLANKS, 6);
        assertEquals("craft.iron_pickaxe", s.id());
        s.recipe(IRON_PICKAXE, 1, 2, IRON_INGOT, IRON_INGOT, IRON_INGOT, IRON_INGOT);
        s.clear().add(IRON_INGOT, 2).add(MINE_IRON);
        assertEquals("铁锭 2/4", s.update().count());
        s.recipes.remove(IRON_PICKAXE);
        assertEquals("recipe.check.iron_pickaxe", s.id());
        s.session.select(Goal.SHIELD);
        s.recipe(Kind.SHIELD, 1, 1, PLANKS);
        s.clear().add(RAW_IRON, PLANKS);
        assertEquals("craft.shield", s.id());
    }

    @Test void refitKeepsOriginalIntentEvenOnReconnect() {
        session.select(Goal.BUILD);
        s.add(MINE_DIAMOND, FOOD).update();
        session.die();
        assertEquals("recover.choose", s.clear().id());
        session.choose(Choice.REFIT);
        assertEquals("wood.log", s.id());
        assertTrue(session.detail().choices().contains(Choice.RESUME));
        assertEquals(Goal.BUILD, s.profile.goal());
        assertEquals("build.plan", s.add(MINE_DIAMOND).id());
        assertFalse(session.interrupted());
        GuideSession rejoined = new GuideSession(s.profile);
        rejoined.update(s.state(), Optional.empty());
        assertEquals("build.plan", rejoined.detail().id());
    }

    @Test void finishingTheAdventureLeavesAutoQuietButStillProtectsThePlayer() {
        s.profile.mark(Profile.Mark.DRAGON);
        s.time = 12000;
        s.food = 4;
        assertNull(s.update());
        session.tick(new Safety.Vitals(16, 20, 300, 300, false, true));
        assertEquals("danger.fire", session.visible().id());
    }

    @Test void automaticDetourEndsOnPickupAndDoesNotOverrideTheNextMilestone() {
        s.add(MINE_IRON);
        assertEquals("iron.mine", s.id());
        assertTrue(session.alternate());
        assertEquals(Goal.SHIELD.title, session.visible().title());
        assertEquals("iron.mine", s.add(SHIELD).id());
        assertEquals("portal.choose", s.add(MINE_DIAMOND).id());
        assertEquals(Goal.AUTO, s.profile.goal());
    }

    @Test void changingDimensionDropsPositionButKeepsTheConfirmedSupplyGoal() {
        session.select(Goal.DRAGON);
        s.add(ENDER_EYE, 2).add(BLAZE_ROD, 2).update();
        session.slots(6);
        s.dimension = Observation.Dimension.NETHER;
        assertEquals("nether.land", s.id());
        session.choose(Choice.READY);
        assertEquals("nether.return", s.id());
        assertEquals(-1, session.route().slots());
    }
}
