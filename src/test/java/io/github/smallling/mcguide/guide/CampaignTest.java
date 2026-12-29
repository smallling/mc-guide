package io.github.smallling.mcguide.guide;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.guide.Observation.Dimension;
import static io.github.smallling.mcguide.guide.Observation.Focus;
import static io.github.smallling.mcguide.guide.Profile.Mark;
import static io.github.smallling.mcguide.guide.Step.Choice;
import static org.junit.jupiter.api.Assertions.*;

/** A deterministic regression for the multi-trip route. The live-world audit is separate. */
final class CampaignTest {
    private final Scene s = new Scene();

    private void expect(String hint) {
        assertEquals(Goal.AUTO, s.profile.goal());
        assertEquals(hint, s.id());
    }

    private void action(Choice choice) {
        assertTrue(s.session.detail().choices().contains(choice),
                () -> "Cannot select " + choice + " at " + s.session.detail());
        s.session.choose(choice);
    }

    private void used(int blocks, int frames, boolean thrown) {
        s.session.update(s.state(), Optional.empty(), new GuideSession.Placements(blocks, frames, thrown));
    }

    @Test void oneAutomaticGoalAcrossTwoNetherTripsAPearlHuntAllTwelveFramesAndTheReturn() {
        s.recipe(DIAMOND_PICKAXE, 1, 3, DIAMOND, DIAMOND, DIAMOND, null, STICK, null, null, STICK, null);
        expect("wood.log");
        s.focus = Focus.TABLE;
        s.add(PLANKS, 9).add(STICK, 4);
        expect("craft.wooden_pickaxe");
        s.clear().add(MINE_STONE).add(STICK, 2);
        expect("stone.gather");
        s.add(STONE, 3);
        expect("craft.stone_pickaxe");
        s.clear().add(MINE_STONE, MINE_IRON);
        expect("iron.mine");
        s.focus = Focus.FURNACE;
        s.furnace = new Observation.Furnace(false, 4, false, true, true, 0, 30);
        expect("iron.wait");
        s.furnace = new Observation.Furnace(true, 0, true, true, false, 4, 0);
        expect("iron.take");
        s.focus = Focus.TABLE;
        s.furnace = null;
        s.add(IRON_INGOT, 4).add(STICK, 4).add(PLANKS, 6);
        expect("craft.iron_pickaxe");
        s.clear().add(MINE_STONE, MINE_IRON, MINE_DIAMOND, IRON_INGOT).add(PLANKS, 6);
        expect("craft.shield");
        s.add(SHIELD);
        expect("portal.choose");
        action(Choice.MINE);
        s.add(DIAMOND, 3).add(STICK, 2);
        expect("craft.diamond_pickaxe");
        s.clear().add(MINE_DIAMOND, MINE_OBSIDIAN, SHIELD, FLINT_AND_STEEL);
        s.focus = Focus.NONE;
        expect("portal.mine");
        s.add(OBSIDIAN, 10);
        expect("portal.build");
        for (int count = 9; count >= 0; count--) {
            s.clear().add(MINE_DIAMOND, MINE_OBSIDIAN, SHIELD, FLINT_AND_STEEL);
            if (count > 0) s.add(OBSIDIAN, count);
            used(1, 0, false);
            expect("portal.building");
        }
        action(Choice.FRAME);
        expect("portal.light");
        s.focus = Focus.PORTAL;
        expect("portal.enter");
        s.focus = Focus.NONE;
        s.dimension = Dimension.NETHER;
        s.profile.mark(Mark.FORTRESS);
        expect("nether.land");
        action(Choice.READY);
        expect("nether.blaze");
        action(Choice.MORE);
        action(Choice.MORE);
        s.add(BLAZE_ROD, 6);
        expect("nether.blaze");
        s.add(BLAZE_ROD);
        expect("nether.return");
        s.dimension = Dimension.OVERWORLD;
        expect("craft.blaze_powder");
        for (int n = 1; n < 14; n++) action(Choice.MORE);
        assertEquals(7, s.update().batches());
        s.clear().add(BLAZE_POWDER, 14);
        expect("eyes.pearls");
        s.clear().add(MINE_OBSIDIAN, SHIELD);
        s.dimension = Dimension.NETHER;
        expect("nether.land");
        action(Choice.PEARLS);
        s.add(ENDER_PEARL, 13);
        expect("nether.pearls");
        s.add(ENDER_PEARL, 2);
        expect("nether.return");
        s.dimension = Dimension.OVERWORLD;
        s.focus = Focus.PORTAL;
        expect("eyes.powder");
        s.focus = Focus.NONE;
        s.add(BLAZE_POWDER, 14);
        expect("craft.ender_eye");
        assertEquals(14, s.update().batches());
        s.clear().add(ENDER_PEARL).add(ENDER_EYE, 14);
        expect("eyes.trace");
        s.clear().add(ENDER_PEARL).add(ENDER_EYE, 13);
        used(0, 0, true);
        expect("eyes.follow");
        s.add(ENDER_EYE);
        s.tick(2400);
        s.update();
        assertEquals("eyes.follow", s.session.detail().id());
        s.profile.mark(Mark.STRONGHOLD);
        expect("stronghold.room");
        s.session.slots(12);
        expect("eyes.fill");
        for (int n = 11; n >= 0; n--) {
            s.clear().add(ENDER_EYE, n + 2);
            used(0, 1, false);
            expect(n == 0 ? "eyes.verify" : "eyes.fill");
        }
        s.focus = Focus.END_PORTAL;
        expect("end.prepare");
        action(Choice.READY);
        expect("end.enter");
        s.focus = Focus.NONE;
        s.dimension = Dimension.END;
        expect("dragon.land");
        action(Choice.READY);
        expect("dragon.crystal");
        action(Choice.NEXT);
        expect("dragon.fight");
        s.profile.mark(Mark.DRAGON);
        expect("done.DRAGON");
        s.tick(240);
        expect("done.DRAGON");
        s.dimension = Dimension.OVERWORLD;
        assertNull(s.update());
        assertNull(s.session.detail());
    }
}
