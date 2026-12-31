package io.github.smallling.mcguide.projects;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeverBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Disposable Nether rigs. Set the initial pose and input only, then let vanilla run all physics and redstone. */
public final class PlanTransit implements Consumer<MinecraftClient> {
    private final PlanFixture fixture = new PlanFixture();
    private final List<Rig> rigs = new ArrayList<>();
    private volatile MinecraftServer server;
    private volatile boolean done;
    private Throwable failure;
    private boolean reported;
    private ServerWorld world;
    private int tick, running;
    private final BlockPos gate = new BlockPos(0, 78, 0);
    private int phase, entered;

    public PlanTransit() { ServerTickEvents.END_SERVER_TICK.register(this::simulate); }

    @Override public void accept(MinecraftClient mc) {
        if (server == null) server = mc.getServer();
        if (!done || reported) return;
        reported = true;
        if (failure != null) throw new AssertionError("Transit at " + tick, failure);
        System.out.println("MCGUIDE TRANSIT PASS orientations=4 stations=8 switchExits=8 iceRuns=12 portalTrips=2");
        mc.scheduleStop();
    }

    private static void require(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    private void simulate(MinecraftServer current) {
        if (current != server || done) return;
        try {
            var player = server.getPlayerManager().getPlayerList().getFirst();
            if (++tick == 1) {
                world = current.getWorld(World.NETHER);
                for (int x = -2; x <= 1; x++) for (int z = -2; z <= 1; z++) world.setChunkForced(x, z, true);
                // The test rigs are above the roof solely for deterministic terrain clearance.
                world.setBlockState(new BlockPos(0, 139, 0), Blocks.STONE.getDefaultState());
                player.teleport(world, .5, 140, .5, 0, 0);
            }
            if (tick == 25) {
                for (int i = 0; i < 4; i++) rigs.add(new Rig(i));
                light(world);
                light(current.getOverworld());
            }
            if (tick >= 30 && phase == 0) {
                if (running == 0) for (int x = -2; x <= 1; x++) for (int z = -2; z <= 1; z++) {
                    if (!world.shouldTickEntity(new BlockPos(x * 16, 153, z * 16))) {
                        require(tick < 600, "No Nether entity ticks in " + x + " " + z);
                        return;
                    }
                }
                for (var rig : rigs) rig.step(running);
                running++;
                if (rigs.stream().allMatch(Rig::complete)) {
                    phase++;
                    entered = tick;
                    player.teleport(world, .5, 79, .5, 0, 0);
                }
            }
            if (phase == 1 && player.getWorld() == current.getOverworld()) {
                require(gate.isWithinDistance(player.getBlockPos(), 4), "Wrong surface exit " + player.getBlockPos());
                player.teleport(current.getOverworld(), .5, 79, -1.5, 0, 0);
                entered = tick;
                phase++;
                System.out.println("MCGUIDE TRANSIT arrived in Overworld");
            } else if (phase == 2 && tick > entered + 320) {
                player.teleport(current.getOverworld(), .5, 79, .5, 0, 0);
                phase++;
            } else if (phase == 3 && player.getWorld() == world) {
                require(gate.isWithinDistance(player.getBlockPos(), 4), "Wrong Nether exit " + player.getBlockPos());
                done = true;
            }
            require(tick < 2100, "No portal return " + phase + " at " + player.getBlockPos() + " entered=" + entered);
        } catch (RuntimeException | AssertionError problem) {
            failure = problem;
            problem.printStackTrace();
            done = true;
        }
    }

    private void light(ServerWorld dimension) {
        for (var p : BlockPos.iterate(gate.add(-4, 0, -4), gate.add(5, 6, 4)))
            dimension.setBlockState(p, Blocks.AIR.getDefaultState());
        fixture.build(dimension, "portal_hub", gate);
        dimension.setBlockState(gate.up(), Blocks.FIRE.getDefaultState());
        for (int x = 0; x <= 1; x++) for (int y = 1; y <= 3; y++)
            require(dimension.getBlockState(gate.add(x, y, 0)).isOf(Blocks.NETHER_PORTAL), "Unlit portal " + dimension);
    }

    private final class Rig {
        private final int turn;
        private final int level;
        private MinecartEntity shuttle, branch;
        private BoatEntity boat;
        private boolean stopped, restarted, returned;
        private int firstExit, branches, ice;
        private int crossed, arrival, dispatch;
        private double peak;

        Rig(int turn) {
            this.turn = turn;
            level = 152 + turn * 18;
            fixture.place(world, "rail_station", at(0, 0, -16), turn, c -> true);
            fixture.place(world, "rail_line", at(0, 0, -8), turn, c -> true);
            fixture.place(world, "rail_station", at(0, 0, 15), (turn + 2) % 4, c -> true);
            fixture.place(world, "rail_switch", at(13, 0, 0), turn, c -> true);
            fixture.place(world, "ice_line", at(-12, 0, -14), turn, c -> true);
            fixture.place(world, "ice_junction", at(-12, 0, 7), turn, c -> true);
        }

        BlockPos at(int x, int y, int z) {
            return SiteReader.block(new Blueprint.Pos(x, y + level, z).turn(turn));
        }

        Vec3d point(int x, int z) { return Vec3d.ofBottomCenter(at(x, 1, z)).add(0, .065, 0); }

        double along(Entity actor, int dx, int dz) {
            return actor.getPos().subtract(point(0, 0)).dotProduct(point(dx, dz).subtract(point(0, 0)));
        }

        MinecartEntity cart(int x, int z) {
            var p = point(x, z);
            var cart = new MinecartEntity(world, p.x, p.y, p.z);
            require(world.spawnEntity(cart), "Cart did not spawn");
            return cart;
        }

        void boat(int x, int z, int dx, int dz) {
            var p = point(x, z);
            boat = new BoatEntity(world, p.x, p.y, p.z);
            require(world.spawnEntity(boat), "Boat did not spawn");
            boat.setVelocity(point(dx, dz).subtract(point(0, 0)).multiply(.65));
        }

        boolean on(int z) { return world.getBlockState(at(0, 1, z)).get(Properties.POWERED); }

        void step(int age) {
            if (age == 0) {
                require(!on(-16) && !on(15) && on(-10) && on(-5) && on(3) && on(9), "Power at " + turn);
                shuttle = cart(0, -16);
                PlanFixture.switchAt(world, at(-1, 1, -17), true);
                boat(-12, -13, 0, 1);
            }
            if (age == 20) PlanFixture.switchAt(world, at(-1, 1, -17), false);
            if (age == 0 || age == 45) {
                if (age == 45) {
                    var lever = at(13, 1, 1);
                    var state = world.getBlockState(lever);
                    ((LeverBlock) state.getBlock()).togglePower(state, world, lever, null);
                }
                branch = cart(13, -5);
                branch.setVelocity(point(0, 1).subtract(point(0, 0)).multiply(.3));
            }
            if (branch != null) {
                double side = along(branch, 1, 0) - 13;
                if (Math.abs(side) > 3.25) {
                    int exit = side > 0 ? 1 : -1;
                    require(branches == 0 || exit != firstExit, "Stuck switch at " + turn + " exit " + exit);
                    if (branches++ == 0) firstExit = exit;
                    branch.discard();
                    branch = null;
                }
                require(age % 45 < 44 || branch == null, "No exit at " + turn + " side " + side + " position " +
                        (branch == null ? "" : branch.getPos() + " age=" + branch.age));
            }
            if (boat != null) {
                double moved = ice == 0 ? along(boat, 0, 1) - 7 : (along(boat, 1, 0) + 12) * (ice == 1 ? -1 : 1);
                if (moved >= (ice == 0 ? -.5 : 4)) {
                    boat.discard();
                    boat = null;
                    if (++ice < 3) boat(-12, 7, ice == 1 ? -1 : 1, 0);
                }
                require(age < 160 || ice == 3, "Boat blocked " + turn + " leg " + ice + " moved " + moved);
            }
            double position = along(shuttle, 0, 1);
            peak = Math.max(position, peak);
            if (crossed == 0 && on(11)) crossed = age;
            if (!stopped && position >= 14.5 && !on(15) && shuttle.getVelocity().horizontalLength() < .005) {
                arrival = age;
                stopped = true;
            }
            if (stopped && !restarted && on(15) && position < 14.5) {
                restarted = true;
                dispatch = age;
            }
            if (restarted && !returned && position < -15.5 && shuttle.getVelocity().horizontalLength() < .005) {
                returned = true;
                System.out.println("MCGUIDE TRANSIT turn=" + turn + " firstExit=" + firstExit + " detected=" + crossed
                        + " stop=" + arrival + " auto=" + dispatch + " home=" + age);
                require(crossed > 0 && arrival > crossed && dispatch >= crossed + 40, "Delay " + turn);
            }
            require(age < 480 || complete(), "Shuttle " + turn + " pos=" + position + " peak=" + peak
                    + " detector=" + crossed + " stop=" + arrival + " auto=" + dispatch + " home=" + returned);
        }

        boolean complete() { return returned && branches == 2 && ice == 3; }
    }
}
