package io.github.smallling.mcguide.client;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.CropBlock;
import net.minecraft.block.entity.CrafterBlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.Orientation;
import net.minecraft.block.enums.WireConnection;
import net.minecraft.client.MinecraftClient;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.List;

import static net.minecraft.block.Blocks.*;
import net.minecraft.item.Items;
import static net.minecraft.state.property.Properties.*;
import static net.minecraft.util.math.Direction.NORTH;
import static net.minecraft.util.math.Direction.EAST;
import static net.minecraft.util.math.Direction.DOWN;
import static net.minecraft.util.math.Direction.SOUTH;
import static net.minecraft.util.math.Direction.WEST;

/** Vanilla mechanism checks on the integrated server. Invoked only from a fresh isolated smoke world. */
final class RedstoneExercise {
    private static final BlockPos BASE = new BlockPos(0, 80, 0);
    private static final BlockPos LAMP = BASE.add(-9, 0, -5), LINE = BASE.add(-12, 0, -12),
            DOOR = BASE.add(-10, 0, 2), GATE = BASE.add(-3, 0, 3), CLOCK = BASE.add(0, 0, -5),
            CANE = BASE.add(10, 0, 3), FIELD = BASE.add(-12, 0, 10), DROP = BASE.add(-1, 0, 10),
            CRAFT = BASE.add(5, 0, 10), ALARM = BASE.add(11, 0, 10), FILTER = BASE.add(7, 3, -6);
    private volatile MinecraftServer target;
    private volatile boolean finished;
    private boolean reported;
    private final List<String> errors = new ArrayList<>();
    private ServerWorld w;
    private int step, checks, cycles, frozen, after;
    private boolean atLeft;

    RedstoneExercise() { ServerTickEvents.END_SERVER_TICK.register(this::run); }

    void tick(MinecraftClient mc) {
        if (target == null) target = mc.getServer();
        if (!finished || reported) return;
        reported = true;
        if (!errors.isEmpty()) throw new AssertionError("Redstone " + errors);
        System.out.println("MCGUIDE MECHANISMS PASS " + checks);
        mc.scheduleStop();
    }

    private void run(MinecraftServer server) {
        if (target != server || finished) return;
        try {
            w = server.getOverworld();
            if (step >= 10) {
                boolean current = is(CLOCK.up(), REDSTONE_BLOCK);
                if (current != atLeft) cycles++;
                atLeft = current;
            }
            switch (++step) {
                case 1 -> build(server);
                case 35 -> testInitial();
                case 162 -> mix();
                case 195 -> energize(FILTER.up(2), false);
                case 70 -> testPowered();
                case 100 -> testOff();
                case 135 -> secondPulse();
                case 210 -> stopClock();
                case 270 -> restartClock();
                case 390 -> {
                    check(cycles >= after + 2, "clock restarted " + cycles);
                    finished = true;
                }
            }
        } catch (RuntimeException | AssertionError ex) {
            errors.add(ex.toString());
            ex.printStackTrace();
            finished = true;
        }
    }

    private void check(boolean value, String test) {
        ++checks;
        if (!value) errors.add(test);
        System.out.println("MCGUIDE MECHANISM " + (value ? "OK " : "FAIL ") + test);
    }

    private void put(BlockPos p, Block block) { put(p, block.getDefaultState()); }
    private void put(BlockPos p, BlockState state) { w.setBlockState(p, state); }
    private BlockState state(BlockPos pos) { return w.getBlockState(pos); }
    private boolean is(BlockPos pos, Block b) { return state(pos).isOf(b); }
    private Inventory inv(BlockPos p) { return (Inventory) w.getBlockEntity(p); }
    private void dust(BlockPos p) { put(p, REDSTONE_WIRE); }
    private void hopper(BlockPos p, Direction facing) {
        put(p, HOPPER.getDefaultState().with(net.minecraft.block.HopperBlock.FACING, facing));
    }
    private void compare(BlockPos p, Direction input) {
        put(p, COMPARATOR.getDefaultState().with(HORIZONTAL_FACING, input));
    }
    private void repeat(BlockPos p, Direction input) {
        put(p, REPEATER.getDefaultState().with(HORIZONTAL_FACING, input));
    }
    private void energize(BlockPos p, boolean powered) { put(p, powered ? REDSTONE_BLOCK : AIR); }

