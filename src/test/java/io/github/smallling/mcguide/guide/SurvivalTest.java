package io.github.smallling.mcguide.guide;

import org.junit.jupiter.api.Test;
import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.guide.Observation.*;
import static io.github.smallling.mcguide.guide.Step.Choice;
import static org.junit.jupiter.api.Assertions.*;

class SurvivalTest {
    final Scene s = new Scene();

    @Test void emptyThenGiftedStonePickaxe() {
        assertEquals("wood.log", s.id());
        assertEquals("原木 0/3", s.update().count());
        s.add(MINE_IRON, MINE_STONE);
        assertEquals("iron.mine", s.id());
        assertTrue(s.profile.knows(Profile.Mark.STONE_TOOLS));
        assertEquals("", s.clear().id(), "moving a tool to a chest must not restart onboarding");
    }

    @Test void canSkipWoodenPickWithGiftedStone() {
        s.add(STONE, 3).add(STICK, 2);
        s.focus = Focus.TABLE;
        assertEquals("craft.stone_pickaxe", s.id());
    }

    @Test void directCraftWithoutStonePick() {
        s.add(IRON_INGOT, 3).add(STICK, 2);
        s.focus = Focus.TABLE;
        assertEquals("craft.iron_pickaxe", s.id());
        assertEquals(3, s.update().recipe().width());
        assertEquals(3, s.update().recipe().needs(1).get(IRON_INGOT));
        s.session.select(Goal.MINING);
        assertEquals(Step.Tone.DONE, s.add(MINE_DIAMOND).update().tone());
        s.tick(65);
        assertNull(s.update());
    }

    @Test void sharesBoardsAndReusesExcess() {
        s.add(PLANKS, 4).add(IRON_INGOT, 3);
        var jobs = new Requirements(s.state(), false).plan(IRON_PICKAXE, 1);
        assertEquals(1, jobs.stream().filter(j -> j.kind() == LOG).mapToInt(Requirements.Job::amount).sum());
        assertTrue(jobs.stream().anyMatch(j -> j.kind() == STICK));
        assertTrue(jobs.stream().anyMatch(j -> j.kind() == CRAFTING_TABLE));
        assertNotEquals("craft.iron_pickaxe", s.id());
        s.clear().add(LOG, 2).add(IRON_INGOT, 3);
        assertTrue(new Requirements(s.state(), false).plan(IRON_PICKAXE, 1).stream().noneMatch(j -> j.kind() == LOG));
    }

    @Test void canSeeTheRemainingMiningBudgetBeforeChoosingAFurnace() {
        s.add(MINE_IRON, RAW_IRON);
        assertEquals("iron.find", s.id());
        assertEquals("粗铁还差 2 块", s.update().count());
        s.add(RAW_IRON, FURNACE);
        assertEquals("iron.place", s.id());
        assertEquals("粗铁还差 1 块", s.update().count());
        s.add(IRON_INGOT);
        assertEquals("铁锭 1/3", s.update().count());
        s.add(RAW_IRON, 5);
        assertEquals("铁锭 1/3", s.update().count());
        s.smelt = false;
        assertFalse(s.update().count().contains("粗铁"));
    }

    @Test void theFurnaceRecipeTakesPrecedenceOverMoreMining() {
        s.add(MINE_IRON, RAW_IRON, FUEL);
        s.focus = Focus.FURNACE;
        assertEquals("iron.load", s.id());
        assertEquals("把 1 块粗铁放进熔炉", s.update().action());
        s.furnace = new Furnace(false, 2, false, true, true, 0, 35);
        assertEquals("35%", s.update().count());
        s.furnace = null;
        assertEquals("iron.recheck", s.id());
    }

    @Test void finishingFoodDoesNotAssumeTheFurnaceIsFreeOnceClosed() {
        s.add(MINE_IRON, RAW_IRON, FUEL);
        s.focus = Focus.FURNACE;
        s.furnace = new Furnace(false, 0, true, true, true, 0, 20);
        assertEquals("iron.occupied", s.id());
        s.furnace = null;
        assertEquals("iron.recheck", s.id());
        assertTrue(s.update().action().contains("是否空闲"));
        s.furnace = new Furnace(true, 0, true, false, false, 0, 0);
        assertEquals("iron.occupied", s.id());
        s.furnace = null;
        assertEquals("iron.recheck", s.id());
        s.furnace = new Furnace(true, 0, true, true, true, 0, 0);
        assertEquals("iron.load", s.id());
        s.furnace = null;
        assertEquals("iron.load", s.id());
    }

