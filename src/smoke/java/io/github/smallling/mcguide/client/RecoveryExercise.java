package io.github.smallling.mcguide.client;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameRules;

import static io.github.smallling.mcguide.client.SmokeClient.*;

/** Real client death/respawn packets and synchronized fire status, in the disposable QA world only. */
final class RecoveryExercise {
    private int tick, wait, deaths;
    private boolean dying, requested;

    void tick(MinecraftClient mc) {
        if (dying) {
            if (++wait > 400) throw new AssertionError("Respawn timeout " + deaths + " " + mc.currentScreen);
            if (!requested && mc.currentScreen instanceof DeathScreen && wait > 25) {
                requested = true;
                mc.player.requestRespawn();
            } else if (requested && mc.player.isAlive()) {
                if (mc.currentScreen instanceof DeathScreen) mc.setScreen(null);
                dying = false;
                System.out.println("MCGUIDE RESPAWN " + deaths);
            }
            return;
        }
        switch (++tick) {
            case 1 -> pressG();
            case 13 -> {
                click(mc, "选择目标");
                click(mc, "优先下矿");
                dismiss(mc);
                inventory(mc, new ItemStack(Items.STONE_PICKAXE));
            }
            case 45 -> {
                hint("iron.mine");
                var server = mc.getServer();
                server.execute(() -> server.getPlayerManager().getPlayerList().getFirst().setOnFireForTicks(65));
            }
            case 70 -> {
                hint("danger.fire");
                capture(mc, "r01-fire");
                inventory(mc, new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.SHIELD));
            }
            case 100 -> hint("danger.fire");
            case 205 -> pressG();
            case 214 -> {
                detail(mc, "done.MINING");
                click(mc, "选择目标");
                click(mc, "修建小屋");
                dismiss(mc);
            }
            case 244 -> {
                hint("build.plan");
                mc.options.hudHidden = true;
            }
            case 255 -> {
                capture(mc, "r02-hidden");
                mc.options.hudHidden = false;
                move(mc);
            }
            case 292 -> kill(mc, true);
            case 337 -> {
                if (!mc.player.getInventory().contains(new ItemStack(Items.IRON_PICKAXE)))
                    throw new AssertionError("KEEP_INVENTORY did not retain iron pickaxe");
                hint("build.plan");
                capture(mc, "r03-keep");
                move(mc);
            }
            case 384 -> kill(mc, false);
            case 425 -> {
                if (!mc.player.getInventory().isEmpty()) throw new AssertionError("Expected ordinary inventory loss");
                hint("recover.choose");
                pressG();
            }
            case 434 -> {
                detail(mc, "recover.choose");
                capture(mc, "r04-loss");
                click(mc, "取回物品");
                detail(mc, "recover.travel");
                click(mc, "就地补给");
                if (!((GuideScreen)mc.currentScreen).currentStep().choices()
                        .contains(io.github.smallling.mcguide.guide.Step.Choice.RESUME))
                    throw new AssertionError("Original goal no longer available");
                dismiss(mc);
                inventory(mc, new ItemStack(Items.IRON_PICKAXE));
            }
            case 470 -> {
                hint("build.plan");
                capture(mc, "r05-resume");
                System.out.println("MCGUIDE RECOVERY PASS");
                mc.scheduleStop();
            }
        }
    }

    private static void hint(String expected) {
        var step = GuideClient.currentHint();
        if (step == null || !step.id().equals(expected)) throw new AssertionError("Expected " + expected + " got " + step);
        System.out.println("MCGUIDE RECOVERY " + expected);
    }

    private static void detail(MinecraftClient mc, String expected) {
        if (!(mc.currentScreen instanceof GuideScreen view) || view.currentStep() == null || !view.currentStep().id().equals(expected))
            throw new AssertionError("Expected " + expected + " got " + mc.currentScreen);
        System.out.println("MCGUIDE DETAIL " + expected);
    }

    private static void move(MinecraftClient mc) {
        var server = mc.getServer();
        server.execute(() -> {
            var world = server.getOverworld();
            var player = server.getPlayerManager().getPlayerList().getFirst();
            // Keep dropped items far enough from the spawn point to avoid an accidental pickup.
            var base = new BlockPos(48, 80, 0);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
                world.setBlockState(base.add(x, -1, z), Blocks.STONE.getDefaultState());
            player.teleport(world, 48.5, 80, .5, 0, 0);
        });
    }

    private void kill(MinecraftClient mc, boolean keep) {
        deaths++;
        wait = 0;
        dying = true;
        requested = false;
        var server = mc.getServer();
        server.execute(() -> {
            server.getGameRules().get(GameRules.KEEP_INVENTORY).set(keep, server);
            server.getPlayerManager().getPlayerList().getFirst().kill();
        });
    }
}
