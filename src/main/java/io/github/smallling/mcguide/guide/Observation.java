package io.github.smallling.mcguide.guide;

import java.util.Map;

/** Facts currently observable on the client. A closed container is never inspected. */
public record Observation(Bag bag, Dimension dimension, Focus focus, int food, int level, int time,
                          boolean outside, boolean peaceful, boolean naturalDay,
                          boolean holdingSuitableTool, boolean inventoryEmpty, int occupiedSlots,
                          Furnace furnace, Map<Kind, Formula> recipes, int ironFuelTicks,
                          boolean warpedForest) {
    public enum Dimension { OVERWORLD, NETHER, END, OTHER }
    public enum Focus {
        NONE, TABLE, FURNACE, BLAST_FURNACE, BED, IRON_ORE, DIAMOND_ORE, OBSIDIAN,
        PORTAL, FRAME, FILLED_FRAME, END_PORTAL, ENCHANTING_TABLE, FARMLAND,
        DIRT, WHEAT, RIPE_WHEAT, VILLAGER, DRAGON, CRYSTAL, CHEST
    }

    /** Null in Observation if the UI isn't open. An occupied slot can have an unrelated stack. */
    public record Furnace(boolean inputEmpty, int raw, boolean fuelEmpty, boolean burning,
                          boolean outputEmpty, int iron, int progress) {}

    public Observation {
        recipes = Map.copyOf(recipes);
    }

    public boolean canSmeltIron() { return ironFuelTicks > 0; }
    public boolean overworld() { return dimension == Dimension.OVERWORLD; }
    public boolean has(Kind item) { return bag.has(item); }
    public int count(Kind item) { return bag.count(item); }
}