    @Test void closedNonIronFurnaceDoesNotTrapThePlayer() {
        s.add(MINE_IRON, FUEL);
        s.furnace = new Furnace(false, 0, true, true, true, 0, 20);
        assertEquals("iron.occupied", s.id());
        s.furnace = null;
        assertEquals("iron.mine", s.id());
        s.add(RAW_IRON);
        assertEquals("iron.recheck", s.id());
        s.session.leaveArea();
        assertEquals("iron.find", s.id());
        s.furnace = new Furnace(false, 0, true, true, true, 0, 20);
        assertEquals("iron.occupied", s.id());
        s.furnace = null;
        assertEquals("iron.recheck", s.id());
        s.session.choose(Choice.NEW_FURNACE);
        assertNotEquals("iron.recheck", s.id());
    }

    @Test void smeltOnlyMissingIronAndFollowOpenFurnace() {
        s.add(IRON_INGOT, 2).add(MINE_IRON, RAW_IRON, FUEL);
        s.focus = Focus.FURNACE;
        Step first = s.update();
        assertEquals("iron.load", first.id());
        assertEquals("把 1 块粗铁放进熔炉", first.action());
        s.clear().add(IRON_INGOT, 2).add(MINE_IRON, FUEL);
        s.furnace = new Furnace(false, 1, true, false, true, 0, 0);
        assertEquals("iron.fuel", s.id());
        s.furnace = new Furnace(false, 1, true, true, true, 0, 60);
        assertEquals("iron.wait", s.id());
        s.furnace = null;
        assertEquals("iron.recheck", s.id());
        s.furnace = new Furnace(true, 0, true, true, false, 1, 0);
        assertEquals("iron.take", s.id());
        assertEquals("炉内铁锭 1", s.update().count());
        s.furnace = null;
        s.focus = Focus.TABLE;
        s.add(IRON_INGOT, 1).add(STICK, 2);
        assertEquals("craft.iron_pickaxe", s.id());
    }

    @Test void standardPlanksWorkForIronWithoutBecomingTorchIngredients() {
        s.add(MINE_IRON, STICK).add(RAW_IRON, 14).add(PLANKS, 17).add(BURNABLE_PLANKS, 17);
        s.focus = Focus.FURNACE;
        Step load = s.update();
        assertEquals("iron.load", load.id());
        assertEquals("把 3 块粗铁放进熔炉", load.action());
        assertTrue(load.how().contains("2 块可燃木板"));
        var jobs = new Crafting(s.state(), s.profile, new Route(), "照明");
        assertEquals("fuel", jobs.make(TORCH).id());
        assertEquals("把 6 块粗铁放进熔炉", jobs.iron(6).action());
        assertTrue(jobs.iron(6).how().contains("4 块可燃木板"));
        s.furnace = new Furnace(false, 14, true, false, true, 0, 0);
        assertEquals("下格可放 2 块可燃木板", s.update().action());
    }

    @Test void notEveryPlankBurnsAndOpenFurnaceStateTakesPriority() {
        s.add(MINE_IRON).add(RAW_IRON, 3).add(PLANKS, 8);
        s.focus = Focus.BLAST_FURNACE;
        assertEquals("fuel", s.id());
        s.add(BURNABLE_PLANKS);
        assertEquals("把 1 块粗铁放进熔炉", s.update().action());
        s.furnace = new Furnace(false, 3, true, false, true, 0, 0);
        assertEquals("下格可放 1 块可燃木板", s.update().action());
        s.add(FUEL);
        assertEquals("在下格放入煤炭或木炭", s.update().action());
        s.furnace = new Furnace(false, 3, true, true, true, 0, 0);
        assertEquals("iron.wait", s.id());
        s.furnace = new Furnace(false, 2, true, true, false, 1, 0);
        assertEquals("iron.take", s.id());
    }

    @Test void syncedIronCookingTimeControlsBatchSize() {
        s.add(MINE_IRON).add(RAW_IRON, 4).add(PLANKS, 2).add(BURNABLE_PLANKS, 2);
        s.ironFuelTicks = 250;
        s.focus = Focus.FURNACE;
        assertEquals("把 2 块粗铁放进熔炉", s.update().action());
        s.ironFuelTicks = 100;
        assertEquals("把 3 块粗铁放进熔炉", s.update().action());
        assertTrue(s.update().how().contains("1 块可燃木板"));
        s.smelt = false;
        assertEquals("recipe.check.iron_ingot", s.id());
    }

    @Test void openingAnotherFurnaceAfterMakingAToolShowsOnlyItsOutput() {
        s.recipe(DIAMOND_PICKAXE, 1, 3, DIAMOND, DIAMOND, DIAMOND, null, STICK, null, null, STICK, null);
        s.add(IRON_INGOT, 14).add(MINE_IRON, MINE_DIAMOND, SHIELD)
                .add(STICK, 15).add(LOG, 29).add(PLANKS, 2);
        s.focus = Focus.TABLE;
        assertEquals("portal.choose", s.id());
        s.session.choose(Choice.MINE);
        s.focus = Focus.NONE;
        assertEquals("diamond.gather", s.id());
        s.furnace = new Furnace(true, 0, true, false, false, 8, 0);
        assertEquals("iron.take", s.id());
        assertEquals("炉内铁锭 8", s.update().count());
        s.furnace = new Furnace(false, 2, false, true, false, 6, 27);
        assertEquals("炉内铁锭 6", s.update().count());
        s.furnace = null;
        assertEquals("diamond.gather", s.id());
    }

