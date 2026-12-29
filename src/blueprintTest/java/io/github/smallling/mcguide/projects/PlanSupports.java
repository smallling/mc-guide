package io.github.smallling.mcguide.projects;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.vehicle.HopperMinecartEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import static io.github.smallling.mcguide.client.SmokeClient.inventory;

/** Exercise the two side supports in the cane harvester in four headings.
 * Only the preceding steps, a work platform and item supplies are provided.
 * The client installs the cart, builds against a temporary block and mines it again. */
final class PlanSupports {
    private final PlanFixture fixture = new PlanFixture();
    private final BuildPlan plan = BuildPlan.create(Project.load().stream()
            .filter(p -> p.id().equals("cane")).findFirst().orElseThrow(), false);
    private int round, tick, elapsed;
    private BlockPos target, support, feet;
    private BuildPlan.Cell cell;
    private Direction towards;
    private Phase phase = Phase.START;

    private enum Phase { START, ARRIVE, CART, PROP, BUILD, MINE, VERIFY }

    private void next(Phase state) { elapsed = 0; phase = state; }

    private void prepare(MinecraftClient mc, boolean root, int turns) {
        var relative = root ? new Blueprint.Pos(2, 2, 0) : new Blueprint.Pos(3, 3, 0);
        cell = plan.steps().stream().filter(c -> c.at().equals(relative)).findFirst().orElseThrow();
        var before = plan.steps().subList(0, plan.steps().indexOf(cell));
        var side = Blueprint.Face.NORTH.turn(turns);
        if (!cell.how(turns).contains(side.text + "侧相邻格临时垫块，点它的" + side.turn(2).text + "面"))
            throw new AssertionError("Missing side support for " + cell.how(turns));
        towards = Direction.valueOf(side.name());
        var origin = new BlockPos(root ? -9 : 9, 80, 10 * turns - 15);
        target = origin.add(SiteReader.block(relative.turn(turns)));
        support = target.offset(towards);
        feet = target.offset(towards.getOpposite(), 2).up();
        var stand = feet;
        var server = mc.getServer();
        server.execute(() -> {
            var world = server.getOverworld();
            fixture.place(world, "cane", origin, turns, before::contains);
            world.setBlockState(stand.down(), Blocks.STONE.getDefaultState());
            server.getPlayerManager().getPlayerList().getFirst().teleport(world,
                    stand.getX() + .5, stand.getY(), stand.getZ() + .5, 0, 30);
        });
        inventory(mc, new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.COBBLESTONE),
                new ItemStack(root ? Items.DIRT : Items.GLASS), new ItemStack(Items.HOPPER_MINECART));
        next(Phase.ARRIVE);
    }

    private boolean aim(MinecraftClient mc, int slot, BlockPos pos, Direction face) {
        var p = mc.player;
        p.getInventory().selectedSlot = slot;
        var center = Vec3d.ofCenter(pos);
        // The ray to the rail centre just grazes the top of the near retaining block.
        var point = phase == Phase.CART ? Vec3d.ofBottomCenter(pos).add(0, .125, 0).offset(towards, .24)
                : center.offset(face, .5);
        var delta = point.subtract(p.getEyePos());
        p.setYaw((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        p.setPitch((float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalLength())));
        return elapsed >= 8 && mc.crosshairTarget instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos) && hit.getSide() == face;
    }

    private void place(MinecraftClient mc, Phase after) {
        if (!mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, (BlockHitResult) mc.crosshairTarget).isAccepted())
            throw new AssertionError("Refused action " + phase);
        next(after);
    }

    boolean tick(MinecraftClient mc) {
        boolean root = round < 4;
        int turns = round % 4;
        if (++tick > 500) throw new AssertionError("Support timeout " + round + " " + phase + " "
                + (mc.crosshairTarget instanceof BlockHitResult hit
                    ? hit.getType() + " " + hit.getBlockPos() + " " + hit.getSide() : mc.crosshairTarget)
                + " at " + target + " holding " + mc.player.getMainHandStack());
        elapsed++;
        switch (phase) {
            case START -> prepare(mc, root, turns);
            case ARRIVE -> {
                if (mc.player.squaredDistanceTo(Vec3d.ofBottomCenter(feet)) < .02
                        && mc.player.getInventory().getStack(1).isOf(Items.COBBLESTONE)
                        && mc.world.getBlockState(target.down()).isOf(root ? Blocks.RAIL : Blocks.WATER))
                    next(root ? Phase.CART : Phase.PROP);
            }
            case CART -> {
                if (aim(mc, 3, target.down(), Direction.UP)) place(mc, Phase.PROP);
            }
            case PROP -> {
                if (root && !mc.player.getInventory().getStack(3).isEmpty()) return false;
                if (aim(mc, 1, support.down(), Direction.UP)) place(mc, Phase.BUILD);
            }
            case BUILD -> {
                if (!mc.world.getBlockState(support).isOf(Blocks.COBBLESTONE)) return false;
                if (aim(mc, 2, support, towards.getOpposite())) place(mc, Phase.MINE);
            }
            case MINE -> {
                if (mc.world.getBlockState(target).isAir()) return false;
                if (mc.world.getBlockState(support).isAir()) {
                    mc.interactionManager.cancelBlockBreaking();
                    next(Phase.VERIFY);
                } else if (aim(mc, 0, support, Direction.UP)) {
                    mc.interactionManager.updateBlockBreakingProgress(support, Direction.UP);
                }
            }
            case VERIFY -> {
                if (elapsed < 25) return false;
                boolean safe = root ? mc.world.getBlockState(target.down()).isOf(Blocks.RAIL)
                        && !mc.world.getEntitiesByClass(HopperMinecartEntity.class, new Box(target.down()), e -> e.isAlive()).isEmpty()
                        : mc.world.getBlockState(target.down()).isOf(Blocks.WATER) && mc.world.getFluidState(target.down()).isStill();
                if (!safe || !mc.world.getBlockState(support).isAir()
                        || BuildProbe.compare(mc.world, target, mc.world.getBlockState(target), cell, turns).state() != BuildProbe.State.FIT)
                    throw new AssertionError("Temporary support damaged " + cell.how(turns) + " at " + target);
                System.out.println("MCGUIDE SUPPORT OK " + cell.tile() + " rotation=" + turns + " prop=" + towards);
                tick = 0;
                next(Phase.START);
                if (++round == 8) {
                    System.out.println("MCGUIDE SUPPORT PASS checks=" + round);
                    return true;
                }
            }
        }
        return false;
    }
}
