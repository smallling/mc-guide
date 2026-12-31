package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.Kind;
import io.github.smallling.mcguide.guide.Profile;
import io.github.smallling.mcguide.guide.Step;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.block.EndPortalFrameBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.NetworkTest.*;

/** Guest with no integrated server. Wait for network state, then give the guide a fixed tick budget. */
final class RemoteChecks implements Consumer<MinecraftClient> {
    private record Probe(String name, BooleanSupplier ready, int ticks, Runnable action) {}
    private final Deque<Probe> probes = new ArrayDeque<>();
    private final boolean projects = FabricLoader.getInstance().isModLoaded("mcguide_projects");
    private MinecraftClient mc;
    private int tick, visit, request, delay, elapsed;
    private boolean connecting, stopping;
    private long opened, chestStart;
    private int menuTick;

    @Override public void accept(MinecraftClient client) {
        if (stopping) return;
        mc = client;
        tick++;
        require(mc.getServer() == null && !mc.isIntegratedServerRunning(), "Guest started a local world");
        require(!(mc.currentScreen instanceof DisconnectedScreen), "Unexpected disconnect on visit " + visit);
        if (!connecting) {
            if (!(mc.currentScreen instanceof TitleScreen) || mc.getOverlay() != null) return;
            require(GuideClient.currentHint() == null, "HUD leaked back to title");
            var config = FabricLoader.getInstance().getConfigDir();
            require(!Files.exists(config.resolve("mcguide")) && !Files.exists(config.resolve("mcguide-projects")),
                    "Remote data escaped the client session");
            if (visit == VISITS) {
                System.out.println("MCGUIDE NETWORK GUEST PASS projects=" + projects);
                stopping = true;
                mc.scheduleStop();
                return;
            }
            String port = read("port-" + visit);
            if (port == null) return;
            String address = "127.0.0.1:" + Integer.parseInt(port);
            var info = new ServerInfo("Guide QA", address, ServerInfo.ServerType.LAN);
            connecting = true;
            request = delay = elapsed = 0;
            sequence();
            ConnectScreen.connect(mc.currentScreen, mc, ServerAddress.parse(address), info, false, null);
            return;
        }
        Probe next = probes.element();
        require(++elapsed < 2400, "Timeout waiting for " + next.name + ", screen " + mc.currentScreen);
        if (mc.world == null || mc.player == null || mc.getNetworkHandler() == null
                || mc.currentScreen instanceof DownloadingTerrainScreen || mc.getOverlay() != null) return;
        if (!next.ready.getAsBoolean()) {
            delay = 0;
            return;
        }
        if (++delay <= next.ticks) return;
        probes.remove();
        elapsed = delay = 0;
        next.action.run();
        System.out.printf("MCGUIDE NETWORK GUEST visit=%d tick=%d pass=%s%n", visit, tick, next.name);
    }

    private void after(String name, int ticks, Runnable action) {
        probes.add(new Probe(name, () -> true, ticks, action));
    }

    private void when(String name, BooleanSupplier ready, int ticks, Runnable action) {
        probes.add(new Probe(name, ready, ticks, action));
    }

    private void server(String action) {
        String key = visit + "-" + request++;
        after("send-" + action, 0, () -> write(key + ".request", action));
        when("server-" + action, () -> action.equals(read(key + ".reply")), 0, () -> {});
    }

    private static void press(int code) {
        KeyBinding.onKeyPressed(InputUtil.fromKeyCode(code, 0));
    }

    private PressableWidget button(String label) {
        if (mc.currentScreen != null) for (var child : mc.currentScreen.children())
            if (child instanceof PressableWidget btn && btn.active && btn.getMessage().getString().equals(label))
                return btn;
        throw new AssertionError("Missing " + label + " on " + mc.currentScreen);
    }

    private boolean active(String label) {
        return mc.currentScreen != null && mc.currentScreen.children().stream().anyMatch(c ->
                c instanceof PressableWidget btn && btn.active && btn.getMessage().getString().equals(label));
    }

