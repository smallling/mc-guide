package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.Kind;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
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
    private final String world = "mcguide-qa-" + UUID.randomUUID();
    private boolean launched;
    private int ticks;
    private int frame;

    @Override public void onInitializeClient() {
        if (!FabricLoader.getInstance().isDevelopmentEnvironment() || !Boolean.getBoolean("mcguide.smoke"))
            throw new IllegalStateException("Only run via the dedicated Gradle task");
        ClientTickEvents.END_CLIENT_TICK.register(this::run);
    }

    private void run(MinecraftClient mc) {
        if (++ticks > 4000) throw new AssertionError("Timed out at " + frame + " on " + mc.currentScreen);
        if (!launched) {
            if (mc.currentScreen instanceof AccessibilityOnboardingScreen screen) {
                screen.close();
                return;
            }
            if (!(mc.currentScreen instanceof TitleScreen) || mc.getOverlay() != null) return;
            launched = true;
            mc.options.pauseOnLostFocus = false;
            mc.options.getViewDistance().setValue(3);
            mc.options.getSimulationDistance().setValue(5);
            mc.options.getMaxFps().setValue(30);
            mc.options.getGuiScale().setValue(2);
            mc.onResolutionChanged();
            LevelInfo level = new LevelInfo(world, GameMode.SURVIVAL, false, Difficulty.PEACEFUL,
                    false, new GameRules(), DataConfiguration.SAFE_MODE);
            mc.createIntegratedServerLoader().createAndStart(world, level, new GeneratorOptions(918236L, false, false),
                    registries -> registries.get(RegistryKeys.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                            .createDimensionsRegistryHolder(), mc.currentScreen);
            return;
        }
        if (mc.player == null || mc.world == null || mc.getServer() == null
                || mc.currentScreen instanceof DownloadingTerrainScreen || mc.getOverlay() != null) return;
        if (!mc.getServer().getSaveProperties().getLevelName().equals(world))
            throw new AssertionError("Unexpected world");
        switch (++frame) {
            case 50 -> capture(mc, "01-spawn");
            case 54, 106, 160, 210 -> KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_G, 0));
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
            case 298 -> {
                System.out.println("MCGUIDE SMOKE PASS " + world);
                mc.scheduleStop();
            }
        }
    }

    private static void inventory(MinecraftClient mc, ItemStack... content) {
        var server = mc.getServer();
        server.execute(() -> {
            var player = server.getPlayerManager().getPlayerList().getFirst();
            var bag = player.getInventory();
            bag.clear();
            for (int i = 0; i < content.length; i++) bag.setStack(i, content[i]);
            player.currentScreenHandler.sendContentUpdates();
        });
    }

    private static void dismiss(MinecraftClient mc) {
        if (!mc.currentScreen.keyPressed(GLFW.GLFW_KEY_G, 0, 0) || mc.currentScreen != null)
            throw new AssertionError("G should close handbook");
    }

    private static void detail(MinecraftClient mc, String expected, String name) {
        capture(mc, name);
        if (!(mc.currentScreen instanceof GuideScreen guide)) throw new AssertionError("No handbook: " + mc.currentScreen);
        if (guide.currentStep() == null || !guide.currentStep().id().equals(expected))
            throw new AssertionError("Expected " + expected + ", got " + guide.currentStep());
        System.out.println("MCGUIDE CHECK " + expected);
    }

    private static void capture(MinecraftClient mc, String name) {
        try (var image = ScreenshotRecorder.takeScreenshot(mc.getFramebuffer())) {
            var target = mc.runDirectory.toPath().resolve("captures");
            Files.createDirectories(target);
            image.writeTo(target.resolve(name + ".png"));
        } catch (IOException ex) {
            throw new AssertionError(ex);
        }
    }
}
