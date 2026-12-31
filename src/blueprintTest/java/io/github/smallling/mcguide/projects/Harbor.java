package io.github.smallling.mcguide.projects;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SignText;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameRules;

import java.util.List;
import java.util.Random;

import static net.minecraft.state.property.Properties.*;

/** Scenery for the disposable client trial and a walkable sample save. Never in a player JAR. */
final class Harbor {
    static final BlockPos HOUSE = base(-14,1), FARM = base(-29,-9), MILL = base(-8,-15);
    static final BlockPos DOCK = base(1,8), BOOK = base(11,-10), TOWER = base(22,11);
    static final List<BlockPos> DOORS = List.of(HOUSE,FARM,MILL,BOOK,TOWER);
    static final BlockPos START = base(-4,3);
    static final int Y = -60;
    private final ServerWorld world;
    private final Random rand = new Random(26332);

    static BlockPos base(int x,int z) { return new BlockPos(x,Y,z); }
    Harbor(ServerWorld world) { this.world = world; }

    private void set(BlockPos p,Block b) { set(p,b.getDefaultState()); }
    private void set(BlockPos p,BlockState s) {
        world.setBlockState(p,s,Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
    }

    private int coast(int x) {
        if (x>=-5 && x<=7) return 8;
        return 7+(int)Math.round(12*Math.exp(-Math.pow((x-23)/9.0,2))
                +6*Math.exp(-Math.pow((x+24)/9.0,2))+1.2*Math.sin(x/4.0));
    }

    private int top(int x,int z) {
        if(z>=coast(x)-2) return 1;
        int height=0;
        for (int[] peak:HILLS) {
            double d=Math.hypot((x-peak[0])*.87,z-peak[1]);
            height=Math.max(height,(int)(peak[2]-d*.80+.5*Math.sin(x+z*.45)+.4*Math.cos(z-.8*x)));
        }
        // Leave a flat setback for each building, including a strip for scaffolding.
        for (var door:DOORS) {
            int margin=Math.max(Math.abs(x-door.getX()),Math.abs(z+4-door.getZ()));
            height=Math.min(height,Math.max(0,margin-6));
        }
        return height;
    }
    private static final int[][] HILLS={{-39,-13,7},{-33,-27,9},{-23,-34,8},{-9,-36,9},
            {4,-34,10},{17,-36,8},{25,-23,9},{34,-11,6},{40,0,7},{-45,6,5}};
    private BlockPos ground(int x,int z) { return base(x,z).up(top(x,z)); }

    private void terrain() {
        for (int x=-57;x<=57;x++) for (int z=2;z<=63;z++) {
            int shore = coast(x);
            var p = base(x,z);
            if (z>=shore && Math.abs(x)<57 && z<63) {
                set(p.down(2),rand.nextInt(5)==0?Blocks.GRAVEL:Blocks.SAND);
                set(p.down(),Blocks.WATER);
                set(p,Blocks.WATER);
            } else if (top(x,z)>0) {
                set(p,z==shore-1 || z>=shore ? Blocks.SAND : Blocks.GRASS_BLOCK);
            }
        }
        for (int x=-54;x<=51;x++) for (int z=-48;z<coast(x)-2;z++) {
            int h=top(x,z);
            for(int i=0;i<h;i++) {
                var p=base(x,z).up(i);
                if(i==h-1) set(p,Blocks.GRASS_BLOCK);
                else set(p,i>h-3?Blocks.DIRT:Blocks.STONE);
            }
            int n=rand.nextInt(100);
            if(n<19) set(base(x,z).up(h), n<15?Blocks.SHORT_GRASS:n==15?Blocks.CORNFLOWER:n==16?Blocks.DANDELION:Blocks.OXEYE_DAISY);
        }
        // Keep air around every template, including the porch and ladder.
        for (var door:DOORS) for (int x=-5;x<=5;x++) for(int z=-9;z<=3;z++) {
            var p=door.add(x,0,z);
            if (!world.getBlockState(p).isOf(Blocks.GRASS_BLOCK) && !world.getBlockState(p).isOf(Blocks.SAND))
                set(p,Blocks.AIR);
        }
    }

    private void lane(int x0,int z0,int x1,int z1,int radius) {
        int dx=Integer.compare(x1,x0),dz=Integer.compare(z1,z0);
        for (int x=x0,z=z0; ; x+=dx,z+=dz) {
            for (int i=-radius;i<=radius;i++) {
                var p=ground(x+i*dz,z+i*dx);
                if (p.getY()<=Y) set(p,Blocks.AIR);
                int n=rand.nextInt(14);
                set(p.down(),n<2?Blocks.COARSE_DIRT:n==2?Blocks.GRAVEL:Blocks.DIRT_PATH);
            }
            if(x==x1 && z==z1) break;
        }
    }

    private void tree(int x,int z,int h,boolean cherry) {
        var foot=ground(x,z);
        var leaves=(cherry?Blocks.CHERRY_LEAVES:Blocks.SPRUCE_LEAVES).getDefaultState().with(PERSISTENT,true);
        set(foot,Blocks.AIR);
        for(int y=0;y<h-1;y++) set(foot.up(y),cherry?Blocks.CHERRY_LOG:Blocks.SPRUCE_LOG);
        for (int t=0;t<h-2;t++) {
            if (cherry && t>3) break;
            int r=cherry?(t==0?2:3):t==0?0:Math.min(3,(t+1)/2+(t%2==0?1:0));
            for(int i=-r;i<=r;i++) for(int j=-r;j<=r;j++) {
                if (i==0 && j==0 && t>1 || r>1 && i*i+j*j>r*r+rand.nextInt(2)) continue;
                if (cherry && Math.abs(i)+Math.abs(j)>2 && rand.nextInt(4)==0) continue;
                var p=foot.add(i,h-t,j);
                if (world.isAir(p) || world.getBlockState(p).isOf(Blocks.SHORT_GRASS)) set(p,leaves);
            }
        }
    }
    private void light(int x,int z) {
        var p=ground(x,z);
        set(p,Blocks.STONE_BRICK_WALL);
        for(int y=1;y<=2;y++) set(p.up(y),Blocks.SPRUCE_FENCE);
        set(p.up(3),Blocks.LANTERN);
    }

    private void garden() {
        lane(-30,3,16,3,1);
        lane(1,3,1,7,1);
        lane(-29,-7,-29,3,1);
        lane(-29,-5,19,-5,1);
        lane(-8,-14,-8,-5,1);
        lane(-2,-5,-2,3,1);
        lane(11,-8,11,3,1);
        lane(16,3,16,14,1);
        lane(16,14,23,14,1);
        for (int[] t:new int[][]{{-35,-6,8},{-38,-17,11},{-24,-23,9},{-33,-23,13},{-13,-32,12},
                {-11,-28,8},{-6,-32,11},{1,-28,9},{4,-25,6},{22,-20,9},{25,-16,11},{25,-7,8},
                {29,-8,8},{33,5,10},{36,1,7},{29,1,6},{-35,0,6},{-38,4,12},
                {-39,7,9},{-36,5,7},{-27,-30,9},{-3,-32,8},{-17,-29,11},{-16,-26,8},{24,-23,8}})
            tree(t[0],t[1],t[2],false);
        for(int x=-45;x<=43;x+=5) tree(x,-36+rand.nextInt(8),8+rand.nextInt(6),false);
        for(int z=-23;z<=3;z+=5) {
            tree(37+rand.nextInt(4),z,7+rand.nextInt(6),false);
            tree(-41+rand.nextInt(4),z,7+rand.nextInt(6),false);
        }
        tree(3,-15,7,true);
        tree(19,-14,7,true);
        tree(15,-24,7,true);
        tree(-21,-16,7,true);
        for (int[] l : new int[][]{{-27,1},{-19,5},{-7,5},{-4,-7},{-13,-7},{-19,-3},{5,-3},{13,1},
                {3,5},{14,8},{19,12},{26,14},{-31,-7}}) light(l[0],l[1]);

        // Small neighbouring plots for context. Not part of the greenhouse test.
        for (int sx:new int[]{-18,-3}) for(int x=sx;x<sx+6;x++) for(int z=-14;z<=-8;z++) {
            var p=base(x,z);
            if(x==sx+2 && z==-11) {
                set(p.down(),Blocks.WATER);
                set(p,Blocks.AIR);
            } else {
                set(p.down(),Blocks.FARMLAND.getDefaultState().with(MOISTURE,7));
                set(p,Blocks.WHEAT.getDefaultState().with(AGE_7,rand.nextInt(5)==0?6:7));
            }
        }
        for (int[] bed:new int[][]{{-25,0,6},{-19,6,8},{-10,0,4},{-5,1,4},{3,1,6},
                {7,-9,1},{6,-11,1},{16,-11,1},{6,-8,3},{14,-8,4},{4,5,5},{24,6,6},{-35,-7,4}}) {
            for (int i=0;i<bed[2];i++) {
                var p=ground(bed[0]+i,bed[1]);
                if (world.getBlockState(p.down()).isOf(Blocks.GRASS_BLOCK)) {
                    if(i%3==0) set(p,i%2==0?Blocks.ORANGE_TULIP:Blocks.WHITE_TULIP);
                    else set(p,(i%2==0?Blocks.AZALEA_LEAVES:Blocks.FLOWERING_AZALEA_LEAVES).getDefaultState().with(PERSISTENT,true));
                }
            }
        }
        for(int x=-32;x<=32;x++) {
            if (x>=-5 && x<=7 || x>=20 && x<=24 || x==16 || x==-19) continue;
            var p=base(x,coast(x));
            int n=rand.nextInt(7);
            if(n<=1) {
                set(p.north().up(),Blocks.SUGAR_CANE);
                if(n==1) set(p.north().up(2),Blocks.SUGAR_CANE);
            } else if(n==2) {
                set(p,Blocks.STONE);
                set(p.up(),Blocks.ANDESITE_SLAB);
            } else if(n==3) set(p.south(1+rand.nextInt(2)).up(),Blocks.LILY_PAD);
        }
        for(int x:new int[]{-31,-24,-11,10,27}) {
            var p=base(x,coast(x)+3);
            for(int i=-1;i<=1;i++) {
                set(p.east(i),Blocks.STONE);
                set(p.east(i).up(),i==0?Blocks.MOSSY_COBBLESTONE:Blocks.COBBLESTONE_SLAB);
            }
            set(p.south(),Blocks.ANDESITE);
        }
    }

    void landscape() {
        var rules=world.getGameRules();
        for (var key:List.of(GameRules.DO_DAYLIGHT_CYCLE,GameRules.DO_MOB_SPAWNING,GameRules.DO_WEATHER_CYCLE,GameRules.DO_FIRE_TICK))
            rules.get(key).set(false,world.getServer());
        rules.get(GameRules.RANDOM_TICK_SPEED).set(0,world.getServer());
        world.setTimeOfDay(2000);
        world.setWeather(200000,0,false,false);
        terrain();
        garden();
    }

    void build() {
        landscape();
        var f=new PlanFixture();
        f.build(world,"cottage",HOUSE);
        // The light engine runs independently. The middle rib shades the beds until
        // lantern light propagates. Plant only after that update, as a player would.
        f.place(world,"glasshouse",FARM,0,c->c.tile()!=Tile.FARMLAND && c.tile()!=Tile.WHEAT);
        f.build(world,"windmill",MILL);
        f.build(world,"boathouse",DOCK);
        f.build(world,"library",BOOK);
        f.build(world,"lighthouse",TOWER);
        for (var door:DOORS) for(int dx=-2;dx<=2;dx++) for(int dz=1;dz<=2;dz++) {
            var soil=door.add(dx,0,dz);
            if(world.getBlockState(soil).isOf(Blocks.DIRT)) set(soil,Blocks.GRASS_BLOCK);
        }
        // A direct fixture bypasses the item's placement-state calculation. Reconnect
        // glass panes and railings before checking the world's real collision shapes.
        for (var door:List.of(HOUSE,FARM,MILL,DOCK,BOOK,TOWER)) connect(door);
    }

    void connect(BlockPos door) {
        for (var p:BlockPos.iterate(door.add(-5,0,-9),door.add(5,22,10))) {
            var state=world.getBlockState(p);
            if (state.isOf(Blocks.GLASS_PANE) || state.isOf(Blocks.SPRUCE_FENCE)
                    || state.isOf(Blocks.BRICK_WALL) || state.getBlock() instanceof net.minecraft.block.StairsBlock)
                set(p,Block.postProcessState(state,world,p));
        }
    }

    private void sign(BlockPos p, String title,String note,BlockPos origin) {
        var at=ground(p.getX(),p.getZ());
        set(at.down(),Blocks.STONE_BRICKS);
        set(at,Blocks.BIRCH_SIGN);
        var tag=new SignText().withMessage(0,Text.literal("◆  "+title+"  ◆"))
                .withMessage(1,Text.literal(note)).withMessage(2,Text.literal("图纸原点  XYZ"))
                .withMessage(3,Text.literal(origin.getX()+"  "+origin.getY()+"  "+origin.getZ()));
        if (!(world.getBlockEntity(at) instanceof SignBlockEntity entity)) throw new AssertionError("Sign");
        entity.setText(tag,true);
        entity.setText(tag,false);
        entity.setWaxed(true);
    }

    void labels() {
        sign(HOUSE.add(-3,0,3),"炉边木屋","床与手作角",HOUSE);
        sign(FARM.add(2,0,2),"拱顶温室","两畦小麦",FARM);
        sign(MILL.add(-2,0,3),"风车仓库","16 只木桶",MILL);
        sign(BOOK.add(-2,0,2),"附魔书阁","15 个书架",BOOK);
        sign(DOCK.add(3,0,-1),"水岸船坞","船道朝南",DOCK);
        sign(TOWER.add(3,0,2),"海岬灯塔","沿内梯登顶",TOWER);
    }
}
