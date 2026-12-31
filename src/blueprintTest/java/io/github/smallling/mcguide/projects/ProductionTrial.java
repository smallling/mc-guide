package io.github.smallling.mcguide.projects;

import com.google.gson.Gson;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.DispenserBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.LightType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Long-run test behind -PguideSmoke -PguideAddons -PguideProduction. The first day is warm-up.
 * Geometry, bucket loads and residents are fixtures. The server produces all mobs and loot.
 * The optional follow-up adds a second waiting cell and moves the observer there after
 * one day of clearing tower chests. The decks and hoppers are never reset. No time skips.
 */
public final class ProductionTrial implements Consumer<MinecraftClient> {
    private static final int DAY = 24_000;
    private static final int MINUTE = 1200;
    private static final Gson JSON = new Gson();
    private final int days = Integer.getInteger("mcguide.days", 12);
    private final boolean mirror = Boolean.getBoolean("mcguide.mirror");
    // The offset keeps even the closest edge of each deck beyond the usual 32-block despawn boundary.
    private final int standZ = Integer.getInteger("mcguide.standZ", 0);
    private final String towers = System.getProperty("mcguide.towers", "both");
    private final boolean idle = Boolean.getBoolean("mcguide.idle");
    private final boolean unattended = idle || Boolean.getBoolean("mcguide.unattended");
    private final int period = Integer.getInteger("mcguide.period", 600);
    private enum Phase {
        BASELINE("production"), REOPEN("restart"), COLLECT("collect"), MOVE("move");
        final String file;
        Phase(String stem) { file = stem + ".jsonl"; }
    }

    private final boolean interventions = Boolean.getBoolean("mcguide.interventions");
    private Phase phase = System.getProperty("mcguide.productionCopy") == null ? Phase.BASELINE : Phase.REOPEN;
    private final Map<UUID, ReloadTrace> reloads = new LinkedHashMap<>();
    private final List<Farm> farms = new ArrayList<>();
    private volatile MinecraftServer target;
    private volatile boolean done;
    private boolean reported;
    private Throwable failure;
    private ServerWorld world;
    private long start, age, dayTime;
    private int tick = -1;
    private Village panic;
    private int setupTicks, shadedTicks;

    private boolean baseline() { return phase == Phase.BASELINE; }
    private int position() { return phase == Phase.MOVE ? -26 : standZ; }
    private boolean retained() { return (baseline() || phase == Phase.REOPEN) && unattended; }

    public ProductionTrial() {
        require(days >= 1 && days <= 60 && (period == 600 || period == 1200 || period == 2400), "Trial duration");
        require(standZ == 0 || standZ == -26, "Unknown waiting position");
        require(Set.of("both", "natural", "creeper").contains(towers), "Unknown tower selection");
        require(!idle || period == 600, "Idle trials have a fixed dry inspection interval");
        if (interventions || !baseline()) {
            require(!mirror && !idle && period == 600 && towers.equals("both"), "Follow-up settings");
            require(interventions ? baseline() && standZ == 0 && unattended : days == 1, "Follow-up sequence");
        }
        ServerTickEvents.END_SERVER_TICK.register(this::run);
    }

    @Override public void accept(MinecraftClient mc) {
        if (target == null) target = mc.getServer();
        if (!done || reported) return;
        reported = true;
        if (failure != null) throw new AssertionError("Trial aborted", failure);
        if (interventions) System.out.println("MCGUIDE INTERVENTIONS PASS");
        System.out.println(phase == Phase.REOPEN ? "MCGUIDE RESTART PASS" : "MCGUIDE PRODUCTION PASS days=" + days);
        mc.scheduleStop();
    }

    private static void require(boolean valid, String reason) {
        if (!valid) throw new AssertionError(reason);
    }

    private void waitingCell(int offset) {
        for (int y = 135; y <= 138; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (x == 0 && z == 0 && (y == 136 || y == 137)) continue;
            var block = y == 138 ? Blocks.STONE : Blocks.GLASS;
            world.setBlockState(new BlockPos(x, y, z + offset), block.getDefaultState());
        }
    }

