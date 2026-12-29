package io.github.smallling.mcguide.guide;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static io.github.smallling.mcguide.guide.Kind.*;

/** Expand a craft into executable jobs. Reserve stock exactly once and reuse excess output. */
final class Requirements {
    record Job(Kind kind, int amount, Formula recipe) {}

    private static final EnumSet<Kind> CRAFTED = EnumSet.of(PLANKS, STICK, CRAFTING_TABLE, WOODEN_PICKAXE,
            STONE_PICKAXE, FURNACE, IRON_PICKAXE, Kind.SHIELD, IRON_CHESTPLATE, BUCKET, TORCH, BREAD,
            DIAMOND_PICKAXE, FLINT_AND_STEEL, ENCHANTING_TABLE, PAPER, BOOK, BLAZE_POWDER,
            ENDER_EYE, CHEST, STONE_HOE);

    private final Map<Kind, Formula> recipes;
    private final EnumMap<Kind, Integer> available = new EnumMap<>(Kind.class);
    private final EnumSet<Kind> path = EnumSet.noneOf(Kind.class);
    private final List<Job> jobs = new ArrayList<>();
    private boolean table;

    Requirements(Observation observation, boolean hasTable) {
        recipes = observation.recipes();
        available.putAll(observation.bag().counts());
        table = hasTable;
    }

    static boolean crafted(Kind kind) { return CRAFTED.contains(kind); }

    List<Job> plan(Kind output, int amount) {
        if (amount < 1 || !produce(output, amount)) return List.of();
        return List.copyOf(jobs);
    }

    private boolean produce(Kind item, int amount) {
        if (amount > 4096 || jobs.size() > 128) return false;
        if (!crafted(item)) {
            jobs.add(new Job(item, amount, null));
            return true;
        }
        Formula recipe = recipes.get(item);
        if (recipe == null || !path.add(item)) return false;
        if (recipe.table() && !table) {
            table = true;
            if (!produce(CRAFTING_TABLE, 1)) return false;
        }
        int batches = recipe.batches(amount);
        for (var cost : recipe.needs(batches).entrySet()) {
            Kind ingredient = cost.getKey();
            int held = available.getOrDefault(ingredient, 0);
            int used = Math.min(cost.getValue(), held);
            available.put(ingredient, held - used);
            int shortfall = cost.getValue() - used;
            if (shortfall > 0 && !produce(ingredient, shortfall)) return false;
        }
        jobs.add(new Job(item, batches, recipe));
        available.merge(item, batches * recipe.yield() - amount, Integer::sum);
        path.remove(item);
        return true;
    }
}
