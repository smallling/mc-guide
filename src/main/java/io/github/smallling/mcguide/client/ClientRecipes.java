package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.Formula;
import io.github.smallling.mcguide.guide.Kind;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.*;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static io.github.smallling.mcguide.guide.Kind.*;

/** Translate synced recipes once per update. Never guess client-unknown ingredients. */
final class ClientRecipes {
    private static final List<Kind> SUPPORTED = List.of(PLANKS, STICK, CRAFTING_TABLE, WOODEN_PICKAXE,
            STONE_PICKAXE, FURNACE, IRON_PICKAXE, SHIELD, IRON_CHESTPLATE, BUCKET, TORCH, BREAD,
            DIAMOND_PICKAXE, FLINT_AND_STEEL, ENCHANTING_TABLE, PAPER, BOOK, BLAZE_POWDER,
            ENDER_EYE, CHEST, STONE_HOE);
    private static final Map<String, Kind> DIRECT = new java.util.HashMap<>();
    static {
        for (Kind k : Kind.values()) {
            if (k.name().equalsIgnoreCase(k.icon)) DIRECT.put(k.icon, k);
        }
        DIRECT.put("coal", FUEL);
    }

    private Collection<RecipeEntry<?>> entries;
    private Map<Kind, Formula> recipes = Map.of();
    private int smelt;
    private int blast;

    static Kind resource(ItemStack stack) {
        if (stack.isIn(ItemTags.LOGS)) return LOG;
        if (stack.isIn(ItemTags.PLANKS)) return PLANKS;
        if (stack.isIn(ItemTags.STONE_TOOL_MATERIALS) && stack.isIn(ItemTags.STONE_CRAFTING_MATERIALS))
            return STONE;
        if (stack.isIn(ItemTags.BEDS)) return BED;
        if (stack.isIn(ItemTags.BOATS)) return BOAT;
        if (stack.isOf(net.minecraft.item.Items.CHARCOAL)) return FUEL;
        Identifier id = Registries.ITEM.getId(stack.getItem());
        return id.getNamespace().equals("minecraft") ? DIRECT.get(id.getPath()) : null;
    }

    private static boolean produces(Recipe<?> recipe, Kind expected, ClientWorld world) {
        ItemStack output = recipe.getResult(world.getRegistryManager());
        return !output.isEmpty() && resource(output) == expected;
    }

    private static Formula read(Recipe<?> recipe, Kind output, ClientWorld world) {
        if (!(recipe instanceof ShapedRecipe || recipe instanceof ShapelessRecipe)
                || !produces(recipe, output, world)) return null;
        List<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients.isEmpty() || ingredients.size() > 9) return null;
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth()
                : ingredients.size() <= 4 ? Math.min(2, ingredients.size()) : 3;
        if (width <= 0 || width > 3) return null;
        List<Kind> cells = new ArrayList<>();
        for (Ingredient ingredient : ingredients) {
            if (ingredient.isEmpty()) {
                cells.add(null);
                continue;
            }
            Kind kind = null;
            for (ItemStack match : ingredient.getMatchingStacks()) {
                Kind next = resource(match);
                if (next == null || (kind != null && next != kind) || next == output) return null;
                kind = next;
            }
            if (kind == null) return null;
            cells.add(kind);
        }
        while (cells.size() % width != 0) cells.add(null);
        if (cells.size() > width * 3 || cells.stream().allMatch(java.util.Objects::isNull)) return null;
        return new Formula(output, recipe.getResult(world.getRegistryManager()).getCount(), width, cells);
    }

    private int cookTime(ClientWorld world, String id, RecipeType<?> type) {
        return world.getRecipeManager().get(Identifier.ofVanilla(id)).map(RecipeEntry::value)
                .filter(r -> r.getType() == type && produces(r, IRON_INGOT, world))
                .filter(r -> r.getResult(world.getRegistryManager()).getCount() == 1)
                .filter(r -> r.getIngredients().size() == 1)
                .filter(r -> r.getIngredients().getFirst().test(net.minecraft.item.Items.RAW_IRON.getDefaultStack()))
                .filter(AbstractCookingRecipe.class::isInstance)
                .map(r -> ((AbstractCookingRecipe) r).getCookingTime())
                .filter(t -> t > 0 && t <= Integer.MAX_VALUE / 2)
                .orElse(0);
    }

    Map<Kind, Formula> recipes(ClientWorld world) {
        RecipeManager manager = world.getRecipeManager();
        Collection<RecipeEntry<?>> latest = manager.values();
        if (entries == latest) return recipes;
        entries = latest;
        var next = new EnumMap<Kind, Formula>(Kind.class);
        for (Kind kind : SUPPORTED) {
            manager.get(Identifier.ofVanilla(kind.icon)).map(RecipeEntry::value)
                    .map(r -> read(r, kind, world)).ifPresent(r -> next.put(kind, r));
        }
        smelt = cookTime(world, "iron_ingot_from_smelting_raw_iron", RecipeType.SMELTING);
        // Blast furnaces burn through each fuel item twice as fast.
        blast = 2 * cookTime(world, "iron_ingot_from_blasting_raw_iron", RecipeType.BLASTING);
        recipes = Map.copyOf(next);
        return recipes;
    }

    int ironFuelTicks(boolean inBlastFurnace) { return inBlastFurnace ? blast : smelt; }
}