    private boolean hasPistonBookmark() {
        return mc.currentScreen!=null && mc.currentScreen.children().stream().anyMatch(c ->
                c instanceof PressableWidget b && b.getMessage().getString().startsWith("活塞的推与拉"));
    }

    private void click(String... labels) {
        for (String label : labels) button(label).onPress();
    }

    private void guide() {
        require(mc.currentScreen == null, "Blocked handbook: " + mc.currentScreen);
        press(GLFW.GLFW_KEY_G);
    }

    private Step expect(String id) {
        Step hint = GuideClient.currentHint();
        require(hint != null && hint.id().equals(id), "Expected " + id + ", got " + hint);
        System.out.printf("MCGUIDE NETWORK HINT %d %s %s %s%n", visit, id, hint.action(), hint.count());
        return hint;
    }

    private void save(String name) {
        try (var image = ScreenshotRecorder.takeScreenshot(mc.getFramebuffer())) {
            var dir = mc.runDirectory.toPath().resolve("captures");
            Files.createDirectories(dir);
            image.writeTo(dir.resolve(visit + "-" + name + ".png"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private int eyes() { return mc.player.getInventory().count(Items.ENDER_EYE); }

    private void use(BlockPos pos) {
        var hit = new BlockHitResult(Vec3d.ofCenter(pos).add(0, .5, 0), Direction.UP, pos, false);
        require(mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit).isAccepted(), "Rejected " + pos);
    }

    private void transfer(boolean fromChest) {
        var handler = mc.player.currentScreenHandler;
        int end = fromChest ? 27 : handler.slots.size();
        for (int i = fromChest ? 0 : 27; i < end; i++) {
            if (!handler.getSlot(i).getStack().isOf(Items.ENDER_EYE)) continue;
            mc.interactionManager.clickSlot(handler.syncId, i, 0, SlotActionType.QUICK_MOVE, mc.player);
            return;
        }
        throw new AssertionError("Nothing to transfer");
    }

    private void sequence() {
        server("ready");
        when("tcp-pair", () -> mc.player.squaredDistanceTo(.5, 85, .5) < .01
                && mc.world.getBlockState(CHEST).isOf(Blocks.CHEST)
                && mc.getNetworkHandler().getPlayerList().size() == 2, 30, () -> {
            var connection = mc.getNetworkHandler().getConnection();
            require(!connection.isLocal() && connection.getAddress() instanceof InetSocketAddress remote
                    && remote.getAddress().isLoopbackAddress(), "Expected a real TCP guest");
            delayIncoming(connection);
            var seen = new ClientObservation().read(mc);
            require(seen.inventoryEmpty(), "Inventory at join has " + seen.occupiedSlots() + " occupied slots, eyes=" + eyes());
            require(!seen.has(Kind.MINE_OBSIDIAN), "Guest has a tool intended for the host");
            require(seen.canSmeltIron(), "Vanilla iron recipe not synchronized");
            if (visit < 2) expect("wood.log");
            else {
                // Vanilla milestones can legitimately reappear when reconnecting to A.
                var p = new Profile();
                Advancements.observe(mc.getNetworkHandler().getAdvancementHandler(), p);
                require(!p.knows(Profile.Mark.NETHER), "Wrong server advancements");
                if (p.knows(Profile.Mark.STONE_TOOLS)) require(GuideClient.currentHint() == null, "Old target leaked");
                else expect("wood.log");
            }
            save("start");
            guide();
        });
        after("default-preferences", 6, () -> {
            click("偏好设置");
            button("提示位置 · 左上");
            opened = mc.world.getTime();
            menuTick = tick;
        });
        when("non-pausing-menu", () -> {
            // The first server clock sync after joining can wind back the client clock.
            // Fail immediately on a paused screen. Require 13 consecutive ticks ahead
            // of the opening time instead of relying on a single clock reading.
            require(!mc.isPaused() && mc.currentScreen instanceof GuideScreen, "Online menu paused or closed");
            require(elapsed <= 200, "Online clock did not advance: " + opened + " -> " + mc.world.getTime());
            return mc.world.getTime() > opened;
        }, 12, () -> {
            System.out.printf("MCGUIDE NETWORK MENU visit=%d before=%d after=%d ticks=%d%n",
                    visit, opened, mc.world.getTime(), tick - menuTick);
            save("session");
            click("关闭");
        });
        if (visit == 0) {
            recipes();
            storage();
            placement();
            recovery();
        } else if (visit == 1) {
            for (var mode : new GameMode[]{GameMode.ADVENTURE, GameMode.SPECTATOR}) {
                server(mode.getName());
                when("hide-" + mode.getName(), () -> mc.interactionManager.getCurrentGameMode() == mode, 15, () -> {
                    require(GuideClient.currentHint() == null, "Survival HUD in " + mode);
                    press(GLFW.GLFW_KEY_G);
                    press(GLFW.GLFW_KEY_U);
                    press(GLFW.GLFW_KEY_B);
                });
                after("ignore-keys-" + mode.getName(), 8, () ->
                        require(mc.currentScreen == null, "Opened a guide menu in " + mode));
            }
            server("survival");
            when("back-in-survival", () -> mc.interactionManager.getCurrentGameMode() == GameMode.SURVIVAL,
                    25, () -> expect("wood.log"));
            server("nether");
            when("nether", () -> mc.world.getRegistryKey().equals(World.NETHER), 28, () -> {
                expect("nether.land");
                save("nether");
            });
            trail();
            server("return");
            when("out-of-nether", () -> mc.world.getRegistryKey().equals(World.OVERWORLD), 24,
                    () -> expect("eyes.pearls"));
            server("nether");
            when("back-in-nether", () -> mc.world.getRegistryKey().equals(World.NETHER), 30, this::guide);
            after("no-old-trail", 8, () -> {
                click("返程路标");
                require(!active("上一处") && !active("下一处") && !active("撤销末点") && active("记下这里"),
                        "Marks from a previous dimension visit");
                click("关闭");
            });
            server("return");
            when("overworld", () -> mc.world.getRegistryKey().equals(World.OVERWORLD), 28, () -> {
                expect("eyes.pearls");
                save("overworld");
            });
        } else {
            server("iron");
            when("fresh-recipe", () -> mc.player.getInventory().contains(Items.FURNACE.getDefaultStack()), 24,
                    () -> expect("iron.place"));
            server("recover-drops");
            when("original-drop", () -> eyes() == 14, 25, () -> {
                require(expect("eyes.trace").count().equals("随身 14 颗"), "Reconnected with stale frame count");
                save("recovered");
            });
            server("recovered");
            when("back-at-home", () -> mc.player.squaredDistanceTo(.5, 85, .5) < .01, 10, () -> {
                require(eyes() == 14, "Lost real drop on return");
                expect("eyes.trace");
            });
        }
        preferences();
        if (visit == 1 && projects) {
            towerMarkers();
            stationBrake();
        }
        server("leave");
        after("disconnect", 5, () -> {
            leave(mc);
            require(GuideClient.currentHint() == null, "Stale hint on disconnect");
            visit++;
            connecting = false;
        });
    }

    private void recipes() {
        server("iron");
        when("iron", () -> mc.player.getInventory().count(Items.RAW_IRON) == 1, 22, () ->
                require(expect("iron.place").count().equals("粗铁还差 2 块"), "Wrong iron shortfall"));
        server("missing");
        when("recipe-unknown", () -> !new ClientObservation().read(mc).canSmeltIron(), 22, () -> {
            require(expect("recipe.check.iron_ingot").recipe() == null, "Invented a smelting recipe");
            save("missing-recipe");
        });
        server("restored");
        when("recipe-restored", () -> new ClientObservation().read(mc).canSmeltIron(), 22,
                () -> expect("iron.place"));
    }

    private void storage() {
        server("eyes");
        when("eyes-on-hand", () -> eyes() == 16, 24, () -> {
            expect("eyes.trace");
            guide();
        });
        after("target-16", 6, () -> {
            for (int i = 1; i < 16; i++) click("增加目标量");
            click("关闭");
            mc.player.setPitch(35);
            mc.player.setYaw(0);
        });
        after("open", 8, () -> {
            chestStart = System.nanoTime();
            use(CHEST);
        });
        when("chest-ack", () -> mc.player.currentScreenHandler instanceof GenericContainerScreenHandler,
                0, () -> {
                    long elapsed = (System.nanoTime() - chestStart) / 1_000_000;
                    System.out.println("MCGUIDE NETWORK chest_open_ms=" + elapsed);
                    require(elapsed >= 2 * Integer.getInteger("mcguide.latency", 0), "Latency fixture inactive");
                });
        after("deposit", 8, () -> transfer(false));
        server("stored");
        when("close", () -> eyes() == 0, 8, () -> mc.player.closeHandledScreen());
        after("eyes-recheck", 25, () -> {
            require(expect("eyes.recheck").count().equals("随身 0/16"), "Lost custom target");
            save("eyes-recheck");
            guide();
        });
        after("check-then-retrieve", 10, () -> {
            save("eyes-recheck-detail");
            click("关闭");
            use(CHEST);
        });
        when("withdraw", () -> mc.player.currentScreenHandler instanceof GenericContainerScreenHandler
                && mc.player.currentScreenHandler.getSlot(0).getStack().isOf(Items.ENDER_EYE),
                8, () -> transfer(true));
        server("retrieved");
        when("close-again", () -> eyes() == 16, 8, () -> mc.player.closeHandledScreen());
        after("search-resumed", 25, () -> {
            expect("eyes.trace");
            var inv = mc.player.getInventory();
            for (int i = 0; i < 9; i++) if (inv.getStack(i).isOf(Items.ENDER_EYE)) inv.selectedSlot = i;
            require(mc.player.getMainHandStack().isOf(Items.ENDER_EYE), "No eye on hotbar");
            guide();
        });
    }

    private void placement() {
        after("count", 6, () -> click("登记空槽", "2 格", "关闭"));
        server("other-player");
        when("ignore-other-player", () -> mc.world.getBlockState(OTHER).get(EndPortalFrameBlock.EYE), 25, () -> {
            require(eyes() == 16 && expect("eyes.fill").action().contains("剩余 2 个"), "Teammate counted as local");
            mc.player.setYaw(90);
            mc.player.setPitch(25);
        });
        after("observe-host", 10, () -> {
            save("other-player");
            mc.player.setYaw(180);
            mc.player.setPitch(26);
        });
        after("first-use", 8, () -> use(LEFT));
        when("one-left", () -> eyes() == 15 && mc.world.getBlockState(LEFT).get(EndPortalFrameBlock.EYE),
                23, () -> {
                    require(expect("eyes.fill").action().contains("剩余 1 个"), "Local placement missed");
                    save("one-left");
                    use(RIGHT);
                });
        server("placed");
        when("no-false-portal", () -> eyes() == 14 && mc.world.getBlockState(RIGHT).get(EndPortalFrameBlock.EYE),
                23, () -> {
                    expect("eyes.verify");
                    save("verify");
                });
    }

    private void recovery() {
        server("creative");
        when("hide-creative", () -> mc.interactionManager.getCurrentGameMode() == GameMode.CREATIVE, 12, () -> {
            require(GuideClient.currentHint() == null, "Survival HUD in creative");
            press(GLFW.GLFW_KEY_G);
        });
        after("creative-key", 6, () -> require(mc.currentScreen == null, "Survival menu in creative"));
        server("survival");
        when("restore-survival", () -> mc.interactionManager.getCurrentGameMode() == GameMode.SURVIVAL,
                22, () -> expect("eyes.verify"));
        server("death-pad");
        when("at-death-pad", () -> mc.player.getBlockPos().equals(DEATH_PAD), 10, () -> {
            require(eyes() == 14, "Missing eyes before death");
        });
        server("death");
        when("respawn", () -> mc.currentScreen instanceof DeathScreen && !mc.player.isAlive(), 28, () -> {
            require(GuideClient.currentHint() == null, "HUD visible on death screen");
            mc.player.requestRespawn();
        });
        when("revived", () -> mc.player.isAlive() && mc.player.getLastDeathPos().isPresent(), 26, () -> {
            if (mc.currentScreen instanceof DeathScreen) mc.setScreen(null);
            require(eyes() == 0, "Expected empty inventory on respawn, got eyes=" + eyes());
            require(mc.player.getLastDeathPos().orElseThrow().pos().equals(DEATH_PAD), "Wrong death position");
            require(expect("recover.choose").how().contains("主世界"), "Missing last death");
            guide();
        });
        after("choose-recovery", 7, () -> {
            save("respawn");
            click("取回物品", "关闭");
        });
        after("recovery-location", 10, () -> {
            var pos = mc.player.getLastDeathPos().orElseThrow().pos();
            require(expect("recover.travel").why().contains(pos.toShortString()), "Incorrect last death");
            guide();
        });
        server("hide-coords");
        when("hide-death", mc::hasReducedDebugInfo, 10, () -> {
            require(expect("recover.travel").why().equals("死亡位置未确认"), "Death address still visible");
            save("no-position");
        });
        server("show-coords");
        when("no-old-death", () -> !mc.hasReducedDebugInfo(), 12, () -> {
            require(expect("recover.travel").why().equals("死亡位置未确认"), "Replayed old coordinates");
            click("接续目标", "关闭");
        });
    }

    private void towerMarkers() {
        when("aim-platform", () -> lookingDownAt(HOME.down()), 4, () -> press(GLFW.GLFW_KEY_B));
        after("mark-platform", 9, () -> click("目录", "刷怪与铁锭", "自然刷怪塔", "现场", "标记平台", "追踪工程"));
        after("peaceful-tower", 18, () -> expect("work.natural.rules"));
        mark("tower-end", "标记远端");
        mark("tower-exit", "标记收尾区");
        readField("tower-limit", "24.0 格", "远离平台");
        readField("tower-edge", "略大于 24 格", "确认队友");
        readField("tower-near", "26.0 格", "确认队友");
        readField("tower-far", "34.0 格", "确认队友");
        readField("tower-reverse", "46.0 格", "重标");
        collectionChest();
        server("peaceful");
        when("rules-rechecked", () -> mc.world.getDifficulty() == Difficulty.PEACEFUL, 24, () -> {
            expect("work.natural.rules");
            press(GLFW.GLFW_KEY_B);
        });
        after("pause-project", 10, () -> click("暂停追踪"));
        after("resume-personal-goal", 22, () -> expect("build.plan"));
    }

    // Place a real rail over a deliberately wrong power source. The client initially predicts
    // an unpowered rail. A delayed reply must not allow the construction cursor to skip the fault.
    private void stationBrake() {
        String brake = "work.rail_station.block.73";
        server("brake-pad");
        when("aim-brake", () -> lookingDownAt(BRAKE.down()), 5, () -> press(GLFW.GLFW_KEY_B));
        after("mark-brake", 10, () -> click("下界交通", "矿车站与自动发车", "逐格建造",
                "下一段", "下一段", "全息投影", "标记并投影"));
        server("brake-feed");
        when("place-brake", () -> mc.world.getBlockState(BRAKE).isOf(Blocks.REDSTONE_BLOCK)
                && mc.player.getInventory().getStack(0).isOf(Items.POWERED_RAIL)
                && mc.crosshairTarget instanceof BlockHitResult hit && hit.getBlockPos().equals(BRAKE)
                && hit.getSide() == Direction.UP, 20, () -> {
            require(expect(brake).action().contains("铺制动"), "Incorrect station cursor");
            mc.player.getInventory().selectedSlot = 0;
            use(BRAKE);
        });
        server("brake-check");
        when("powered-brake", () -> brakePower(true), 16, () -> {
            var hint=expect(brake);
            require(hint.action().contains("停车轨应熄灭") && hint.title().contains("全息"),
                    "Skipped predicted brake or lost projection");
            save("brake-powered");
        });
        server("brake-off");
        when("unpowered-brake", () -> brakePower(false), 16, () -> {
            require(expect("work.rail_station.block.74").action().contains("铺直轨"), "Brake did not advance");
            save("brake-ready");
            guide();
        });
        after("pause-brake", 10, () -> click("暂停追踪"));
        after("resume-after-brake", 20, () -> expect("build.plan"));
    }

    private boolean brakePower(boolean expected) {
        var state = mc.world.getBlockState(BRAKE.up());
        return state.isOf(Blocks.POWERED_RAIL) && state.get(Properties.POWERED) == expected;
    }

    private void collectionChest() {
        server("stock-near");
        when("aim-at-chest", () -> mc.player.getBlockPos().equals(HOME)
                && mc.crosshairTarget instanceof BlockHitResult hit && hit.getBlockPos().equals(CHEST),
                8, () -> use(CHEST));
        when("three-slots", () -> stock(24 * 64), 14, () -> checkWarning("three-left", true));
        server("stock-partial");
        when("no-empty-slots", () -> stock(26 * 64 + 1), 14, () -> checkWarning("still-stacks", true));
        server("stock-full");
        when("full-stacks", () -> stock(27 * 64), 14, () -> {
            checkWarning("all-full", true);
            for (int i = 0; i < 4; i++) mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId,
                    i, 0, SlotActionType.QUICK_MOVE, mc.player);
        });
        server("freed");
        when("four-slots", () -> stock(23 * 64) && mc.player.getInventory().count(Items.BONE) == 4 * 64,
                14, () -> {
                    checkWarning("four-free", false);
                    mc.player.closeHandledScreen();
                });
        after("chest-closed", 18, () -> expect("work.natural.range"));
    }

    private boolean stock(int expected) {
        if (!(mc.player.currentScreenHandler instanceof GenericContainerScreenHandler handler)
                || handler.getRows() != 3) return false;
        int count = 0;
        for (int i = 0; i < 27; i++) {
            var stack = handler.getSlot(i).getStack();
            if (stack.isOf(Items.BONE)) count += stack.getCount();
        }
        return count == expected;
    }

    private void checkWarning(String name, boolean visible) {
        save(name);
        // The solid top margin of the guide appears above the chest. NativeImage stores ABGR.
        try (var image = ScreenshotRecorder.takeScreenshot(mc.getFramebuffer())) {
            int y = (int) (5 * mc.getWindow().getScaleFactor());
            int pixels = 0;
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getColor(x, y) & 0xffffff) == 0x252910) pixels++;
            }
            require((pixels > 80) == visible, name + " expected chest warning " + visible + ", pixels=" + pixels);
        }
    }

    private boolean lookingDownAt(BlockPos block) {
        return mc.crosshairTarget instanceof BlockHitResult hit && hit.getBlockPos().equals(block)
                && mc.world.getBlockState(block).isOf(Blocks.STONE);
    }

    private void mark(String name, String button) {
        server(name);
        var pos = station(name);
        when("aim-" + name, () -> mc.player.squaredDistanceTo(pos) < .00001
                && lookingDownAt(BlockPos.ofFloored(pos).down()), 12, () -> press(GLFW.GLFW_KEY_B));
        after("mark-" + name, 10, () -> click("现场", button, "返回游戏"));
    }

    private void readField(String name, String distance, String instruction) {
        server(name);
        when("reach-" + name, () -> mc.world.getDifficulty() == Difficulty.NORMAL
                && mc.player.squaredDistanceTo(station(name)) < .00001, 24, () -> {
            Step step = expect("work.natural.range");
            require(step.count().equals(distance) && step.action().contains(instruction), "Range mismatch " + step);
            press(GLFW.GLFW_KEY_B);
        });
        after("field-" + name, 10, () -> click("现场"));
        after("read-" + name, 10, () -> {
            save(name);
            click("返回游戏");
        });
    }

    private void trail() {
        after("open-trail", 3, this::guide);
        after("first-mark", 6, () -> {
            click("返程路标", "记下这里");
            require(!active("上一处") && !active("下一处") && !active("记下这里"), "Duplicate or inherited marks");
            click("关闭");
        });
        server("trail-bend");
        when("bend", () -> mc.player.squaredDistanceTo(-3.5, 85, 3.5) < .01, 10, this::guide);
        after("second-mark", 6, () -> {
            click("返程路标", "记下这里", "上一处");
            require(active("下一处") && !active("上一处") && !active("撤销末点"), "Older mark is not protected");
        });
        after("read-trail", 12, () -> save("trail"));
        server("hide-coords");
        when("reduced-debug", mc::hasReducedDebugInfo, 6, () -> {
            require(!active("返程路标") && !active("记下这里") && active("已准备好"), "Mark controls still visible");
            save("restricted");
        });
        server("show-coords");
        when("restored-debug", () -> !mc.hasReducedDebugInfo(), 6, () -> {
            click("返程路标");
            require(!active("撤销末点") && !active("上一处") && !active("下一处") && active("记下这里"),
                    "Private positions survived reduced debug");
            click("记下这里", "撤销末点", "记下这里", "当前建议", "关闭");
            expect("nether.land");
        });
    }

    private void preferences() {
        after("options", 12, this::guide);
        after("set-local-options", 8, () -> {
            click("偏好设置", "提示位置 · 左上");
            button("提示位置 · 右上");
            click("选择目标", "修建小屋", "关闭");
            mc.player.setPitch(90);
        });
        after("personal-goal", 22, () -> {
            expect("build.plan");
            save("goal");
        });
        if (!projects) return;
        if (visit == 0 && FabricLoader.getInstance().isModLoaded("mcguide_questions")) {
            after("ask", 3, () -> press(GLFW.GLFW_KEY_U));
            after("preview", 10, () -> {
                var field = mc.currentScreen.children().stream().filter(TextFieldWidget.class::isInstance)
                        .map(TextFieldWidget.class::cast).findFirst().orElseThrow();
                field.setText("这一步需要多少木板？");
                click("附上当前提示 · 关", "预览发送内容");
            });
            after("offline-answer", 9, () -> {
                save("preview");
                click("返回编辑", "本地做法");
            });
            after("close-answer", 10, () -> {
                save("offline");
                mc.currentScreen.close();
            });
        }
        after("open-project", 9, () -> {
            expect("build.plan");
            press(GLFW.GLFW_KEY_B);
        });
        after("house-preview", 10, () -> click("实用建筑", "炉边木屋", "看成品", "看室内", "转视角"));
        after("house-track", 9, () -> {
            save("house");
            expect("build.plan");
            click("返回", "追踪工程");
        });
        after("house-active", 16, () -> {
            expect("work.cottage.stage");
            guide();
        });
        after("house-stop", 9, () -> click("暂停追踪"));
        after("resume-house-goal", 12, () -> {
            expect("build.plan");
            press(GLFW.GLFW_KEY_B);
        });
        after("portal-memory", 10, () -> {
            click("下界交通", "地狱门与交通枢纽", "坐标工具", "门对核查");
            require(!active("清空这一对"), "Portal pair from an earlier connection");
            click("记录当前门口");
            button("清空这一对");
        });
        after("village-tools", 8, () -> {
            save("portal-memory");
            click("返回工程", "目录", "村民交易", "图书管理员与修补", "职业手册", "选书补货");
            expect("build.plan");
        });
        after("village-track", 8, () -> {
            save("village-reference");
            click("返回工程", "追踪工程");
        });
        after("village-active", 18, () -> {
            expect("work.librarian.stage");
            guide();
        });
        after("village-stop", 9, () -> click("暂停追踪"));
        after("rail-track", 12, () -> {
            expect("build.plan");
            press(GLFW.GLFW_KEY_B);
        });
        after("rail-start", 10, () -> click("下界交通", "三向铁路道岔", "追踪工程"));
        after("rail-active", 18, () -> {
            expect("work.rail_switch.stage");
            guide();
        });
        after("rail-stop", 9, () -> click("暂停追踪"));
        after("resume-route-goal", 10, () -> {
            expect("build.plan");
            press(GLFW.GLFW_KEY_B);
        });
        // Each connection starts clean, including A after a trip through B. Deliberately leave
        // the saved view enabled when pausing so a leaked view cannot pass the next visit.
        after("projection-open", 12, () -> {
            click("实用建筑", "炉边木屋", "逐格建造", "全息投影");
            require(!active("关闭投影"), "Projection preference leaked from another server");
            click("标记并投影");
        });
        after("projection-all", 18, () -> {
            require(expect("work.cottage.block.0").title().contains("全图"), "Missing whole projection");
            save("whole");
            press(GLFW.GLFW_KEY_RIGHT_BRACKET);
        });
        after("projection-layer", 18, () -> {
            require(expect("work.cottage.block.0").title().contains("单层 Y1"), "Layer moved construction cursor");
            save("layer");
            guide();
        });
        after("projection-pause", 10, () -> click("暂停追踪"));
        after("projection-return", 18, () -> {
            expect("build.plan");
            press(GLFW.GLFW_KEY_J);
        });
        after("workshop-clean", 12, () -> {
            require(!active("继续施工") && !active("当前任务"), "Stale workshop overlay");
            click("施工记录");
            require(!hasPistonBookmark(), "Workshop bookmark leaked between servers");
            click("回到主页", "红石学院", "第 3 级  活塞与黏性", "活塞的推与拉", "原理演示");
        });
        after("workshop-preview", 20, () -> {
            require(expect("projects.workshop").title().contains("试摆"), "Missing workshop preview");
            save("workshop");
            guide();
        });
        after("workshop-apply", 10, () -> click("开始施工"));
        after("workshop-hud", 18, () -> {
            require(expect("projects.workshop").title().contains("施工"), "Missing workshop construction");
            guide();
        });
        after("workshop-pause", 10, () -> {
            click("暂停", "主页", "施工记录");
            require(hasPistonBookmark(), "Workshop lost the connection's bookmark");
            click("关闭");
        });
        after("workshop-return", 14, () -> {
            expect("build.plan");
            press(GLFW.GLFW_KEY_B);
        });
        after("no-stale-site", 12, () -> {
            click("红石入门", "自动路灯", "逐格建造");
            button("标记原点");
            click("下一格", "标记原点");
            button("重设原点");
        });
        after("site", 9, () -> save("site"));
        if (visit == 1) {
            after("open-pair", 6, () -> {
                click("工程指南", "目录", "下界交通", "地狱门与交通枢纽", "坐标工具", "门对核查");
                button("清空这一对");
            });
            server("hide-coords");
            when("private-pair", mc::hasReducedDebugInfo, 10, () -> {
                require(!active("记录当前门口") && !active("清空这一对"), "Restricted pair still visible");
                save("private-pair");
                click("返回工程", "目录", "红石入门", "自动路灯", "逐格建造");
            });
            when("relative-site", mc::hasReducedDebugInfo, 10, () -> {
                save("relative-site");
                click("全息投影", "跟随步骤", "开启投影");
            });
            after("relative-block", 16, () -> {
                var hint = expect("work.lamp.block.1");
                require(hint.action().contains("相对 0 1 0") && hint.title().contains("跟随 Y1"),
                        "Wrong layer or absolute target under reduced debug");
                save("relative-block");
                press(GLFW.GLFW_KEY_J);
            });
            after("workshop-private", 12, () -> {
                click("本地图纸");
                require(!active("记录角 A") && !active("记录角 B"), "Corner capture under reduced debug");
                click("主页", "传送门配对");
                require(!active("记录脚下这一端"), "Workshop coordinates still active");
                save("workshop-private");
                click("关闭");
            });
            server("show-coords");
            when("absolute-block", () -> !mc.hasReducedDebugInfo(), 12, () -> {
                require(expect("work.lamp.block.1").action().contains("0 86 0"), "Missing absolute target");
                save("absolute-block");
                guide();
            });
        }
        after("start-project", 9, () -> {
            click(visit == 1 ? "暂停返回" : "工程指南", "目录", "刷怪与铁锭", "普通刷怪笼经验房");
            button("确认此步");
            click("确认此步", "追踪工程");
        });
        after("project-isolation", 15, () -> {
            expect("work.spawner.rules");
            save("project");
        });
    }
}