    @Test void explicitShieldOverNightOpportunity() {
        s.time = 12000;
        s.focus = Focus.TABLE;
        s.add(PLANKS, 6).add(IRON_INGOT);
        assertEquals("night.shelter", s.id());
        s.session.select(Goal.SHIELD);
        assertEquals("craft.shield", s.id());
        s.add(SHIELD);
        assertEquals("done.SHIELD", s.id());
        s.session.select(Goal.AUTO);
        assertEquals("night.shelter", s.id());
        s.session.choose(Choice.SAFE_NIGHT);
        assertNotEquals("night.shelter", s.id());
    }

    @Test void repeatedSkyChangesInAShaftDoNotReopenTheNightPrompt() {
        s.add(BED);
        s.time = 11007;
        assertEquals("night.shelter", s.id());
        // Times from a two-column shaft, with the sky obscured briefly between cuts.
        for (int t : new int[]{11195, 11277, 11407, 11488, 11803, 11885, 11905}) {
            s.tick(t - s.time);
            s.time = t;
            s.outside = !s.outside;
            assertNotEquals("night.shelter", s.id(), "world time " + t);
        }
        s.outside = true;
        s.tick(200);
        s.time += 200;
        assertEquals("night.shelter", s.id(), "still exposed later in the evening");
        s.session.choose(Choice.SAFE_NIGHT);
        s.tick(850);
        s.time = 12955;
        assertNotEquals("night.shelter", s.id());
    }

    @Test void aShelterReminderNeverBlocksGearProgressOrExplicitGoals() {
        s.time = 11100;
        s.add(BED);
        assertEquals("night.shelter", s.id());
        s.outside = false;
        s.add(MINE_IRON, MINE_STONE);
        assertEquals("iron.mine", s.id());
        s.tick(110);
        s.outside = true;
        assertEquals("iron.mine", s.id());
        s.session.select(Goal.SHELTER);
        assertEquals("night.shelter", s.id());
        s.dimension = Dimension.NETHER;
        assertEquals("night.dimension", s.id());
    }

    @Test void sleepingThroughDawnClearsTheShortReminderDelay() {
        s.add(BED);
        s.time = 12600;
        assertEquals("night.shelter", s.id());
        s.outside = false;
        s.update();
        // A server can advance the day without 800 client ticks elapsing.
        s.time = 150;
        s.tick(5);
        s.update();
        s.outside = true;
        s.time = 11500;
        s.tick(100);
        assertEquals("night.shelter", s.id());
    }

    @Test void noBedOutsideOverworldOrPeacefulNightSpam() {
        s.time = 12000;
        s.add(BED);
        s.peaceful = true;
        assertNotEquals("night.shelter", s.id());
        s.peaceful = false;
        s.dimension = Dimension.NETHER;
        assertNotEquals("night.shelter", s.id());
        s.session.select(Goal.SHELTER);
        assertEquals("night.dimension", s.id());
        s.dimension = Dimension.END;
        assertEquals("night.dimension", s.id());
    }

    @Test void changedRecipeAndMissingRecipe() {
        s.focus = Focus.TABLE;
        s.add(IRON_INGOT, 3).add(STICK, 2);
        s.recipe(IRON_PICKAXE, 1, 3, IRON_INGOT, IRON_INGOT, IRON_INGOT, null, STICK, null, null, DIAMOND, null);
        s.add(MINE_DIAMOND);
        var jobs = new Requirements(s.state(), true).plan(IRON_PICKAXE, 1);
        assertEquals(DIAMOND, jobs.getFirst().kind());
        s.clear().add(IRON_INGOT, 3).add(STICK, 2);
        s.recipes.remove(IRON_PICKAXE);
        assertEquals("recipe.check.iron_pickaxe", s.id());
        s.recipe(IRON_PICKAXE, 1, 1, STICK);
        s.recipe(STICK, 1, 1, IRON_PICKAXE);
        s.clear().add(IRON_INGOT, 3);
        assertEquals("recipe.check.iron_pickaxe", s.id());
    }

    @Test void noRepeatingAfterBaseOrSkipping() {
        assertEquals("wood.log", s.id());
        s.session.choose(Choice.BASE);
        assertEquals("", s.id());
        s.session.select(Goal.MINING);
        assertEquals("wood.log", s.id());
        s.session.snooze();
        assertNull(s.session.visible());
        s.tick(60);
        assertNull(s.session.visible());
        s.add(MINE_IRON);
        assertEquals("iron.mine", s.id());
    }
}
