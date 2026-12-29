package io.github.smallling.mcguide.mixin;

import net.minecraft.client.gui.hud.BossBarHud;
import net.minecraft.client.gui.hud.ClientBossBar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.UUID;

/** Read only the number of vanilla boss bars to reserve their screen space. */
@Mixin(BossBarHud.class)
public interface BossBarAccess {
    @Accessor("bossBars")
    Map<UUID, ClientBossBar> mcguide$getBossBars();
}
