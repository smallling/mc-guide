package io.github.smallling.mcguide.projects.mixin;

import net.minecraft.block.BlockState;
import net.minecraft.block.RedstoneWireBlock;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The read-only overload used when redstone dust connects to adjacent components. */
@Mixin(RedstoneWireBlock.class)
public interface WireShapeAccess {
    @Invoker("getPlacementState")
    BlockState mcguideProjects$wire(BlockView blocks, BlockState state, BlockPos pos);
}
