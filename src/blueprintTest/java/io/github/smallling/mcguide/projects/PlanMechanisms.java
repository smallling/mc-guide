package io.github.smallling.mcguide.projects;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.CropBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.vehicle.HopperMinecartEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameRules;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static net.minecraft.block.Blocks.*;
import static net.minecraft.state.property.Properties.*;

/** Physical tests, including all return paths. Only test inputs, time and switches are driven here. */
public final class PlanMechanisms implements Consumer<MinecraftClient> {
    private volatile MinecraftServer server;
    private volatile boolean finished;
    private boolean reported;
    private final List<String> errors = new ArrayList<>();
    private final PlanFixture fixture = new PlanFixture();
    private final List<Rig> layers = new ArrayList<>();
    private ServerWorld w;
    private int tick, checks;

    public PlanMechanisms() { ServerTickEvents.END_SERVER_TICK.register(this::run); }

    @Override public void accept(MinecraftClient mc) {
        if (server == null) server = mc.getServer();
        if (!finished || reported) return;
        reported = true;
        if (!errors.isEmpty()) throw new AssertionError("Plan trials " + errors);
        System.out.println("MCGUIDE PLAN MECHANISMS PASS checks=" + checks);
        mc.scheduleStop();
    }

    private void run(MinecraftServer current) {
        if (server != current || finished) return;
        try {
            if (++tick == 1) {
                w = current.getOverworld();
                w.setTimeOfDay(6000);
                w.setWeather(16000, 0, false, false);
                w.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false, current);
                w.setBlockState(new BlockPos(0, 140, 0), GLASS.getDefaultState());
                current.getPlayerManager().getPlayerList().getFirst().teleport(w, .5, 141, .5, 0, 35);
                for (int i = 0; i < 4; i++) layers.add(new Rig(i));
            }
            if (tick == 85) w.setTimeOfDay(18000);
            if (tick == 180) w.setTimeOfDay(6000);
            for (var rig : layers) rig.trial();
            if (tick == 450) finished = true;
        } catch (RuntimeException | AssertionError failure) {
            errors.add(failure.toString());
            failure.printStackTrace();
            finished = true;
        }
    }

    private BlockState state(BlockPos p) { return w.getBlockState(p); }
    private Inventory inv(BlockPos p) { return (Inventory)w.getBlockEntity(p); }
    private void load(BlockPos p, int slot, Item item, int count) {
        inv(p).setStack(slot, new ItemStack(item, count));
        w.updateComparators(p, state(p).getBlock());
    }
    private void toggle(BlockPos p, boolean on) { PlanFixture.switchAt(w, p, on); }

    private final class Rig {
        final int turns;
        final Machine line, lamp, door, gate, clock, cane, field, drop, sort, alarm, craft, furnace;
        boolean left;
        int cycles, before, frozen;
        Rig(int turns) {
            this.turns = turns;
            line = new Machine("repeater", -20, -17);
            lamp = new Machine("lamp", 24, 2);
            door = new Machine("doors", 4, -15);
            gate = new Machine("piston", -20, -12);
            clock = new Machine("clock", -8, -10);
            cane = new Machine("cane", 10, -14);
            field = new Machine("wheat", 9, -6);
            drop = new Machine("dropper", -16, 0);
            sort = new Machine("sorter", -9, 1);
            alarm = new Machine("alarm", 5, 3);
            craft = new Machine("crafter", 13, 2);
            furnace = new Machine("smelter", 4, 12);
        }
        private final class Machine {
            final String id;
            final BlockPos zero;
            Machine(String id, int x, int z) {
                this.id = id;
                zero = SiteReader.block(new Pos(x, 72 + turns * 14, z).turn(turns));
            }
            BlockPos p(int x, int y, int z) { return zero.add(SiteReader.block(new Pos(x, y, z).turn(turns))); }
            void build() { place(c -> true); }
            void place(Predicate<BuildPlan.Cell> include) { fixture.place(w, id, zero, turns, include); }
            BlockState read(int x, int y, int z) { return state(p(x, y, z)); }
            int count(int x, int y, int z, Item item) { return inv(p(x, y, z)).count(item); }
            void set(int x, int y, int z, int slot, Item item, int amount) { load(p(x, y, z), slot, item, amount); }
            void power(int x, int y, int z, boolean value) { toggle(p(x, y, z), value); }
        }

        void check(boolean condition, String detail) {
            checks++;
            var message = "rotation=" + turns + " tick=" + tick + " " + detail;
            if (!condition) errors.add(message);
            System.out.println("MCGUIDE PLAN " + (condition ? "OK " : "FAIL ") + message);
        }

        void trial() {
            if (tick == 5 + turns * 5) build();
            if (tick >= 30) {
                boolean next = clock.read(2, 2, 0).isOf(REDSTONE_BLOCK);
                if (left != next) cycles++;
                left = next;
            }
            switch (tick) {
                case 38 -> {
                    check(!lamp.read(0, 0, 0).get(LIT), "daylight off");
                    check(!line.read(19, 1, 0).get(LIT), "long line initially off");
                    check(!alarm.read(3, 1, 0).get(LIT), "empty store");
                    check(panels(true), "gate open");
                    gate.power(3, 3, 2, false);
                    line.power(0, 1, 0, false);
                    door.power(0, 1, -3, true);
                    drop.set(0, 1, 0, 0, Items.COBBLESTONE, 3);
                    clock.set(2, 1, 0, 0, Items.COBBLESTONE, 4);
                    sort.set(0, 2, 0, 0, Items.IRON_INGOT, 41);
                    for (int i = 1; i < 5; i++) sort.set(0, 2, 0, i, Items.STICK, 1);
                    for (int i = 0; i < 13; i++) alarm.set(0, 1, 0, i, Items.COBBLESTONE, 64);
                    for (int i = 0; i < 9; i++) craft.set(1, 1, 0, i, Items.IRON_INGOT, 1);
                    craft.power(1, 1, -1, true);
                    field.set(0, 2, 0, 0, Items.WATER_BUCKET, 1);
                    field.power(0, 2, -1, true);
                    w.setBlockState(cane.p(2, 4, 0), SUGAR_CANE.getDefaultState());
                    w.setBlockState(cane.p(2, 5, 0), SUGAR_CANE.getDefaultState());
                    furnace.set(1, 3, 0, 0, Items.COAL, 1);
                    furnace.set(0, 4, 0, 0, Items.RAW_IRON, 1);
                }
                case 51 -> {
                    check(panels(false), "gate closed");
                    check(doors(true), "both doors entrance");
                    check(!alarm.read(3, 1, 0).get(LIT), "half store");
                    check(sort.count(0, 2, 0, Items.IRON_INGOT) == 41, "filter at rest");
                    gate.power(3, 3, 2, true);
                    door.power(0, 1, -3, false);
                    craft.power(1, 1, -1, false);
                    field.power(0, 2, -1, false);
                    line.place(c -> c.section().title().equals("插入中继器"));
                    line.power(0, 1, 0, true);
                    for (int i = 13; i < 27; i++) alarm.set(0, 1, 0, i, Items.COBBLESTONE, 64);
                }
                case 70 -> {
                    check(panels(true), "gate reopened");
                    check(doors(false), "doors close");
                    check(alarm.read(3, 1, 0).get(LIT), "full store");
                    check(line.read(19, 1, 0).get(LIT), "amplified line");
                    check(craft.count(2, 1, 0, Items.IRON_BLOCK) == 1, "manual iron block");
                    check(cane.read(2, 3, 0).isOf(SUGAR_CANE) && cane.read(2, 4, 0).isAir(), "harvest keeps root");
                    door.power(1, 1, 3, true);
                    alarm.set(0, 1, 0, 26, Items.COBBLESTONE, 63);
                    craft.place(c -> (c.at().z() > 0 || c.at().x() <= 0 || c.at().y() > 1) && c.at().y() > 0);
                    craft.set(1, 3, 0, 0, Items.IRON_INGOT, 8);
                    sort.set(0, 3, 0, 0, Items.IRON_INGOT, 1);
                    sort.set(0, 3, 0, 1, Items.COBBLESTONE, 1);
                }
                case 82 -> {
                    check(doors(true), "both doors exit");
                    check(!alarm.read(3, 1, 0).get(LIT), "one item removed");
                    door.power(1, 1, 3, false);
                }
                case 120 -> {
                    check(lamp.read(0, 0, 0).get(LIT), "midnight on");
                    check(drop.count(1, 1, 0, Items.COBBLESTONE) == 3, "auto drop three");
                    check(!drop.read(0, 1, 1).get(POWERED) && !drop.read(-1, 1, 0).get(POWERED), "empty auto stop");
                    check(!field.read(5, 2, 0).isOf(WHEAT) && field.read(5, 2, 0).isOf(WATER), "flush reaches crop");
                    field.power(0, 2, -1, true);
                    check(sort.count(0, 0, 1, Items.IRON_INGOT) == 1, "iron sorted");
                    check(sort.count(0, 3, 1, Items.COBBLESTONE) == 1, "bypass");
                    check(sort.count(0, 2, 0, Items.IRON_INGOT) == 41, "filter reset");
                }
                case 135 -> field.power(0, 2, -1, false);
                case 160 -> {
                    check(cycles >= 2, "hopper clock cycling " + cycles);
                    clock.power(2, 1, -1, true);
                    clock.power(3, 1, -1, true);
                    check(craft.count(1, 1, 0, Items.IRON_INGOT) == 8 && craft.count(2, 1, 0, Items.IRON_BLOCK) == 1,
                            "eight ingots must not trigger");
                    craft.set(1, 3, 0, 0, Items.IRON_INGOT, 1);
                }
                case 183 -> {
                    before = cycles;
                    frozen = clock.count(2, 1, 0, Items.COBBLESTONE);
                }
                case 240 -> {
                    check(field.read(5, 2, 0).isAir() && field.count(0, 2, 0, Items.WATER_BUCKET) == 1, "water retracted");
                    check(craft.count(2, 1, 0, Items.IRON_BLOCK) == 2 && craft.count(1, 1, 0, Items.IRON_INGOT) == 0,
                            "automatic iron block");
                    check(cycles == before && frozen == clock.count(2, 1, 0, Items.COBBLESTONE), "stopped clock");
                    clock.power(2, 1, -1, false);
                    clock.power(3, 1, -1, false);
                    craft.set(1, 3, 0, 0, Items.IRON_INGOT, 9);
                }
                case 430 -> {
                    check(cycles >= before + 2, "clock restarted");
                    check(furnace.count(0, 0, 0, Items.IRON_INGOT) == 1, "smelt and deliver");
                    check(cane.count(3, 0, 0, Items.SUGAR_CANE) > 0, "cane in chest");
                    check(field.count(7, 1, 0, Items.WHEAT) > 0, "wheat in chest");
                    check(craft.count(2, 1, 0, Items.IRON_BLOCK) == 3, "second automatic iron block");
                    check(!lamp.read(0, 0, 0).get(LIT), "noon reset");
                }
            }
        }

        boolean doors(boolean open) {
            for (int x = 0; x < 2; x++) for (int y = 1; y <= 2; y++)
                if (door.read(x, y, 0).get(OPEN) != open) return false;
            return true;
        }

        boolean panels(boolean opened) {
            for (int y = 3; y <= 4; y++) for (int x = 2; x <= 5; x++) {
                boolean panel = opened ? x == 2 || x == 5 : x == 3 || x == 4;
                if (gate.read(x, y, 0).isOf(STONE) != panel) return false;
            }
            return true;
        }

        void build() {
            line.place(c -> !c.section().title().equals("插入中继器"));
            line.power(0, 1, 0, true);
            lamp.build();
            door.build();
            gate.place(c -> c.at().y() < 3 || c.tile() == Tile.LEVER);
            gate.power(3, 3, 2, true);
            gate.place(c -> c.at().y() >= 3 && c.tile() != Tile.LEVER);
            clock.build();
            cane.place(c -> c.at().y() <= 1);
            var rail = cane.p(2, 1, 0);
            w.spawnEntity(new HopperMinecartEntity(w, rail.getX() + .5, rail.getY() + .0625, rail.getZ() + .5));
            cane.place(c -> c.at().y() > 1);
            field.build();
            for (int i = 2; i <= 5; i++)
                w.setBlockState(field.p(i, 2, 0), ((CropBlock)WHEAT).withAge(7));
            drop.build();
            sort.build();
            alarm.build();
            craft.place(c -> c.at().z() <= 0 && c.at().x() > 0 && c.at().y() == 1 || c.at().y() == 0);
            furnace.build();
        }
    }
}
