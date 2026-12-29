package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.*;

/**
 * A real client places the seven parts in the displayed order, then opens all three chests.
 * The test rig supplies stock and moves one external work platform. No machine block is injected.
 */
public final class PlanAssembly implements Consumer<MinecraftClient> {
    private static final BlockPos BASE = new BlockPos(0, 80, 0);
    private static final int[] HOTBAR = {0, 1, 2, 1, 0, 1, 0};
    private final BuildPlan plan = BuildPlan.create(Project.load().stream().filter(Project::smelter).findFirst().orElseThrow(), false);
    private int index, time, stock;
    private BlockPos foot, hitBlock;
    private Direction side;
    private Vec3d aim;
    private String phase = "supplies";

    private void next(String value) {
        phase = value;
        time = 0;
    }

    private void position(MinecraftClient mc) {
        var cell = plan.at(index);
        var at = BASE.add(SiteReader.block(cell.at()));
        boolean fuel = cell.tile() == Tile.HOPPER && cell.facing() == Blueprint.Face.WEST;
        boolean trial = cell.tile() == Tile.CHECK;
        var previous = foot;
        foot = fuel ? at.east(2) : at.south(2);
        hitBlock = trial ? at : fuel ? at.west() : at.down();
        side = trial ? Direction.SOUTH : fuel ? Direction.EAST : Direction.UP;
        var center = Vec3d.ofCenter(hitBlock);
        boolean rim = index == 2 || index == 4 || index == 6;
        // Start near the far edge. Recomputing a crouched player's aim after opening B
        // can make the crosshair miss the support entirely.
        double offset = index == 0 ? -.31 : rim ? .44 : 0;
        aim = trial ? center : fuel ? center.add(.5, 0, 0) : center.add(0, .5, offset);
        var server = mc.getServer();
        var stand = foot;
        server.execute(() -> {
            var w = server.getOverworld();
            if (previous != null && !previous.equals(stand)) w.setBlockState(previous.down(), Blocks.AIR.getDefaultState());
            if (index == 0) w.setBlockState(BASE.down(), Blocks.STONE.getDefaultState());
            w.setBlockState(stand.down(), Blocks.GLASS.getDefaultState());
            var player = server.getPlayerManager().getPlayerList().getFirst();
            player.teleport(w, stand.getX() + .5, stand.getY(), stand.getZ() + .5, 180, 30);
        });
        next("position");
    }

