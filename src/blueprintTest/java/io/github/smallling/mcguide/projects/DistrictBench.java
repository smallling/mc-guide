package io.github.smallling.mcguide.projects;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.List;
import java.util.function.BiConsumer;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;

/** The scope here is the interfaces between modules. Drive each farm's output chest,
 * retain every intervening hopper and circuit, and inspect the far warehouse and bypass. */
final class DistrictBench {
    private final ServerWorld world;
    private final int y, outlet, z, sorter, warehouse;
    private final boolean iron;
    private final Item input;
    private final BiConsumer<Boolean,String> verify;

    DistrictBench(ServerWorld world, List<Project> catalog, District area, int y, int outlet, int z, Item input,
                  BiConsumer<Boolean,String> verify) {
        this.world=world; this.y=y; this.outlet=outlet; this.z=z; this.input=input;
        this.verify=verify;
        iron=area==District.IRON;
        sorter=iron?19:outlet+7;
        warehouse=iron?sorter+17:sorter+10;
        var build=area.design(catalog,0,false).styled(Style.DEFAULT);
        // Extract only the relevant links, filter and craft modules. Source blocks from the
        // separate farm test cases are replaced by the same chest in the same location.
        world.setBlockState(p(outlet,input==Items.WHEAT?1:0,z),Blocks.CHEST.getDefaultState());
        for (Task task:build.steps) {
            var at=task.pos();
            if (task.check() || at.z()<z || at.z()>z+11 || at.x()<outlet || at.x()>warehouse) continue;
            if (at.y()>=0 && !(at.y()==0 && at.x()==outlet && at.z()==z && input==Items.WHEAT)) continue;
            world.setBlockState(p(at.x(),at.y(),at.z()),task.state(),Block.NOTIFY_ALL);
        }
    }
    private BlockPos p(int x,int h,int depth) { return new BlockPos(x-19,y+h,depth-8); }
    private Inventory at(BlockPos p) { return (Inventory) world.getBlockEntity(p); }
    private void set(BlockPos p,int i,Item item,int n) {
        at(p).setStack(i,new ItemStack(item,n));
        world.updateComparators(p,world.getBlockState(p).getBlock());
    }
    void step(int tick) {
        var source=p(outlet,input==Items.WHEAT?1:0,z);
        var filter=p(sorter,-2,z);
        if (tick==18) {
            set(filter,0,input,41);
            for(int i=1;i<=4;i++) set(filter,i,Items.STICK,1);
        }
        if (tick==50) {
            set(source,0,input,iron?9:3);
            set(source,1,Items.COBBLESTONE,1);
        }
        if (tick==452) {
            var output=p(warehouse,iron?-8:-5,z+1);
            int count=at(output).count(iron?Items.IRON_BLOCK:input);
            verify.accept(at(source).isEmpty(),input+" source not empty");
            verify.accept(at(filter).count(input)==41,input+" filter balance "+at(filter).count(input));
            verify.accept(at(p(sorter,-1,z+1)).count(Items.COBBLESTONE)==1,input+" bypass");
            verify.accept(count==(iron?1:3),input+" net "+count);
        }
    }
}
