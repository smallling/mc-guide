package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.*;

/** Temporary supports and deliberate faults are supplied by the fixture. Actual player clicks
 * place the station's braking rail and the hall's chosen lectern, using the visible B/G controls. */
public final class PlanRouteField implements Consumer<MinecraftClient> {
    private static final BlockPos STATION = new BlockPos(0, 80, 0);
    private static final BlockPos HALL = STATION.east(12);
    private static final BlockPos COUNTER = HALL.south().up();
    private static final String BRAKE = "work.rail_station.block.73";
    private static final String DESK = "work.trade_hall.block.111";
    private boolean rendered;
    private int tick, waiting;

    public PlanRouteField() {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> ScreenEvents.afterRender(screen)
                .register((s, draw, x, y, delta) -> rendered = true));
    }

    private static boolean aimed(MinecraftClient mc, BlockPos support) {
        return mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && hit.getSide() == Direction.UP && hit.getBlockPos().equals(support);
    }

    private static void place(MinecraftClient mc, BlockPos support) {
        var owner = FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
                .filter(ProjectsClient.class::isInstance).map(ProjectsClient.class::cast).findFirst().orElseThrow();
        var build = owner.tracking.build;
        int index = build.mark().index();
        if (!aimed(mc, support) || !mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND,
                (BlockHitResult) mc.crosshairTarget).isAccepted()) throw new AssertionError("Cannot place on " + support);
        // Force the same-tick refresh before Minecraft handles the server response. The initial
        // local power flag can be wrong, even in single-player, and must not move the cursor.
        var pending = build.update(mc, owner.tracking.project, "");
        if (build.mark().index() != index || build.reading.state() != BuildProbe.State.PENDING
                || !pending.action().contains("等待同步")) throw new AssertionError("Premature advance " + pending);
        System.out.println("MCGUIDE FIELD pending " + pending.id());
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    private static void open(MinecraftClient mc, BlockPos base) {
        inventory(mc, new ItemStack(Items.APPLE));
        var server = mc.getServer();
        server.execute(() -> {
            var world = server.getOverworld();
            for (int x = -3; x <= 6; x++) for (int z = -4; z <= 7; z++)
                world.setBlockState(base.add(x, -1, z), Blocks.STONE.getDefaultState());
            server.getPlayerManager().getPlayerList().getFirst().teleport(world,
                    base.getX() + .5, base.getY(), -2.5, 0, 28.4f);
        });
    }

    private static void station(MinecraftClient mc) {
        inventory(mc, new ItemStack(Items.POWERED_RAIL), new ItemStack(Items.APPLE));
        var server = mc.getServer();
        server.execute(() -> {
            var world = server.getOverworld();
            new PlanFixture().place(world, "rail_station", STATION, 0, cell -> cell.at().y() == 0);
            world.setBlockState(STATION, Blocks.REDSTONE_BLOCK.getDefaultState());
            world.setBlockState(STATION.north(3), Blocks.STONE.getDefaultState());
            server.getPlayerManager().getPlayerList().getFirst().teleport(world, .5, 81, -2.5, 0, 28.4f);
        });
    }

    private static void hall(MinecraftClient mc) {
        var server = mc.getServer();
        server.execute(() -> {
            var world = server.getOverworld();
            new PlanFixture().place(world, "trade_hall", HALL, 0, cell -> cell.tile() != Tile.JOB);
            world.setBlockState(COUNTER, Blocks.COMPOSTER.getDefaultState());
            world.setBlockState(HALL.south(4), Blocks.STONE.getDefaultState());
            server.getPlayerManager().getPlayerList().getFirst().teleport(world, 12.5, 81, 4.5, 180, 28.4f);
        });
    }

    private static void expect(String id, String contains) {
        var step = GuideClient.currentHint();
        if (step == null || !step.id().equals(id) || !step.action().contains(contains))
            throw new AssertionError("Expected " + id + " " + contains + ", got " + step);
        System.out.println("MCGUIDE FIELD " + id + " " + step.action());
    }

    private static void menu() { KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_B, 0)); }

    private static void select(MinecraftClient mc, String... actions) {
        for (String action : actions) click(mc, action);
    }

    @Override public void accept(MinecraftClient mc) {
        if (mc.currentScreen != null && !rendered) return;
        if (mc.currentScreen == null && mc.isPaused()) return;
        rendered = false;
        boolean ready = switch (tick) {
            case 1 -> aimed(mc, STATION.down());
            case 34 -> mc.world.getBlockState(STATION).isOf(Blocks.REDSTONE_BLOCK)
                    && aimed(mc, STATION) && mc.player.getMainHandStack().isOf(Items.POWERED_RAIL);
            case 53 -> mc.world.getBlockState(STATION.up()).isOf(Blocks.POWERED_RAIL)
                    && mc.world.getBlockState(STATION.up()).get(Properties.POWERED);
            case 76 -> mc.world.getBlockState(STATION).isOf(Blocks.STONE_BRICKS);
            case 112 -> aimed(mc, HALL.down());
            case 147 -> mc.world.getBlockState(COUNTER).isOf(Blocks.COMPOSTER)
                    && mc.player.squaredDistanceTo(12.5, 81, 4.5) < .02;
            case 193 -> mc.world.getBlockState(COUNTER).isOf(Blocks.LECTERN);
            case 216 -> mc.world.getBlockState(COUNTER).isAir() && aimed(mc, COUNTER.down())
                    && mc.player.getMainHandStack().isOf(Items.LECTERN);
            case 238 -> mc.world.getBlockState(COUNTER).isOf(Blocks.LECTERN)
                    && mc.world.getBlockState(COUNTER).get(Properties.HORIZONTAL_FACING) == Direction.SOUTH;
            default -> true;
        };
        if (!ready) {
            if (++waiting > 400) throw new AssertionError("Field t=" + tick + " " + mc.crosshairTarget + " "
                    + mc.player.getPos() + " " + mc.world.getBlockState(COUNTER) + " " + GuideClient.currentHint());
            return;
        }
        waiting = 0;
        var server = mc.getServer();
        switch (++tick) {
            case 1 -> open(mc, STATION);
            case 3 -> pressG();
            case 10 -> select(mc, "选择目标", "修建小屋", "关闭");
            case 21 -> { expect("build.plan", ""); menu(); }
            case 30 -> select(mc, "下界交通", "矿车站与自动发车", "逐格建造", "下一段", "下一段", "标记并追踪");
            case 34 -> station(mc);
            case 53 -> {
                expect(BRAKE, "制动");
                capture(mc, "f01-brake");
                place(mc, STATION);
            }
            case 76 -> {
                expect(BRAKE, "停车轨应熄灭");
                capture(mc, "f02-powered");
                server.execute(() -> server.getOverworld().setBlockState(STATION, Blocks.STONE_BRICKS.getDefaultState()));
            }
            case 96 -> {
                expect("work.rail_station.block.74", "直轨");
                capture(mc, "f03-next");
                pressG();
            }
            case 104 -> click(mc, "暂停追踪");
            case 112 -> open(mc, HALL);
            case 134 -> { expect("build.plan", ""); menu(); }
            case 143 -> select(mc, "村民交易", "模块化交易大厅", "职业手册", "分配工位", "图书管理员",
                    "查看这组图纸", "下一段", "下一段", "下一段", "下一段", "标记并追踪");
            case 147 -> hall(mc);
            case 163 -> { expect("work.trade_hall.block.110", "后门"); pressG(); }
            case 171 -> click(mc, "已确认，继续");
            case 193 -> {
                expect(DESK, "核对占用");
                capture(mc, "f04-occupied");
                server.execute(() -> server.getOverworld().setBlockState(COUNTER,
                        Blocks.LECTERN.getDefaultState().with(Properties.HORIZONTAL_FACING, Direction.EAST)));
            }
            case 216 -> {
                expect(DESK, "转向 · 书面朝南");
                capture(mc, "f05-facing");
                inventory(mc, new ItemStack(Items.LECTERN), new ItemStack(Items.APPLE));
                server.execute(() -> server.getOverworld().setBlockState(COUNTER, Blocks.AIR.getDefaultState()));
            }
            case 238 -> { expect(DESK, "放空讲台"); place(mc, COUNTER.down()); }
            case 264 -> {
                expect("work.trade_hall.block.112", "核实本人");
                capture(mc, "f06-confirm");
                pressG();
            }
            case 273 -> click(mc, "暂停追踪");
            case 294 -> {
                expect("build.plan", "");
                System.out.println("MCGUIDE FIELD PASS clicks=2 faults=3 manual=1 resumes=2");
                mc.scheduleStop();
            }
        }
    }
}