    private void setup(MinecraftServer server) {
        world = server.getOverworld();
        var player = server.getPlayerManager().getPlayerList().getFirst();
        if (!towers.equals("creeper")) farms.add(new Tower("natural", mirror ? -41 : 26));
        if (!towers.equals("natural")) farms.add(new Tower("creeper", mirror ? 26 : -41));
        panic = new Village("panic", mirror ? -40 : 40);
        farms.add(panic);
        farms.add(new Village("social", mirror ? 40 : -40));
        if (!baseline()) {
            require(world.getSeed() == 918236L && player.squaredDistanceTo(.5, 136, .5) < .01, "Unexpected source");
            // Preserve the original decks, contents, creatures and time. Census before moving or collecting.
            for (var farm : farms) {
                if (farm instanceof Village village) village.findResidents();
                farm.sample();
            }
            // Match both waiting cells before comparing positions. Prevent spawns on the unoccupied roof.
            if (phase != Phase.MOVE) {
                waitingCell(-26);
                for (int z : new int[]{0, -26}) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                    world.setBlockState(new BlockPos(dx, 139, z + dz), Blocks.GLASS.getDefaultState());
            }
            dayTime = world.getTimeOfDay();
        } else {
            server.setDifficulty(Difficulty.NORMAL, true);
            waitingCell(standZ);
        }
        if (baseline() || position() != 0) player.teleport(world, .5, 136, position() + .5, 0, 0);
        if (baseline()) {
            var plans = new PlanFixture();
            for (var farm : farms) plans.build(world, farm.id, farm.base);
        }
    }

    // Placing the entire structure in one tick does not finish the lighting work.
    // Check the actual roof and two consecutive light samples before introducing
    // the zombie. Never recreate residents or reset time during a follow-up.
    private boolean readyToStart() {
        var eyes = panic.base.add(0, 4, -5);
        var roof = eyes.up();
        require(world.getBlockState(roof).isOf(Blocks.TINTED_GLASS), "Missing zombie shade");
        int cover = world.getLightLevel(LightType.SKY, roof);
        int light = world.getLightLevel(LightType.SKY, eyes);
        require(++setupTicks <= 200, "Zombie shade timeout: roof=" + cover + " eyes=" + light);
        shadedTicks = cover == 0 && light < 15 ? shadedTicks + 1 : 0;
        if (shadedTicks < 2) return false;
        System.out.printf("MCGUIDE SHADE ready samples=%d roof=%d eyes=%d%n", setupTicks, cover, light);
        return true;
    }

    private void startLedger() {
        if (baseline()) {
            for (var farm : farms) farm.prepare();
            world.setTimeOfDay(0);
        }
        if (baseline() || phase == Phase.REOPEN)
            world.setWeather((days + (interventions ? 4 : 2)) * DAY, 0, false, false);
        age = world.getTime();
        start = System.nanoTime();
    }

    // Creatures already move while the client is joining. Track the two decks before
    // the first player action, so a reload cannot be mistaken for a recovery by moving.
    private record ReloadTrace(String tower, String species, long seen, long landed) { }

    private void observeReload(ServerWorld level) {
        for (int left : new int[]{26, -41}) {
            var box = new Box(left, 105, -4, left + 16, 138, 5);
            for (var mob : level.getEntitiesByClass(HostileEntity.class, box, Entity::isAlive)) {
                UUID id = mob.getUuid();
                var trace = reloads.get(id);
                if (trace == null && mob.getY() >= 135.9)
                    reloads.put(id, new ReloadTrace(left > 0 ? "natural" : "creeper",
                            Registries.ENTITY_TYPE.getId(mob.getType()).getPath(), level.getTime(), 0));
                if (trace != null && trace.landed == 0 && mob.getY() < 110)
                    reloads.put(id, new ReloadTrace(trace.tower, trace.species, trace.seen, level.getTime()));
            }
        }
    }

