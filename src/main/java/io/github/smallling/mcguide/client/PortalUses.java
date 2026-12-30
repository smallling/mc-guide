package io.github.smallling.mcguide.client;

import io.github.smallling.mcguide.guide.GuideSession;
import io.github.smallling.mcguide.guide.Kind;
import io.github.smallling.mcguide.guide.Observation;
import net.minecraft.block.Blocks;
import net.minecraft.block.EndPortalFrameBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/** Match local input with a change in the world and a change in the inventory. */
final class PortalUses {
    private record Attempt(Kind kind, int expires) {}
    private static final int MAX_DELAY = 10;
    private int retryUntil = -1;
    private final Map<BlockPos, Attempt> attempts = new HashMap<>();

    private final EyeLaunch launch;

    PortalUses() { this(new EyeLaunch()); }
    PortalUses(EyeLaunch launch) { this.launch = launch; }

    void clear() {
        retryUntil = -1;
        attempts.clear();
        launch.clear();
    }

    void throwAttempt(World world, ItemStack hand, int tick) {
        if (hand.isOf(Items.ENDER_EYE) && world.getRegistryKey().equals(World.OVERWORLD)) {
            launch.use(tick);
        }
    }

    void observeSpawn(Entity entity, Entity player, int tick) {
        if (launch.waiting(tick) && entity.getType() == EntityType.EYE_OF_ENDER && player.squaredDistanceTo(entity) < 16)
            launch.spawn(tick);
    }

    void use(World world, ItemStack hand, BlockHitResult hit, int tick) {
        if (!world.getRegistryKey().equals(World.OVERWORLD)) return;
        if (!hand.isOf(Items.OBSIDIAN) && !hand.isOf(Items.ENDER_EYE)) return;
        BlockPos pos = hit.getBlockPos();
        var block = world.getBlockState(pos);
        Kind kind;
        if (hand.isOf(Items.ENDER_EYE)) {
            if (!block.isOf(Blocks.END_PORTAL_FRAME) || block.get(EndPortalFrameBlock.EYE)) return;
            kind = Kind.ENDER_EYE;
        } else {
            if (!block.isReplaceable()) pos = pos.offset(hit.getSide());
            if (!world.getBlockState(pos).isReplaceable()) return;
            kind = Kind.OBSIDIAN;
        }
        expect(pos, kind, tick);
    }

    void expect(BlockPos pos, Kind kind, int tick) {
        if (attempts.size() < 12 || attempts.containsKey(pos))
            attempts.put(pos.toImmutable(), new Attempt(kind, tick + 30));
    }

    boolean retrying() { return retryUntil >= 0 || launch.pendingSpend(); }

    Optional<GuideSession.Placements> check(World world, int tick, Observation before, Observation now) {
        if (attempts.isEmpty() && !launch.waiting(tick)) {
            clear();
            return Optional.of(GuideSession.Placements.NONE);
        }
        if (before == null || !now.overworld() || !before.overworld()) {
            clear();
            return Optional.of(GuideSession.Placements.NONE);
        }
        return sample(tick, before.count(Kind.OBSIDIAN) - now.count(Kind.OBSIDIAN),
                before.count(Kind.ENDER_EYE) - now.count(Kind.ENDER_EYE),
                world::isChunkLoaded, (pos, kind) -> {
                    var state = world.getBlockState(pos);
                    return kind == Kind.OBSIDIAN ? state.isOf(Blocks.OBSIDIAN)
                            : state.isOf(Blocks.END_PORTAL_FRAME) && state.get(EndPortalFrameBlock.EYE);
                });
    }

    // Empty means keep the previous snapshot. Safety still runs every tick. Never delay an
    // unrelated loss, guess from a spent item alone or carry an unmatched click into the next loss.
    Optional<GuideSession.Placements> sample(int tick, int stoneLoss, int eyeLoss,
                                            Predicate<BlockPos> loaded, BiPredicate<BlockPos, Kind> matches) {
        int stones = 0, eyes = 0, stoneClicks = 0, eyeClicks = 0;
        var verified = new HashSet<BlockPos>();
        var it = attempts.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            var used = entry.getValue();
            if (tick > used.expires() || !loaded.test(entry.getKey())) {
                it.remove();
                continue;
            }
            if (used.kind() == Kind.OBSIDIAN) {
                if (stoneLoss <= 0) continue;
                stoneClicks++;
            } else {
                if (eyeLoss <= 0) continue;
                eyeClicks++;
            }
            if (matches.test(entry.getKey(), used.kind())) {
                verified.add(entry.getKey());
                if (used.kind() == Kind.OBSIDIAN) stones++;
                else eyes++;
            }
        }
        if (stoneLoss > 0 && stoneLoss <= stoneClicks && stoneLoss != stones
                || eyeLoss > 0 && eyeLoss <= eyeClicks && eyeLoss != eyes) {
            if (retryUntil < 0) retryUntil = tick + MAX_DELAY;
            if (tick < retryUntil) return Optional.empty();
        }
        retryUntil = -1;
        // Two fast clicks can have separate inventory replies. Consume only the confirmed
        // positions on a match, but discard stale attempts of that kind on an ambiguous loss.
        boolean rejectStone = stoneLoss > 0 && stoneLoss != stones;
        boolean rejectEye = eyeLoss > 0 && eyeLoss != eyes;
        attempts.entrySet().removeIf(e -> verified.contains(e.getKey())
                || (e.getValue().kind() == Kind.OBSIDIAN ? rejectStone : rejectEye));
        boolean launched = launch.sample(tick, eyeLoss, eyes);
        // A throw may reach a remote client as an inventory packet followed by
        // a spawn packet. Avoid flashing the storage hint between those replies.
        if (eyeLoss == 1 && stoneLoss <= 0 && eyeClicks == 0 && launch.pendingSpend())
            return Optional.empty();
        return Optional.of(new GuideSession.Placements(stones, eyes, launched));
    }
}
