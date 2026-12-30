package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.Profile;
import io.github.smallling.mcguide.guide.Profile.Mark;
import io.github.smallling.mcguide.guide.Step;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screen.CreditsScreen;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;

/**
 * Observe a played survival campaign. No item fixtures, simulated facts, game commands or timeout.
 * This has its own event handler so no step of the superflat smoke scenario can run here.
 */
final class CampaignAudit {
    private static final long FIXED_SEED = 3125476L;
    private final boolean blind = Boolean.getBoolean("mcguide.randomcampaign");
    private long seed;
    private static final Set<Mark> REQUIRED = EnumSet.of(Mark.STONE_TOOLS, Mark.IRON_TOOLS,
            Mark.NETHER, Mark.FORTRESS, Mark.STRONGHOLD, Mark.END, Mark.DRAGON);
    private final Profile advancements = new Profile();
    private final String name = "mcguide-survival-" + UUID.randomUUID();
    private final Path log = FabricLoader.getInstance().getGameDir().resolve(name + ".tsv");
    private boolean launched, started, alive = true, credits, returned, recorded;
    private int tick, deaths, settled;
    private String previous = "";

    void register() {
        if (FabricLoader.getInstance().isModLoaded("mcguide_projects")
                || FabricLoader.getInstance().isModLoaded("mcguide_questions"))
            throw new IllegalStateException("Campaign requires the core mod alone");
        ClientTickEvents.END_CLIENT_TICK.register(this::run);
    }

    private String seedRecord() {
        if (!blind) return "seed=" + seed;
        try {
            byte[] bytes = (name + "\n" + seed).getBytes(StandardCharsets.UTF_8);
            return "random-sha256=" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private void launch(MinecraftClient mc) {
        if (mc.currentScreen instanceof AccessibilityOnboardingScreen screen) {
            screen.close();
            return;
        }
        if (!(mc.currentScreen instanceof TitleScreen) || mc.getOverlay() != null) return;
        launched = true;
        mc.options.pauseOnLostFocus = false;
        mc.options.getViewDistance().setValue(5);
        mc.options.getSimulationDistance().setValue(5);
        mc.options.getMaxFps().setValue(30);
        mc.options.getGuiScale().setValue(2);
        mc.onResolutionChanged();
        var level = new LevelInfo(name, GameMode.SURVIVAL, false, Difficulty.EASY, false,
                new GameRules(), DataConfiguration.SAFE_MODE);
        seed = blind ? new SecureRandom().nextLong() : FIXED_SEED;
        write("# " + name + " " + seedRecord() + " survival easy structures=true cheats=false bonusChest=false");
        mc.createIntegratedServerLoader().createAndStart(name, level, new GeneratorOptions(seed, true, false),
                registries -> registries.get(RegistryKeys.WORLD_PRESET).getOrThrow(WorldPresets.DEFAULT)
                        .createDimensionsRegistryHolder(), mc.currentScreen);
        write("tick\tworldTime\tdimension\tdeaths\tadvancements\trods\tpowder\tpearls\teyes\thint\taction\tcount");
    }

    private void run(MinecraftClient mc) {
        if (recorded) return;
        if (!launched) {
            launch(mc);
            return;
        }
        if (mc.currentScreen instanceof CreditsScreen && !credits) {
            credits = true;
            write("# credits");
        }
        if (mc.player == null || mc.world == null || mc.getServer() == null
                || mc.interactionManager == null || mc.getNetworkHandler() == null
                || mc.currentScreen instanceof DownloadingTerrainScreen || mc.getOverlay() != null) return;
        var save = mc.getServer().getSaveProperties();
        if (!save.getLevelName().equals(name) || save.areCommandsAllowed()
                || save.getGeneratorOptions().getSeed() != seed
                || save.getGameMode() != GameMode.SURVIVAL || save.getDifficulty() != Difficulty.EASY
                || save.getGameRules().getBoolean(GameRules.KEEP_INVENTORY)
                || mc.interactionManager.getCurrentGameMode() != GameMode.SURVIVAL)
            throw new AssertionError("Campaign save or rules changed");
        if (mc.isPaused()) return;
        if (!started) {
            if (!mc.world.getRegistryKey().equals(World.OVERWORLD) || !mc.player.getInventory().isEmpty())
                throw new AssertionError("Expected an empty start in the Overworld");
            started = true;
            write("# empty inventory");
        }
        tick++;
        if (alive && !mc.player.isAlive()) deaths++;
        alive = mc.player.isAlive();
        Advancements.observe(mc.getNetworkHandler().getAdvancementHandler(), advancements);
        Step step = GuideClient.currentHint();
        String state = mc.world.getRegistryKey().getValue().getPath() + "\t" + deaths + "\t" + advancements.marks()
                + "\t" + count(mc, Items.BLAZE_ROD) + "\t" + count(mc, Items.BLAZE_POWDER)
                + "\t" + count(mc, Items.ENDER_PEARL) + "\t" + count(mc, Items.ENDER_EYE)
                + "\t" + (step == null ? "-\t-\t-" : step.id() + "\t" + step.action() + "\t" + step.count());
        if (!state.equals(previous)) {
            write(tick + "\t" + mc.world.getTime() + "\t" + state);
            previous = state;
        }
        if (mc.world.getRegistryKey().equals(World.END) && advancements.knows(Mark.DRAGON)) returned = true;
        if (returned && credits && mc.world.getRegistryKey().equals(World.OVERWORLD)
                && advancements.marks().containsAll(REQUIRED) && alive && mc.currentScreen == null && step == null) {
            if (++settled >= 60) {
                recorded = true;
                if (blind) write("# reveal seed=" + seed);
                write("# MCGUIDE CAMPAIGN PASS deaths=" + deaths + " tick=" + tick);
            }
        } else settled = 0;
    }

    private static int count(MinecraftClient mc, Item item) {
        return mc.player.getInventory().count(item);
    }

    private void write(String line) {
        System.out.println("MCGUIDE CAMPAIGN " + line);
        try {
            Files.writeString(log, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
