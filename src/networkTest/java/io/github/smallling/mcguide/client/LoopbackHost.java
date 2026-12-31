package io.github.smallling.mcguide.client;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.block.EndPortalFrameBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.SynchronizeRecipesS2CPacket;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.NetworkTest.*;

/** The default host has no guide. All world mutations run on the server thread. */
final class LoopbackHost implements Consumer<MinecraftClient> {
    private final String name = "mcguide-network-" + UUID.randomUUID();
    private boolean launched, opening, stopping;
    private volatile int visit;
    private volatile boolean finished;
    private volatile MinecraftServer active;
    private int request, waiting;
    private boolean leaving;

    // Acknowledgements can wait for the local client, without blocking either game thread.
    private record Pending(String key, String task) {}
    private final LocalGuideChecks local;
    private volatile Pending pending;

    LoopbackHost(LocalGuideChecks local) {
        this.local = local;
        ServerTickEvents.END_SERVER_TICK.register(this::serverTick);
    }

    private String level() { return name + (visit == 1 ? "-b" : "-a"); }

    @Override public void accept(MinecraftClient mc) {
        if (stopping) return;
        Pending check = pending;
        if (check != null) {
            if (local.verify(mc, visit, check.task())) {
                pending = null;
                write(check.key() + ".reply", check.task());
            }
            return;
        }
        if (finished) {
            if (visit == VISITS - 1) {
                System.out.println("MCGUIDE NETWORK HOST PASS");
                stopping = true;
                mc.scheduleStop();
                return;
            }
            active = null;
            leave(mc);
            visit++;
            launched = opening = finished = false;
            return;
        }
        if (!launched) {
            if (!(mc.currentScreen instanceof TitleScreen) || mc.getOverlay() != null || mc.getServer() != null) return;
            launched = true;
            var loader = mc.createIntegratedServerLoader();
            if (visit == 2) {
                loader.start(level(), () -> { throw new AssertionError("Could not reopen A"); });
            } else {
                LevelInfo info = new LevelInfo(level(), GameMode.SURVIVAL, false, Difficulty.PEACEFUL,
                        false, new GameRules(), DataConfiguration.SAFE_MODE);
                loader.createAndStart(level(), info, new GeneratorOptions(8104L + visit, false, false),
                        registry -> registry.get(RegistryKeys.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                                .createDimensionsRegistryHolder(), mc.currentScreen);
            }
            return;
        }
        if (opening || mc.player == null || mc.world == null || mc.getServer() == null
                || mc.currentScreen instanceof DownloadingTerrainScreen || mc.getOverlay() != null) return;
        var server = mc.getServer();
        require(level().equals(server.getSavePath(WorldSavePath.ROOT).normalize().getFileName().toString()),
                "Wrong test world");
        if (local != null && !local.preferences(mc, visit)) return;
        opening = true;
        server.execute(() -> listen(server));
    }

    private void listen(MinecraftServer server) {
        request = waiting = 0;
        leaving = false;
        try {
            InetAddress loopback = InetAddress.getByName("127.0.0.1");
            int port;
            try (var probe = new ServerSocket(0, 1, loopback)) {
                port = probe.getLocalPort();
            }
            // Two offline test names. Never broadcast to LAN or accept non-loopback connections.
            server.setOnlineMode(false);
            server.getNetworkIo().bind(loopback, port);
            var world = server.getOverworld();
            world.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false, server);
            world.setTimeOfDay(1500L);
            platform(world);
            // Generate B's landing pad before giving the guest a port. Generating it on demand
            // can consume the whole vanilla TCP timeout on a busy machine.
            if (visit == 1) platform(server.getWorld(World.NETHER));
            world.setBlockState(CHEST, Blocks.CHEST.getDefaultState());
            for (var frame : new BlockPos[]{LEFT, RIGHT, OTHER})
                world.setBlockState(frame, Blocks.END_PORTAL_FRAME.getDefaultState());
            var host = server.getPlayerManager().getPlayer(HOST);
            require(host != null, "Local player missing");
            // Keep the instrumented host looking away from the nearby portal frame.
            host.teleport(world, -3.5, 85, .5, local == null ? -90 : 90, 34);
            give(host, new ItemStack(Items.ENDER_EYE, 16), new ItemStack(Items.DIAMOND_PICKAXE));
            System.out.printf("MCGUIDE NETWORK LISTEN visit=%d level=%s loopback=true guide=%s%n",
                    visit, level(), local != null);
            // Publish only after clearing the previous visit's leave flag on this thread.
            active = server;
            write("port-" + visit, Integer.toString(port));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void platform(ServerWorld world) {
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            var pos = HOME.add(x, 0, z);
            world.setBlockState(pos.down(), Blocks.STONE.getDefaultState());
            for (int i = 0; i < 4; i++) world.setBlockState(pos.up(i), Blocks.AIR.getDefaultState());
        }
    }

    private static void give(ServerPlayerEntity player, ItemStack... items) {
        var inv = player.getInventory();
        inv.clear();
        for (int i = 0; i < items.length; i++) inv.setStack(i, items[i]);
        inv.markDirty();
        player.playerScreenHandler.sendContentUpdates();
    }

    private void serverTick(MinecraftServer server) {
        if (active != server || finished || pending != null) return;
        var players = server.getPlayerManager();
        if (leaving) {
            if (players.getCurrentPlayerCount() == 1 && players.getPlayer(GUEST) == null) finished = true;
            return;
        }
        String key = visit + "-" + request;
        String task = read(key + ".request");
        if (task == null || players.getPlayer(GUEST) == null) return;
        var guest = players.getPlayer(GUEST);
        var host = players.getPlayer(HOST);
        require(host != null && host != guest && players.getCurrentPlayerCount() == 2, "Expected two players");
        var world = server.getOverworld();
        var chest = (ChestBlockEntity) world.getBlockEntity(CHEST);
        // Test coordination files can arrive before the actual TCP inventory or placement packet.
        boolean processed = switch (task) {
            case "stored" -> chest != null && chest.count(Items.ENDER_EYE) == 16;
            case "freed" -> chest != null && chest.count(Items.BONE) == 23 * 64
                    && guest.getInventory().count(Items.BONE) == 4 * 64;
            case "retrieved" -> guest.getInventory().count(Items.ENDER_EYE) == 16;
            case "placed" -> filled(world, RIGHT);
            case "brake-check" -> world.getBlockState(BRAKE.up()).isOf(Blocks.POWERED_RAIL)
                    && world.getBlockState(BRAKE.up()).get(Properties.POWERED)
                    && guest.getInventory().count(Items.POWERED_RAIL) == 0;
            case "recover-drops" -> !droppedEyes(world).isEmpty();
            default -> true;
        };
        if (!processed && ++waiting < 200) return;
        waiting = 0;
        switch (task) {
            case "ready" -> {
                var connections = server.getNetworkIo().getConnections();
                synchronized (connections) {
                    delayIncoming(connections.stream().filter(c -> !c.isLocal() && c.isOpen())
                            .findFirst().orElseThrow());
                }
                guest.changeGameMode(GameMode.SURVIVAL);
                guest.teleport(world, .5, 85, .5, 0, 65);
                // Death drops scatter. An adjacent respawn can pick up all 14 eyes before the first check.
                for (int x = 10; x <= 14; x++) for (int z = -2; z <= 2; z++)
                    world.setBlockState(HOME.add(x, -1, z), Blocks.STONE.getDefaultState());
                guest.setSpawnPoint(World.OVERWORLD, HOME.east(12), 0, true, false);
                give(guest);
                require(host.getInventory().count(Items.ENDER_EYE) == 16, "Wrong host loadout");
            }
            case "iron" -> give(guest, new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.RAW_IRON),
                    new ItemStack(Items.COAL), new ItemStack(Items.FURNACE));
            case "missing", "restored" -> {
                var recipes = server.getRecipeManager().values();
                if (task.equals("missing")) recipes = recipes.stream().filter(entry ->
                        !entry.id().equals(Identifier.ofVanilla("iron_ingot_from_smelting_raw_iron"))).toList();
                guest.networkHandler.sendPacket(new SynchronizeRecipesS2CPacket(recipes));
            }
            case "eyes" -> give(guest, new ItemStack(Items.ENDER_EYE, 16));
            case "stored" -> require(chest != null && chest.count(Items.ENDER_EYE) == 16
                    && guest.getInventory().count(Items.ENDER_EYE) == 0, "Storage not confirmed by server");
            case "retrieved" -> require(chest != null && chest.isEmpty()
                    && guest.getInventory().count(Items.ENDER_EYE) == 16, "Retrieval not confirmed by server");
            case "other-player" -> {
                var hit = new BlockHitResult(Vec3d.ofCenter(OTHER), Direction.UP, OTHER, false);
                host.interactionManager.interactBlock(host, world, host.getMainHandStack(), Hand.MAIN_HAND, hit);
                require(filled(world, OTHER) && host.getInventory().count(Items.ENDER_EYE) == 15
                        && guest.getInventory().count(Items.ENDER_EYE) == 16, "Host placement failed");
            }
            case "placed" -> require(filled(world, LEFT) && filled(world, RIGHT)
                    && guest.getInventory().count(Items.ENDER_EYE) == 14, "Guest placements not confirmed by server");
            case "spectator" -> guest.changeGameMode(GameMode.SPECTATOR);
            case "adventure" -> guest.changeGameMode(GameMode.ADVENTURE);
            case "creative" -> guest.changeGameMode(GameMode.CREATIVE);
            case "survival" -> guest.changeGameMode(GameMode.SURVIVAL);
            case "death-pad" -> {
                // Keep the real drop available on rejoining A, away from both login and respawn.
                for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++)
                    world.setBlockState(DEATH_PAD.add(x, -1, z), Blocks.STONE.getDefaultState());
                guest.teleport(world, DEATH_PAD.getX() + .5, 85, .5, 0, 65);
            }
            case "death" -> {
                require(guest.getBlockPos().equals(DEATH_PAD), "Wrong test death point");
                require(guest.getInventory().count(Items.ENDER_EYE) == 14, "Missing pre-death items");
                guest.kill();
            }
            case "recover-drops" -> {
                var drops = droppedEyes(world);
                require(visit == 2 && guest.getInventory().count(Items.ENDER_EYE) == 0
                        && drops.size() == 1 && drops.getFirst().getStack().getCount() == 14, "Original drop missing");
                var drop = drops.getFirst();
                guest.teleport(world, drop.getX(), 85, drop.getZ(), 0, 65);
            }
            case "recovered" -> {
                require(droppedEyes(world).isEmpty() && guest.getInventory().count(Items.ENDER_EYE) == 14,
                        "The original stack was not recovered");
                guest.teleport(world, .5, 85, .5, 0, 90);
            }
            case "nether" -> guest.teleport(server.getWorld(World.NETHER), .5, 85, .5, 0, 65);
            case "trail-bend" -> guest.teleport(server.getWorld(World.NETHER), -3.5, 85, 3.5, 0, 65);
            case "hide-coords", "show-coords" ->
                    world.getGameRules().get(GameRules.REDUCED_DEBUG_INFO).set(task.equals("hide-coords"), server);
            case "return" -> guest.teleport(world, .5, 85, .5, 0, 65);
            case "tower-end", "tower-exit", "tower-limit", "tower-edge", "tower-near",
                    "tower-far", "tower-reverse" -> {
                if (task.equals("tower-limit")) server.setDifficulty(Difficulty.NORMAL, true);
                var spot = station(task);
                world.setBlockState(BlockPos.ofFloored(spot).down(), Blocks.STONE.getDefaultState());
                guest.teleport(world, spot.x, spot.y, spot.z, 0, 90);
            }
            case "stock-near" -> {
                require(visit == 1 && chest != null && chest.isEmpty(), "Expected empty chest in B");
                guest.teleport(world, .5, 85, .5, 0, 35);
                // This is an inventory fixture, completely separate from the timed production trials.
                for (int i = 0; i < 24; i++) chest.setStack(i, new ItemStack(Items.BONE, 64));
            }
            case "stock-partial", "stock-full" -> {
                require(visit == 1 && chest != null && guest.currentScreenHandler != guest.playerScreenHandler,
                        "Expected guest to be viewing the chest");
                for (int i = 24; i < 27; i++)
                    chest.setStack(i, new ItemStack(Items.BONE, i == 26 && task.equals("stock-partial") ? 1 : 64));
                guest.currentScreenHandler.sendContentUpdates();
            }
            case "freed" -> require(processed, "Four stacks must reach the guest");
            case "peaceful" -> server.setDifficulty(Difficulty.PEACEFUL, true);
            case "brake-pad" -> {
                require(visit == 1 && world.getBlockState(BRAKE).isAir(), "Expected a clear site in B");
                guest.teleport(world, BRAKE.getX() + .5, BRAKE.getY(), -2.5, 0, 28.4f);
            }
            case "brake-feed" -> {
                give(guest, new ItemStack(Items.POWERED_RAIL));
                for (int z = -3; z <= 2; z++)
                    world.setBlockState(BRAKE.add(0, 0, z), Blocks.STONE_BRICKS.getDefaultState());
                world.setBlockState(BRAKE, Blocks.REDSTONE_BLOCK.getDefaultState());
                guest.teleport(world, BRAKE.getX() + .5, BRAKE.getY() + 1, -2.5, 0, 28.4f);
            }
            case "brake-check" -> require(processed, "Guest did not place the powered brake rail");
            case "brake-off" -> world.setBlockState(BRAKE, Blocks.STONE_BRICKS.getDefaultState());
            case "leave" -> {
                give(guest);
                leaving = true;
            }
            default -> throw new AssertionError("Unexpected request " + task);
        }
        System.out.printf("MCGUIDE NETWORK HOST %s %s players=2 eyes=%d%n",
                key, task, guest.getInventory().count(Items.ENDER_EYE));
        request++;
        if (local != null && LocalGuideChecks.probe(task)) pending = new Pending(key, task);
        else write(key + ".reply", task);
    }

    private static List<? extends ItemEntity> droppedEyes(ServerWorld world) {
        return world.getEntitiesByType(EntityType.ITEM, item -> item.isAlive() && item.getStack().isOf(Items.ENDER_EYE));
    }

    private static boolean filled(ServerWorld world, BlockPos pos) {
        return world.getBlockState(pos).get(EndPortalFrameBlock.EYE);
    }
}
