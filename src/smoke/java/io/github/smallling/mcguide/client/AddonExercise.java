package io.github.smallling.mcguide.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.block.HopperBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.CrafterBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.lwjgl.glfw.GLFW;

import static io.github.smallling.mcguide.client.SmokeClient.*;

/** Black-box tests of installed jars. All fixture changes are confined to SmokeClient's new flat world. */
final class AddonExercise {
    private int tick, rotation;
    private BlockPos origin;
    private static final Direction[] FACES = {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST};
    private volatile int received;
    private boolean checking;
    private boolean traveling;

    void tick(MinecraftClient mc) {
        if (traveling) {
            if (!mc.world.getRegistryKey().equals(World.NETHER)) return;
            traveling = false;
        }
        if (checking) {
            if (received < 0) throw new AssertionError("Unexpected iron quantity");
            if (received != 1) {
                if (++tick > 740) throw new AssertionError("Smelting timeout " + FACES[rotation]);
                if (tick % 10 == 0) {
                    var server = mc.getServer();
                    server.execute(() -> received = chest(server.getOverworld(), origin).count(Items.IRON_INGOT));
                }
                return;
            }
            checking = false;
            received = 0;
            System.out.println("MCGUIDE TRIAL PASS " + FACES[rotation]);
            if (++rotation == 4) tick = 500;
            else {
                tick = 200;
                construct(mc, false);
            }
        }
        switch (++tick) {
            case 1 -> {
                expect("wood.log");
                key(GLFW.GLFW_KEY_B);
            }
            case 12 -> {
                capture(mc, "a01-projects");
                click(mc, "三村民恐慌型刷铁机");
                click(mc, "现场");
            }
            case 20 -> {
                capture(mc, "a02-panic");
                mc.currentScreen.close();
            }
            case 42 -> {
                expect("wood.log");
                pressG();
            }
            case 53 -> {
                click(mc, "选择目标");
                click(mc, "优先下矿");
                dismiss(mc);
                inventory(mc, new ItemStack(Items.IRON_INGOT, 3), new ItemStack(Items.STICK, 2),
                        new ItemStack(Items.CRAFTING_TABLE));
                origin = new BlockPos(mc.player.getBlockX(), 80, mc.player.getBlockZ());
                construct(mc, true);
            }
            case 92 -> {
                expect("table.place");
                key(GLFW.GLFW_KEY_B);
            }
            case 102 -> {
                click(mc, "红石入门");
                click(mc, "单炉自动熔炉");
            }
            case 112 -> {
                capture(mc, "a03-smelter");
                click(mc, "追踪工程");
            }
            case 134 -> {
                expect("work.smelter.anchor");
                if (!(mc.crosshairTarget instanceof BlockHitResult hit) || !hit.getBlockPos().equals(origin))
                    throw new AssertionError("Fixture aim " + mc.crosshairTarget + " expected " + origin);
                pressG();
            }
            case 144 -> {
                click(mc, "分层图纸");
                click(mc, "设置原点");
            }
            case 153 -> {
                capture(mc, "a04-orientation");
                click(mc, "备料");
            }
            case 161 -> {
                capture(mc, "a05-stock");
                click(mc, "返回游戏");
            }
            case 170 -> mc.player.setPitch(-15f);
            case 182 -> {
                expect("work.smelter.piece.fuel");
                if (!GuideClient.currentHint().action().contains("调整")) throw new AssertionError(GuideClient.currentHint());
                capture(mc, "a06-marker");
                inventory(mc, new ItemStack(Items.IRON_PICKAXE));
                occlude(mc, true);
            }
            case 203 -> {
                if (rotation != 0) break;
                var step = GuideClient.currentHint();
                if (step == null || !step.action().startsWith("换个角度"))
                    throw new AssertionError("Hidden block exposed: " + step);
                capture(mc, "a06-hidden");
                System.out.println("MCGUIDE OCCLUSION PASS");
                occlude(mc, false);
                correct(mc);
            }
            case 231 -> {
                if (rotation == 0) expect("work.smelter.aligned");
                pressG();
            }
            case 241 -> {
                click(mc, "分层图纸");
                if (rotation > 0) click(mc, "旋转 90°");
            }
            case 251 -> {
                capture(mc, "a07-plan-" + rotation);
                click(mc, "返回游戏");
            }
            case 279 -> {
                expect("work.smelter.aligned");
                trial(mc);
            }
            case 501 -> pressG();
            case 511 -> {
                click(mc, "排错");
                click(mc, "烧好没入箱");
            }
            case 521 -> {
                capture(mc, "a08-fault");
                click(mc, "追踪这项故障");
            }
            case 541 -> {
                expect("work.smelter.check");
                key(GLFW.GLFW_KEY_B);
            }
            case 551 -> click(mc, "暂停追踪");
            case 577 -> pressG();
            case 585 -> {
                var s = ((GuideScreen) mc.currentScreen).currentStep();
                if (!s.id().equals("done.MINING")) throw new AssertionError("Did not restore goal " + s);
                capture(mc, "a09-resumed");
                dismiss(mc);
            }
            case 605 -> key(GLFW.GLFW_KEY_B);
            case 616 -> {
                click(mc, "生产与仓储");
                click(mc, "漏斗分类仓库");
                click(mc, "读数与图纸");
                click(mc, "查看参考布局");
                click(mc, "升高一层");
                click(mc, "升高一层");
            }
            case 624 -> {
                capture(mc, "a10-layout");
                click(mc, "目录");
                click(mc, "合成器压铁块");
                click(mc, "追踪工程");
            }
            case 644 -> {
                expect("work.crafter.stage");
                crafter(mc);
            }
            case 674 -> {
                if (!(mc.player.currentScreenHandler instanceof net.minecraft.screen.CrafterScreenHandler h)
                        || !h.isSlotDisabled(8)) throw new AssertionError("Crafter fixture");
                capture(mc, "a10-disabled");
                mc.currentScreen.close();
            }
            case 694 -> key(GLFW.GLFW_KEY_B);
            case 702 -> click(mc, "暂停追踪");
            case 725 -> { if (FabricLoader.getInstance().isModLoaded("mcguide_questions")) pressG(); else pass(mc); }
            case 734 -> {
                click(mc, "选择目标");
                click(mc, "修建小屋");
                dismiss(mc);
            }
            case 755 -> {
                expect("build.plan");
                key(GLFW.GLFW_KEY_U);
            }
            case 768 -> {
                if (mc.currentScreen == null) throw new AssertionError("Questions screen missing");
                capture(mc, "a11-question");
                var field = (net.minecraft.client.gui.widget.TextFieldWidget) mc.currentScreen.children().stream()
                        .filter(net.minecraft.client.gui.widget.TextFieldWidget.class::isInstance).findFirst().orElseThrow();
                field.setText("这一步需要多少木板？");
                click(mc, "附上当前提示 · 关");
                click(mc, "预览发送内容");
            }
            case 779 -> {
                capture(mc, "a12-preview");
                click(mc, "返回编辑");
                click(mc, "本地做法");
            }
            case 790 -> {
                capture(mc, "a13-local");
                mc.currentScreen.close();
            }
            case 815 -> {
                expect("build.plan");
                key(GLFW.GLFW_KEY_B);
            }
            case 825 -> {
                click(mc, "三村民恐慌型刷铁机");
                click(mc, "追踪工程");
            }
            case 847 -> {
                expect("work.panic.rules");
                key(GLFW.GLFW_KEY_B);
            }
            case 858 -> {
                click(mc, "现场");
                click(mc, "查看五村民交流型刷铁机");
                click(mc, "下一步");
                click(mc, "追踪工程");
            }
            case 884 -> {
                expect("work.social.stage");
                var server = mc.getServer();
                server.execute(() -> server.getPlayerManager().getPlayerList().getFirst().setOnFireForTicks(45));
            }
            case 907 -> {
                expect("danger.fire");
                capture(mc, "a14-interrupt");
            }
            // Looking up a stalled tower must leave the tracked iron farm intact.
            case 963 -> key(GLFW.GLFW_KEY_B);
            case 973 -> {
                click(mc, "目录");
                click(mc, "自然刷怪塔");
                click(mc, "排错");
                click(mc, "没有怪");
            }
            case 983 -> {
                capture(mc, "a15-stalled");
                click(mc, "目录");
                click(mc, "苦力怕火药塔");
                click(mc, "排错");
                click(mc, "没有生成");
            }
            case 993 -> {
                capture(mc, "a16-neighbor");
                click(mc, "返回游戏");
            }
            case 1028 -> {
                expect("work.social.stage");
                traveling = true;
                var server = mc.getServer();
                server.execute(() -> {
                    var world = server.getWorld(World.NETHER);
                    var player = server.getPlayerManager().getPlayerList().getFirst();
                    var pos = new BlockPos(50, 100, 0);
                    world.setBlockState(pos.down(), Blocks.STONE.getDefaultState());
                    for (int i = 0; i < 3; i++) world.setBlockState(pos.up(i), Blocks.AIR.getDefaultState());
                    player.teleport(world, 50.5, 100, .5, 0, 0);
                });
            }
            case 1070 -> {
                expect("build.plan");
                System.out.println("MCGUIDE DETACH PASS");
                pass(mc);
            }
        }
    }