    private void build(MinecraftServer server) {
        w.setTimeOfDay(6000);
        w.setWeather(10000, 0, false, false);
        for (int x = -15; x <= 15; x++) for (int z = -14; z <= 14; z++)
            put(BASE.add(x, -1, z), STONE);
        put(BASE.up(8), GLASS);
        server.getPlayerManager().getPlayerList().getFirst().teleport(w, .5, 89, .5, 0, 76);
        put(LAMP, REDSTONE_LAMP);
        put(LAMP.up(), DAYLIGHT_DETECTOR.getDefaultState().with(INVERTED, true));
        for (int i = 0; i < 18; i++) dust(LINE.east(i));
        energize(LINE.west(), true);
        for (int x = 0; x < 2; x++) {
            var pos = DOOR.east(x);
            var door = IRON_DOOR.getDefaultState().with(HORIZONTAL_FACING, SOUTH);
            w.setBlockState(pos, door.with(DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER), Block.FORCE_STATE | Block.NOTIFY_LISTENERS);
            w.setBlockState(pos.up(), door.with(DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), Block.FORCE_STATE | Block.NOTIFY_LISTENERS);
            repeat(pos.north(), NORTH);
            dust(pos.north(2));
        }
        for (int i = 0; i < 2; i++) {
            var p = GATE.up(i);
            put(p, STICKY_PISTON.getDefaultState().with(FACING, EAST));
            put(p.east(), STONE);
            put(p.east(5), STICKY_PISTON.getDefaultState().with(FACING, WEST));
            put(p.east(4), STONE);
        }
        buildClock();
        buildCrops();
        buildInventoryTests();
        buildFilter();
        verifyLayers(false);
    }

    private void buildClock() {
        hopper(CLOCK, EAST);
        hopper(CLOCK.east(), WEST);
        compare(CLOCK.west(), EAST);
        compare(CLOCK.east(2), WEST);
        for (var p : List.of(CLOCK.west(2), CLOCK.east(3))) {
            put(p, STONE);
            // Isolated dust is placed as a cross by a player. The raw default state is a dot.
            put(p.up(), REDSTONE_WIRE.getDefaultState().with(NORTH_WIRE_CONNECTION, WireConnection.SIDE)
                    .with(SOUTH_WIRE_CONNECTION, WireConnection.SIDE).with(EAST_WIRE_CONNECTION, WireConnection.SIDE)
                    .with(WEST_WIRE_CONNECTION, WireConnection.SIDE));
        }
        put(CLOCK.west().up(), STICKY_PISTON.getDefaultState().with(FACING, EAST));
        put(CLOCK.east(2).up(), STICKY_PISTON.getDefaultState().with(FACING, WEST));
        put(CLOCK.east().up(), REDSTONE_BLOCK);
        inv(CLOCK).setStack(0, new ItemStack(Items.COBBLESTONE, 4));
        w.updateComparators(CLOCK, HOPPER);
    }

