package io.github.smallling.mcguide.projects;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.inventory;
import static io.github.smallling.mcguide.projects.Tile.*;

/** Follow the relative standing and clicking instructions with real block items, in all four rotations. */
public final class PlanFacing implements Consumer<MinecraftClient> {
    private static final BlockPos AT = new BlockPos(0, 80, 0);
    private final List<Sample> samples = new ArrayList<>();
    private record Sample(BuildPlan.Cell cell, Item item, boolean lookTowardsFace) {}
    private PlanSupports supports;
    private int round, elapsed, timeout;
    private BlockPos feet;
    private Vec3d click;
    private String phase = "prepare";

    public PlanFacing() {
        add("doors", DOOR_RIGHT, Items.IRON_DOOR, true);
        add("doors", DOOR_LEFT, Items.IRON_DOOR, true);
        add("panic", SHUTTER, Items.IRON_TRAPDOOR, false);
        add("social", BED, Items.RED_BED, true);
        add("repeater", REPEATER, Items.REPEATER, true);
        add("sorter", COMPARE, Items.COMPARATOR, true);
        add("cane", OBSERVER, Items.OBSERVER, true);
        add("cane", PISTON, Items.PISTON, false);
        add("piston", STICKY, Items.STICKY_PISTON, false);
        add("natural", DISPENSER, Items.DISPENSER, false);
        add("dropper", DROPPER, Items.DROPPER, false);
        add("crafter", CRAFTER, Items.CRAFTER, false);
    }

    private void add(String project, Tile tile, Item item, boolean towards) {
        var p = Project.load().stream().filter(x -> x.id().equals(project)).findFirst().orElseThrow();
        var c = BuildPlan.create(p, false).steps().stream().filter(x -> x.tile() == tile).findFirst().orElseThrow();
        samples.add(new Sample(c, item, towards));
    }

    private void advance(String stage) { phase = stage; elapsed = 0; }

    @Override public void accept(MinecraftClient mc) {
        if (round >= samples.size() * 4) {
            if (supports == null) supports = new PlanSupports();
            if (supports.tick(mc)) {
                System.out.println("MCGUIDE FACING PASS checks=" + round);
                mc.scheduleStop();
            }
            return;
        }
        var test = samples.get(round / 4);
        int turn = round % 4;
        var p = mc.player;
        if (++timeout > 400) throw new AssertionError("No " + phase + " for " + test.cell().tile() + " / " + turn);
        ++elapsed;
        switch (phase) {
            case "prepare" -> {
                var face = test.cell().direction(turn);
                var approach = Direction.valueOf(face.name());
                if (test.lookTowardsFace()) approach = approach.getOpposite();
                feet = AT.offset(approach, 3);
                click = Vec3d.ofBottomCenter(AT);
                if (test.cell().tile() == DOOR_RIGHT || test.cell().tile() == DOOR_LEFT) {
                    var hinge = test.cell().tile() == DOOR_RIGHT ? face.turn(1) : face.turn(-1);
                    click = click.add(hinge.offset.x() * .32, 0, hinge.offset.z() * .32);
                }
                var server = mc.getServer();
                var stand = feet;
                server.execute(() -> {
                    var w = server.getOverworld();
                    for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                        w.setBlockState(AT.add(dx, -1, dz), Blocks.STONE.getDefaultState());
                        for (int dy = 0; dy <= 1; dy++)
                            w.setBlockState(AT.add(dx, dy, dz), Blocks.AIR.getDefaultState());
                    }
                    server.getPlayerManager().getPlayerList().getFirst().teleport(w,
                            stand.getX() + .5, stand.getY(), stand.getZ() + .5, 0, 20);
                });
                inventory(mc, new ItemStack(test.item()));
                p.getInventory().selectedSlot = 0;
                advance("arrive");
            }
            case "arrive" -> {
                if (p.squaredDistanceTo(Vec3d.ofBottomCenter(feet)) < .02 && mc.world.getBlockState(AT).isAir()
                        && p.getMainHandStack().isOf(test.item())) advance("aim");
            }
            case "aim" -> {
                var delta = click.subtract(p.getEyePos());
                p.setYaw((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
                p.setPitch((float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalLength())));
                if (elapsed < 10) return;
                if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                        || hit.getSide() != Direction.UP || !hit.getBlockPos().equals(AT.down()))
                    throw new AssertionError("Could not see support for " + test.cell().tile() + " " + mc.crosshairTarget);
                if (!mc.interactionManager.interactBlock(p, Hand.MAIN_HAND, hit).isAccepted())
                    throw new AssertionError("Placement refused for " + test.cell().tile());
                advance("read");
            }
            case "read" -> {
                if (elapsed < 10 || !p.getMainHandStack().isEmpty() || mc.world.getBlockState(AT).isAir()) return;
                var state = mc.world.getBlockState(AT);
                var result = BuildProbe.compare(mc.world, AT, state, test.cell(), turn);
                if (result.state() != BuildProbe.State.FIT)
                    throw new AssertionError("Actual " + state + " " + result + " on " + test.cell().title(turn)
                            + " " + test.cell().how(turn) + " " + test.cell().placement(turn));
                System.out.println("MCGUIDE FACING OK " + test.cell().tile() + " rotation=" + turn + " " + state);
                timeout = 0;
                advance("prepare");
                round++;
            }
        }
    }
}