    private static void expect(String id) {
        var s = GuideClient.currentHint();
        if (s == null || !s.id().equals(id)) throw new AssertionError("Expected " + id + ", got " + s);
        System.out.println("MCGUIDE ADDON " + id);
    }

    private static void key(int code) { KeyBinding.onKeyPressed(InputUtil.fromKeyCode(code, 0)); }

    private static void pass(MinecraftClient mc) {
        System.out.println("MCGUIDE EXTENDED PASS");
        mc.scheduleStop();
    }

    private void construct(MinecraftClient mc, boolean wrong) {
        var server = mc.getServer();
        Direction face = FACES[rotation], side = face.rotateYCounterclockwise();
        var base = origin;
        server.execute(() -> {
            var world = server.getOverworld();
            var player = server.getPlayerManager().getPlayerList().getFirst();
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
                world.setBlockState(base.add(x, -1, z), Blocks.STONE.getDefaultState());
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
                for (int y = 0; y <= 4; y++) world.setBlockState(base.add(x, y, z), Blocks.AIR.getDefaultState());
            var chest = Blocks.CHEST.getDefaultState().with(Properties.HORIZONTAL_FACING, face);
            var down = Blocks.HOPPER.getDefaultState().with(HopperBlock.FACING, Direction.DOWN);
            world.setBlockState(base, chest);
            world.setBlockState(base.up(), down);
            world.setBlockState(base.up(2), Blocks.FURNACE.getDefaultState().with(Properties.HORIZONTAL_FACING, face));
            world.setBlockState(base.up(2).offset(side), down.with(HopperBlock.FACING, wrong ? side : side.getOpposite()));
            world.setBlockState(base.up(3).offset(side), chest);
            world.setBlockState(base.up(3), down);
            world.setBlockState(base.up(4), chest);
            var feet = base.offset(face, 3);
            player.teleport(world, feet.getX() + .5, feet.getY(), feet.getZ() + .5,
                    face.getOpposite().asRotation(), 20f);
        });
    }

