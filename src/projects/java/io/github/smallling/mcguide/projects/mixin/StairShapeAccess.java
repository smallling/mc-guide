package io.github.smallling.mcguide.projects.mixin;

import net.minecraft.block.BlockState;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.StairShape;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Ask vanilla for the corner shape using just the neighboring blocks in a drawing. */
@Mixin(StairsBlock.class)
public interface StairShapeAccess {
    @Invoker("getStairShape")
    static StairShape mcguideProjects$stairs(BlockState state, BlockView blocks, BlockPos pos) {
        throw new AssertionError();
    }
}
