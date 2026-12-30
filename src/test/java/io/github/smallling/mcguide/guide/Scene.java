package io.github.smallling.mcguide.guide;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Optional;

import static io.github.smallling.mcguide.guide.Kind.*;
import static io.github.smallling.mcguide.guide.Observation.*;

final class Scene {
    final Profile profile = new Profile();
    final GuideSession session = new GuideSession(profile);
    final EnumMap<Kind, Formula> recipes = new EnumMap<>(Kind.class);
    Bag.Builder bag = new Bag.Builder();
    Dimension dimension = Dimension.OVERWORLD;
    Focus focus = Focus.NONE;
    int time, food = 20, level;
    int ironFuelTicks = 200;
    boolean warpedForest, peaceful, natural = true, outside = true, holdingSuitable, smelt = true;
    Furnace furnace;

    Scene() {
        recipe(PLANKS, 4, 1, LOG);
        recipe(CRAFTING_TABLE, 1, 2, PLANKS, PLANKS, PLANKS, PLANKS);
        recipe(STICK, 4, 1, PLANKS, PLANKS);
        recipe(TORCH, 4, 1, FUEL, STICK);
        recipe(WOODEN_PICKAXE, 1, 3, PLANKS, PLANKS, PLANKS, null, STICK, null, null, STICK, null);
        recipe(STONE_PICKAXE, 1, 3, STONE, STONE, STONE, null, STICK, null, null, STICK, null);
        recipe(IRON_PICKAXE, 1, 3, IRON_INGOT, IRON_INGOT, IRON_INGOT, null, STICK, null, null, STICK, null);
        recipe(SHIELD, 1, 3, PLANKS, IRON_INGOT, PLANKS, PLANKS, PLANKS, PLANKS, null, PLANKS, null);
        recipe(FURNACE, 1, 3, STONE, STONE, STONE, STONE, null, STONE, STONE, STONE, STONE);
        recipe(BREAD, 1, 3, WHEAT, WHEAT, WHEAT);
        recipe(BLAZE_POWDER, 2, 1, BLAZE_ROD);
        recipe(ENDER_EYE, 1, 2, ENDER_PEARL, BLAZE_POWDER);
        recipe(BUCKET, 1, 3, IRON_INGOT, null, IRON_INGOT, null, IRON_INGOT, null);
        recipe(FLINT_AND_STEEL, 1, 2, FLINT, IRON_INGOT);
        recipe(STONE_HOE, 1, 2, STONE, STONE, null, STICK, null, STICK);
        recipe(ENCHANTING_TABLE, 1, 3, null, BOOK, null, DIAMOND, OBSIDIAN, DIAMOND, OBSIDIAN, OBSIDIAN, OBSIDIAN);
        recipe(PAPER, 3, 3, SUGAR_CANE, SUGAR_CANE, SUGAR_CANE);
        recipe(BOOK, 1, 2, PAPER, PAPER, PAPER, LEATHER);
    }

    void recipe(Kind kind, int yield, int width, Kind... cells) {
        recipes.put(kind, new Formula(kind, yield, width, Arrays.asList(cells)));
    }

    Scene add(Kind kind, int amount) {
        bag.add(kind, amount);
        return this;
    }

    Scene add(Kind... kinds) {
        for (Kind kind : kinds) add(kind, 1);
        return this;
    }

    Scene clear() { bag = new Bag.Builder(); return this; }
    Observation state() {
        Bag owned = bag.build();
        return new Observation(owned, dimension, focus, food, level, time, outside, peaceful, natural,
                holdingSuitable, owned.empty(), owned.counts().size(), furnace, recipes, smelt ? ironFuelTicks : 0, warpedForest);
    }

    Step update() {
        session.update(state(), Optional.empty());
        return session.visible();
    }

    String id() { Step step = update(); return step == null ? "" : step.id(); }

    void tick(int n) {
        for (int i = 0; i < n; i++) session.tick(new Safety.Vitals(20, 20, 300, 300, false, false));
    }
}
