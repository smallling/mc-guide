package io.github.smallling.mcguide.client;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.HopperBlock;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameRules;
import net.minecraft.world.LightType;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static net.minecraft.block.Blocks.*;
import static net.minecraft.util.math.Direction.*;

/**
 * Controlled survival samples. Two high, dark decks use timed dispenser flushing for repeatability.
 * The central zombie room has a normal spawner. No hostile entities, loot or spawn attempts are injected.
 */
final class MobExercise {
    private final PlanHook plans = PlanHook.farms();
    private final Deck general = new Deck(26, false);
    private final Deck shortDeck = new Deck(-41, true);
    private final BlockPos cage = new BlockPos(0, 110, 20);
    private volatile MinecraftServer target;
    private volatile boolean done;
    private boolean reported, activated, spawning;
    private final Set<UUID> fromCage = new HashSet<>();
    private int tick;
    private String error;
    private ServerWorld world;

    MobExercise() { ServerTickEvents.END_SERVER_TICK.register(this::run); }

    void tick(MinecraftClient mc) {
        if (target == null) target = mc.getServer();
        if (!done || reported) return;
        reported = true;
        if (error != null) throw new AssertionError(error);
        System.out.println("MCGUIDE MOBS PASS");
        mc.scheduleStop();
    }

    private void run(MinecraftServer server) {
        if (target != server || done) return;
        try {
            if (++tick == 1) {
                world = server.getOverworld();
                server.setDifficulty(Difficulty.NORMAL, true);
                world.setWeather(18000, 0, false, false);
                world.setTimeOfDay(6000);
                world.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false, server);
                world.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(false, server);
                for (int z = 0; z <= 7; z++) put(0, 109, z, GLASS);
                move(0);
                return;
            }
            if (tick == 25) {
                general.build();
                shortDeck.build();
                spawner();
            }
            if (tick < 30) return;
            if (tick == 160) {
                if (nearCage()) throw new AssertionError("Spawner active from twenty blocks");
                System.out.println("MCGUIDE MOBS quiet at 20");
                move(7);
            }
            if (plans != null && !activated && tick > 160 && tick % 5 == 0) {
                for (var z : world.getEntitiesByType(EntityType.ZOMBIE, new Box(-5, 102, 15, 6, 115, 26), e -> e.isAlive())) {
                    if (z.getY() >= 108) {
                        if (!spawning) System.out.println("MCGUIDE PLAN cage spawning at " + tick);
                        spawning = true;
                        fromCage.add(z.getUuid());
                    }
                    if (z.getY() < 104 && fromCage.contains(z.getUuid())) {
                        System.out.println("MCGUIDE PLAN same zombie reached XP slit " + z.getPos());
                        activated = true;
                        break;
                    }
                }
                if (spawning && tick > 2300) throw new AssertionError("No zombie reached the slit");
                if (!activated && tick > 1700 && !spawning) throw new AssertionError("No spawner output");
            } else if (plans == null && !activated && tick > 160 && tick % 5 == 0 && nearCage()) {
                activated = true;
            }
            if (activated && !world.getGameRules().getBoolean(GameRules.DO_MOB_SPAWNING)) {
                activated = true;
                System.out.println("MCGUIDE MOBS activated near 13 tick=" + tick);
                // Seal the isolated cage again. Only the two decks are available for natural attempts.
                world.setBlockState(cage, STONE.getDefaultState());
                move(0);
                world.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(true, server);
            }
            if (plans == null && !activated && tick > 1400) throw new AssertionError("No ordinary spawner output");
            if (!activated) return;
            general.step();
            shortDeck.step();
            if (tick % 400 == 0 || general.complete() && shortDeck.complete())
                System.out.println("MCGUIDE MOBS tick=" + tick + " normal=" + general.report()
                        + " creeper=" + shortDeck.report());
            if (general.complete() && shortDeck.complete()) done = true;
            if (tick > 15000) throw new AssertionError("Natural trial timed out");
        } catch (RuntimeException | AssertionError problem) {
            problem.printStackTrace();
            error = problem.toString();
            done = true;
        }
    }

    private void move(int z) {
        target.getPlayerManager().getPlayerList().getFirst().teleport(world, .5, 110, z + .5, 0, 0);
    }

    private void put(int x, int y, int z, Block block) {
        world.setBlockState(new BlockPos(x, y, z), block.getDefaultState());
    }

    private void spawner() {
        if (plans != null) {
            world.setBlockState(cage, SPAWNER.getDefaultState());
            plans.build(world, "spawner", cage);
        } else for (int x = -5; x <= 5; x++) for (int z = 15; z <= 25; z++) {
            put(x, 108, z, STONE);
            put(x, 114, z, STONE);
            if (Math.abs(x) == 5 || z == 15 || z == 25)
                for (int y = 109; y <= 113; y++) put(x, y, z, STONE);
        }
        world.setBlockState(cage, SPAWNER.getDefaultState());
        ((MobSpawnerBlockEntity)world.getBlockEntity(cage)).setEntityType(EntityType.ZOMBIE, world.getRandom());
    }

    private boolean nearCage() {
        return !world.getEntitiesByType(EntityType.ZOMBIE, new Box(-5, 108, 15, 6, 115, 26), z -> z.isAlive()).isEmpty();
    }

    private final class Deck {
        private final int left, right;
        private final boolean creepers;
        private final Set<UUID> seen = new HashSet<>(), arrived = new HashSet<>();
        private int cycle = -1, flushes;

        Deck(int x, boolean creepers) {
            left = x;
            right = x + 15;
            this.creepers = creepers;
        }

        void build() {
            if (plans != null) {
                plans.build(world, creepers ? "creeper" : "natural", new BlockPos(left, 79, 0));
                return;
            }
            for (int x = left - 1; x <= right + 1; x++) {
                boolean wall = x < left || x > right;
                for (int z = -5; z <= 5; z++) {
                    put(x, 112, z, STONE);
                    if (z < 3 || z > 4 || wall) put(x, 109, z, STONE);
                    if (wall || z == -5 || z == 5) {
                        put(x, 110, z, STONE);
                        put(x, 111, z, STONE);
                    } else if (creepers && z <= 2) {
                        world.setBlockState(new BlockPos(x, 111, z), OAK_TRAPDOOR.getDefaultState()
                                .with(Properties.BLOCK_HALF, BlockHalf.TOP));
                    }
                }
                for (int z = 2; z <= 5; z++) {
                    if (wall || z == 2 || z == 5) for (int y = 80; y < 109; ++y) put(x, y, z, STONE);
                    else {
                        world.setBlockState(new BlockPos(x, 109, z), OAK_WALL_SIGN.getDefaultState()
                                .with(Properties.HORIZONTAL_FACING, z == 3 ? SOUTH : NORTH));
                        world.setBlockState(new BlockPos(x, 79, z), HOPPER.getDefaultState()
                                .with(HopperBlock.FACING, z == 3 ? SOUTH : EAST));
                    }
                }
                if (wall) continue;
                BlockPos dispenser = new BlockPos(x, 110, -5);
                world.setBlockState(dispenser, DISPENSER.getDefaultState().with(Properties.FACING, SOUTH));
            }
            put(right + 1, 79, 4, CHEST);
            put(right + 1, 80, 4, GLASS);
            if (creepers) carpets();
        }

        private void carpets() {
            for (int x = left + 1; x <= right; x += 3) for (int z = -3; z <= 1; z += 3)
                if (world.isAir(new BlockPos(x, 110, z))) put(x, 110, z, GRAY_CARPET);
        }

        private void power(boolean on) {
            if (plans != null) {
                var button = new BlockPos(left + 7, 110, -8);
                world.setBlockState(button, world.getBlockState(button).with(Properties.POWERED, on));
                world.updateNeighbors(button.down(), STONE_BUTTON);
                return;
            }
            for (int x = left; x <= right; ++x) put(x, 110, -6, on ? REDSTONE_BLOCK : AIR);
        }

        private void load() {
            for (int x = left; x <= right; ++x) {
                Inventory dispenser = (Inventory)world.getBlockEntity(new BlockPos(x, 110, -5));
                if (dispenser != null && dispenser.isEmpty()) dispenser.setStack(0, new ItemStack(Items.WATER_BUCKET));
            }
        }

        void step() {
            if (tick % 5 == 0) {
                var box = new Box(left, 79, -4, right + 1, 112, 5);
                for (var hostile : world.getEntitiesByClass(HostileEntity.class, box, h -> true)) {
                    if (creepers && !(hostile instanceof CreeperEntity)) {
                        if (plans != null && hostile.getY() >= 109.9)
                            throw new AssertionError("Unexpected hostile on low platform " + hostile);
                        continue;
                    }
                    if (hostile.getY() >= 109.9) {
                        if (seen.add(hostile.getUuid()) && cycle < 0 && !complete()) {
                            System.out.println("MCGUIDE MOBS observed " + hostile.getType().getTranslationKey()
                                    + " on " + left + " tick=" + tick);
                            cycle = 0;
                        }
                    } else if (hostile.getY() < 84 && seen.contains(hostile.getUuid())) arrived.add(hostile.getUuid());
                }
            }
            if (cycle < 0) return;
            switch (++cycle) {
                case 30 -> { load(); power(true); flushes++; }
                case 40, 200 -> power(false);
                case 190 -> power(true);
                case 255 -> {
                    if (creepers && plans == null) carpets();
                    cycle = -1;
                }
            }
        }

        int drops() {
            Inventory out = (Inventory)world.getBlockEntity(new BlockPos(right + 1, 79, 4));
            if (creepers) return out.count(Items.GUNPOWDER);
            return out.count(Items.GUNPOWDER) + out.count(Items.BONE) + out.count(Items.ARROW)
                    + out.count(Items.ROTTEN_FLESH) + out.count(Items.STRING);
        }

        boolean complete() { return !arrived.isEmpty() && drops() > 0; }

        String report() {
            var p = new BlockPos(left + 3, 110, -1);
            return seen.size() + "/" + arrived.size() + "/" + drops() + " runs=" + flushes + " light="
                    + world.getLightLevel(LightType.BLOCK, p) + "," + world.getLightLevel(LightType.SKY, p);
        }
    }
}
