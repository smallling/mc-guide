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

    @Test void criticalHitInterruptsEvenAfterALullAndThenClears() {
        s.add(MINE_IRON, RAW_IRON);
        assertEquals("iron.find", s.id());
        session.tick(new Safety.Vitals(9, 20, 300, 300, false, false));
        var low = new Safety.Vitals(5.7f, 20, 300, 300, false, false);
        for (int t = 0; t < 90; t++) session.tick(low);
        assertFalse(session.dangerous());
        var critical = new Safety.Vitals(2.2f, 20, 300, 300, false, false);
        session.tick(critical);
        assertEquals("danger.hurt", session.visible().id());
        for (int t = 0; t < 125; t++) session.tick(critical);
        assertFalse(session.dangerous());
        assertEquals("iron.find", s.id());
    }

    @Test void aSingleHeavyHitIntoLowHealthAlsoInterrupts() {
        Safety safety = new Safety();
        assertNull(safety.tick(new Safety.Vitals(20, 20, 300, 300, false, false), 1));
        assertEquals("danger.hurt", safety.tick(new Safety.Vitals(5, 20, 300, 300, false, false), 2).id());
        safety.reset();
        assertNull(safety.tick(new Safety.Vitals(19, 20, 300, 300, false, false), 1));
        assertEquals("danger.hurt", safety.tick(new Safety.Vitals(4.6f, 20, 300, 300, false, false), 2).id());
        safety.reset();
        assertNull(safety.tick(new Safety.Vitals(19, 20, 300, 300, false, false), 1));
        assertNull(safety.tick(new Safety.Vitals(8, 20, 300, 300, false, false), 2));
    }

    @Test void fortressLandingSurvivesHeavyFallWithoutPushingThePlayerStraightIntoCombat() {
        s.update();
        s.dimension = Observation.Dimension.NETHER;
        assertEquals("nether.land", s.id());
        session.choose(Choice.READY);
        assertEquals("nether.fortress", s.id());
        s.tick(1);
        // Observed together when landing on a Nether fortress roof in the random campaign.
        session.tick(new Safety.Vitals(4, 20, 300, 300, false, false));
        s.profile.mark(Profile.Mark.FORTRESS);
        assertEquals("danger.hurt", s.id());
        for (int i = 0; i < 125; i++) session.tick(new Safety.Vitals(5.3f, 20, 300, 300, false, false));
        assertEquals("combat.recover", s.id());
        assertFalse(session.dangerous());
        assertTrue(session.detail().choices().contains(Choice.RETURN));
        for (int i = 0; i < 4; i++) session.choose(Choice.MORE);
        s.food = 17;
        s.add(FOOD);
        assertEquals("food.recover", s.id());
        assertTrue(session.detail().choices().contains(Choice.RETURN));
        s.food = 20;
        session.tick(new Safety.Vitals(6.5f, 20, 300, 300, false, false));
        assertEquals("nether.blaze", s.id());
        assertTrue(session.detail().count().contains("0/16"));
        s.add(BLAZE_ROD, 8);
        assertEquals("nether.return", s.id());
    }

    @Test void heavyHitDuringPearlSearchKeepsTheChosenTargetAndAccountsForTrades() {
        s.add(BLAZE_POWDER, 16).add(FOOD);
        assertEquals("eyes.pearls", s.id());
        for (int i = 1; i < 16; i++) session.choose(Choice.MORE);
        s.tick(1);
        var hurt = new Safety.Vitals(4.6f, 20, 300, 300, false, false);
        session.tick(hurt);
        assertEquals("danger.hurt", s.id());
        for (int t = 0; t < 125; t++) session.tick(hurt);
        assertEquals("combat.recover", s.id());
        assertTrue(session.detail().choices().contains(Choice.LESS));
        s.food = 17;
        assertEquals("food.recover", s.id());
        s.add(ENDER_PEARL, 3);
        s.food = 20;
        s.tick(1);
        assertEquals("eyes.pearls", s.id());
        assertEquals("珍珠 3/16", session.detail().count());
        s.add(ENDER_PEARL, 13);
        assertEquals("craft.ender_eye", s.id());
    }

    @Test void lowHealthInTheEndKeepsLandingAndExitAdvice() {
        s.dimension = Observation.Dimension.END;
        assertEquals("dragon.land", s.id());
        session.tick(new Safety.Vitals(5, 20, 300, 300, false, false));
        assertEquals("dragon.land", s.id());
        session.choose(Choice.READY);
        assertEquals("combat.recover", s.id());
        session.snooze();
        assertNull(s.update());
        assertEquals("combat.recover", session.detail().id());
        s.tick(1);
        assertEquals("dragon.crystal", s.id());
        session.choose(Choice.NEXT);
        assertEquals("dragon.fight", s.id());
        session.tick(new Safety.Vitals(5, 20, 300, 300, false, false));
        for (int i = 0; i < 125; i++) session.tick(new Safety.Vitals(5, 20, 300, 300, false, false));
        assertEquals("combat.recover", s.id());
        s.profile.mark(Profile.Mark.DRAGON);
        assertEquals("done.DRAGON", s.id());
    }

    @Test void dragonFightAtSixPointThreeHealthRequiresFoodThenHealingBeforeAttackingAgain() {
        s.dimension = Observation.Dimension.END;
        assertEquals("dragon.land", s.id());
        session.choose(Choice.READY);
        assertEquals("dragon.crystal", s.id());
        session.choose(Choice.NEXT);
        assertEquals("dragon.fight", s.id());
        s.add(FOOD);
        s.food = 17;
        s.tick(1);
        var hurt = new Safety.Vitals(4.3f, 20, 300, 300, false, false);
        session.tick(hurt);
        assertEquals("danger.hurt", s.id());
        for (int t = 0; t < 125; t++) session.tick(hurt);
        session.tick(new Safety.Vitals(6.3f, 20, 300, 300, false, false));
        assertFalse(session.dangerous());
        assertEquals("food.recover", s.id());
        assertTrue(session.detail().choices().contains(Choice.DRAGON));
        s.food = 18;
        session.tick(new Safety.Vitals(10, 20, 300, 300, false, false));
        assertEquals("combat.recover", s.id());
        session.tick(new Safety.Vitals(10.1f, 20, 300, 300, false, false));
        assertEquals("dragon.fight", s.id());
    }

    @Test void crystalRecoveryScalesWithMaxHealthAndLeavesLandingAndVictoryIntact() {
        s.dimension = Observation.Dimension.END;
        assertEquals("dragon.land", s.id());
        session.tick(new Safety.Vitals(16, 32, 300, 300, false, false));
        assertEquals("dragon.land", s.id());
        session.choose(Choice.READY);
        assertEquals("combat.recover", s.id());
        assertFalse(session.dangerous());
        session.tick(new Safety.Vitals(16.1f, 32, 300, 300, false, false));
        assertEquals("dragon.crystal", s.id());
        session.tick(new Safety.Vitals(15, 32, 300, 300, false, false));
        assertEquals("combat.recover", s.id());
        s.profile.mark(Profile.Mark.DRAGON);
        assertEquals("done.DRAGON", s.id());
    }

    @Test void criticalDamageRequiresANewHitAndScalesWithMaxHealth() {
        Safety safety = new Safety();
        var three = new Safety.Vitals(3, 20, 300, 300, false, false);
        assertNull(safety.tick(three, 1));
        assertNull(safety.tick(three, 2));
        assertNull(safety.tick(new Safety.Vitals(8, 20, 300, 300, false, false), 3));
        assertEquals("danger.hurt", safety.tick(three, 4).id());
        safety.reset();
        assertNull(safety.tick(new Safety.Vitals(4, 10, 300, 300, false, false), 5));
        assertNull(safety.tick(new Safety.Vitals(2, 10, 300, 300, false, false), 6));
        assertEquals("danger.hurt", safety.tick(new Safety.Vitals(1.5f, 10, 300, 300, false, false), 70).id());
    }

    @Test void lowHealthWithInsufficientFoodIsSnoozableAfterFindingCover() {
        s.add(MINE_IRON, RAW_IRON);
        s.food = 17;
        assertEquals("iron.find", s.id());
        session.tick(new Safety.Vitals(7, 20, 300, 300, false, false));
        var halfHeart = new Safety.Vitals(1, 20, 300, 300, false, false);
        session.tick(halfHeart);
        assertEquals("danger.hurt", s.id());
        for (int t = 0; t < 125; t++) session.tick(halfHeart);
        assertFalse(session.dangerous());
        assertEquals("food.recover", s.id());
        assertEquals("饥饿 17/20", session.visible().count());
        assertEquals("先找掩体和食物", session.visible().action());
        s.add(FOOD);
        assertEquals("到掩体里进食", s.update().action());
        session.snooze();
        assertNull(session.visible());
        assertEquals("food.recover", session.detail().id());
        s.food = 18;
        assertEquals("iron.find", s.id());
        s.food = 16;
        session.tick(new Safety.Vitals(4, 20, 300, 300, false, false));
        assertEquals("iron.find", s.id());
    }

    @Test void foodRecoveryDoesNotDisplaceSelectedGoalsOrReopenTheCompletedRoute() {
        s.food = 16;
        s.add(MINE_IRON, RAW_IRON);
        var low = new Safety.Vitals(2, 20, 300, 300, false, false);
        session.tick(low);
        assertEquals("food.recover", s.id());
        session.select(Goal.MINING);
        assertEquals("iron.find", s.id());
        session.select(Goal.FREE);
        assertNull(s.update());
        session.select(Goal.AUTO);
        s.peaceful = true;
        assertEquals("iron.find", s.id());
        s.peaceful = false;
        s.profile.mark(Profile.Mark.DRAGON);
        assertNull(s.update());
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

    @Test void lavaRequiresSurfacingFirstAndChangesBackToFireOnLand() {
        String normal = s.id();
        session.tick(new Safety.Vitals(20, 20, 300, 300, false, false, false, true));
        assertEquals("danger.lava", session.visible().id());
        assertTrue(session.visible().action().contains("跳跃上浮"));
        s.tick(1);
        assertEquals(normal, s.id());
        session.tick(new Safety.Vitals(4, 20, 300, 300, false, true, false, true));
        assertEquals("danger.lava", session.visible().id());
        session.tick(new Safety.Vitals(3, 20, 300, 300, false, true));
        assertEquals("danger.fire", session.visible().id());
        s.tick(59);
        assertEquals("danger.fire", session.visible().id());
        s.tick(1);
        assertEquals(normal, s.id());
    }

    @Test void poisonInterruptsAHiddenTaskEvenAtHighHealthAndEndsWithTheEffect() {
        s.add(MINE_IRON).update();
        s.tick(2000);
        assertNull(session.visible());
        session.tick(new Safety.Vitals(14.5f, 20, 300, 300, false, false, false, false, Safety.Ailment.POISON));
        assertEquals("danger.poison", session.visible().id());
        assertTrue(session.visible().how().contains("蜂蜜瓶"));
        s.tick(1);
        assertTrue(session.visible() == null || !session.visible().id().startsWith("danger."));
        session.tick(new Safety.Vitals(12, 20, 300, 300, false, false, false, false, Safety.Ailment.WITHER));
        assertEquals("danger.wither", session.visible().id());
        session.tick(new Safety.Vitals(12, 20, 300, 300, false, false, false, true, Safety.Ailment.WITHER));
        assertEquals("danger.lava", session.visible().id());
        session.tick(new Safety.Vitals(12, 20, 300, 300, false, false, false, false, Safety.Ailment.WITHER));
        assertEquals("danger.wither", session.visible().id());
        s.tick(1);
        assertTrue(session.visible() == null || !session.visible().id().startsWith("danger."));
    }

    @Test void lastLiveFireWarnsOnRecoveryWithoutGuessingCauseOrSurvivingDrops() {
        s.add(MINE_IRON, FOOD).update();
        var fire = new Safety.Vitals(3, 20, 300, 300, false, true);
        session.tick(fire);
        session.die();
        session.die(); // The death screen lasts multiple ticks.
        session.changeDimension();
        s.clear();
        session.update(s.state(), Optional.of("下界 12 64 0"));
        assertEquals("recover.choose", session.visible().id());
        assertEquals("此前着火", session.visible().count());
        assertTrue(session.visible().how().contains("下界 12 64 0"));
        assertTrue(session.visible().how().contains("可能"));
        session.choose(Choice.RECLAIM);
        assertEquals("recover.travel", session.visible().id());
        assertTrue(session.visible().action().contains("上方"));
        assertTrue(session.visible().how().contains("掩体"));
        assertFalse(session.visible().how().contains("熔岩"));
        session.choose(Choice.RESUME);
        s.add(MINE_IRON, FOOD).update();
        session.tick(fire);
        // A lingering warning is insufficient if the player had already put out the fire.
        session.tick(new Safety.Vitals(3, 20, 300, 300, false, false));
        session.die();
        assertEquals("recover.choose", s.clear().id());
        assertEquals("", session.visible().count());
        session.choose(Choice.RECLAIM);
        assertEquals("确认路线后再出发", session.visible().action());
    }

    @Test void lavaContactPersistsForTheLossEvenAfterDimensionChangeAndHiddenCoordinates() {
        s.add(MINE_IRON, FOOD).update();
        session.tick(new Safety.Vitals(2, 20, 300, 300, false, true, false, true));
        session.die();
        session.die();
        session.changeDimension();
        session.update(s.clear().state(), Optional.of("下界 12 64 0"));
        assertEquals("此前接触熔岩", session.visible().count());
        assertTrue(session.visible().how().contains("可能已烧毁"));
        session.choose(Choice.RECLAIM);
        session.forgetDeathLocations();
        var advice = session.visible();
        assertEquals("死亡位置未确认", advice.why());
        assertTrue(advice.action().contains("退路"));
        assertTrue(advice.how().contains("隔断"));
        // An unrelated second loss must not inherit the first one's hazard.
        loseAt("主世界 8 65 2");
        assertEquals("", session.visible().count());
    }

    @Test void touchingLavaWithoutBurningAndBurningOnDryGroundAreDistinct() {
        var contact = new Safety.Vitals(3, 20, 300, 300, false, false, false, true);
        s.add(FOOD).update();
        session.tick(contact);
        session.die();
        assertEquals("此前接触熔岩", s.clear().update().count());
        session.choose(Choice.RESUME);
        s.add(FOOD).update();
        session.tick(contact);
        session.tick(new Safety.Vitals(2, 20, 300, 300, false, true));
        session.die();
        assertEquals("此前着火", s.clear().update().count());
        session.choose(Choice.RECLAIM);
        assertTrue(session.visible().how().contains("盾牌"));
    }

    private void loseAt(String location) {
        s.add(FOOD, SHIELD).update();
        session.die();
        session.die();
        session.changeDimension();
        session.update(s.clear().state(), Optional.ofNullable(location));
        assertEquals("recover.choose", session.visible().id());
    }

    @Test void aSecondLossKeepsBothLocationsWhileRecoveringAndRefitting() {
        String forest = "下界 -196, 33, 14";
        String bridge = "下界 -160, 30, 69";
        session.select(Goal.BUILD);
        loseAt(forest);
        session.choose(Choice.RECLAIM);
        loseAt(bridge);
        String how = session.detail().how();
        assertTrue(how.contains(bridge) && how.indexOf(forest) > how.indexOf(bridge));
        session.choose(Choice.REFIT);
        assertEquals("wood.log", s.id());
        assertTrue(session.detail().choices().containsAll(java.util.List.of(Choice.RECLAIM, Choice.RESUME)));
        session.choose(Choice.RECLAIM);
        assertEquals("recover.travel", session.visible().id());
        assertTrue(session.detail().why().contains(forest));
        assertTrue(session.detail().why().contains(bridge));
        loseAt("主世界 42, 67, 9");
        assertFalse(session.detail().how().contains(forest));
        assertTrue(session.detail().how().contains(bridge));
        session.choose(Choice.RESUME);
        assertEquals("build.plan", s.id());
        loseAt("末地 34, 61, 29");
        assertFalse(session.detail().how().contains("主世界"));
        assertFalse(session.detail().how().contains(bridge));
    }

    @Test void restrictedCoordinatesForgetBothDeathsWithoutDroppingRecovery() {
        loseAt("下界 72, 32, 16");
        session.choose(Choice.RECLAIM);
        loseAt("主世界 10, 64, 9");
        session.choose(Choice.RECLAIM);
        session.forgetDeathLocations();
        assertEquals("recover.travel", session.detail().id());
        assertEquals("死亡位置未确认", session.detail().why());
        session.update(s.state(), Optional.of("主世界 10, 64, 9"));
        assertEquals("死亡位置未确认", session.detail().why());
        loseAt("主世界 8, 77, 2");
        session.choose(Choice.REFIT);
        assertTrue(session.detail().choices().contains(Choice.RECLAIM));
        session.forgetDeathLocations();
        assertFalse(session.detail().choices().contains(Choice.RECLAIM));
        assertTrue(session.detail().choices().contains(Choice.RESUME));
    }

    @Test void aDeathWithoutFurtherLossCannotEraseOrReplaceAnActiveRoute() {
        loseAt("下界 10, 62, 4");
        session.choose(Choice.RECLAIM);
        var travel = session.detail();
        session.die(); // empty handed
        session.update(s.state(), Optional.of("主世界 41, 69, 2"));
        assertEquals(travel, session.detail());
        s.add(SHIELD).update();
        session.tick(new Safety.Vitals(2, 18, 300, 300, false, true));
        session.die(); // keepInventory
        session.update(s.state(), Optional.of("主世界 40, 67, 2"));
        assertEquals(travel, session.detail());
        session.choose(Choice.REFIT);
        s.add(MINE_DIAMOND).update();
        assertFalse(session.interrupted());
        loseAt("主世界 39, 67, 2");
        assertFalse(session.detail().how().contains("下界"));
    }

    @Test void unknownAndRepeatedLocationsStayDistinctFromOlderRecords() {
        String village = "主世界 1, 70, 2";
        loseAt(village);
        loseAt(village);
        assertFalse(session.detail().how().contains("较早"));
        loseAt(null);
        assertTrue(session.detail().how().contains("位置未确认"));
        assertTrue(session.detail().how().contains("较早一次在" + village));
        GuideSession rejoined = new GuideSession(s.profile);
        rejoined.update(s.state(), Optional.of(village));
        assertFalse(rejoined.interrupted());
        session.select(Goal.MINING);
        loseAt(null);
        assertFalse(session.detail().how().contains(village));
        session.choose(Choice.REFIT);
        assertFalse(session.detail().choices().contains(Choice.RECLAIM));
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

    @Test void refitAtNetherLossSiteUsesLocalMaterialsThenReturnsToOverworldMining() {
        session.select(Goal.BUILD);
        loseAt("下界 -3, 55, 52");
        session.choose(Choice.RECLAIM);
        session.changeDimension();
        s.dimension = Observation.Dimension.NETHER;
        assertEquals("recover.travel", s.id());
        session.choose(Choice.REFIT);
        assertEquals("recover.stems", s.id());
        assertTrue(session.visible().action().contains("菌柄"));
        assertTrue(session.detail().count().startsWith("木料 "));
        assertTrue(session.detail().why().contains("木料"));
        assertTrue(session.detail().choices().containsAll(java.util.List.of(Choice.RECLAIM, Choice.RESUME)));
        assertEquals(Step.Tone.RECOVERY, session.detail().tone());
        assertEquals("craft.oak_planks", s.add(LOG).id());
        assertTrue(session.detail().action().contains("菌柄"));
        assertEquals("recover.blackstone", s.clear().add(MINE_STONE, CRAFTING_TABLE).add(STICK, 2).id());
        assertEquals("table.place", s.add(STONE, 3).id());
        s.focus = Observation.Focus.TABLE;
        assertEquals("craft.stone_pickaxe", s.id());
        s.focus = Observation.Focus.NONE;
        assertEquals("recover.return", s.clear().add(MINE_IRON).id());
        s.focus = Observation.Focus.IRON_ORE;
        assertEquals("iron.swap", s.id());
        s.holdingSuitable = true;
        assertEquals("iron.mine", s.id());
        s.focus = Observation.Focus.NONE;
        assertEquals("recover.return", s.id());
        session.changeDimension();
        s.dimension = Observation.Dimension.OVERWORLD;
        assertEquals("iron.mine", s.id());
        assertEquals("build.plan", s.add(MINE_DIAMOND).id());
        assertFalse(session.interrupted());
    }

    @Test void refitPreservesAvailableSuppliesAndPrivacyAcrossDimensions() {
        loseAt("下界 -3, 55, 52");
        session.choose(Choice.REFIT);
        s.dimension = Observation.Dimension.NETHER;
        assertEquals("iron.place", s.add(RAW_IRON, FURNACE).id());
        s.focus = Observation.Focus.FURNACE;
        assertEquals("recover.return", s.id());
        s.focus = Observation.Focus.NONE;
        assertTrue(session.visible().why().contains("燃料"));
        s.furnace = new Observation.Furnace(true, 0, true, false, false, 1, 0);
        assertEquals("iron.take", s.id());
        s.furnace = null;
        session.changeDimension();
        s.dimension = Observation.Dimension.END;
        assertEquals("recover.end", s.clear().id());
        assertTrue(session.detail().next().contains("不要在末地使用床"));
        session.forgetDeathLocations();
        assertFalse(session.detail().choices().contains(Choice.RECLAIM));
        assertEquals("craft.oak_planks", s.add(LOG).id());
        assertTrue(session.detail().choices().contains(Choice.RESUME));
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
