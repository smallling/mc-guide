package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.state.property.Properties;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.*;

/** Black box test of the two opt-in keys, map controls, placement feedback and return to survival. */
public final class PlanInteraction implements Consumer<MinecraftClient> {
    private static final BlockPos BASE = new BlockPos(0, 80, 0);
    private int ticks, waiting;
    private boolean rendered;

    public PlanInteraction() {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> ScreenEvents.afterRender(screen)
                .register((view, draw, x, y, delta) -> rendered = true));
    }

    private static void menu() { KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_B, 0)); }

    private void set(MinecraftClient mc, Block block, Direction facing, boolean wall) {
        var server = mc.getServer();
        server.execute(() -> {
            var w = server.getOverworld();
            var state = block.getDefaultState();
            if (facing != null) state = state.with(Properties.HORIZONTAL_FACING, facing);
            w.setBlockState(BASE, state);
            for (int y = 0; y < 3; y++) for (int x = -1; x <= 1; x++)
                w.setBlockState(BASE.north().up(y).east(x), (wall ? Blocks.STONE : Blocks.AIR).getDefaultState());
        });
    }

    // One source in a well by the player's feet, with an opaque cover for the negative control.
    private static final BlockPos WELL = BASE.north(2).down();

    private static void fill(MinecraftClient mc, Block contents, boolean covered) {
        var server = mc.getServer();
        server.execute(() -> {
            var w = server.getOverworld();
            w.setBlockState(WELL.down(), Blocks.STONE.getDefaultState());
            w.setBlockState(WELL, contents.getDefaultState());
            w.setBlockState(WELL.up(), (covered ? Blocks.STONE : Blocks.AIR).getDefaultState());
        });
    }

    private static void checkWell(MinecraftClient mc, Tile tile, BuildProbe.State expected, String word) {
        var at = new Blueprint.Pos(WELL.getX(), WELL.getY(), WELL.getZ());
        var c = new BuildPlan.Cell(at, tile, null, "核对流体", "", new BuildPlan.Section("排水", ""));
        var result = BuildProbe.inspect(mc, c, at, 0);
        if (result.state() != expected || !result.note().contains(word))
            throw new AssertionError("Well " + mc.world.getBlockState(WELL) + " for " + tile + " got " + result);
    }

    private void expect(String id, String text) {
        var step = GuideClient.currentHint();
        if (step == null || !step.id().equals(id) || !step.action().contains(text))
            throw new AssertionError("Expected " + id + " " + text + " at " + ticks + " got " + step);
        System.out.println("MCGUIDE BLUEPRINT " + id + " " + step.action());
    }

    @Override public void accept(MinecraftClient mc) {
        // Several ticks can run between renders. Do not capture the preceding paused page.
        if ((mc.currentScreen instanceof BuildScreen || mc.currentScreen instanceof ProjectScreen) && !rendered) return;
        rendered = false;
        var s = mc.world.getBlockState(BASE);
        boolean ready = switch (ticks) {
            case 1 -> mc.player.squaredDistanceTo(.5, 80, -2.5) < .1 && mc.world.getBlockState(BASE.down()).isOf(Blocks.STONE);
            case 98 -> s.isOf(Blocks.STONE);
            case 131 -> s.isOf(Blocks.CHEST);
            case 165 -> mc.world.getBlockState(BASE.north()).isOf(Blocks.STONE);
            case 289 -> mc.player.getInventory().count(net.minecraft.item.Items.APPLE) == 1;
            case 199 -> mc.world.getBlockState(BASE.north()).isAir();
            case 470 -> mc.world.getBlockState(WELL).isOf(Blocks.WATER);
            case 471 -> mc.world.getBlockState(WELL).isOf(Blocks.LAVA);
            case 472 -> mc.world.getBlockState(WELL.up()).isOf(Blocks.STONE);
            case 473 -> mc.world.getBlockState(WELL).isAir() && mc.world.getBlockState(WELL.up()).isAir();
            default -> true;
        };
        if (!ready) {
            if (++waiting > 600) throw new AssertionError("Test platform missing at " + ticks);
            return;
        }
        waiting = 0;
        switch (++ticks) {
            case 1 -> {
                var server = mc.getServer();
                server.execute(() -> {
                    var w = server.getOverworld();
                    for (int x = -3; x <= 3; x++) for (int z = -5; z <= 3; z++)
                        w.setBlockState(BASE.down().add(x, 0, z), Blocks.STONE.getDefaultState());
                    server.getPlayerManager().getPlayerList().getFirst().teleport(w, .5, 80, -2.5, 0, 28.4f);
                });
            }
            case 30 -> {
                expect("wood.log", "");
                if (!(mc.crosshairTarget instanceof BlockHitResult hit) || !hit.getBlockPos().equals(BASE.down()))
                    throw new AssertionError("Expected ground anchor " + mc.crosshairTarget);
                menu();
            }
            case 39 -> {
                click(mc, "红石入门");
                click(mc, "单炉自动熔炉");
            }
            case 45 -> {
                capture(mc, "b01-entry");
                click(mc, "逐格建造");
            }
            case 52 -> {
                capture(mc, "b02-preview");
                click(mc, "标记原点");
                click(mc, "右转 90°");
            }
            case 58 -> {
                capture(mc, "b03-change");
                click(mc, "保留书签");
                click(mc, "右转 90°");
                click(mc, "确认调整");
                click(mc, "材料清单");
            }
            case 65 -> {
                capture(mc, "b04-materials");
                click(mc, "返回逐格");
                click(mc, "继续建造");
            }
            case 98 -> {
                expect("work.smelter.block.0", "朝西");
                capture(mc, "b05-outline");
                set(mc, Blocks.STONE, null, false);
            }
            case 131 -> {
                expect("work.smelter.block.0", "核对占用");
                capture(mc, "b06-occupied");
                set(mc, Blocks.CHEST, Direction.NORTH, false);
            }
            case 165 -> {
                expect("work.smelter.block.0", "朝西");
                if (!GuideClient.currentHint().action().startsWith("转向")) throw new AssertionError("Direction");
                capture(mc, "b07-direction");
                set(mc, Blocks.CHEST, Direction.WEST, true);
            }
            case 199 -> {
                expect("work.smelter.block.0", "换视角");
                capture(mc, "b08-hidden");
                set(mc, Blocks.CHEST, Direction.WEST, false);
            }
            case 230 -> {
                expect("work.smelter.block.1", "出料漏斗");
                capture(mc, "b09-next");
                pressG();
            }
            case 241 -> {
                capture(mc, "b10-bookmark");
                click(mc, "下一段");
                click(mc, "下一段");
                click(mc, "从此格追踪");
            }
            case 269 -> {
                expect("work.smelter.block.7", "煤");
                menu();
            }
            case 280 -> {
                capture(mc, "b11-trial");
                click(mc, "已确认，继续");
            }
            // The empty-inventory welcome lasts only twelve seconds. Start survival
            // while tracking so the return assertion checks a visible current hint.
            case 289 -> inventory(mc, new net.minecraft.item.ItemStack(net.minecraft.item.Items.APPLE));
            case 300 -> {
                expect("work.smelter.block.8", "粗铁");
                pressG();
            }
            case 310 -> click(mc, "暂停追踪");
            case 327 -> {
                expect("wood.log", "");
                menu();
            }
            case 337 -> {
                click(mc, "红石入门");
                click(mc, "单炉自动熔炉");
                click(mc, "逐格建造");
                click(mc, "继续建造");
            }
            case 366 -> {
                expect("work.smelter.block.8", "粗铁");
                pressG();
            }
            case 376 -> {
                click(mc, "已确认，继续");
            }
            case 397 -> {
                expect("work.smelter.block.9", "铁锭");
                pressG();
            }
            case 410 -> {
                click(mc, "结束逐格");
                click(mc, "目录");
                click(mc, "刷怪与铁锭");
                click(mc, "自然刷怪塔");
                click(mc, "现场");
                click(mc, "收尾方式 · 自动收集掉落物");
                click(mc, "逐格建造");
            }
            case 417 -> {
                capture(mc, "b12-tower");
                click(mc, "施工段落");
                click(mc, "下一页");
            }
            case 424 -> {
                capture(mc, "b13-sections");
                click(mc, "返回逐格");
                click(mc, "下一段");
                click(mc, "下一段");
                click(mc, "下一段");
            }
            case 430 -> {
                capture(mc, "b14-shaft");
                click(mc, "工程指南");
                click(mc, "目录");
                click(mc, "三村民恐慌型刷铁机");
                click(mc, "逐格建造");
                for (int i = 0; i < 4; i++) click(mc, "下一段");
            }
            case 436 -> {
                capture(mc, "b15-iron");
                click(mc, "材料清单");
            }
            case 442 -> {
                capture(mc, "b16-iron-parts");
                click(mc, "工程指南");
                click(mc, "目录");
                click(mc, "生产与仓储");
                click(mc, "漏斗分类仓库");
                click(mc, "逐格建造");
                click(mc, "下一段");
                for (int i = 0; i < 10; i++) click(mc, "下一格");
            }
            case 449 -> {
                capture(mc, "b17-sorter");
                dismiss(mc);
            }
            case 470 -> {
                expect("wood.log", "");
                fill(mc, Blocks.WATER, false);
            }
            case 471 -> {
                checkWell(mc, Tile.WATER, BuildProbe.State.FIT, "");
                checkWell(mc, Tile.AIR, BuildProbe.State.ADJUST, "水");
                checkWell(mc, Tile.LAVA, BuildProbe.State.ADJUST, "水");
                fill(mc, Blocks.LAVA, false);
            }
            case 472 -> {
                checkWell(mc, Tile.LAVA, BuildProbe.State.FIT, "");
                checkWell(mc, Tile.WATER, BuildProbe.State.ADJUST, "熔岩");
                checkWell(mc, Tile.AIR, BuildProbe.State.ADJUST, "熔岩");
                checkWell(mc, Tile.WALL, BuildProbe.State.ADJUST, "熔岩");
                fill(mc, Blocks.LAVA, true);
            }
            case 473 -> {
                checkWell(mc, Tile.AIR, BuildProbe.State.HIDDEN, "");
                fill(mc, Blocks.AIR, false);
            }
            case 474 -> {
                checkWell(mc, Tile.AIR, BuildProbe.State.FIT, "");
                System.out.println("MCGUIDE BLUEPRINT FLUID PASS");
                System.out.println("MCGUIDE BLUEPRINT INTERFACE PASS");
                mc.scheduleStop();
            }
        }
    }
}