    private void run(MinecraftServer server) {
        if (done) return;
        try {
            if (phase == Phase.REOPEN && tick < 0) observeReload(server.getOverworld());
            if (target != server) return;
            if (tick < 0) {
                if (world == null) setup(server);
                if (baseline() && !readyToStart()) return;
                startLedger();
            }
            ++tick;
            var speed = server.getTickManager();
            require(!speed.isSprinting() && !speed.isFrozen() && speed.getTickRate() == 20, "Tick pacing");
            require(world.getTime() == age + tick && world.getTimeOfDay() == dayTime + tick, "Clock discontinuity");
            if (tick % 20 == 0) {
                var players = server.getPlayerManager().getPlayerList();
                var p = players.getFirst();
                require(players.size() == 1 && p.isAlive() && p.getWorld() == world
                        && p.interactionManager.getGameMode() == GameMode.SURVIVAL
                        && p.squaredDistanceTo(.5, 136, position() + .5) < .01, "Waiting player moved");
                var rules = world.getGameRules();
                require(world.getDifficulty() == Difficulty.NORMAL && !world.isRaining()
                        && rules.getBoolean(GameRules.DO_DAYLIGHT_CYCLE)
                        && rules.getBoolean(GameRules.DO_MOB_SPAWNING)
                        && rules.getBoolean(GameRules.DO_MOB_LOOT), "World rules changed");
            }
            if (tick > 0) for (var farm : farms) {
                farm.control();
                if (tick % 5 == 0) farm.sample();
            }
            if (tick % MINUTE == 0) record();
            if (tick == (baseline() ? (days + 1) * DAY : DAY)) {
                if (interventions && phase != Phase.MOVE) {
                    // Finish and open the next ledger on this same server tick, without unloading or advancing time.
                    phase = baseline() ? Phase.COLLECT : Phase.MOVE;
                    tick = 0;
                    farms.clear();
                    setup(server);
                    startLedger();
                    record();
                } else done = true;
            }
        } catch (IOException | RuntimeException | AssertionError problem) {
            failure = problem;
            done = true;
        }
    }

    private void record() throws IOException {
        long ms = (System.nanoTime() - start) / 1_000_000;
        // Clear the warm-up balance once even in the no-pickup trial.
        boolean collect = !baseline() ? !retained() && tick % 6000 == 0
                : tick > 0 && tick % 6000 == 0 && (!unattended || tick <= DAY);
        var row = new LinkedHashMap<String, Object>();
        row.put("tick", tick);
        row.put("age", world.getTime());
        if (phase == Phase.REOPEN && tick == 0) row.put("during_join", reloads);
        if (!baseline()) row.put("day_time", world.getTimeOfDay());
        row.put("elapsed_ms", ms);
        row.put("days", baseline() ? days : 1);
        row.put("mirror", mirror);
        row.put("stand_z", position());
        row.put("towers", towers);
        row.put("idle", idle);
        row.put("period", period);
        row.put("unattended", retained());
        row.put("collect", collect);
        for (var farm : farms) row.put(farm.id, farm.snapshot(collect && (baseline() || farm instanceof Tower)));
        var mode = tick == 0 ? StandardOpenOption.CREATE_NEW : StandardOpenOption.APPEND;
        Path log = FabricLoader.getInstance().getGameDir().resolve(phase.file);
        Files.writeString(log, JSON.toJson(row) + "\n", mode);
        if (tick % 6000 == 0) System.out.printf("MCGUIDE PRODUCTION tick=%d elapsed_ms=%d phase=%s%n", tick, ms, phase);
    }

    private static void count(Map<String, Integer> items, ItemStack stack) {
        if (!stack.isEmpty()) items.merge(Registries.ITEM.getId(stack.getItem()).getPath(), stack.getCount(), Integer::sum);
    }

    private abstract class Farm {
        final String id;
        final BlockPos base, output;
        final List<BlockPos> hoppers = new ArrayList<>();
        final Map<UUID, Integer> firstSeen = new HashMap<>();
        final Set<UUID> arrived = new HashSet<>();
        final Map<String, Integer> species = new TreeMap<>(), oldAlive = new TreeMap<>();
        int live, oldest, maxAge, initialLive;

        Farm(String id, BlockPos base, int left, int right, int z) {
            this.id = id;
            this.base = base;
            this.output = base.add(right + 1, 0, z + 1);
            for (int x = left; x <= right; x++) {
                hoppers.add(base.add(x, 0, z));
                hoppers.add(base.add(x, 0, z + 1));
            }
        }

        abstract void prepare();
        abstract void control();
        abstract void sample();
        abstract void diagnostics(Map<String, Object> out);

