package io.github.smallling.mcguide.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Manual opt-in, thirty minutes in a throwaway world. Excluded from every player JAR. */
final class SoakTest {
    private static final int TICKS = 36_000;
    private static final long NANOS = 1_800_000_000_000L;
    private final List<Double> visibleFrames = new ArrayList<>();
    private final List<Double> hiddenFrames = new ArrayList<>();
    private long start, previous;
    private int tick, delay, maxDelay, changes, drags;
    private boolean hidden, waiting, finished;
    private String expectation;

    SoakTest() {
        WorldRenderEvents.END.register(ctx -> {
            long now = System.nanoTime();
            if (previous != 0 && tick % 200 > 20 && tick % 200 < 185
                    && MinecraftClient.getInstance().currentScreen == null) {
                (hidden ? hiddenFrames : visibleFrames).add((now - previous) / 1e6);
            }
            previous = now;
        });
    }

    void tick(MinecraftClient mc) {
        if (finished) return;
        if (tick == 0) {
            start = System.nanoTime();
            System.out.println("MCGUIDE SOAK BEGIN");
        }
        if (tick >= TICKS && System.nanoTime() - start >= NANOS) {
            if (waiting || changes != TICKS / 100 || drags != TICKS / 200)
                throw new AssertionError("Incomplete soak changes=" + changes + " transfers=" + drags);
            finished = true;
            System.out.printf(Locale.ROOT, "MCGUIDE SOAK PASS ticks=%d seconds=%.2f changes=%d drags=%d maxTicks=%d%n",
                    tick, (System.nanoTime() - start) / 1e9, changes, drags, maxDelay);
            report("visible", visibleFrames);
            report("silent", hiddenFrames);
            mc.scheduleStop();
            return;
        }
        if (tick >= TICKS) { tick++; return; }

        if (tick > 0 && tick % 1200 == 0)
            System.out.println("MCGUIDE SOAK ticks=" + tick + " changes=" + changes + " drags=" + drags);

        int part = tick % 200;
        if (tick % 3000 == 0) SmokeClient.pressG();
        if (tick % 3000 == 6) {
            if (tick == 6) {
                SmokeClient.click(mc, "选择目标");
                SmokeClient.click(mc, "优先下矿");
            } else {
                SmokeClient.click(mc, "偏好设置");
                SmokeClient.click(mc, "完全静默 · " + (hidden ? "开" : "关"));
                hidden = !hidden;
            }
            SmokeClient.dismiss(mc);
        }
        if (part == 28 || part == 128) {
            if (waiting) throw new AssertionError("Missing server update for " + expectation);
            boolean stone = part == 28;
            expectation = stone ? "iron.mine" : "done.MINING";
            SmokeClient.inventory(mc, new ItemStack(stone ? Items.STONE_PICKAXE : Items.IRON_PICKAXE),
                    new ItemStack(Items.OAK_PLANKS, 16));
            waiting = true;
            delay = 0;
        }
        if (waiting && mc.player.getInventory().getStack(0).isOf(expectation.equals("iron.mine") ?
                Items.STONE_PICKAXE : Items.IRON_PICKAXE)) {
            var step = GuideClient.currentHint();
            if (hidden ? step == null : step != null && step.id().equals(expectation)) {
                maxDelay = Math.max(maxDelay, delay);
                changes++;
                waiting = false;
            } else if (++delay > 20) {
                throw new AssertionError("Guidance still stale after 20 ticks: " + expectation + " got " + step);
            }
        }
        if (part == 76) mc.setScreen(new InventoryScreen(mc.player));
        if (part == 80 || part == 87) {
            mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, part == 80 ? 37 : 38,
                    0, SlotActionType.PICKUP, mc.player);
        }
        if (part == 95) {
            if (!(mc.currentScreen instanceof InventoryScreen) ||
                    !mc.player.currentScreenHandler.getCursorStack().isEmpty()
                    || mc.player.getInventory().getStack(2).getCount() != 16)
                throw new AssertionError("Unexpected state after inventory transfer");
            mc.currentScreen.close();
            drags++;
        }
        if (part % 8 == 0 && mc.currentScreen == null)
            mc.player.getInventory().selectedSlot = (tick / 8) % 3;
        tick++;
    }

    private static void report(String mode, List<Double> values) {
        if (values.isEmpty()) throw new AssertionError("No rendered frames recorded");
        Collections.sort(values);
        System.out.printf(Locale.ROOT, "MCGUIDE FRAMES %s n=%d median=%.2fms p95=%.2fms%n",
                mode, values.size(), values.get(values.size() / 2), values.get((int)(values.size() * .95)));
    }
}
