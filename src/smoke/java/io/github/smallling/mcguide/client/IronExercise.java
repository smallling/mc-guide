package io.github.smallling.mcguide.client;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.HopperBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LargeEntitySpawnHelper;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.GlobalPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameRules;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static net.minecraft.block.Blocks.*;
import static net.minecraft.util.math.Direction.*;

/**
 * Test two compact Java iron farms in parallel, changing only the time of day and a shutter after
 * setup. No forced sleep, injected golems, loot or private villager state checks. The two pods
 * in the reference fixture start with assigned beds and a meeting place. With the project
 * add-on, villagers need to discover both naturally. All construction is limited to this save.
 */
final class IronExercise {
    private volatile MinecraftServer target;
    private volatile boolean done;
    private boolean reported;
    private String error;
    private ServerWorld world;
    private final PlanHook plans = PlanHook.farms();
    private final Pod panic = new Pod(-20, 3);
    private final Pod social = new Pod(20, 5);
    private int tick, phaseStart, cycle = 1;
    private boolean night = true;
    private IronLine line;

    IronExercise() { ServerTickEvents.END_SERVER_TICK.register(this::run); }

    void tick(MinecraftClient mc) {
        if (target == null) target = mc.getServer();
        if (!done || reported) return;
        reported = true;
        if (error != null) throw new AssertionError(error);
        System.out.println("MCGUIDE IRON PASS");
        mc.scheduleStop();
    }

    private void run(MinecraftServer server) {
        if (target != server || done) return;
        try {
            if (++tick == 1) {
                world = server.getOverworld();
                server.setDifficulty(Difficulty.NORMAL, true);
                world.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(false, server);
                world.setWeather(12000, 0, false, false);
                world.setTimeOfDay(14000);
                world.setBlockState(new BlockPos(0, 79, 0), GLASS.getDefaultState());
                server.getPlayerManager().getPlayerList().getFirst().teleport(world, .5, 80, .5, 90, 0);
                panic.build();
                social.build();
            }
            if (tick % 5 != 0) return;
            if (tick == 100) {
                panic.checkDeck();
                social.checkDeck();
            }
            if (line != null) {
                if (line.complete()) {
                    System.out.println("MCGUIDE IRON LINE PASS " + line.status());
                    done = true;
                } else if (tick - phaseStart > 3200) {
                    throw new AssertionError("No iron block produced " + line.status());
                } else if (tick % 200 == 0) log(line.status());
                return;
            }
            for (Pod pod : List.of(panic, social)) pod.sample();
            int elapsed = tick - phaseStart;
            if (!night && elapsed % 1400 == 0) world.setTimeOfDay(9000 + 24000L * cycle);
            if (tick % 200 == 0) log("status");
            if (night && elapsed > 100 && panic.rested() && social.rested()
                    && panic.drained() && social.drained()) {
                // At dusk, a previous golem may still be in lava or its ingots en route.
                // Count only deliveries after the previous run has fully cleared both farms.
                panic.initial = panic.count();
                social.initial = social.count();
                log("confirmed sleep");
                System.out.println("MCGUIDE IRON baseline cycle=" + cycle + " panic=" + panic.initial
                        + " social=" + social.initial);
                night = false;
                phaseStart = tick;
                world.setTimeOfDay(9000 + 24000L * cycle);
                panic.shutter(true);
            } else if (!night && panic.produced() && social.produced()) {
                log("received both");
                if (cycle == 2) {
                    phaseStart = tick;
                    line = new IronLine(world, panic.p(5, -3, 3));
                    return;
                }
                cycle++;
                night = true;
                panic.shutter(false);
                panic.restart();
                social.restart();
                phaseStart = tick;
                world.setTimeOfDay(14000 + 24000L * (cycle - 1));
            } else if (elapsed > (night ? 1300 : 4200)) {
                log("timeout");
                throw new AssertionError("Iron trial stalled " + (night ? "at night" : "during the day"));
            }
        } catch (RuntimeException | AssertionError problem) {
            problem.printStackTrace();
            error = problem.toString();
            done = true;
        }
    }