        void observe(List<? extends Entity> entities, double height, double exit) {
            live = oldest = initialLive = 0;
            oldAlive.clear();
            for (var entity : entities) {
                var uuid = entity.getUuid();
                double y = entity.getY() - base.getY();
                if (y >= height && firstSeen.putIfAbsent(uuid, tick) == null)
                    species.merge(Registries.ENTITY_TYPE.getId(entity.getType()).getPath(), 1, Integer::sum);
                var seen = firstSeen.get(uuid);
                if (seen == null) continue;
                if (y < exit) arrived.add(uuid);
                if (!entity.isAlive()) continue;
                live++;
                if (seen == 0) initialLive++;
                oldest = Math.max(oldest, tick - seen);
                if (tick - seen >= 2400)
                    oldAlive.merge(Registries.ENTITY_TYPE.getId(entity.getType()).getPath(), 1, Integer::sum);
            }
            maxAge = Math.max(maxAge, oldest);
        }

        Map<String, Object> snapshot(boolean collect) {
            if (tick > 0) require(world.shouldTickEntity(base) && world.shouldTickEntity(output), id + " unloaded");
            var chest = (ChestBlockEntity) world.getBlockEntity(output);
            require(chest != null && chest.size() == 27, "Missing output " + id);
            var stored = new TreeMap<String, Integer>();
            var queue = new TreeMap<String, Integer>();
            var taken = new TreeMap<String, Integer>();
            int slots = 0;
            for (int slot = 0; slot < chest.size(); slot++) {
                var stack = chest.getStack(slot);
                if (stack.isEmpty()) continue;
                count(stored, stack);
                slots++;
                if (collect) count(taken, chest.removeStack(slot));
            }
            if (collect) {
                chest.markDirty();
                require(chest.isEmpty() && stored.equals(taken), "Pickup did not balance");
            }
            for (var pos : hoppers) {
                var hopper = (HopperBlockEntity) world.getBlockEntity(pos);
                require(hopper != null, "Missing hopper " + pos);
                for (int i = 0; i < hopper.size(); i++) count(queue, hopper.getStack(i));
            }
            var fields = new LinkedHashMap<String, Object>();
            fields.put("chest", stored);
            fields.put("removed", taken);
            fields.put("slots", slots);
            fields.put("hopper", queue);
            fields.put("seen", species);
            fields.put("arrived", arrived.size());
            fields.put("alive", live);
            if (!baseline()) {
                fields.put("initial_alive", initialLive);
                if (tick == 0) fields.put("initial_ids", firstSeen.keySet().stream().sorted().toList());
            }
            fields.put("oldest_ticks", oldest);
            fields.put("old_alive", oldAlive);
            fields.put("max_age_ticks", maxAge);
            diagnostics(fields);
            return fields;
        }
    }

    private final class Tower extends Farm {
        final List<BlockPos> mouths = new ArrayList<>(), floor = new ArrayList<>();
        final BlockPos button;
        final Box inside;
        int flushes, wetFailures, dryFailures, lightLeaks;

        Tower(String id, int left) {
            super(id, new BlockPos(left, 105, 0), 0, 15, 3);
            button = base.add(7, 31, -8);
            inside = new Box(left, 105, -4, left + 16, 138, 5);
            for (int x = 0; x < 16; x++) {
                if (id.equals("creeper") && x % 3 == 2) continue;
                mouths.add(base.add(x, 31, -5));
                for (int z = -4; z <= 2; z++) floor.add(base.add(x, 31, z));
            }
        }

        @Override void prepare() {
            for (var pos : mouths) {
                var dispenser = (DispenserBlockEntity) world.getBlockEntity(pos);
                require(dispenser != null && dispenser.isEmpty(), id + " dispenser");
                dispenser.setStack(0, new ItemStack(Items.WATER_BUCKET));
                dispenser.markDirty();
            }
        }

        @Override void control() {
            switch (tick % period) {
                case 300, 460 -> {
                    if (idle) return;
                    var state = world.getBlockState(button);
                    require(!state.get(Properties.POWERED), id + " button held");
                    ((ButtonBlock) state.getBlock()).powerOn(state, world, button, null);
                }
                case 410 -> {
                    if (!idle && !valid(true)) wetFailures++;
                }
                case 580 -> {
                    if (!valid(false)) dryFailures++;
                    if (floor.stream().anyMatch(pos -> world.getLightLevel(LightType.BLOCK, pos) != 0
                            || world.getLightLevel(LightType.SKY, pos) != 0)) lightLeaks++;
                    if (!idle) flushes++;
                }
                default -> { }
            }
        }

