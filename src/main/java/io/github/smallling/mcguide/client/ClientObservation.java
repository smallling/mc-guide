package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.Bag;
import io.github.smallling.mcguide.guide.Kind;
import io.github.smallling.mcguide.guide.Observation;
import io.github.smallling.mcguide.guide.Observation.Dimension;
import io.github.smallling.mcguide.guide.Observation.Focus;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CropBlock;
import net.minecraft.block.EndPortalFrameBlock;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.AbstractFurnaceScreenHandler;
import net.minecraft.screen.BlastFurnaceScreenHandler;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.Difficulty;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeKeys;

import static io.github.smallling.mcguide.guide.Kind.*;

/** Only the inventory, crosshair, local environment and open UI are sampled. */
final class ClientObservation {
    private final ClientRecipes recipes = new ClientRecipes();
    private long lastTime = Long.MIN_VALUE;
    private int frozenSamples;

    Observation read(MinecraftClient client) {
        ClientPlayerEntity p = client.player;
        ClientWorld w = client.world;
        PlayerInventory inv = p.getInventory();
        var bag = new Bag.Builder();
        int occupied = 0;
        // main (including the selected hotbar slot), armor and offhand exactly once
        for (int slot = 0; slot < inv.size(); slot++) {
            ItemStack stack = inv.getStack(slot);
            if (stack.isEmpty()) continue;
            occupied++;
            count(bag, stack, slot >= inv.main.size() && slot < inv.main.size() + inv.armor.size());
        }
        BlockState lookingAt = null;
        Focus focus = Focus.NONE;
        if (client.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            lookingAt = w.getBlockState(hit.getBlockPos());
            focus = classify(lookingAt);
        } else if (client.crosshairTarget instanceof EntityHitResult hit) {
            if (hit.getEntity() instanceof VillagerEntity) focus = Focus.VILLAGER;
            if (hit.getEntity() instanceof EnderDragonEntity) focus = Focus.DRAGON;
            if (hit.getEntity() instanceof EndCrystalEntity) focus = Focus.CRYSTAL;
        }
        long time = w.getTimeOfDay();
        frozenSamples = time == lastTime ? frozenSamples + 1 : 0;
        boolean natural = lastTime != Long.MIN_VALUE && frozenSamples < 2 && !w.getDimension().hasFixedTime();
        lastTime = time;
        boolean blast = p.currentScreenHandler instanceof BlastFurnaceScreenHandler
                || p.currentScreenHandler == p.playerScreenHandler && focus == Focus.BLAST_FURNACE;
        var dimension = w.getRegistryKey().equals(World.OVERWORLD) ? Dimension.OVERWORLD
                : w.getRegistryKey().equals(World.NETHER) ? Dimension.NETHER
                : w.getRegistryKey().equals(World.END) ? Dimension.END : Dimension.OTHER;
        // Only the player's current, loaded position. Never search for a biome or assume a spawn.
        boolean warpedForest = dimension == Dimension.NETHER && w.isChunkLoaded(p.getBlockPos())
                && w.getBiome(p.getBlockPos()).matchesKey(BiomeKeys.WARPED_FOREST);
        return new Observation(bag.build(), dimension, focus, p.getHungerManager().getFoodLevel(),
                p.experienceLevel, Math.floorMod(time, 24000), w.isSkyVisible(p.getBlockPos()),
                w.getDifficulty() == Difficulty.PEACEFUL, natural,
                lookingAt != null && p.getMainHandStack().isSuitableFor(lookingAt), occupied == 0, occupied,
                furnace(p), recipes.recipes(w), recipes.ironFuelTicks(blast), warpedForest);
    }

