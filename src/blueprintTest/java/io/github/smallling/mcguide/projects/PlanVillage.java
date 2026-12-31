package io.github.smallling.mcguide.projects;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.brain.MemoryModuleType;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.mob.ZombieVillagerEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.projectile.thrown.PotionEntity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Items;
import net.minecraft.potion.Potions;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.VillagerProfession;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameRules;
import net.minecraft.world.poi.PointOfInterestTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Disposable survival world. Give the test its inputs; observe POI assignment, AI and vanilla transformations. */
public final class PlanVillage implements Consumer<MinecraftClient> {
    private final PlanFixture fixture = new PlanFixture();
    private final BlockPos home = new BlockPos(0, 6, 0);
    private final BlockPos track = new BlockPos(10, 40, -5);
    private final BlockPos clinic = new BlockPos(0, 254, 0);
    private final List<Hall> halls = new ArrayList<>();
    private volatile MinecraftServer server;
    private volatile boolean finished;
    private boolean reported;
    private Throwable failure;
    private ServerWorld world;
    private ServerPlayerEntity player;
    private MinecartEntity car;
    private VillagerEntity passenger, resident;
    private ZombieEntity attacker;
    private ZombieVillagerEntity patient;
    private boolean bred, delivered, converted, healed, boarded;
    private int time, treated, splashed;
    private VillagerEntity left, right;

    public PlanVillage() { ServerTickEvents.END_SERVER_TICK.register(this::step); }

    @Override public void accept(MinecraftClient mc) {
        if (server == null) server = mc.getServer();
        if (!finished || reported) return;
        reported = true;
        if (failure != null) throw new AssertionError("Village at " + time, failure);
        System.out.println("MCGUIDE VILLAGE PASS professions=13 assigned=7 reroll=1 restocked=7 feeders=2 child=1 "
                + "transport=1 conversion=1 cure=1 ticks=" + time);
        mc.scheduleStop();
    }

    private static void require(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }

    private void step(MinecraftServer current) {
        if (current != server || finished) return;
        try {
            if (++time == 1) setup(current);
            if (time == 40) current.getTickManager().setTickRate(80);
            transport();
            nursery();
            for (var hall : halls) hall.advance();
            rescue();
            if (time % 1200 == 0) System.out.println("MCGUIDE VILLAGE t=" + time + " child=" + bred
                    + " assignments=" + halls + " converted=" + converted + " treated=" + treated + " healed=" + healed);
            if (bred && delivered && converted && healed && halls.stream().allMatch(Hall::complete)) {
                current.getTickManager().setTickRate(20);
                finished = true;
            }
            require(time < 31000, "Incomplete " + halls + " child=" + bred + " converted=" + converted + " healed=" + healed);
        } catch (RuntimeException | AssertionError ex) {
            failure = ex;
            ex.printStackTrace();
            finished = true;
        }
    }

    private void setup(MinecraftServer current) {
        world = current.getOverworld();
        current.setDifficulty(Difficulty.HARD, true);
        world.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(false, current);
        world.setTimeOfDay(2100);
        player = current.getPlayerManager().getPlayerList().getFirst();
        world.setWeather(42000, 0, false, false);
        fixture.build(world, "breeder", home);
        fixture.build(world, "villager_transport", track);
        fixture.build(world, "cure_clinic", clinic);
        var catalog = Project.load();
        var job = BuildPlan.create(catalog.stream().filter(p -> p.id().equals("trade_hall")).findFirst().orElseThrow(), false)
                .steps().stream().filter(c -> c.tile() == Tile.JOB).findFirst().orElseThrow();
        for (var entry : TradeGuide.JOBS) {
            var profession = Registries.VILLAGER_PROFESSION.get(Identifier.ofVanilla(entry.id()));
            var station = Registries.BLOCK.get(Identifier.ofVanilla(entry.block())).getDefaultState();
            var poi = PointOfInterestTypes.getTypeForState(station).orElseThrow();
            require(profession.heldWorkstation().test(poi), "Wrong station " + entry);
            require(BuildProbe.compare(world, home, station, job, 0).state() == BuildProbe.State.FIT, "Job " + entry);
        }
        // Keep the three independent villages further apart than job searches can reach.
        halls.add(new Hall("librarian", 70, "lectern"));
        halls.add(new Hall("emerald_exchange", 132, "fletching_table", "composter", "stonecutter"));
        halls.add(new Hall("trade_hall", 194, "cartography_table", "brewing_stand", "blast_furnace"));
        player.teleport(world, .5, clinic.getY() + 1, 3.5, 180, 0);
        resident = spawn(clinic.up());
        attacker = new ZombieEntity(world);
        attacker.refreshPositionAndAngles(.5 + 2, clinic.getY() + 1, .5, 90, 0);
        attacker.setPersistent();
        require(world.spawnEntity(attacker), "No attacker");
        left = spawn(home.up().west(2));
        right = spawn(home.up().east(2));
    }

