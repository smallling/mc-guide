package io.github.smallling.mcguide.client;

import net.minecraft.block.Blocks;
import net.minecraft.block.EndPortalFrameBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.AreaEffectCloudEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.World;

import java.util.concurrent.CompletableFuture;

import static io.github.smallling.mcguide.client.SmokeClient.*;

/** Disposable test platform in a world with strongholds. Exercise real use packets and the G menu. */
final class PlacementExercise {
    private int ticks = -1220;
    private int waiting;
    private int plankTicks;
    private int dragonTicks;
    private CompletableFuture<Boolean> furnaceClosed;
    private BlockPos pad, left, right;

    void tick(MinecraftClient mc, SmokeClient smoke) {
        if (ticks == -465 && !plankFuel(mc)) return;
        if (ticks == 880 && !dragonRecovery(mc)) return;
        // Don't spend a gameplay delay waiting for a server inventory packet. The client
        // can tick well ahead of the integrated server during normal terrain generation.
        var bag = mc.player.getInventory();
        boolean ready = switch (ticks) {
            case -1180 -> bag.count(Items.RAW_IRON) == 1 && mc.world.getDifficulty() == Difficulty.EASY;
            case -1135 -> bag.count(Items.FURNACE) == 1;
            case -1090 -> mc.player.getHealth() == 5;
            case -1012 -> mc.player.getHealth() == 19;
            case -942 -> Math.abs(mc.player.getHealth() - 4.6f) < 0.01f;
            case -855 -> mc.player.getHealth() == 20;
            case -730 -> mc.player.getHealth() == 2 && mc.player.getHungerManager().getFoodLevel() == 17;
            case -548 -> bag.count(Items.BREAD) == 1;
            case -507 -> mc.player.getHealth() == 20 && mc.player.getHungerManager().getFoodLevel() == 20;
            case -462 -> mc.player.currentScreenHandler instanceof net.minecraft.screen.FurnaceScreenHandler furnace
                    && furnace.getSlot(0).getStack().isOf(Items.MUTTON) && furnace.isBurning();
            case -402 -> closedOnBothSides(mc);
            case -348 -> bag.count(Items.IRON_INGOT) == 14 && bag.count(Items.IRON_PICKAXE) == 1;
            case -345 -> mc.player.currentScreenHandler instanceof net.minecraft.screen.FurnaceScreenHandler furnace
                    && furnace.getSlot(2).getStack().isOf(Items.IRON_INGOT)
                    && furnace.getSlot(2).getStack().getCount() == 8;
            case -331 -> GuideClient.currentHint() != null && "iron.take".equals(GuideClient.currentHint().id());
            case -326 -> closedOnBothSides(mc);
            case -323 -> bag.count(Items.OBSIDIAN) == 11;
            case -281 -> bag.count(Items.OBSIDIAN) == 0;
            case -165, -62 -> bag.count(Items.ENDER_EYE) == 14;
            case -115 -> bag.count(Items.ENDER_EYE) == 13;
            case 1 -> bag.count(Items.OBSIDIAN) == 11 && mc.world.getBlockState(right).isOf(Blocks.END_PORTAL_FRAME);
            case 40 -> bag.count(Items.OBSIDIAN) == 10 && mc.world.getBlockState(pad.up()).isOf(Blocks.OBSIDIAN);
            case 77 -> bag.count(Items.ENDER_EYE) == 2;
            case 150 -> bag.count(Items.ENDER_EYE) == 1;
            case 183 -> bag.count(Items.ENDER_EYE) == 0;
            case 231 -> bag.count(Items.BLAZE_ROD) == 6 && mc.world.getDifficulty() == Difficulty.EASY;
            case 318 -> bag.count(Items.ENDER_PEARL) == 11
                    && mc.world.getBiome(mc.player.getBlockPos()).matchesKey(net.minecraft.world.biome.BiomeKeys.WARPED_FOREST);
            case 369 -> bag.count(Items.ENDER_PEARL) == 12;
            case 461 -> bag.count(Items.DIAMOND_PICKAXE) == 1;
            case 501 -> bag.count(Items.BLAZE_POWDER) == 12;
            case 533 -> mc.player.playerScreenHandler.getSlot(0).getStack().isOf(Items.ENDER_EYE);
            case 562 -> bag.count(Items.ENDER_EYE) == 12;
            case 881 -> bag.count(Items.BREAD) == 1;
            case 986 -> mc.player.getHealth() == 4 && mc.player.getHungerManager().getFoodLevel() == 17;
            case 1150 -> mc.player.getHungerManager().getFoodLevel() == 18;
            case 1183 -> mc.player.getHealth() == 20;
            case 1219 -> bag.count(Items.BLAZE_ROD) == 6;
            case 1269 -> bag.count(Items.BLAZE_ROD) == 0 && bag.count(Items.ENDER_PEARL) == 3;
            case 1345 -> mc.world.getRegistryKey().equals(World.OVERWORLD);
            case 1408 -> bag.count(Items.BREAD) == 1 && bag.count(Items.ENDER_PEARL) == 3 && mc.player.getHealth() == 20;
            case 1467 -> Math.abs(mc.player.getHealth() - 4.6f) < 0.01f && mc.player.getHungerManager().getFoodLevel() == 17;
            case 1620 -> bag.count(Items.ENDER_PEARL) == 6 && mc.player.getHealth() == 20;
            default -> true;
        };
        if (!ready) {
            if (++waiting > 600) throw new AssertionError("Server state did not arrive at placement step " + ticks);
            return;
        }
        waiting = 0;
        if (ticks >= 533 && ticks < 580) {
            var hint = GuideClient.currentHint();
            if (!(mc.currentScreen instanceof InventoryScreen) || hint == null || !hint.id().equals("craft.ender_eye"))
                throw new AssertionError("Recalculated supplies mid-craft at " + ticks + " " + hint);
        }
        switch (++ticks) {
            // Reproduce the observed inventory and health transitions on this separate
            // platform. None of these fixtures run in either survival campaign.
            case -1219 -> smoke.travel(mc, World.OVERWORLD);
            case -1180 -> {
                var server = mc.getServer();
                server.execute(() -> server.setDifficulty(Difficulty.EASY, true));
                inventory(mc, new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.RAW_IRON));
            }
            case -1141 -> {
                expect("iron.find", "粗铁还差 2 块");
                capture(mc, "placement-a-iron");
            }
            case -1135 -> inventory(mc, new ItemStack(Items.STONE_PICKAXE),
                    new ItemStack(Items.RAW_IRON, 2), new ItemStack(Items.FURNACE));
            case -1096 -> expect("iron.place", "粗铁还差 1 块");
            // Reproduce two isolated drops from the blind run. Keep hunger below
            // the regeneration threshold so the client can verify the exact values.
            case -1090 -> vitals(mc, 5, 17);
            case -1059 -> {
                expect("danger.hurt");
                capture(mc, "placement-hit-20-to-5");
            }
            case -1012 -> vitals(mc, 19, 17);
            case -950 -> expect("iron.place");
            case -942 -> vitals(mc, 4.6f, 17);
            case -914 -> {
                expect("danger.hurt");
                capture(mc, "placement-hit-19-to-4");
            }
            case -855 -> vitals(mc, 20, 17);
            case -750 -> {
                expect("iron.place");
                System.out.println("MCGUIDE PLACEMENTS HEAVY HITS PASS");
            }
            case -730 -> vitals(mc, 2, 17);
            case -704 -> {
                expect("danger.hurt");
                capture(mc, "placement-b-hurt");
            }
            case -560 -> {
                expect("food.recover", "饥饿 17/20");
                capture(mc, "placement-c-cover");
            }
            case -548 -> inventory(mc, new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.RAW_IRON, 2),
                    new ItemStack(Items.FURNACE), new ItemStack(Items.BREAD));
            case -514 -> {
                expect("food.recover");
                if (!GuideClient.currentHint().action().contains("进食")) throw new AssertionError("Missing edible supply");
            }
            case -507 -> vitals(mc, 20, 20);
            case -469 -> expect("iron.place", "粗铁还差 1 块");
            case -462 -> {
                openFurnace(mc);
                feedFurnace(mc, 0, new ItemStack(Items.MUTTON, 5));
                feedFurnace(mc, 1, new ItemStack(Items.COAL));
            }
            case -419 -> {
                expect("iron.occupied");
                capture(mc, "placement-food-open");
            }
            case -402 -> mc.currentScreen.close();
            case -350 -> {
                expect("iron.recheck");
                if (!GuideClient.currentHint().action().contains("是否空闲"))
                    throw new AssertionError("Furnace availability is unknown");
                capture(mc, "placement-food-closed");
                System.out.println("MCGUIDE PLACEMENTS OTHER INPUT PASS");
            }
            // In the second blind run, a later furnace held eight ingots.
            // The old automatic hint showed the inventory vs. pickaxe cost (14/3).
            case -348 -> inventory(mc, new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.SHIELD),
                    new ItemStack(Items.IRON_INGOT, 14));
            case -345 -> {
                openFurnace(mc);
                feedFurnace(mc, 2, new ItemStack(Items.IRON_INGOT, 8));
            }
            case -328 -> {
                expect("iron.take", "炉内铁锭 8");
                if (bag.count(Items.IRON_INGOT) != 14) throw new AssertionError("Furnace output counted twice");
                capture(mc, "placement-iron-surplus");
                System.out.println("MCGUIDE PLACEMENTS FURNACE OUTPUT PASS");
            }
            case -326 -> mc.currentScreen.close();
            case -323 -> inventory(mc, new ItemStack(Items.OBSIDIAN, 11));
            case -281 -> {
                expect("portal.build");
                inventory(mc);
            }
            case -236 -> {
                expect("portal.recheck", "随身 0/10");
                capture(mc, "placement-d-obsidian");
                System.out.println("MCGUIDE PLACEMENTS SUPPLIES PASS");
            }
            case -199 -> smoke.travel(mc, World.OVERWORLD);
            case -165 -> inventory(mc, new ItemStack(Items.ENDER_EYE, 14));
            case -135 -> {
                expect("eyes.trace");
                pressG();
            }
            case -125 -> {
                for (int i = 1; i < 14; i++) click(mc, "增加目标量");
                dismiss(mc);
                mc.player.setPitch(-25);
            }
            case -115 -> mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
            case -82 -> {
                expect("eyes.follow");
                if (mc.player.getInventory().count(Items.ENDER_EYE) != 13)
                    throw new AssertionError("Expected to launch one eye");
                pressG();
            }
            case -70 -> capture(mc, "placement-00-follow");
            case -62 -> {
                dismiss(mc);
                inventory(mc, new ItemStack(Items.ENDER_EYE, 14));
            }
            case -32 -> {
                expect("eyes.follow");
                pressG();
            }
            case -22 -> {
                click(mc, "重新备料");
                for (int i = 1; i < 14; i++) click(mc, "减少目标量");
                dismiss(mc);
            }
            case 1 -> {
                var feet = mc.player.getBlockPos();
                pad = feet.south(2).down();
                left = feet.north(2);
                right = left.east();
                mc.player.setYaw(0);
                mc.player.setPitch(35);
                var server = mc.getServer();
                server.execute(() -> {
                    var world = server.getOverworld();
                    world.setBlockState(pad, Blocks.STONE.getDefaultState());
                    world.setBlockState(pad.up(), Blocks.AIR.getDefaultState());
                    // Two separate frames, deliberately not a complete portal.
                    world.setBlockState(left, Blocks.END_PORTAL_FRAME.getDefaultState());
                    world.setBlockState(right, Blocks.END_PORTAL_FRAME.getDefaultState());
                });
                inventory(mc, new ItemStack(Items.OBSIDIAN, 11));
            }
            case 24 -> {
                // The fixture exchanged the entire search stack for obsidian.
                // This is neither a fresh launch nor proof that the eyes are lost.
                expect("eyes.recheck", "随身 0/1");
                pressG();
            }
            case 32 -> {
                click(mc, "重新备料");
                dismiss(mc);
            }
            case 40 -> {
                expect("portal.build");
                System.out.println("MCGUIDE PLACEMENTS EYE RECHECK PASS");
                use(mc, pad);
            }
            case 72 -> {
                expect("portal.building", "随身黑曜石 10 块");
                if (!mc.world.getBlockState(pad.up()).isOf(Blocks.OBSIDIAN)
                        || mc.player.getInventory().count(Items.OBSIDIAN) != 10)
                    throw new AssertionError("Obsidian was not placed");
                capture(mc, "placement-01-building");
            }
            case 77 -> {
                mc.player.setYaw(180);
                mc.player.setPitch(20);
                inventory(mc, new ItemStack(Items.ENDER_EYE, 2));
            }
            case 107 -> pressG();
            case 116 -> click(mc, "登记空槽");
            case 120 -> click(mc, "2 格");
            case 125 -> dismiss(mc);
            case 138 -> {
                expect("eyes.fill");
                mc.setScreen(new GameMenuScreen(false));
            }
            case 150 -> {
                if (!mc.isPaused()) throw new AssertionError("Expected a paused single-player game");
                // Reproduce a use between the menu closing and the first resumed HUD refresh.
                mc.setScreen(null);
                use(mc, left);
            }
            case 178 -> {
                expect("eyes.fill");
                if (!mc.world.getBlockState(left).get(EndPortalFrameBlock.EYE)
                        || !GuideClient.currentHint().action().contains("1 个空槽"))
                    throw new AssertionError("First insertion lost the slot count");
                System.out.println("MCGUIDE PLACEMENTS RESUME PASS slots=1");
                capture(mc, "placement-02-last-slot");
            }
            case 183 -> use(mc, right);
            case 215 -> {
                expect("eyes.verify");
                if (!mc.world.getBlockState(right).get(EndPortalFrameBlock.EYE)
                        || mc.player.getInventory().count(Items.ENDER_EYE) != 0)
                    throw new AssertionError("The second frame was not filled");
                capture(mc, "placement-03-verify");
            }
            case 224 -> pressG();
            case 231 -> {
                click(mc, "登记空槽");
                click(mc, "12 格");
                dismiss(mc);
                inventory(mc, new ItemStack(Items.BLAZE_ROD, 6));
                var server = mc.getServer();
                server.execute(() -> server.setDifficulty(Difficulty.EASY, true));
            }
            case 252 -> smoke.travel(mc, World.NETHER);
            case 305 -> {
                expect("nether.land");
                pressG();
            }
            case 312 -> {
                click(mc, "返程路标");
                click(mc, "记下这里");
                click(mc, "当前建议");
                click(mc, "已准备好");
            }
            case 318 -> {
                click(mc, "顺路收珍珠");
                dismiss(mc);
                // Change only the disposable fixture pad. The observation must come through
                // the vanilla biome update packet, just like a newly loaded forest would.
                var testServer = mc.getServer();
                testServer.execute(() -> testServer.getCommandManager().executeWithPrefix(
                        testServer.getCommandSource().withWorld(testServer.getWorld(World.NETHER)).withSilent(),
                        "fillbiome 92 102 -8 108 118 8 minecraft:warped_forest"));
                inventory(mc, new ItemStack(Items.ENDER_PEARL, 11));
            }
            case 347 -> {
                expect("nether.pearls");
                if (!GuideClient.currentHint().count().equals("诡异森林 11/12")
                        || !GuideClient.currentHint().action().contains("搭顶棚"))
                    throw new AssertionError("Local forest or stored powder target not reflected in the pearl hint");
                System.out.println("MCGUIDE PLACEMENTS FOREST PASS");
                pressG();
            }
            // Leave more than one capped client tick batch for the menu to render.
            case 366 -> capture(mc, "placement-04-pearls");
            case 369 -> {
                click(mc, "返程路标");
                if (mc.currentScreen.children().stream().noneMatch(c -> c instanceof PressableWidget b
                        && b.active && b.getMessage().getString().equals("撤销末点")))
                    throw new AssertionError("Lost a mark during the pearl trip");
                dismiss(mc);
                inventory(mc, new ItemStack(Items.ENDER_PEARL, 12));
            }
            case 400 -> {
                expect("nether.return");
                smoke.travel(mc, World.OVERWORLD);
            }
            case 453 -> {
                expect("stronghold.known");
                pressG();
            }
            case 461 -> {
                click(mc, "登记空槽");
                click(mc, "12 格");
                dismiss(mc);
                inventory(mc, new ItemStack(Items.ENDER_PEARL, 12), new ItemStack(Items.DIAMOND_PICKAXE));
            }
            case 485 -> {
                expect("eyes.powder");
                pressG();
            }
            case 496 -> capture(mc, "placement-05-stored-powder");
            case 501 -> {
                dismiss(mc);
                inventory(mc, new ItemStack(Items.ENDER_PEARL, 12), new ItemStack(Items.BLAZE_POWDER, 12));
            }
            case 528 -> {
                expect("craft.ender_eye");
                mc.setScreen(new InventoryScreen(mc.player));
            }
            case 533 -> {
                // Put both full stacks into the 2x2 grid. The regular inventory is empty until
                // the player picks up the output, even with an empty cursor for several refreshes.
                for (int slot : new int[]{36, 1, 37, 2})
                    mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, slot, 0,
                            SlotActionType.PICKUP, mc.player);
            }
            case 550 -> {
                if (bag.count(Items.ENDER_PEARL) != 0 || bag.count(Items.BLAZE_POWDER) != 0
                        || bag.count(Items.ENDER_EYE) != 0 || !mc.player.playerScreenHandler.getCursorStack().isEmpty())
                    throw new AssertionError("Expected both ingredients in the crafting grid");
                capture(mc, "placement-05-inventory");
            }
            case 562 -> mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, 0, 0,
                    SlotActionType.QUICK_MOVE, mc.player);
            case 580 -> mc.currentScreen.close();
            case 604 -> {
                expect("eyes.fill");
                if (bag.count(Items.ENDER_EYE) != 12 || !mc.player.playerScreenHandler.getSlot(0).getStack().isEmpty())
                    throw new AssertionError("Expected 12 completed eyes and no remaining output");
                System.out.println("MCGUIDE PLACEMENTS INVENTORY PASS eyes=12");
                smoke.travel(mc, World.END);
            }
            case 680 -> {
                expect("dragon.land");
                capture(mc, "placement-06-end-hud");
                spawnCloud(mc, false, 0);
                spawnCloud(mc, true, 4);
            }
            case 706 -> {
                expect("dragon.land");
                spawnCloud(mc, true, 0);
            }
            case 737 -> {
                expect("danger.breath");
                capture(mc, "placement-07-breath");
            }
            case 881 -> smoke.travel(mc, World.NETHER);
            case 946 -> {
                expect("nether.land");
                pressG();
            }
            case 954 -> {
                click(mc, "返程路标");
                if (mc.currentScreen.children().stream().anyMatch(c -> c instanceof PressableWidget b
                        && b.active && b.getMessage().getString().equals("撤销末点")))
                    throw new AssertionError("Old Nether visit leaked into another one");
                click(mc, "记下这里");
                click(mc, "当前建议");
                System.out.println("MCGUIDE PLACEMENTS TRAIL PASS");
                click(mc, "找到下界要塞");
                dismiss(mc);
            }
            case 986 -> {
                expect("nether.blaze");
                vitals(mc, 4, 17);
            }
            case 1015 -> {
                expect("danger.hurt");
                capture(mc, "placement-08-fortress-fall");
            }
            case 1150 -> {
                expect("food.recover");
                vitals(mc, 4, 18);
            }
            case 1174 -> {
                expect("combat.recover");
                capture(mc, "placement-09-fortress-rest");
            }
            case 1183 -> vitals(mc, 20, 20);
            case 1219 -> {
                expect("nether.blaze");
                capture(mc, "placement-10-fortress-resume");
                inventory(mc, new ItemStack(Items.BLAZE_ROD, 6));
            }
            case 1260 -> {
                expect("nether.return");
                System.out.println("MCGUIDE FORTRESS RECOVERY PASS");
                pressG();
            }
            case 1269 -> {
                click(mc, "顺路收珍珠");
                dismiss(mc);
                inventory(mc, new ItemStack(Items.ENDER_PEARL, 3));
            }
            case 1307 -> {
                expect("nether.pearls");
                pressG();
            }
            case 1314 -> {
                click(mc, "准备返程");
                dismiss(mc);
            }
            case 1336 -> {
                expect("nether.return");
                if (!GuideClient.currentHint().count().equals("珍珠 3/12"))
                    throw new AssertionError("Early return lost the pearl count");
                capture(mc, "placement-11-early-return");
            }
            case 1345 -> {
                System.out.println("MCGUIDE PLACEMENTS EARLY RETURN PASS");
                smoke.travel(mc, World.OVERWORLD);
            }
            case 1394 -> {
                expect("stronghold.known");
                pressG();
            }
            case 1408 -> {
                click(mc, "重新定位");
                dismiss(mc);
                inventory(mc, new ItemStack(Items.ENDER_PEARL, 3), new ItemStack(Items.BREAD));
                vitals(mc, 20, 20);
            }
            case 1440 -> {
                expect("eyes.pearls", "珍珠 3/12");
                if (!GuideClient.currentHint().how().contains("专家级牧师"))
                    throw new AssertionError("Missing pearl trade guidance");
                pressG();
            }
            case 1460 -> capture(mc, "placement-12-pearl-sources");
            case 1467 -> {
                dismiss(mc);
                // Match the health change after the explosion. Keep hunger low so
                // natural regeneration cannot change the observed low-health value.
                vitals(mc, 4.6f, 17);
            }
            case 1497 -> {
                expect("danger.hurt");
                capture(mc, "placement-13-pearl-hit");
            }
            case 1610 -> {
                expect("food.recover", "饥饿 17/20");
                capture(mc, "placement-14-pearl-cover");
            }
            case 1620 -> {
                inventory(mc, new ItemStack(Items.ENDER_PEARL, 6), new ItemStack(Items.BREAD));
                vitals(mc, 20, 20);
            }
            case 1656 -> {
                expect("eyes.pearls", "珍珠 6/12");
                System.out.println("MCGUIDE PLACEMENTS PEARL RECOVERY PASS");
                System.out.println("MCGUIDE PLACEMENTS PASS");
                mc.scheduleStop();
            }
        }
    }

    // Closing the client screen only queues a packet. If we reset the inventory
    // before the server receives it, the new stacks can go to the closed menu.
    // Poll on the server thread and keep the ordinary timeout on the client.
    private boolean closedOnBothSides(MinecraftClient mc) {
        if (mc.player.currentScreenHandler != mc.player.playerScreenHandler) return false;
        if (furnaceClosed == null) {
            var server = mc.getServer();
            furnaceClosed = server.submit(() -> {
                var player = server.getPlayerManager().getPlayerList().getFirst();
                return player.currentScreenHandler == player.playerScreenHandler;
            });
        }
        if (!furnaceClosed.isDone()) return false;
        boolean closed = furnaceClosed.join();
        furnaceClosed = null;
        return closed;
    }

    // Replay a near miss in the second blind world. Sync each health and hunger
    // packet before starting the delay for the corresponding HUD assertion.
    private boolean dragonRecovery(MinecraftClient mc) {
        float hp = mc.player.getHealth();
        int food = mc.player.getHungerManager().getFoodLevel();
        boolean ready = switch (dragonTicks) {
            case 37 -> Math.abs(hp - 4.3f) < .01f && food == 17 && mc.player.getInventory().count(Items.BREAD) == 1;
            case 179 -> Math.abs(hp - 6.3f) < .01f && food == 17;
            case 211 -> hp >= 6.29f && food == 18;
            case 241 -> hp == 20 && food == 20;
            default -> true;
        };
        if (!ready) {
            if (++waiting > 600) throw new AssertionError("End recovery timeout at " + dragonTicks);
            return false;
        }
        waiting = 0;
        switch (++dragonTicks) {
            case 1 -> {
                expect("dragon.land");
                pressG();
            }
            case 9 -> click(mc, "已准备好");
            case 16 -> {
                click(mc, "下一步");
                dismiss(mc);
            }
            case 37 -> {
                expect("dragon.fight");
                inventory(mc, new ItemStack(Items.BREAD));
                vitals(mc, 4.3f, 17);
            }
            case 61 -> expect("danger.hurt");
            case 179 -> {
                expect("food.recover", "饥饿 17/20");
                vitals(mc, 6.3f, 17);
            }
            case 211 -> {
                expect("food.recover", "饥饿 17/20");
                capture(mc, "placement-end-eat");
                vitals(mc, 6.3f, 18);
            }
            case 241 -> {
                expect("combat.recover");
                capture(mc, "placement-end-heal");
                vitals(mc, 20, 20);
            }
            case 273 -> {
                expect("dragon.fight");
                capture(mc, "placement-end-resume");
                System.out.println("MCGUIDE PLACEMENTS DRAGON RECOVERY PASS");
                return true;
            }
        }
        return false;
    }

    // Reproduce a coal-free iron run with the real, unaccelerated furnace. Use
    // the player's actual clicks to load the two stacks and wait for the result.
    private boolean plankFuel(MinecraftClient mc) {
        var bag = mc.player.getInventory();
        var handler = mc.player.currentScreenHandler;
        boolean ready = switch (plankTicks) {
            case 1, 98 -> handler instanceof net.minecraft.screen.FurnaceScreenHandler;
            case 35 -> bag.count(Items.BIRCH_PLANKS) == 2;
            case 61, 767 -> closedOnBothSides(mc);
            case 110 -> handler.getSlot(0).getStack().getCount() == 3;
            case 148 -> handler instanceof net.minecraft.screen.FurnaceScreenHandler f && f.isBurning();
            case 738 -> handler.getSlot(2).getStack().isOf(Items.IRON_INGOT)
                    && handler.getSlot(2).getStack().getCount() == 3;
            case 768 -> handler == mc.player.playerScreenHandler && bag.count(Items.RAW_IRON) == 2
                    && bag.count(Items.FURNACE) == 1 && bag.count(Items.BREAD) == 1;
            default -> true;
        };
        if (!ready) {
            if (++waiting > 600) throw new AssertionError("Furnace timeout at " + plankTicks);
            return false;
        }
        waiting = 0;
        switch (++plankTicks) {
            case 1 -> {
                inventory(mc, new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.RAW_IRON, 3),
                        new ItemStack(Items.WARPED_PLANKS, 8), new ItemStack(Items.CRIMSON_PLANKS, 8));
                openFurnace(mc);
            }
            case 35 -> {
                expect("fuel");
                inventory(mc, new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.RAW_IRON, 3),
                        new ItemStack(Items.BIRCH_PLANKS, 2), new ItemStack(Items.CRIMSON_PLANKS, 8));
            }
            case 61 -> {
                expect("iron.load");
                if (!GuideClient.currentHint().how().contains("2 块可燃木板"))
                    throw new AssertionError("Unexpected fuel cost " + GuideClient.currentHint());
                mc.currentScreen.close();
                mc.player.setYaw(-90);
                mc.player.setPitch(45);
            }
            case 76 -> pressG();
            case 89 -> {
                if (!(mc.currentScreen instanceof GuideScreen guide) || guide.currentStep() == null
                        || !guide.currentStep().id().equals("iron.load")
                        || !guide.currentStep().how().contains("2 块可燃木板"))
                    throw new AssertionError("Missing plank instructions in the handbook");
                capture(mc, "placement-planks-menu");
            }
            case 98 -> {
                dismiss(mc);
                openFurnace(mc);
            }
            case 110 -> mc.interactionManager.clickSlot(handler.syncId, 31, 0, SlotActionType.QUICK_MOVE, mc.player);
            case 137 -> {
                expect("iron.fuel");
                if (!GuideClient.currentHint().action().contains("2 块可燃木板"))
                    throw new AssertionError("Wrong fuel slot cue");
                capture(mc, "placement-planks-slot");
            }
            case 148 -> mc.interactionManager.clickSlot(handler.syncId, 32, 0, SlotActionType.QUICK_MOVE, mc.player);
            case 186 -> expect("iron.wait");
            case 759 -> {
                expect("iron.take", "炉内铁锭 3");
                if (!handler.getSlot(0).getStack().isEmpty() || !handler.getSlot(1).getStack().isEmpty()
                        || bag.count(Items.BIRCH_PLANKS) != 0 || bag.count(Items.CRIMSON_PLANKS) != 8)
                    throw new AssertionError("Wrong material balance");
                capture(mc, "placement-planks-result");
            }
            case 767 -> {
                feedFurnace(mc, 2, ItemStack.EMPTY);
                mc.currentScreen.close();
            }
            case 768 -> inventory(mc, new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.RAW_IRON, 2),
                    new ItemStack(Items.FURNACE), new ItemStack(Items.BREAD));
            case 785 -> {
                System.out.println("MCGUIDE PLACEMENTS TWO PLANKS THREE IRON PASS");
                return true;
            }
        }
        return false;
    }

    private static void spawnCloud(MinecraftClient mc, boolean breath, int dy) {
        var server = mc.getServer();
        server.execute(() -> {
            var world = server.getWorld(World.END);
            var player = server.getPlayerManager().getPlayerList().getFirst();
            var cloud = new AreaEffectCloudEntity(world, player.getX(), player.getY() + dy, player.getZ());
            if (breath) cloud.setParticleType(ParticleTypes.DRAGON_BREATH);
            cloud.setRadius(2.5F);
            cloud.setDuration(50);
            world.spawnEntity(cloud);
        });
    }

    private static void use(MinecraftClient mc, BlockPos pos) {
        var hit = new BlockHitResult(Vec3d.ofCenter(pos).add(0, .5, 0), Direction.UP, pos, false);
        if (!mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit).isAccepted())
            throw new AssertionError("Rejected interaction at " + pos);
    }

    private static void vitals(MinecraftClient mc, float health, int food) {
        var server = mc.getServer();
        server.execute(() -> {
            var player = server.getPlayerManager().getPlayerList().getFirst();
            player.getHungerManager().setFoodLevel(food);
            player.setHealth(health);
        });
    }

    private static void expect(String id, String count) {
        expect(id);
        if (!count.equals(GuideClient.currentHint().count()))
            throw new AssertionError("Expected " + count + ", got " + GuideClient.currentHint());
    }

    private static void expect(String id) {
        var hint = GuideClient.currentHint();
        if (hint == null || !hint.id().equals(id)) throw new AssertionError(id + " got " + hint);
        System.out.println("MCGUIDE PLACEMENTS " + id + " " + hint.action());
    }
}