        private boolean valid(boolean wet) {
            for (var pos : mouths) {
                var inv = (Inventory) world.getBlockEntity(pos);
                if (inv.count(wet ? Items.BUCKET : Items.WATER_BUCKET) != 1) return false;
            }
            for (var pos : floor)
                if (world.getBlockState(pos).isOf(Blocks.WATER) != wet) return false;
            for (int x = 0; x < 16; x++) for (int z = 3; z <= 4; z++)
                if (!world.getFluidState(base.add(x, 30, z)).isEmpty()) return false;
            return true;
        }

        @Override void sample() {
            observe(world.getEntitiesByClass(HostileEntity.class, inside, e -> true), 30.9, 5);
        }

        @Override void diagnostics(Map<String, Object> out) {
            out.put("cycles", flushes);
            out.put("wet_faults", wetFailures);
            out.put("dry_faults", dryFailures);
            out.put("lit", lightLeaks);
        }
    }

    private final class Village extends Farm {
        final List<VillagerEntity> residents = new ArrayList<>();
        final Set<UUID> rested = new HashSet<>();
        final BlockPos lever;
        final int size;
        ZombieEntity zombie;
        int switches, shutterFaults, goodNights;

        Village(String id, int center) {
            super(id, new BlockPos(center, 270, 40), -4, 4, 2);
            size = id.equals("panic") ? 3 : 5;
            lever = base.add(-6, 1, -2);
        }

        void findResidents() {
            var area = new Box(base).expand(10);
            residents.addAll(world.getEntitiesByClass(VillagerEntity.class, area, Entity::isAlive));
            require(residents.size() == size, "Missing villagers");
            if (size == 3) {
                var threats = world.getEntitiesByClass(ZombieEntity.class, area, Entity::hasCustomName);
                require(threats.size() == 1, "Missing threat");
                zombie = threats.getFirst();
            }
        }

        @Override void prepare() {
            if (size == 3) {
                zombie = new ZombieEntity(world);
                zombie.refreshPositionAndAngles(base.getX() + .5, 273, 35.5, 0, 0);
                zombie.setCustomName(Text.literal("Iron trial"));
                zombie.setPersistent();
                require(world.spawnEntity(zombie), "No zombie");
            }
            for (int x = -size / 2; x <= size / 2; x++) {
                var villager = new VillagerEntity(EntityType.VILLAGER, world);
                villager.refreshPositionAndAngles(base.getX() + x + .5, 273, 38.5, 0, 0);
                require(world.spawnEntity(villager), "No villager");
                residents.add(villager);
            }
        }

        @Override void control() {
            int time = tick % DAY;
            if (time == 1) rested.clear();
            if (size != 3) return;
            // Wait until after the first full night to allow the residents to claim beds.
            if (!idle && (!baseline() || tick > DAY) && (time == 500 || time == 11_500)) {
                var state = world.getBlockState(lever);
                require(state.get(Properties.POWERED) == (time == 11_500), "Lever phase");
                ((LeverBlock) state.getBlock()).togglePower(state, world, lever, null);
                switches++;
            }
            if (time == 520 || time == 11_520) {
                boolean raised = idle || (baseline() && tick < DAY) || time == 11_520;
                for (int x = -2; x <= 2; x++) {
                    var shutter = world.getBlockState(base.add(x, 4, -4));
                    if (!shutter.isOf(Blocks.IRON_TRAPDOOR) || shutter.get(Properties.OPEN) != raised) shutterFaults++;
                }
            }
        }

        @Override void sample() {
            if (zombie != null) require(zombie.isAlive() && !zombie.isOnFire()
                    && zombie.getHealth() == zombie.getMaxHealth(), "Zombie unsafe");
            for (var resident : residents) {
                require(resident.isAlive() && resident.getHealth() == resident.getMaxHealth(), id + " resident injured");
                if (tick % DAY >= 12_000 && resident.isSleeping()) rested.add(resident.getUuid());
            }
            if (tick % DAY == 0 && rested.size() == size) goodNights++;
            observe(world.getEntitiesByType(EntityType.IRON_GOLEM,
                    e -> Math.abs(e.getX() - base.getX()) < 12 && Math.abs(e.getZ() - base.getZ()) < 12), 5.9, 4.1);
        }

        @Override void diagnostics(Map<String, Object> out) {
            out.put("slept", rested.size());
            out.put("full_nights", goodNights);
            out.put("switches", switches);
            out.put("shutter_faults", shutterFaults);
        }
    }
}