    private static void count(Bag.Builder bag, ItemStack stack, boolean worn) {
        int n = stack.getCount();
        Kind item = ClientRecipes.resource(stack);
        if (item != null) bag.add(item, n);
        // The vanilla map is cached and invalidated on tag reload. Exclude non-burning
        // planks and custom burn times. Only coal and charcoal count towards torches.
        if (item == PLANKS && AbstractFurnaceBlockEntity.createFuelTimeMap()
                .getOrDefault(stack.getItem(), 0) == 300) bag.add(BURNABLE_PLANKS, n);
        var food = stack.get(DataComponentTypes.FOOD);
        if (food != null && food.nutrition() > 0 && food.effects().isEmpty()
                && !stack.isOf(Items.CHORUS_FRUIT) && !stack.isOf(Items.SUSPICIOUS_STEW)
                && !stack.isOf(Items.GOLDEN_APPLE) && !stack.isOf(Items.ENCHANTED_GOLDEN_APPLE)) bag.add(FOOD, n);
        if (stack.isIn(ItemTags.HOES)) bag.add(HOE, 1);
        if (stack.isSuitableFor(Blocks.STONE.getDefaultState())) bag.add(MINE_STONE, 1);
        if (stack.isSuitableFor(Blocks.IRON_ORE.getDefaultState())) bag.add(MINE_IRON, 1);
        if (stack.isSuitableFor(Blocks.DIAMOND_ORE.getDefaultState())) bag.add(MINE_DIAMOND, 1);
        if (stack.isSuitableFor(Blocks.OBSIDIAN.getDefaultState())) bag.add(MINE_OBSIDIAN, 1);
        if (item == STONE || item == PLANKS || stack.isOf(Items.DIRT)
                || stack.isOf(Items.NETHERRACK) || stack.isOf(Items.STONE)) bag.add(BLOCKS, n);
        if (worn && stack.getItem() instanceof net.minecraft.item.ArmorItem) {
            bag.add(ARMOR, 1);
            if (stack.isOf(Items.GOLDEN_BOOTS) || stack.isOf(Items.GOLDEN_CHESTPLATE)
                    || stack.isOf(Items.GOLDEN_LEGGINGS) || stack.isOf(Items.GOLDEN_HELMET))
                bag.add(GOLD_ARMOR, 1);
        }
    }

    private static Observation.Furnace furnace(ClientPlayerEntity p) {
        if (!(p.currentScreenHandler instanceof AbstractFurnaceScreenHandler f)
                || p.currentScreenHandler instanceof net.minecraft.screen.SmokerScreenHandler) return null;
        ItemStack in = f.getSlot(0).getStack(), fuel = f.getSlot(1).getStack(), out = f.getSlot(2).getStack();
        return new Observation.Furnace(in.isEmpty(), in.isOf(Items.RAW_IRON) ? in.getCount() : 0,
                fuel.isEmpty(), f.isBurning(), out.isEmpty(), out.isOf(Items.IRON_INGOT) ? out.getCount() : 0,
                Math.round(100 * f.getCookProgress()));
    }

    private static Focus classify(BlockState b) {
        if (b.isOf(Blocks.CRAFTING_TABLE)) return Focus.TABLE;
        if (b.isOf(Blocks.FURNACE)) return Focus.FURNACE;
        if (b.isOf(Blocks.BLAST_FURNACE)) return Focus.BLAST_FURNACE;
        if (b.isIn(BlockTags.BEDS)) return Focus.BED;
        if (b.isIn(BlockTags.IRON_ORES)) return Focus.IRON_ORE;
        if (b.isIn(BlockTags.DIAMOND_ORES)) return Focus.DIAMOND_ORE;
        if (b.isOf(Blocks.OBSIDIAN)) return Focus.OBSIDIAN;
        if (b.isOf(Blocks.NETHER_PORTAL)) return Focus.PORTAL;
        if (b.isOf(Blocks.END_PORTAL_FRAME))
            return b.get(EndPortalFrameBlock.EYE) ? Focus.FILLED_FRAME : Focus.FRAME;
        if (b.isOf(Blocks.END_PORTAL)) return Focus.END_PORTAL;
        if (b.isOf(Blocks.ENCHANTING_TABLE)) return Focus.ENCHANTING_TABLE;
        if (b.isOf(Blocks.FARMLAND)) return Focus.FARMLAND;
        if (b.isOf(Blocks.DIRT) || b.isOf(Blocks.GRASS_BLOCK)) return Focus.DIRT;
        if (b.isOf(Blocks.WHEAT)) return ((CropBlock)b.getBlock()).isMature(b) ? Focus.RIPE_WHEAT : Focus.WHEAT;
        if (b.isOf(Blocks.CHEST)) return Focus.CHEST;
        return Focus.NONE;
    }
}