    private void buildCrops() {
        put(CANE.down(), DIRT);
        put(CANE.east().down(2), STONE);
        put(CANE.east().down(), WATER);
        put(CANE, SUGAR_CANE);
        put(CANE.up(), SUGAR_CANE);
        put(CANE.west(), STONE);
        put(CANE.west().up(), PISTON.getDefaultState().with(FACING, EAST));
        put(CANE.west().up(2), OBSERVER.getDefaultState().with(FACING, EAST));
        put(CANE.west(2).up(), STONE);
        dust(CANE.west(2).up(2));
        put(FIELD, DISPENSER.getDefaultState().with(FACING, EAST));
        inv(FIELD).setStack(0, new ItemStack(Items.WATER_BUCKET));
        for (int i = 1; i <= 5; i++) {
            var p = FIELD.east(i);
            put(p.north(), STONE);
            put(p.south(), STONE);
            put(p.down(), FARMLAND.getDefaultState().with(MOISTURE, 7));
            if (i > 1) put(p, ((CropBlock)WHEAT).withAge(7));
        }
        put(FIELD.east(6), STONE);
    }

    private void buildInventoryTests() {
        put(DROP, DROPPER.getDefaultState().with(FACING, EAST));
        put(DROP.east(), CHEST);
        inv(DROP).setStack(0, new ItemStack(Items.COBBLESTONE, 3));
        put(CRAFT, CRAFTER.getDefaultState().with(ORIENTATION, Orientation.EAST_UP));
        put(CRAFT.east(), CHEST);
        var crafter = (CrafterBlockEntity) inv(CRAFT);
        for (int i = 0; i < 8; i++) crafter.setStack(i, new ItemStack(Items.IRON_INGOT));
        crafter.setSlotEnabled(8, false);
        check(crafter.getComparatorOutput() == 9, "eight plus disabled reads nine");
        put(ALARM, CHEST);
        compare(ALARM.east(), WEST);
        compare(ALARM.east(2), WEST);
        // Send a strength-15 side reference into the second comparator.
        put(ALARM.east(2).north(2), REDSTONE_BLOCK);
        dust(ALARM.east(2).north());
        put(ALARM.east(3), REDSTONE_LAMP);
    }

    private void buildFilter() {
        hopper(FILTER, EAST);
        // Isolate the lock from the bottom extractor so one ingot reaches the chest without a second pulse.
        hopper(FILTER.down(), DOWN);
        hopper(FILTER.down(2), SOUTH);
        put(FILTER.down(2).south(), CHEST);
        for (int i = 1; i <= 4; i++) put(FILTER.east(i).down(), STONE);
        compare(FILTER.east(), WEST);
        for (int i = 2; i <= 4; i++) dust(FILTER.east(i));
        put(FILTER.east(4).south().down(), STONE);
        repeat(FILTER.east(4).south(), NORTH);
        for (int i = 0; i <= 4; i++) {
            put(FILTER.east(i).south(2).down(), STONE);
            dust(FILTER.east(i).south(2));
        }
        put(FILTER.south().down(), REDSTONE_WALL_TORCH.getDefaultState().with(HORIZONTAL_FACING, NORTH));
        inv(FILTER).setStack(0, new ItemStack(Items.IRON_INGOT, 41));
        for (int i = 1; i < 5; i++) inv(FILTER).setStack(i, new ItemStack(Items.STICK));
        w.updateComparators(FILTER, HOPPER);
        check(ScreenHandler.calculateComparatorOutput(inv(FILTER)) == 2, "filter 41+4 reads two");
    }

    private void testInitial() {
        check(!state(LAMP).get(LIT), "lamp off at noon");
        w.setTimeOfDay(18000);
        check(state(LINE.east(17)).get(POWER) == 0, "long dust unpowered");
        repeat(LINE.east(13), WEST);
        check(!state(ALARM.east(3)).get(LIT), "alarm empty off");
        fillChest(13);
        power(true, 0);
        put(CANE.up(2), SUGAR_CANE);
        check(inv(FILTER).count(Items.IRON_INGOT) == 41, "filter locked at rest");
        inv(FILTER).setStack(0, new ItemStack(Items.IRON_INGOT, 42));
        w.updateComparators(FILTER, HOPPER);
        check(ScreenHandler.calculateComparatorOutput(inv(FILTER)) == 3, "filter 42+4 reads three");
    }