    private void log(String message) {
        var golems = world.getEntitiesByType(EntityType.IRON_GOLEM, e -> e.isAlive())
                .stream().map(e -> e.getPos() + " water=" + e.isTouchingWater() + " age=" + e.age
                        + " fluid=" + world.getFluidState(e.getBlockPos()).getLevel()).toList();
        System.out.println("MCGUIDE IRON " + message + " cycle=" + cycle + " tick=" + tick + " night=" + night
                + " panic=" + panic.report() + " social=" + social.report() + " live=" + golems);
    }

    private final class Pod {
        private final int center, size;
        private final List<VillagerEntity> adults = new ArrayList<>();
        private final Set<UUID> slept = new HashSet<>();
        private final Set<UUID> observed = new HashSet<>();
        private final Set<UUID> entered = new HashSet<>();
        private ZombieEntity zombie;
        private int initial;

        Pod(int center, int size) { this.center = center; this.size = size; }
        BlockPos p(int x, int y, int z) { return new BlockPos(center + x, 80 + y, z); }
        void put(int x, int y, int z, Block block) { put(x, y, z, block.getDefaultState()); }
        void put(int x, int y, int z, BlockState state) { world.setBlockState(p(x, y, z), state); }

        void build() {
            if (plans == null) referenceStructure();
            else plans.build(world, size == 3 ? "panic" : "social", p(0, -3, 0));
            populate();
        }

        void referenceStructure() {
            // Enclosed 9 by 7 deck. A two-wide channel is the only exit.
            for (int x = -5; x <= 5; x++) for (int z = -6; z <= 4; z++) {
                boolean border = Math.abs(x) == 5 || z == -6 || z == 4;
                if (border) for (int y = -2; y <= 8; y++) put(x, y, z, STONE);
                else if (z <= 1) {
                    put(x, -1, z, STONE);
                    Block surface = Math.abs(x) == 4 || z == -5 ? GLASS : STONE;
                    put(x, 2, z, size == 3 && x == 0 && z == -5 ? TINTED_GLASS : surface);
                    if (Math.abs(x) >= 3 || z == 1 || z == -4 || z == -5) {
                        put(x, 0, z, STONE);
                        put(x, 1, z, STONE);
                    }
                }
            }
            for (int x = -4; x <= 4; x++) {
                for (int z = 2; z <= 3; z++) {
                    put(x, -3, z, HOPPER.getDefaultState().with(HopperBlock.FACING, z == 2 ? SOUTH : EAST));
                    for (int y : new int[]{-1, 1}) put(x, y, z, OAK_WALL_SIGN.getDefaultState()
                            .with(Properties.HORIZONTAL_FACING, z == 2 ? SOUTH : NORTH));
                    put(x, 0, z, LAVA);
                }
                put(x, 3, -5, WATER);
            }
            put(5, -3, 3, CHEST);
            put(5, -2, 3, GLASS); // Keep the output accessible for a manual inspection as well.
            if (size == 3) {
                put(0, 0, -5, AIR);
                put(0, 1, -5, AIR);
            } else put(0, 0, -3, BELL);
        }

        /** Call the same floor eligibility rule as the villagers. No test golem is spawned. */
        void checkDeck() {
            int eligible = 0;
            for (int x = -4; x <= 4; x++) for (int z = -5; z <= 1; z++) {
                BlockPos base = p(x, 2, z), feet = base.up();
                if (!world.getBlockState(feet).isOf(WATER))
                    throw new AssertionError("Dry platform cell at " + feet);
                boolean allowed = LargeEntitySpawnHelper.Requirements.IRON_GOLEM.canSpawnOn(
                        world, base, world.getBlockState(base), feet, world.getBlockState(feet));
                if (allowed != (Math.abs(x) < 4 && z > -5))
                    throw new AssertionError("Unexpected golem spawn surface at " + base);
                if (!allowed) continue;
                var bounds = EntityType.IRON_GOLEM.getDimensions().getBoxAt(
                        feet.getX() + .5, feet.getY(), feet.getZ() + .5);
                if (world.getBlockCollisions(null, bounds).iterator().hasNext())
                    throw new AssertionError("Golem spawn overlaps a block at " + feet);
                eligible++;
            }
            if (eligible != 42 || size == 3 && !world.getBlockState(p(0, 2, -5)).isOf(TINTED_GLASS))
                throw new AssertionError("Invalid deck or zombie shade");
            System.out.println("MCGUIDE IRON deck size=" + size + " water=63 clear=" + eligible + " excluded=21");
        }

