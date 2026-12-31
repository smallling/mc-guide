package io.github.smallling.mcguide.projects.mixin;

import net.minecraft.client.network.PendingUpdateManager;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Expose the client prediction manager only to the optional construction guide. */
@Mixin(ClientWorld.class)
public interface WorldUpdatesAccess {
    @Accessor("pendingUpdateManager")
    PendingUpdateManager mcguideProjects$updates();
}