    private void turn(MinecraftClient mc) {
        var delta = aim.subtract(mc.player.getEyePos());
        mc.player.setYaw((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        mc.player.setPitch((float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalLength())));
    }

    private BlockHitResult target(MinecraftClient mc) {
        if (mc.crosshairTarget instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK
                && h.getBlockPos().equals(hitBlock) && h.getSide() == side) return h;
        throw new AssertionError("Expected " + hitBlock + " face " + side + " got " + mc.crosshairTarget + " on " + index);
    }

    private void expect() {
        var hint = GuideClient.currentHint();
        if (hint == null || !hint.id().equals("work.smelter.block." + index))
            throw new AssertionError("Expected assembly step " + index + " got " + hint);
    }

    private void interact(MinecraftClient mc) {
        if (!mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, target(mc)).isAccepted())
            throw new AssertionError("Rejected interaction " + index);
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    @Override public void accept(MinecraftClient mc) {
        var player = mc.player;
        var bag = player.getInventory();
        if (++time > 700) throw new AssertionError("Assembly timed out during " + phase + " on " + index);
        switch (phase) {
            case "supplies" -> {
                inventory(mc, new ItemStack(Items.CHEST, 3), new ItemStack(Items.HOPPER, 3),
                        new ItemStack(Items.FURNACE), new ItemStack(Items.COAL), new ItemStack(Items.RAW_IRON));
                position(mc);
            }
            case "position" -> {
                if (player.squaredDistanceTo(Vec3d.ofBottomCenter(foot)) > .01 ||
                        !mc.world.getBlockState(foot.down()).isOf(Blocks.GLASS)) return;
                if (index == 0 && (bag.count(Items.CHEST) != 3 || !mc.world.getBlockState(BASE.down()).isOf(Blocks.STONE))) return;
                bag.selectedSlot = index < 7 ? HOTBAR[index] : 8;
                mc.options.sneakKey.setPressed(index < 7);
                next("aim");
            }
            case "aim" -> {
                turn(mc);
                if (time < 18 || player.isSneaking() != (index < 7)) return;
                target(mc);
                if (index == 0) {
                    System.out.println("MCGUIDE ASSEMBLY aim before opening " + mc.crosshairTarget.getPos()
                            + " eyes=" + player.getEyePos());
                    KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_B, 0));
                    next("anchor");
                } else next("use");
            }
            case "anchor" -> {
                if (time != 10) return;
                click(mc, "红石入门");
                click(mc, "单炉自动熔炉");
                click(mc, "逐格建造");
                var hit = mc.crosshairTarget;
                System.out.println("MCGUIDE ASSEMBLY anchor before click " + hit + " type=" + (hit == null ? "none" : hit.getType())
                        + " at=" + (hit == null ? "none" : hit.getPos()) + " eyes=" + player.getEyePos());
                click(mc, "标记并追踪");
                if (mc.currentScreen != null) {
                    capture(mc, "assembly-anchor-error");
                    throw new AssertionError("Still in " + mc.currentScreen.getTitle().getString() + " after anchor. "
                            + player.isSneaking() + " " + hit);
                }
                mc.options.sneakKey.setPressed(true);
                next("use");
            }
            case "use" -> {
                if (mc.isPaused()) { time = 0; return; }
                turn(mc);
                if (time < 20) return;
                expect();
                if (index < 7) {
                    if (!player.isSneaking()) throw new AssertionError("Not crouching on " + index);
                    stock = player.getMainHandStack().getCount();
                    if (stock < 1) throw new AssertionError("No building material on " + index);
                    interact(mc);
                    next("placed");
                } else {
                    interact(mc);
                    next("chest");
                }
            }
            case "placed" -> {
                if (time < 20 || !mc.world.getBlockState(hitBlock.offset(side)).isOf(
                        index == 2 ? Blocks.FURNACE : HOTBAR[index] == 0 ? Blocks.CHEST : Blocks.HOPPER)) return;
                if (player.getMainHandStack().getCount() != stock - 1)
                    throw new AssertionError("Placement did not consume exactly one " + index);
                System.out.println("MCGUIDE ASSEMBLY placed " + index + " " + plan.at(index).title(0));
                index++;
                expect();
                if (index == 7) {
                    if (bag.count(Items.CHEST) + bag.count(Items.HOPPER) + bag.count(Items.FURNACE) != 0)
                        throw new AssertionError("Unused components");
                    capture(mc, "assembly-01-placed");
                    mc.options.sneakKey.setPressed(false);
                }
                position(mc);
            }
            case "chest" -> {
                if (!(player.currentScreenHandler instanceof GenericContainerScreenHandler h) || time < 8) return;
                if (h.getRows() != 3) throw new AssertionError("Unexpected chest size");
                if (index == 9) {
                    if (h.getInventory().count(Items.IRON_INGOT) != 1) return;
                    System.out.println("MCGUIDE ASSEMBLY output=1 iron_ingot");
                    next("output");
                    return;
                }
                int slot = index == 7 ? 3 : 4;
                if (!bag.getStack(slot).isOf(index == 7 ? Items.COAL : Items.RAW_IRON)) return;
                mc.interactionManager.clickSlot(h.syncId, h.slots.size() - 9 + slot, 0, SlotActionType.QUICK_MOVE, player);
                next("transfer");
            }
            case "output", "transfer" -> {
                if (time < 14) return;
                if (index == 9) capture(mc, "assembly-02-output");
                else if (!bag.getStack(index == 7 ? 3 : 4).isEmpty()) throw new AssertionError("Chest transfer failed");
                player.closeHandledScreen();
                next("confirm");
            }
            case "confirm" -> {
                if (time != 14) return;
                expect();
                pressG();
                next("next");
            }
            case "next" -> {
                if (time != 10) return;
                if (index < 9) {
                    click(mc, "已确认，继续");
                    index++;
                    position(mc);
                } else {
                    capture(mc, "assembly-03-test");
                    click(mc, "结束逐格");
                    click(mc, "返回游戏");
                    next("exit");
                }
            }
            case "exit" -> {
                if (time != 20) return;
                var hint = GuideClient.currentHint();
                if (hint != null && hint.id().startsWith("work.")) throw new AssertionError("Still tracking");
                System.out.println("MCGUIDE ASSEMBLY PASS placed=7 checks=3");
                mc.scheduleStop();
            }
        }
    }
}
