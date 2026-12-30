package io.github.smallling.mcguide.client;

import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;

import static io.github.smallling.mcguide.client.SmokeClient.*;

/** Real client death/respawn packets and synchronized fire status, in the disposable QA world only. */
final class RecoveryExercise {
    private int tick, wait, deaths, syncTicks;
    private boolean dying, requested;
    private BlockPos roof;

    void tick(MinecraftClient mc, SmokeClient smoke) {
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
        // Start the deadline once the client's copy of the server-side input has arrived.
        // Never wait on the guide's recommendation, which is what this test measures.
        boolean pending = switch (tick) {
            case 464 -> mc.world.getDifficulty() != Difficulty.EASY || !mc.world.isSkyVisible(mc.player.getBlockPos())
                    || mc.player.getInventory().count(Items.SHIELD) != 1
                    || !mc.player.getInventory().getStack(0).isOf(Items.IRON_PICKAXE);
            case 800 -> !mc.player.getInventory().getStack(0).isOf(Items.DIAMOND_PICKAXE);
            case 575, 730 -> mc.world.isSkyVisible(mc.player.getBlockPos());
            case 610, 765 -> !mc.world.isSkyVisible(mc.player.getBlockPos());
            case 13 -> !mc.player.getInventory().getStack(0).isOf(Items.STONE_PICKAXE);
            case 33, 360 -> !mc.player.isOnFire();
            case 53, 442 -> !mc.player.getInventory().getStack(0).isOf(Items.IRON_PICKAXE);
            case 1460 -> mc.player.getBlockX() != 64;
            case 1540 -> mc.player.getBlockX() != 80 || mc.player.getInventory().count(Items.STONE_PICKAXE) != 1;
            case 1640 -> !mc.player.isInLava() || !mc.player.hasStatusEffect(StatusEffects.FIRE_RESISTANCE);
            case 1655 -> mc.player.hasStatusEffect(StatusEffects.FIRE_RESISTANCE);
            case 1664 -> mc.player.isInLava() || !mc.player.isOnFire();
            case 1675 -> mc.player.isOnFire() || !mc.player.hasStatusEffect(StatusEffects.POISON);
            case 1694 -> !mc.player.hasStatusEffect(StatusEffects.WITHER);
            case 1710 -> mc.player.hasStatusEffect(StatusEffects.WITHER) || mc.player.hasStatusEffect(StatusEffects.POISON);
            case 1716, 1858 -> mc.player.getInventory().count(Items.STONE_PICKAXE) != 1;
            case 1815 -> mc.player.getInventory().count(Items.WARPED_STEM) != 1;
            case 1835 -> mc.player.getInventory().count(Items.WOODEN_PICKAXE) != 1;
            case 1905 -> !mc.player.isInLava();
            default -> false;
        };
        if (pending) {
            if (++syncTicks > 300) throw new AssertionError("Server input not synchronized at step " + tick);
            return;
        }
        if (syncTicks > 0) {
            System.out.println("MCGUIDE INPUT step=" + tick + " waited=" + syncTicks);
            syncTicks = 0;
        }
        switch (++tick) {
            case 1 -> pressG();
            case 13 -> {
                click(mc, "选择目标");
                click(mc, "优先下矿");
                dismiss(mc);
                inventory(mc, new ItemStack(Items.STONE_PICKAXE));
            }
            case 33 -> {
                hint("iron.mine");
                var server = mc.getServer();
                server.execute(() -> server.getPlayerManager().getPlayerList().getFirst().setOnFireForTicks(65));
            }
            case 53 -> {
                hint("danger.fire");
                capture(mc, "r01-fire");
                inventory(mc, new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.SHIELD));
            }
            case 73 -> hint("danger.fire");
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
            case 360 -> {
                var server = mc.getServer();
                server.execute(() -> server.getPlayerManager().getPlayerList().getFirst().setOnFireForTicks(200));
            }
            case 384 -> {
                if (!mc.player.isOnFire()) throw new AssertionError("Expected a live fire observation");
                kill(mc, false);
            }
            case 425 -> {
                if (!mc.player.getInventory().isEmpty()) throw new AssertionError("Expected ordinary inventory loss");
                hint("recover.choose");
                if (!GuideClient.currentHint().count().equals("此前着火"))
                    throw new AssertionError("Missing risk on recovery choice");
                pressG();
            }
            case 434 -> {
                detail(mc, "recover.choose");
                capture(mc, "r04-loss");
                click(mc, "取回物品");
                detail(mc, "recover.travel");
                var how = ((GuideScreen) mc.currentScreen).currentStep().how();
                if (!how.contains("物品可能已烧毁") || !how.contains("掩体") || how.contains("熔岩"))
                    throw new AssertionError("Unexpected advice for fire on solid ground: " + how);
            }
            case 442 -> {
                capture(mc, "r04-fire-risk");
                System.out.println("MCGUIDE RECOVERY FIRE RISK PASS");
                click(mc, "就地补给");
                if (!((GuideScreen)mc.currentScreen).currentStep().choices()
                        .contains(io.github.smallling.mcguide.guide.Step.Choice.RESUME))
                    throw new AssertionError("Original goal no longer available");
                dismiss(mc);
                inventory(mc, new ItemStack(Items.IRON_PICKAXE));
            }
            case 459 -> {
                hint("build.plan");
                capture(mc, "r05-resume");
                // Repeat the sky changes seen when mining down an open shaft at dusk.
                var server = mc.getServer();
                roof = mc.player.getBlockPos().up(3);
                server.execute(() -> {
                    server.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(false, server);
                    server.setDifficulty(Difficulty.EASY, true);
                    server.getOverworld().setTimeOfDay(11030);
                });
                inventory(mc, new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.SHIELD),
                        new ItemStack(Items.ORANGE_BED));
            }
            case 464 -> pressG();
            case 475 -> {
                click(mc, "选择目标");
                click(mc, "自动建议");
                dismiss(mc);
            }
            case 575 -> {
                hint("night.shelter");
                cover(mc, true);
            }
            case 610, 765 -> {
                hint("portal.choose");
                cover(mc, false);
            }
            case 730 -> {
                hint("portal.choose");
                cover(mc, true);
            }
            // Equipment changes must still advance the route during the repeat-tip cooldown.
            case 800 -> inventory(mc, new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.SHIELD),
                    new ItemStack(Items.ORANGE_BED));
            case 900, 1200 -> hint("portal.mine");
            case 1460 -> {
                hint("night.shelter");
                System.out.println("MCGUIDE DUSK PASS opening=2 exposedAgain=true");
                move(mc, 64);
            }
            // Reproduce losing a second kit while trying to recover the first one.
            case 1480 -> kill(mc, false);
            case 1520 -> {
                hint("recover.choose");
                pressG();
            }
            case 1530 -> {
                click(mc, "取回物品");
                detail(mc, "recover.travel");
                if (!((GuideScreen) mc.currentScreen).currentStep().why().contains("64, 80, 0"))
                    throw new AssertionError("Missing first recovery location");
                dismiss(mc);
            }
            case 1540 -> {
                inventory(mc, new ItemStack(Items.STONE_PICKAXE));
                move(mc, 80);
            }
            case 1565 -> kill(mc, false);
            case 1610 -> {
                hint("recover.choose");
                if (!mc.player.getLastDeathPos().orElseThrow().pos().equals(new BlockPos(80, 80, 0)))
                    throw new AssertionError("Second location not synchronized");
                pressG();
            }
            case 1620 -> {
                detail(mc, "recover.choose");
                capture(mc, "r06-repeat");
                click(mc, "就地补给");
            }
            case 1630 -> {
                capture(mc, "r07-refit");
                click(mc, "取回物品");
            }
            case 1640 -> {
                detail(mc, "recover.travel");
                String sites = ((GuideScreen) mc.currentScreen).currentStep().why();
                if (!sites.contains("80, 80, 0") || sites.indexOf("64, 80, 0") <= sites.indexOf("80, 80, 0")
                        || sites.contains("48, 80, 0"))
                    throw new AssertionError("Incorrect recovery history " + sites);
                capture(mc, "r08-return");
                click(mc, "接续目标");
                if (((GuideScreen) mc.currentScreen).currentStep().id().startsWith("recover."))
                    throw new AssertionError("Recovery still active");
                System.out.println("MCGUIDE RECOVERY SECOND LOSS PASS");
                dismiss(mc);
                move(mc, 96);
                var server = mc.getServer();
                server.execute(() -> {
                    var player = server.getPlayerManager().getPlayerList().getFirst();
                    player.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 800));
                    server.getOverworld().setBlockState(new BlockPos(96, 80, 0), Blocks.LAVA.getDefaultState());
                });
            }
            case 1655 -> {
                if (GuideClient.currentHint() != null && GuideClient.currentHint().id().startsWith("danger."))
                    throw new AssertionError("Unnecessary warning with long fire resistance");
                var server = mc.getServer();
                server.execute(() -> server.getPlayerManager().getPlayerList().getFirst()
                        .removeStatusEffect(StatusEffects.FIRE_RESISTANCE));
            }
            case 1664 -> {
                if (!mc.player.isInLava()) throw new AssertionError("Lost contact with lava");
                hint("danger.lava");
                capture(mc, "r09-lava");
                move(mc, 108);
                var server = mc.getServer();
                server.execute(() -> server.getPlayerManager().getPlayerList().getFirst().setOnFireForTicks(60));
            }
            case 1675 -> {
                hint("danger.fire");
                capture(mc, "r10-shore");
                System.out.println("MCGUIDE LAVA AND LAND PASS");
                var server = mc.getServer();
                server.execute(() -> {
                    var player = server.getPlayerManager().getPlayerList().getFirst();
                    player.extinguish();
                    player.setHealth(18);
                    player.addStatusEffect(new StatusEffectInstance(StatusEffects.POISON, 200));
                });
            }
            case 1694 -> {
                hint("danger.poison");
                capture(mc, "r11-poison");
                var server = mc.getServer();
                server.execute(() -> server.getPlayerManager().getPlayerList().getFirst()
                        .addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 200)));
            }
            case 1710 -> {
                hint("danger.wither");
                capture(mc, "r12-wither");
                var server = mc.getServer();
                server.execute(() -> {
                    var player = server.getPlayerManager().getPlayerList().getFirst();
                    player.removeStatusEffect(StatusEffects.WITHER);
                    player.removeStatusEffect(StatusEffects.POISON);
                });
            }
            case 1716 -> {
                var step = GuideClient.currentHint();
                if (step != null && step.id().startsWith("danger."))
                    throw new AssertionError("Stale effect after clearing: " + step);
                System.out.println("MCGUIDE POISON AND WITHER PASS");
                inventory(mc, new ItemStack(Items.STONE_PICKAXE));
            }
            // Re-enter the Nether while retrieving a lost kit, then switch to local resupply.
            case 1735 -> kill(mc, false);
            case 1775 -> {
                hint("recover.choose");
                pressG();
            }
            case 1785 -> {
                click(mc, "取回物品");
                dismiss(mc);
                smoke.travel(mc, World.NETHER);
            }
            case 1798 -> {
                hint("recover.travel");
                pressG();
            }
            case 1807 -> {
                click(mc, "就地补给");
                detail(mc, "recover.stems");
            }
            case 1815 -> {
                capture(mc, "r13-stems");
                dismiss(mc);
                inventory(mc, new ItemStack(Items.WARPED_STEM));
            }
            case 1835 -> {
                hint("craft.oak_planks");
                inventory(mc, new ItemStack(Items.WOODEN_PICKAXE), new ItemStack(Items.STICK, 2),
                        new ItemStack(Items.CRAFTING_TABLE));
            }
            case 1858 -> {
                hint("recover.blackstone");
                capture(mc, "r14-blackstone");
                inventory(mc, new ItemStack(Items.STONE_PICKAXE));
            }
            case 1880 -> {
                hint("recover.return");
                capture(mc, "r15-refit-return");
                smoke.travel(mc, World.OVERWORLD);
            }
            case 1905 -> {
                hint("iron.mine");
                System.out.println("MCGUIDE RECOVERY NETHER REFIT PASS");
                move(mc, 124);
                var server = mc.getServer();
                server.execute(() -> {
                    server.getPlayerManager().getPlayerList().getFirst().setHealth(20);
                    server.getOverworld().setBlockState(new BlockPos(124, 80, 0), Blocks.LAVA.getDefaultState());
                });
            }
            case 1912 -> {
                hint("danger.lava");
                kill(mc, false);
            }
            case 1952 -> {
                hint("recover.choose");
                if (!GuideClient.currentHint().count().equals("此前接触熔岩"))
                    throw new AssertionError("No lava contact on recovery");
                pressG();
            }
            case 1961 -> {
                detail(mc, "recover.choose");
                capture(mc, "r16-lava-loss");
                click(mc, "取回物品");
            }
            case 1970 -> {
                detail(mc, "recover.travel");
                var step = ((GuideScreen) mc.currentScreen).currentStep();
                if (!step.how().contains("别冒险下潜") || !step.action().contains("退路"))
                    throw new AssertionError("Missing advice for lava: " + step);
                capture(mc, "r17-lava-risk");
                System.out.println("MCGUIDE RECOVERY LAVA RISK PASS");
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

    private void cover(MinecraftClient mc, boolean covered) {
        var server = mc.getServer();
        server.execute(() -> server.getOverworld().setBlockState(roof,
                (covered ? Blocks.STONE : Blocks.AIR).getDefaultState()));
    }

    private static void move(MinecraftClient mc) {
        move(mc, 48);
    }

    private static void move(MinecraftClient mc, int xPos) {
        var server = mc.getServer();
        server.execute(() -> {
            var world = server.getOverworld();
            var player = server.getPlayerManager().getPlayerList().getFirst();
            // Keep dropped items far enough from the spawn point to avoid an accidental pickup.
            var base = new BlockPos(xPos, 80, 0);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
                world.setBlockState(base.add(x, -1, z), Blocks.STONE.getDefaultState());
            player.teleport(world, xPos + .5, 80, .5, 0, 0);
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