    private VillagerEntity spawn(BlockPos at) {
        var person = new VillagerEntity(EntityType.VILLAGER, world);
        person.refreshPositionAndAngles(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
        require(world.spawnEntity(person), "Villager " + at);
        return person;
    }

    private void nursery() {
        if (!bred && (time == 25 || time == 1300 || time == 6200 || time == 24500)) {
            for (int side : new int[]{-1, 1}) {
                var p = home.add(side * 2, 2, 4);
                var dispenser = (Inventory) world.getBlockEntity(p);
                require(dispenser.isEmpty(), "Stalled feeder " + side);
                dispenser.setStack(0, new ItemStack(Items.BREAD, 6));
                world.updateComparators(p, Blocks.DROPPER);
            }
        }
        if (time == 200) for (int side : new int[]{-1, 1}) {
            var p = home.add(side * 2, 2, 4);
            require(((Inventory) world.getBlockEntity(p)).isEmpty(), "Food left in feeder " + side);
            require(!world.getBlockState(p.south()).get(Properties.POWERED)
                    && !world.getBlockState(p.add(side, 0, 0)).get(Properties.POWERED), "Feeder running empty");
        }
        if (!bred && time % 10 == 0 && !world.getEntitiesByClass(VillagerEntity.class,
                new Box(home).expand(4), VillagerEntity::isBaby).isEmpty()) {
            bred = true;
            System.out.println("MCGUIDE VILLAGE child at tick " + time);
        }
    }

    private void transport() {
        if (time == 10 || time == 130) {
            if (time == 130) {
                passenger = spawn(track.up().south());
                passenger.setAiDisabled(true); // The test holds a waiting passenger on the loading cell only.
            }
            car = new MinecartEntity(world, track.getX() + .5, track.getY() + 1.065, track.getZ() + .5);
            require(world.spawnEntity(car), "Transport spawn");
            PlanFixture.switchAt(world, track.up().north().west(), true);
        }
        if (time == 30 || time == 150) PlanFixture.switchAt(world, track.up().north().west(), false);
        if (passenger != null && !boarded && passenger.getVehicle() == car) {
            boarded = true;
            passenger.setAiDisabled(false);
        }
        if (time == 120 || time == 240) {
            require(car.getBlockPos().equals(track.up().south(11)) && car.getVelocity().horizontalLength() < .005,
                    "Transport position " + car.getPos() + " board=" + boarded);
            if (passenger != null) {
                require(boarded && passenger.getVehicle() == car && passenger.getHealth() == passenger.getMaxHealth(), "Passenger");
                delivered = true;
            }
            car.discard();
        }
    }

    private void rescue() {
        if (time == 80) {
            require(resident.getHealth() == resident.getMaxHealth() && attacker.isAlive(), "Divider failure");
            world.removeBlock(clinic.east().up(2), false);
            world.removeBlock(clinic.east().up(), false);
            attacker.setTarget(resident);
        }
        var chamber = new Box(clinic).expand(3);
        if (!converted && time >= 80) {
            var patients = world.getEntitiesByClass(ZombieVillagerEntity.class, chamber, Entity::isAlive);
            if (!patients.isEmpty()) {
                patient = patients.getFirst();
                attacker.discard();
                converted = true;
                System.out.println("MCGUIDE VILLAGE hard conversion at tick " + time);
            }
        }
        require(converted || time < 600, "No conversion, zombie " + attacker.getPos() + " resident " + resident.getPos());
        if (!converted || healed) return;
        if (splashed == 0) {
            // Align the operator with the window in front of the patient. Use a real splash projectile.
            var at = patient.getBlockPos();
            player.teleport(world, at.getX() + .5, clinic.getY() + 1, 3.5, 180, 0);
            var potion = new PotionEntity(world, at.getX() + .5, clinic.getY() + 2.55, 3.4);
            potion.setItem(PotionContentsComponent.createStack(Items.SPLASH_POTION, Potions.WEAKNESS));
            potion.setVelocity(0, 0, -.55);
            require(world.spawnEntity(potion), "Splash");
            splashed = time;
        } else if (treated == 0 && patient.hasStatusEffect(StatusEffects.WEAKNESS)) {
            require(player.canSee(patient) && player.distanceTo(patient) < 3.75, "Blocked window " + patient.getPos());
            player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE));
            require(patient.interactMob(player, Hand.MAIN_HAND).isAccepted() && patient.isConverting(), "Treatment");
            treated = time;
        }
        require(treated != 0 || time < splashed + 60, "Potion missed " + patient.getPos());
        if (treated != 0 && !world.getEntitiesByClass(VillagerEntity.class, chamber, Entity::isAlive).isEmpty()) {
            healed = true;
            System.out.println("MCGUIDE VILLAGE patient recovered after " + (time - treated) + " ticks");
            require(time - treated >= 3600 && time - treated <= 6002, "Unexpected cure length");
        }
    }

    private final class Hall {
        final String name;
        final BlockPos base;
        final String[] blocks;
        final List<TradeOffer> stock = new ArrayList<>();
        final List<VillagerEntity> people = new ArrayList<>();
        int index, phase, since;
        boolean rerolled;
        Hall(String name, int y, String... blocks) {
            this.name = name;
            this.base = new BlockPos(0, y, 0);
            this.blocks = blocks;
            fixture.place(world, name, base, 0, c -> switch (c.tile()) {
                case LECTERN, FLETCHING, STONECUTTER, COMPOSTER, JOB -> false;
                default -> true;
            });
        }

        void advance() {
            if (index == blocks.length) return;
            var seat = base.up().east(2 * index);
            var counter = seat.south();
            if (phase == 0) {
                people.add(spawn(seat));
                phase++;
                since = time;
                return;
            }
            var person = people.get(index);
            var profession = person.getVillagerData().getProfession();
            var memory = person.getBrain().getOptionalMemory(MemoryModuleType.JOB_SITE);
            if (phase == 1 && time - since >= 10) {
                var state = Registries.BLOCK.get(Identifier.ofVanilla(blocks[index])).getDefaultState();
                world.setBlockState(counter, state);
                phase++;
            } else if (phase == 2 && profession != VillagerProfession.NONE && memory.isPresent()) {
                var id = Registries.VILLAGER_PROFESSION.getId(profession).getPath();
                require(id.equals(TradeGuide.byBlock(blocks[index]).id()) && memory.get().pos().equals(counter),
                        "Claim " + name + " " + id + " " + memory);
                var offer = person.getOffers().getFirst();
                if (name.equals("librarian") && !rerolled) {
                    world.removeBlock(counter, false);
                    phase++;
                    return;
                }
                // Simulate a sold-out offer. Only a genuine workstation visit can clear it.
                offer.disable();
                stock.add(offer);
                System.out.println("MCGUIDE VILLAGE assigned " + id + " tick=" + time);
                index++;
                phase = 0;
            } else if (phase == 3 && profession == VillagerProfession.NONE && memory.isEmpty()) {
                rerolled = true;
                phase = 1;
                since = time;
            }
        }

        boolean complete() {
            if (index != blocks.length || stock.stream().anyMatch(TradeOffer::isDisabled)) return false;
            for (int i = 0; i < index; i++) {
                var person = people.get(i);
                if (!person.isAlive() || !person.getOffers().contains(stock.get(i))) return false;
                var memory = person.getBrain().getOptionalMemory(MemoryModuleType.JOB_SITE);
                if (memory.isEmpty() || !memory.get().pos().equals(base.up().east(i * 2).south())) return false;
            }
            return true;
        }

        @Override public String toString() {
            return name + "=" + index + "/" + blocks.length + " phase=" + phase + " sold="
                    + stock.stream().filter(TradeOffer::isDisabled).count();
        }
    }
}