    private void occlude(MinecraftClient mc, boolean cover) {
        var server = mc.getServer();
        server.execute(() -> server.getOverworld().setBlockState(origin.up(2).east().south(),
                (cover ? Blocks.STONE : Blocks.AIR).getDefaultState()));
    }

    private void correct(MinecraftClient mc) {
        var server = mc.getServer();
        server.execute(() -> server.getOverworld().setBlockState(origin.up(2).east(),
                Blocks.HOPPER.getDefaultState().with(HopperBlock.FACING, Direction.WEST)));
    }

    private static ChestBlockEntity chest(ServerWorld world, BlockPos pos) {
        return (ChestBlockEntity) world.getBlockEntity(pos);
    }

    private void trial(MinecraftClient mc) {
        var server = mc.getServer();
        var side = FACES[rotation].rotateYCounterclockwise();
        server.execute(() -> {
            var world = server.getOverworld();
            chest(world, origin.up(3).offset(side)).setStack(0, new ItemStack(Items.COAL));
            chest(world, origin.up(4)).setStack(0, new ItemStack(Items.RAW_IRON));
        });
        checking = true;
    }

    private void crafter(MinecraftClient mc) {
        var server = mc.getServer();
        server.execute(() -> {
            var world = server.getOverworld();
            var player = server.getPlayerManager().getPlayerList().getFirst();
            var pos = player.getBlockPos().up().north();
            world.setBlockState(pos, Blocks.CRAFTER.getDefaultState());
            var device = (CrafterBlockEntity) world.getBlockEntity(pos);
            for (int i = 0; i < 8; i++) device.setStack(i, new ItemStack(Items.IRON_INGOT));
            device.setSlotEnabled(8, false);
            player.openHandledScreen(device);
        });
    }
}
