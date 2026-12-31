package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.Kind;
import io.github.smallling.mcguide.guide.Step;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.tutorial.TutorialStep;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.client.gui.screen.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;

/** Developer-only integration test. Uses a fresh, isolated superflat save and a local player. */
public final class SmokeClient implements ClientModInitializer {
    private final String copy = System.getProperty("mcguide.productionCopy");
    private final boolean visit = Boolean.getBoolean("mcguide.homevisit");
    private final String world = visit ? "松湾村 · 建筑示范" : copy == null ? "mcguide-qa-" + UUID.randomUUID() : copy;
    private boolean launched;
    private int ticks;
    private int frame;
    private RegistryKey<World> waitingFor;
    private SoakTest soak;
    private AddonExercise addons;
    private RecoveryExercise recovery;
    private RedstoneExercise redstone;
    private IronExercise iron;
    private MobExercise mobs;
    private PlacementExercise placements;
    private RejoinExercise rejoin;
    private java.util.function.Consumer<MinecraftClient> planTest;
    private final boolean production = Boolean.getBoolean("mcguide.production");
    private final boolean browse = Boolean.getBoolean("mcguide.browse");

    @SuppressWarnings("unchecked")
    @Override public void onInitializeClient() {
        if (!Boolean.getBoolean("mcguide.smoke") ||
                !FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize().endsWith("guide-smoke"))
            throw new IllegalStateException("Only run via the dedicated Gradle task");
        if (copy != null && (!production || !copy.matches("mcguide-qa-[a-f0-9-]{36}")
                || !FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize().getParent()
                        .getFileName().toString().startsWith("restart-")))
            throw new IllegalStateException("Only reopen a disposable copy of a production trial");
        if (visit && (copy != null || !FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize()
                .getParent().getFileName().toString().startsWith("visit-")))
            throw new IllegalStateException("Only reopen a disposable copy of the sample world");
        if (Boolean.getBoolean("mcguide.campaign") || Boolean.getBoolean("mcguide.randomcampaign")) {
            new CampaignAudit().register();
            return;
        }
        if (production)
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("ProductionTrial");
        if (Boolean.getBoolean("mcguide.builds"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanMechanisms");
        if (Boolean.getBoolean("mcguide.blueprints"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanInteraction");
        if (Boolean.getBoolean("mcguide.harvest"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanHarvest");
        if (Boolean.getBoolean("mcguide.assembly"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanAssembly");
        if (Boolean.getBoolean("mcguide.facing"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanFacing");
        if (Boolean.getBoolean("mcguide.order") || Boolean.getBoolean("mcguide.routeorder")
                || Boolean.getBoolean("mcguide.homeorder"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanOrder");
        if (Boolean.getBoolean("mcguide.homes"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanHomes");
        if (visit)
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanVisit");
        if (Boolean.getBoolean("mcguide.overlays"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanOverlays");
        if (Boolean.getBoolean("mcguide.structures"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("WorkshopStructures");
        if (Boolean.getBoolean("mcguide.linewatch"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("WorkshopLineWatch");
        if (Boolean.getBoolean("mcguide.survey"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("WorkshopField");
        if (Boolean.getBoolean("mcguide.workshopui"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("WorkshopVisit");
        if (Boolean.getBoolean("mcguide.gallery3") || Boolean.getBoolean("mcguide.motion"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("WorkshopGallery");
        if (Boolean.getBoolean("mcguide.workshop"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanWorkshop");
        if (Boolean.getBoolean("mcguide.projection"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanProjection");
        if (Boolean.getBoolean("mcguide.homefield"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanHomeField");
        if (Boolean.getBoolean("mcguide.transit"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanTransit");
        if (Boolean.getBoolean("mcguide.village"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanVillage");
        if (Boolean.getBoolean("mcguide.handbook"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanHandbook");
        if (Boolean.getBoolean("mcguide.routefield"))
            planTest = (java.util.function.Consumer<MinecraftClient>) PlanHook.load("PlanRouteField");
        if (Boolean.getBoolean("mcguide.soak")) soak = new SoakTest();
        if (Boolean.getBoolean("mcguide.extended")) addons = new AddonExercise();
        if (Boolean.getBoolean("mcguide.recovery")) recovery = new RecoveryExercise();
        if (Boolean.getBoolean("mcguide.redstone")) redstone = new RedstoneExercise();
        if (Boolean.getBoolean("mcguide.iron")) iron = new IronExercise();
        if (Boolean.getBoolean("mcguide.mobs")) mobs = new MobExercise();
        if (Boolean.getBoolean("mcguide.placements")) placements = new PlacementExercise();
        if (Boolean.getBoolean("mcguide.rejoin")) rejoin = new RejoinExercise(world);
        if (Boolean.getBoolean("mcguide.uninstall")) rejoin = RejoinExercise.uninstall();
        ClientTickEvents.END_CLIENT_TICK.register(this::run);
    }

    static void createWorld(MinecraftClient mc, String name) {
        LevelInfo level = new LevelInfo(name, GameMode.SURVIVAL, false, Difficulty.PEACEFUL,
                false, new GameRules(), DataConfiguration.SAFE_MODE);
        boolean strongholds = Boolean.getBoolean("mcguide.placements");
        mc.createIntegratedServerLoader().createAndStart(name, level, new GeneratorOptions(918236L, strongholds, false),
                registries -> registries.get(RegistryKeys.WORLD_PRESET)
                        .getOrThrow(strongholds ? WorldPresets.DEFAULT : WorldPresets.FLAT)
                        .createDimensionsRegistryHolder(), mc.currentScreen);
    }

    private void run(MinecraftClient mc) {
        if (++ticks > (production ? 2_000_000 : soak != null ? 45000 : iron != null || mobs != null || placements != null || planTest != null ? 19000 : 6000))
            throw new AssertionError("Timed out at " + frame + " on " + mc.currentScreen);
        if (!launched) {
            if (mc.currentScreen instanceof AccessibilityOnboardingScreen screen) {
                screen.close();
                return;
            }
            if (!(mc.currentScreen instanceof TitleScreen) || mc.getOverlay() != null) return;
            launched = true;
            mc.options.pauseOnLostFocus = false;
            mc.options.getViewDistance().setValue(Boolean.getBoolean("mcguide.homes") || Boolean.getBoolean("mcguide.overlays") || Boolean.getBoolean("mcguide.gallery3") ? 6 : production ? 5 : 3);
            mc.options.getSimulationDistance().setValue(production ? 6 : 5);
            mc.options.getMaxFps().setValue(production ? 10 : 30);
            mc.options.getGuiScale().setValue(Boolean.getBoolean("mcguide.compact") ? 3 : 2);
            mc.onResolutionChanged();
            if (copy != null || visit) {
                mc.createIntegratedServerLoader().start(visit ? "SongwanVillage" : copy, () -> {
                    throw new AssertionError("Could not reopen the trial copy");
                });
            } else if (rejoin == null || !rejoin.reopen(mc)) createWorld(mc, world);
            return;
        }
        if (rejoin != null) {
            rejoin.tick(mc);
            return;
        }
        if (mc.player == null || mc.world == null || mc.getServer() == null
                || mc.currentScreen instanceof DownloadingTerrainScreen || mc.getOverlay() != null) return;
        if (!mc.getServer().getSaveProperties().getLevelName().equals(world))
            throw new AssertionError("Unexpected world");
        if (waitingFor != null) {
            // Integrated-server chunk generation can take longer than several seconds on CI.
            if (!mc.world.getRegistryKey().equals(waitingFor)
                    || mc.player.squaredDistanceTo(100.5, waitingFor == World.END ? 50 : 110, .5) > .25
                    || !mc.world.getBlockState(mc.player.getBlockPos().down()).isOf(Blocks.OBSIDIAN)) return;
            waitingFor = null;
        }
        if (frame == 0) mc.getTutorialManager().setStep(TutorialStep.NONE);
        mc.getToastManager().clear();
        if (planTest != null && frame >= 50) {
            planTest.accept(mc);
            return;
        }
        if (soak != null && frame >= 50) {
            soak.tick(mc);
            return;
        }
        if (addons != null && frame >= 50) {
            addons.tick(mc);
            return;
        }
        if (recovery != null && frame >= 50) {
            recovery.tick(mc, this);
            return;
        }
        if (redstone != null && frame >= 50) {
            redstone.tick(mc);
            return;
        }
        if (iron != null && frame >= 50) {
            iron.tick(mc);
            return;
        }
        if (mobs != null && frame >= 50) {
            mobs.tick(mc);
            return;
        }
        if (placements != null && frame >= 50) {
            placements.tick(mc, this);
            return;
        }
        if (browse) browse(mc, frame + 1);
        switch (++frame) {
            case 50 -> capture(mc, "01-spawn");
            case 54, 106, 160, 210, 307, 537, 613, 690, 766 -> pressG();
            case 65 -> detail(mc, "wood.log", "02-open");
            case 70 -> {
                dismiss(mc);
                inventory(mc, new ItemStack(Items.STONE_PICKAXE));
            }
            case 117 -> detail(mc, "iron.mine", "03-stone");
            case 120 -> {
                dismiss(mc);
                inventory(mc, new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.IRON_INGOT, 2),
                        new ItemStack(Items.RAW_IRON), new ItemStack(Items.COAL), new ItemStack(Items.FURNACE));
            }
            case 171 -> detail(mc, "iron.place", "04-furnace");
            case 175 -> {
                dismiss(mc);
                inventory(mc, new ItemStack(Items.IRON_INGOT, 3), new ItemStack(Items.STICK, 2),
                        new ItemStack(Items.CRAFTING_TABLE));
            }
            case 221 -> detail(mc, "table.place", "05-recipe");
            case 225 -> {
                dismiss(mc);
                mc.options.getGuiScale().setValue(3);
                mc.onResolutionChanged();
                inventory(mc, new ItemStack(Items.IRON_PICKAXE));
            }
            case 262 -> {
                var current = new ClientObservation().read(mc);
                if (!current.has(Kind.MINE_DIAMOND) || current.has(Kind.MINE_OBSIDIAN)
                        || current.count(Kind.IRON_PICKAXE) != 1 || !current.canSmeltIron()) {
                    throw new AssertionError("Wrong hand or tool classification " + current);
                }
                capture(mc, "06-iron");
                KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_G, 0));
            }
            case 275 -> {
                if (!(mc.currentScreen instanceof GuideScreen guide) || guide.currentStep() == null
                        || guide.currentStep().id().contains("iron_pickaxe")) throw new AssertionError("Recipe repeated");
                capture(mc, "07-small");
                dismiss(mc);
            }
            case 305 -> mc.options.hudHidden = true;
            case 317 -> {
                click(mc, "选择目标");
                click(mc, "优先下矿");
                detail(mc, "done.MINING", "08-mining");
                dismiss(mc);
                mc.options.hudHidden = false;
                inventory(mc, new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.STONE_PICKAXE),
                        new ItemStack(Items.COAL), new ItemStack(Items.RAW_IRON));
            }
            case 326 -> {
                var server = mc.getServer();
                server.execute(() -> {
                    var player = server.getPlayerManager().getPlayerList().getFirst();
                    player.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
                    player.currentScreenHandler.sendContentUpdates();
                });
            }
            case 342 -> {
                if (!mc.player.getOffHandStack().isOf(Items.SHIELD))
                    throw new AssertionError("Test shield not yet synchronized");
                openFurnace(mc);
            }
            case 365 -> {
                var current = new ClientObservation().read(mc);
                if (current.furnace() == null || !current.furnace().inputEmpty()
                        || !current.has(Kind.SHIELD) || current.count(Kind.IRON_INGOT) != 2)
                    throw new AssertionError("Off-hand, hotbar or furnace data: " + current.bag() + " " + current.furnace());
                capture(mc, "09-smelt");
                feedFurnace(mc, 0, new ItemStack(Items.RAW_IRON));
            }
            case 390 -> {
                var f = new ClientObservation().read(mc).furnace();
                if (f.raw() != 1 || !f.fuelEmpty() || f.burning()) throw new AssertionError("Input not synchronized");
                capture(mc, "10-fuel");
                feedFurnace(mc, 1, new ItemStack(Items.COAL));
            }
            case 425 -> {
                var f = new ClientObservation().read(mc).furnace();
                if (!f.burning() || f.progress() < 1) throw new AssertionError("No smelting progress");
                capture(mc, "11-burning");
            }
            case 463 -> mc.currentScreen.close();
            case 490 -> {
                capture(mc, "12-closed");
                inventory(mc, new ItemStack(Items.ENDER_EYE, 2), new ItemStack(Items.ENDER_PEARL, 4),
                        new ItemStack(Items.BLAZE_ROD, 2));
            }
            case 546 -> {
                click(mc, "选择目标");
                click(mc, "开启末地门");
                click(mc, "登记空槽");
                click(mc, "6 格");
            }
            case 558 -> {
                detail(mc, "craft.blaze_powder", "13-eyes");
                if (((GuideScreen)mc.currentScreen).currentStep().batches() != 2)
                    throw new AssertionError("Incorrect blaze powder batches");
                dismiss(mc);
                inventory(mc, new ItemStack(Items.ENDER_EYE, 3), new ItemStack(Items.ENDER_PEARL, 4),
                        new ItemStack(Items.BLAZE_POWDER, 4));
            }
            case 627 -> {
                detail(mc, "craft.ender_eye", "14-pearls");
                if (((GuideScreen)mc.currentScreen).currentStep().batches() != 3)
                    throw new AssertionError("Wrong eye count");
                click(mc, "选择目标");
                click(mc, "挑战末影龙");
                dismiss(mc);
                travel(mc, World.NETHER);
            }
            case 702 -> {
                detail(mc, "nether.land", "15-nether");
                dismiss(mc);
                travel(mc, World.END);
            }
            case 760 -> capture(mc, "15b-end-hud");
            case 778 -> {
                detail(mc, "dragon.land", "16-end");
                click(mc, "已准备好");
            }
            case 784 -> {
                detail(mc, "dragon.crystal", "16b-crystals");
                click(mc, "下一步");
            }
            case 790 -> {
                detail(mc, "dragon.fight", "17-dragon");
                click(mc, "已击败龙");
                dismiss(mc);
            }
            case 810 -> pressG();
            case 820 -> {
                detail(mc, "done.DRAGON", "18-done");
                click(mc, "选择目标");
            }
            case 828 -> {
                capture(mc, "19-goals");
                click(mc, "修建小屋");
            }
            case 836 -> {
                detail(mc, "build.plan", "20-build");
                click(mc, "下一步");
                click(mc, "偏好设置");
            }
            case 844 -> {
                click(mc, "完全静默 · 关");
                click(mc, "提示位置 · 左上");
            }
            case 852 -> {
                capture(mc, "21-options");
                dismiss(mc);
            }
            case 870 -> {
                capture(mc, "22-silent");
                System.out.println("MCGUIDE SMOKE PASS " + world);
                mc.scheduleStop();
            }
        }
    }

    // Read several different projects during the same trace, without changing a checkpoint or tracking.
    private static void browse(MinecraftClient mc, int tick) {
        switch (tick) {
            case 26, 135, 184, 505, 585 ->
                    KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_B, 0));
            case 34 -> click(mc, "自然刷怪塔");
            case 80 -> KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_J, 0));
            case 87 -> {
                click(mc, "建筑与构件 · 36 图");
                click(mc, "屋顶生成器");
                click(mc, "飞檐");
                click(mc, "宽度 + 2");
                click(mc, "进深 + 2");
                click(mc, "查看图纸");
                click(mc, "看剖面");
            }
            case 92 -> {
                click(mc, "主页");
                click(mc, "基地规划");
                click(mc, "综合工业区");
                click(mc, "基地分区");
                click(mc, "额外间距 0");
                click(mc, "备料");
                click(mc, "只看缺口");
            }
            case 98 -> {
                click(mc, "主页");
                click(mc, "红石学院");
                click(mc, "从第一课开始");
                click(mc, "A  关");
                click(mc, "关闭");
                System.out.println("MCGUIDE BROWSE workshop");
            }
            case 36 -> {
                click(mc, "目录");
                click(mc, "下界交通");
                click(mc, "地狱门与交通枢纽");
                click(mc, "坐标工具");
                click(mc, "线路用料");
            }
            case 39 -> click(mc, "返回工程");
            case 143 -> {
                click(mc, "红石入门");
                click(mc, "单炉自动熔炉");
                click(mc, "备料");
            }
            case 145 -> {
                click(mc, "目录");
                click(mc, "实用建筑");
                click(mc, "拱顶温室");
                click(mc, "看成品");
                click(mc, "看室内");
            }
            case 149 -> {
                click(mc, "返回");
                System.out.println("MCGUIDE BROWSE glasshouse");
            }
            case 192 -> {
                click(mc, "三村民恐慌型刷铁机");
                click(mc, "排错");
            }
            case 194 -> {
                click(mc, "目录");
                click(mc, "村民交易");
                click(mc, "图书管理员与修补");
                click(mc, "职业手册");
                click(mc, "选书补货");
            }
            case 197 -> click(mc, "返回工程");
            case 513 -> {
                click(mc, "生产与仓储");
                click(mc, "漏斗分类仓库");
                click(mc, "读数与图纸");
                click(mc, "查看参考布局");
            }
            case 593 -> {
                click(mc, "苦力怕火药塔");
                click(mc, "现场");
            }
            case 41, 150, 199, 520, 600 -> {
                click(mc, "返回游戏");
                System.out.println("MCGUIDE BROWSE " + tick);
            }
        }
    }

    public static void pressG() {
        KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_G, 0));
    }

    public static void click(MinecraftClient mc, String label) {
        for (var child : mc.currentScreen.children()) {
            if (child instanceof PressableWidget button && button.active && button.getMessage().getString().equals(label)) {
                button.onPress();
                return;
            }
        }
        throw new AssertionError("Missing action " + label + " in " + mc.currentScreen);
    }

    void travel(MinecraftClient mc, RegistryKey<World> dimension) {
        waitingFor = dimension;
        var server = mc.getServer();
        server.execute(() -> {
            var destination = server.getWorld(dimension);
            var player = server.getPlayerManager().getPlayerList().getFirst();
            var pos = new BlockPos(100, dimension == World.END ? 50 : 110, 0);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                destination.setBlockState(pos.add(dx, -1, dz), Blocks.OBSIDIAN.getDefaultState());
                for (int dy = 0; dy < 3; dy++)
                    destination.setBlockState(pos.add(dx, dy, dz), Blocks.AIR.getDefaultState());
            }
            player.teleport(destination, 100.5, pos.getY(), 0.5, 90, 0);
        });
    }

    static void openFurnace(MinecraftClient mc) {
        var server = mc.getServer();
        server.execute(() -> {
            var player = server.getPlayerManager().getPlayerList().getFirst();
            var world = server.getOverworld();
            var pos = player.getBlockPos().east();
            world.setBlockState(pos, Blocks.FURNACE.getDefaultState());
            player.openHandledScreen((FurnaceBlockEntity)world.getBlockEntity(pos));
        });
    }

    static void feedFurnace(MinecraftClient mc, int slot, ItemStack stack) {
        var server = mc.getServer();
        server.execute(() -> {
            var player = server.getPlayerManager().getPlayerList().getFirst();
            var pos = player.getBlockPos().east();
            ((FurnaceBlockEntity)server.getOverworld().getBlockEntity(pos)).setStack(slot, stack);
            player.currentScreenHandler.sendContentUpdates();
        });
    }

    public static void inventory(MinecraftClient mc, ItemStack... content) {
        var server = mc.getServer();
        server.execute(() -> {
            var player = server.getPlayerManager().getPlayerList().getFirst();
            var bag = player.getInventory();
            bag.clear();
            for (int i = 0; i < content.length; i++) bag.setStack(i, content[i]);
            player.currentScreenHandler.sendContentUpdates();
        });
    }

    public static void dismiss(MinecraftClient mc) {
        if (!mc.currentScreen.keyPressed(GLFW.GLFW_KEY_G, 0, 0) || mc.currentScreen != null)
            throw new AssertionError("G should close handbook");
    }

    public static Step checkHandbook(MinecraftClient mc, String expected) {
        if (!(mc.currentScreen instanceof GuideScreen guide)) throw new AssertionError("No handbook: " + mc.currentScreen);
        if (guide.currentStep() == null || !guide.currentStep().id().equals(expected))
            throw new AssertionError("Expected " + expected + ", got " + guide.currentStep());
        return guide.currentStep();
    }

    private static void detail(MinecraftClient mc, String expected, String name) {
        capture(mc, name);
        var step = checkHandbook(mc, expected);
        System.out.println("MCGUIDE CHECK " + expected);
        // Deterministic trace for comparing a bare installation with inactive add-ons.
        System.out.println("MCGUIDE TRACE " + step);
    }

    public static void capture(MinecraftClient mc, String name) {
        try (var image = ScreenshotRecorder.takeScreenshot(mc.getFramebuffer())) {
            var target = mc.runDirectory.toPath().resolve("captures");
            Files.createDirectories(target);
            image.writeTo(target.resolve(name + ".png"));
        } catch (IOException ex) {
            throw new AssertionError(ex);
        }
    }
}
