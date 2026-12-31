package io.github.smallling.mcguide.projects.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.network.PendingUpdateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Vanilla's hasPendingUpdate(pos, state) writes the authoritative state. Use containsKey only. */
@Mixin(PendingUpdateManager.class)
public interface PredictionsAccess {
    @Accessor("blockPosToPendingUpdate")
    Long2ObjectOpenHashMap<?> mcguideProjects$predictions();
}
