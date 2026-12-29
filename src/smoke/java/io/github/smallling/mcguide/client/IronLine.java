package io.github.smallling.mcguide.client;

import net.minecraft.block.Block;
import net.minecraft.block.HopperBlock;
import net.minecraft.block.enums.Orientation;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import static net.minecraft.block.Blocks.*;
import static net.minecraft.util.math.Direction.*;

/** Test-only extension of the iron collector. Real hopper input and a comparator threshold, no forced pulses. */
final class IronLine {
    private final ServerWorld world;
    private final BlockPos filter, crafter, source, overflow, output;

    IronLine(ServerWorld world, BlockPos source) {
        this.world = world;
        this.source = source;
        filter = source.east(9).down(2);
        crafter = filter.down(2).north();
        output = crafter.north();
        overflow = filter.up().south();
        compression();
        sorting();
        // Connect last. The only incoming material is whatever the golems dropped.
        for (int i = 8; i >= 0; i--) hopper(source.down().east(i), EAST);
    }

    private void sorting() {
        hopper(filter.up(), SOUTH);
        put(overflow, CHEST);
        hopper(filter, EAST);
        hopper(filter.down(), DOWN);
        hopper(filter.down(2), NORTH);
        component(filter.east(), COMPARATOR, WEST);
        for (int i = 2; i <= 4; i++) wire(filter.east(i));
        component(filter.east(4).south(), REPEATER, NORTH);
        for (int i = 4; i >= 0; i--) wire(filter.south(2).east(i));
        world.setBlockState(filter.south().down(), REDSTONE_WALL_TORCH.getDefaultState()
                .with(Properties.HORIZONTAL_FACING, NORTH));
        inv(filter).setStack(0, new ItemStack(Items.IRON_INGOT, 41));
        for (int i = 1; i < 5; ++i) inv(filter).setStack(i, new ItemStack(Items.STICK));
        world.updateComparators(filter, HOPPER);
    }

    private void compression() {
        world.setBlockState(crafter, CRAFTER.getDefaultState().with(Properties.ORIENTATION, Orientation.NORTH_UP));
        put(output, CHEST);
        component(crafter.west(), COMPARATOR, EAST);
        // Nine dust cells before the repeater. Signal 8 cannot reach it, but signal 9 does.
        for (int i = 2; i <= 5; ++i) wire(crafter.west(i));
        for (int i = 1; i <= 3; ++i) wire(crafter.west(5).north(i));
        wire(crafter.west(4).north(3));
        wire(crafter.west(3).north(3));
        component(crafter.west(2).north(3), REPEATER, WEST);
        for (int i = -1; i <= 2; ++i) wire(crafter.east(i).north(3));
        for (int i = 2; i >= 0; --i) wire(crafter.east(2).north(i));
        wire(crafter.east());
    }

    private void put(BlockPos p, Block b) { world.setBlockState(p, b.getDefaultState()); }
    private void hopper(BlockPos p, Direction d) {
        world.setBlockState(p, HOPPER.getDefaultState().with(HopperBlock.FACING, d));
    }
    private void wire(BlockPos p) {
        put(p.down(), STONE);
        put(p, REDSTONE_WIRE);
    }
    private void component(BlockPos p, Block b, Direction input) {
        put(p.down(), STONE);
        world.setBlockState(p, b.getDefaultState().with(Properties.HORIZONTAL_FACING, input));
    }
    private Inventory inv(BlockPos p) { return (Inventory) world.getBlockEntity(p); }

    boolean complete() {
        return inv(filter).count(Items.IRON_INGOT) == 41 && inv(filter).count(Items.STICK) == 4
                && inv(overflow).count(Items.IRON_INGOT) == 0 && inv(crafter).count(Items.POPPY) == 0
                && inv(output).count(Items.IRON_BLOCK) > 0;
    }

    String status() {
        return "source=" + inv(source).count(Items.IRON_INGOT) + " filter=" + inv(filter).count(Items.IRON_INGOT)
                + " crafter=" + inv(crafter).count(Items.IRON_INGOT) + " bypass=" + inv(overflow).count(Items.IRON_INGOT)
                + " poppies=" + inv(overflow).count(Items.POPPY) + " blocks=" + inv(output).count(Items.IRON_BLOCK);
    }
}
