package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.SmokeClient;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameRules;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static net.minecraft.block.Blocks.*;

/**
 * Normal spawner and short-deck trials in the isolated smoke world. The player is
 * positioned beside the slit and given a sword. No direct damage calls or XP grants.
 */
public final class PlanHarvest implements Consumer<MinecraftClient> {
    private static final BlockPos CAGE = new BlockPos(0, 110, 24), BASE = new BlockPos(26, 89, 0);
    private final PlanFixture fixture = new PlanFixture();
    private final Set<UUID> seen = new HashSet<>();
    private volatile MinecraftServer server;
    private volatile boolean finished, deck;
    private volatile int target = -1, hits;
    private String failure;
    private int tick, since, flush = -1, initialXp, firstHit, hold;
    private boolean cageShot, towerShot, reported;
    private int focusTicks, aimedAt = -1;

    public PlanHarvest() { ServerTickEvents.END_SERVER_TICK.register(this::run); }

    @Override public void accept(MinecraftClient mc) {
        if (server == null) server = mc.getServer();
        if (reported) return;
        if (finished) {
            reported = true;
            mc.options.sneakKey.setPressed(false);
            if (failure != null) throw new AssertionError(failure);
            System.out.println("MCGUIDE HARVEST PASS");
            mc.scheduleStop();
            return;
        }
        mc.options.sneakKey.setPressed(true);
        if (target < 0 || !(mc.world.getEntityById(target) instanceof HostileEntity mob) || !mob.isAlive()) return;
        // Aim at feet. Wait until Minecraft itself picks the entity instead of a slab.
        var aim = mob.getPos().add(0, .23, 0).subtract(mc.player.getEyePos());
        mc.player.setYaw((float)Math.toDegrees(Math.atan2(-aim.x, aim.z)));
        mc.player.setPitch((float)Math.toDegrees(-Math.atan2(aim.y, aim.horizontalLength())));
        if (!(mc.crosshairTarget instanceof EntityHitResult hit) || hit.getEntity() != mob
                || !mc.player.getMainHandStack().isOf(Items.DIAMOND_SWORD)
                || mc.player.getAttackCooldownProgress(0) < .995f) return;
        if (aimedAt != target) {
            aimedAt = target;
            focusTicks = 0;
        }
        if (++focusTicks < 9) return;
        if (deck ? !towerShot : !cageShot) {
            SmokeClient.capture(mc, deck ? "xp-02-tower" : "xp-01-cage");
            if (deck) towerShot = true;
            else cageShot = true;
        }
        mc.interactionManager.attackEntity(mc.player, mob);
        mc.player.swingHand(Hand.MAIN_HAND);
        hits++;
        System.out.println("MCGUIDE HARVEST hit " + mob.getType().getTranslationKey() + " " + hits);
    }

    private void run(MinecraftServer current) {
        if (server != current || finished) return;
        try {
            var w = current.getOverworld();
            var player = current.getPlayerManager().getPlayerList().getFirst();
            if (++tick == 1) {
                current.setDifficulty(Difficulty.NORMAL, true);
                w.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(false, server);
                w.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false, server);
                w.setWeather(20000, 0, false, false);
                w.setTimeOfDay(6000);
                w.setBlockState(new BlockPos(0, 109, 0), GLASS.getDefaultState());
                w.setBlockState(CAGE, SPAWNER.getDefaultState());
                fixture.build(w, "spawner", CAGE);
                ((MobSpawnerBlockEntity)w.getBlockEntity(CAGE)).setEntityType(EntityType.ZOMBIE, w.getRandom());
                fixture.build(w, "natural_xp", BASE);
                for (int i = 0; i < 16; i++) {
                    var dispenser = (Inventory)w.getBlockEntity(BASE.add(i, 21, -5));
                    dispenser.setStack(0, new ItemStack(Items.WATER_BUCKET));
                }
                player.getInventory().setStack(0, new ItemStack(Items.DIAMOND_SWORD));
                player.currentScreenHandler.sendContentUpdates();
                initialXp = player.totalExperience;
                stand(player, w, .5);
                return;
            }
            if (!player.isAlive()) throw new AssertionError("Unsafe slit");
            var base = deck ? BASE : CAGE.down(7);
            int left = deck ? 26 : -4, right = deck ? 42 : 5;
            var space = new Box(left, base.getY(), base.getZ() - 4, right, 113, base.getZ() + 5);
            if (deck && flush >= 0) {
                int elapsed = tick - flush;
                if (elapsed == 20 || elapsed == 40 || elapsed == 180 || elapsed == 200)
                    PlanFixture.switchAt(w, BASE.add(7, 21, -8), elapsed == 20 || elapsed == 180);
                if (elapsed > 270) flush = -1;
            }
            if (tick % 5 != 0) return;
            var mobs = w.getEntitiesByClass(HostileEntity.class, space, e -> e.isAlive());
            if (tick % 300 == 0) System.out.println("MCGUIDE HARVEST tick=" + tick + " deck=" + deck +
                    " hits=" + hits + " xp=" + player.totalExperience + " target=" + target + " mobs=" +
                    mobs.stream().limit(3).map(m -> m.getType().getTranslationKey() + " " + m.getPos()).toList());
            if (hits > firstHit && player.totalExperience > initialXp) {
                System.out.println("MCGUIDE HARVEST " + (deck ? "tower" : "spawner") + " gained=" +
                        (player.totalExperience - initialXp) + " hits=" + (hits - firstHit));
                target = -1;
                if (deck) { finished = true; return; }
                w.setBlockState(CAGE, SEA_LANTERN.getDefaultState());
                deck = true;
                seen.clear();
                firstHit = hits;
                since = tick;
                initialXp = player.totalExperience;
                player.teleport(w, .5, 110, .5, 90, 0);
                w.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(true, server);
                return;
            }
            if (tick - since > (deck ? 13000 : 3200)) throw new AssertionError("No XP, deck=" + deck);
            if (target >= 0 && tick < hold && mobs.stream().anyMatch(m -> m.getId() == target)) return;
            target = -1;
            for (var mob : mobs) {
                if (mob.getY() >= base.getY() + (deck ? 20 : 5)) {
                    seen.add(mob.getUuid());
                    if (deck && flush < 0) flush = tick;
                }
                if (mob.getY() >= base.getY() + 1.15 || !seen.contains(mob.getUuid())) continue;
                if (mob.getType() == EntityType.SPIDER || mob.getType() == EntityType.WITCH) continue;
                stand(player, w, mob.getX());
                target = mob.getId();
                hold = tick + 60;
                break;
            }
        } catch (RuntimeException | AssertionError error) {
            failure = error.toString();
            error.printStackTrace();
            finished = true;
        }
    }

    private void stand(ServerPlayerEntity player, ServerWorld world, double x) {
        var base = deck ? BASE : CAGE.down(7);
        if (!world.getBlockState(base.add(0, -1, 6)).isOf(GLASS))
            throw new AssertionError("Missing player walkway");
        player.teleport(world, x, base.getY(), base.getZ() + 6.32, 180f, 0);
    }
}