    private void verifyLayers(boolean later) {
        try (var raw = RedstoneExercise.class.getResourceAsStream("/mcguide-qa/layouts.json")) {
            if (raw == null) throw new AssertionError("Missing test layouts");
            var root = com.google.gson.JsonParser.parseString(new String(raw.readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            var legend = root.getAsJsonObject("legend");
            int count = 0;
            for (var value : root.getAsJsonArray("examples")) {
                var lab = value.getAsJsonObject();
                String id = lab.get("id").getAsString();
                BlockPos origin = switch (id) {
                    case "lamp" -> LAMP;
                    case "repeater" -> LINE;
                    case "doors" -> DOOR;
                    case "piston" -> GATE;
                    case "clock" -> CLOCK;
                    case "cane" -> CANE;
                    case "wheat" -> FIELD;
                    case "dropper" -> DROP;
                    case "sorter" -> FILTER;
                    case "alarm" -> ALARM;
                    case "crafter" -> CRAFT;
                    default -> throw new AssertionError("No fixture for " + id);
                };
                for (var level : lab.getAsJsonArray("layers")) {
                    int y = level.getAsJsonObject().get("y").getAsInt();
                    int z = lab.get("z").getAsInt();
                    for (var row : level.getAsJsonObject().getAsJsonArray("rows")) {
                        int x = lab.get("x").getAsInt();
                        for (char code : row.getAsString().toCharArray()) {
                            var pos = origin.add(x++, y, z);
                            if (code == '.' || later != (id.equals("sorter") && y == 1 || code == 'E')) continue;
                            var symbol = legend.getAsJsonObject(String.valueOf(code));
                            String block = symbol.get("block").getAsString(), facing = symbol.get("facing").getAsString();
                            // Control and test positions are intentionally empty until triggered.
                            if (block.isEmpty()) continue;
                            BlockState actual = state(pos);
                            String actualName = net.minecraft.registry.Registries.BLOCK.getId(actual.getBlock()).getPath();
                            if (!actualName.equals(block)) errors.add(id + " expected " + block + " at " + pos + ", got " + actualName);
                            if (!facing.isBlank()) {
                                Direction face = actual.isOf(CRAFTER) ? actual.get(ORIENTATION).getFacing()
                                        : actual.isOf(HOPPER) ? actual.get(net.minecraft.block.HopperBlock.FACING)
                                        : actual.contains(HORIZONTAL_FACING) ? actual.get(HORIZONTAL_FACING) : actual.get(FACING);
                                if (!face.asString().equals(facing)) errors.add(id + " orientation " + pos + ": " + face);
                            }
                            count++;
                        }
                        z++;
                    }
                }
            }
            System.out.println("MCGUIDE LAYOUT verified " + count + " cells, later=" + later + ", errors=" + errors.size());
        } catch (java.io.IOException io) {
            throw new AssertionError(io);
        }
    }

    private void testPowered() {
        check(state(LAMP).get(LIT), "lamp on at midnight");
        check(state(LINE.east(14)).get(POWER) == 15 && state(LINE.east(17)).get(POWER) > 0, "repeater restores signal");
        check(doors(true), "double door control A");
        check(gate(true), "piston door closes");
        check(is(CANE, SUGAR_CANE) && is(CANE.up(), AIR) && is(CANE.up(2), AIR), "sugar cane root retained");
        check(is(FIELD.east(), WATER) && !is(FIELD.east(4), WHEAT), "water dispensed and crop cleared");
        check(inv(DROP.east()).count(Items.COBBLESTONE) == 1, "continuous dropper input sends just one");
        check(inv(CRAFT.east()).count(Items.IRON_BLOCK) == 0, "disabled slot prevents iron block");
        check(!state(ALARM.east(3)).get(LIT), "alarm half off");
        fillChest(27);
        check(inv(FILTER).count(Items.IRON_INGOT) == 41 && inv(FILTER.down(2).south()).count(Items.IRON_INGOT) == 1,
                "filter restored to 41, output one");
        power(false, 0);
        energize(LINE.west(), false);
    }

    private void testOff() {
        check(doors(false), "double door closes");
        check(gate(false), "sticky pistons retract all four panels");
        check(state(LINE.east(17)).get(POWER) == 0, "repeater resets");
        check(state(ALARM.east(3)).get(LIT), "alarm full on");
        inv(ALARM).removeStack(26, 1);
        w.updateComparators(ALARM, CHEST);
        var crafter = (CrafterBlockEntity)inv(CRAFT);
        crafter.setSlotEnabled(8, true);
        crafter.setStack(8, new ItemStack(Items.IRON_INGOT));
        power(true, 1);
    }

    private void secondPulse() {
        check(doors(true), "double door control B");
        check(gate(true), "pistons close again");
        check(is(FIELD.east(), AIR) && inv(FIELD).count(Items.WATER_BUCKET) == 1, "water collected back");
        check(inv(CRAFT.east()).count(Items.IRON_BLOCK) == 1, "nine live slots deliver iron block");
        check(inv(DROP.east()).count(Items.COBBLESTONE) == 2, "second pulse sends second item");
        check(!state(ALARM.east(3)).get(LIT), "alarm resets when one item removed");
        power(false, 1);
    }

    private void mix() {
        // Hold the feed briefly to let the filter draw, then open the bypass.
        hopper(FILTER.up(), SOUTH);
        put(FILTER.up().south(), CHEST);
        energize(FILTER.up(2), true);
        inv(FILTER.up()).setStack(0, new ItemStack(Items.POPPY));
        inv(FILTER.up()).setStack(1, new ItemStack(Items.IRON_INGOT));
        verifyLayers(true);
    }

    private void stopClock() {
        check(inv(FILTER.down(2).south()).count(Items.IRON_INGOT) == 2
                && inv(FILTER).count(Items.IRON_INGOT) == 41, "mixed batch iron retained and filter reset");
        check(inv(FILTER.up().south()).count(Items.POPPY) == 1
                && inv(FILTER.up().south()).count(Items.IRON_INGOT) == 0, "poppy bypass");
        check(cycles >= 3, "clock oscillates " + cycles);
        energize(CLOCK.north(), true);
        energize(CLOCK.east().north(), true);
        frozen = inv(CLOCK).count(Items.COBBLESTONE);
    }

    private void restartClock() {
        check(frozen == inv(CLOCK).count(Items.COBBLESTONE) &&
                !state(CLOCK).get(ENABLED) && !state(CLOCK.east()).get(ENABLED), "clock stops");
        after = cycles;
        energize(CLOCK.north(), false);
        energize(CLOCK.east().north(), false);
    }

    private void power(boolean value, int input) {
        energize(DOOR.north(3).east(input), value);
        for (int row = 0; row < 2; row++) {
            energize(GATE.up(row).west(), value);
            energize(GATE.up(row).east(6), value);
        }
        for (var p : List.of(FIELD, DROP, CRAFT)) energize(p.west(), value);
    }
    private boolean doors(boolean expected) {
        for (var door : List.of(DOOR, DOOR.east()))
            if (!is(door, IRON_DOOR) || state(door).get(OPEN) != expected) return false;
        return true;
    }
    private boolean gate(boolean closed) {
        for (int row = 0; row < 2; row++) for (int x = 1; x <= 4; x++) {
            boolean panel = closed ? x == 2 || x == 3 : x == 1 || x == 4;
            if (is(GATE.up(row).east(x), STONE) != panel) return false;
        }
        return true;
    }
    private void fillChest(int slots) {
        for (int i = 0; i < slots; i++) inv(ALARM).setStack(i, new ItemStack(Items.COBBLESTONE, 64));
        w.updateComparators(ALARM, CHEST);
    }
}
