package io.github.smallling.mcguide.netfixture;

import io.netty.channel.Channel;
import net.minecraft.network.ClientConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Test JAR only. Lets each local test endpoint delay incoming traffic on its own event loop. */
@Mixin(ClientConnection.class)
public interface PlayChannel {
    @Accessor("channel") Channel mcguideTestChannel();
}
