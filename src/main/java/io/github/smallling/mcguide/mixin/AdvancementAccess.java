package io.github.smallling.mcguide.mixin;

import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.advancement.AdvancementProgress;
import net.minecraft.client.network.ClientAdvancementManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** Read only the progress the vanilla client already has. Never replace the GUI's listener. */
@Mixin(ClientAdvancementManager.class)
public interface AdvancementAccess {
    @Accessor("advancementProgresses")
    Map<AdvancementEntry, AdvancementProgress> mcguide$getProgress();
}