        void populate() {
            if (size == 3) {
                zombie = new ZombieEntity(world);
                zombie.refreshPositionAndAngles(center + .5, 80, -4.5, 0, 0);
                zombie.setCustomName(Text.literal("Iron trial"));
                zombie.setPersistent();
                world.spawnEntity(zombie);
            }

            for (int x = -size / 2; x <= size / 2; x++) {
                if (plans == null) {
                    var bed = RED_BED.getDefaultState().with(Properties.HORIZONTAL_FACING, NORTH);
                    world.setBlockState(p(x, 0, 0), bed.with(BedBlock.PART, BedPart.FOOT), Block.NOTIFY_LISTENERS);
                    world.setBlockState(p(x, 0, -1), bed.with(BedBlock.PART, BedPart.HEAD), Block.NOTIFY_LISTENERS);
                }
                var villager = new VillagerEntity(EntityType.VILLAGER, world);
                villager.refreshPositionAndAngles(center + x + .5, 80, -1.5, 0, 0);
                if (plans == null) villager.getBrain().remember(MemoryModuleType.HOME, GlobalPos.create(world.getRegistryKey(), p(x, 0, -1)));
                if (size == 5 && plans == null) villager.getBrain().remember(MemoryModuleType.MEETING_POINT,
                        GlobalPos.create(world.getRegistryKey(), p(0, 0, -3)));
                world.spawnEntity(villager);
                adults.add(villager);
            }
        }

        void shutter(boolean open) {
            if (plans != null) {
                var lever = p(-6, -2, -2);
                world.setBlockState(lever, world.getBlockState(lever).with(Properties.POWERED, open));
                world.updateNeighbors(lever.down(), LEVER);
                return;
            }
            for (int x = -2; x <= 2; x++) put(x, 1, -4, open ? AIR : STONE);
        }

        void sample() {
            if (size == 3 && (!zombie.isAlive() || zombie.isOnFire() || zombie.getHealth() < zombie.getMaxHealth()))
                throw new AssertionError("Exposed or injured zombie");
            if (plans != null && size == 3 && tick - phaseStart >= 30) {
                for (int x = -2; x <= 2; x++) {
                    var shutter = world.getBlockState(p(x, 1, -4));
                    if (!shutter.isOf(IRON_TRAPDOOR) || shutter.get(Properties.OPEN) != night)
                        throw new AssertionError("Wrong shutter phase at " + x + " state=" + shutter);
                }
                if (adults.stream().anyMatch(v -> !v.isAlive() || v.getHealth() < v.getMaxHealth()))
                    throw new AssertionError("Injured resident");
            }
            if (night) {
                for (var resident : adults) if (resident.isSleeping()) slept.add(resident.getUuid());
                return;
            }
            for (var golem : world.getEntitiesByType(EntityType.IRON_GOLEM, e -> Math.abs(e.getX() - center) < 8)) {
                if (golem.getY() >= 82.9) observed.add(golem.getUuid());
                if (golem.getY() <= 81 && observed.contains(golem.getUuid())) entered.add(golem.getUuid());
            }
        }

        int count() { return ((Inventory) world.getBlockEntity(p(5, -3, 3))).count(Items.IRON_INGOT); }
        String report() { return slept.size() + "/" + observed.size() + "/" + entered.size() + "/" + count(); }
        boolean drained() {
            if (!world.getEntitiesByType(EntityType.IRON_GOLEM, golem ->
                    Math.abs(golem.getX() - center) < 8).isEmpty()) return false;
            if (!world.getEntitiesByType(EntityType.ITEM, item -> Math.abs(item.getX() - center) < 8
                    && item.getStack().isOf(Items.IRON_INGOT)).isEmpty()) return false;
            for (int x = -4; x <= 4; x++) {
                for (int z = 2; z <= 3; z++) {
                    if (!(world.getBlockEntity(p(x, -3, z)) instanceof Inventory hopper))
                        throw new AssertionError("Missing collection hopper at " + p(x, -3, z));
                    if (hopper.count(Items.IRON_INGOT) > 0) return false;
                }
            }
            return true;
        }

        boolean rested() { return slept.size() == size; }
        boolean produced() { return !entered.isEmpty() && count() >= initial + 3; }

        void restart() {
            slept.clear();
            observed.clear();
            entered.clear();
        }
    }
}
