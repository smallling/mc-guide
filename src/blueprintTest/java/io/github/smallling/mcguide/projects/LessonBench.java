package io.github.smallling.mcguide.projects;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.*;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.*;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.Lessons.*;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;
import static net.minecraft.block.Blocks.*;
import static net.minecraft.state.property.Properties.*;

/** Real server updates in a disposable world. The shipping project JAR never contains these writes. */
final class LessonBench {
    private final List<Rig> rigs=new ArrayList<>();
    private final Set<String> issues=new TreeSet<>();
    private final List<DistrictBench> lines=new ArrayList<>();
    private volatile MinecraftServer server;
    private volatile boolean done;
    private int tick, checks, predictions;
    private ServerWorld w;
    LessonBench() { ServerTickEvents.END_SERVER_TICK.register(this::run); }
    void start(MinecraftServer active) { server=active; }
    boolean done() { return done; }
    void result() {
        if(!issues.isEmpty()) throw new AssertionError("Lesson circuits "+issues);
        System.out.println("MCGUIDE WORKSHOP transfers="+lines.size()+" filter+bypass+storage");
        System.out.println("MCGUIDE WORKSHOP lessons=15 physical="+rigs.size()+" checks="+checks);
        System.out.println("MCGUIDE WORKSHOP predictions="+predictions);
    }
    private void run(MinecraftServer s) {
        if (server!=s || done) return;
        try {
            tick++;
            if(tick==1) {
                w=s.getOverworld();
                var catalog=Project.load();
                lines.add(new DistrictBench(w,catalog,District.IRON,-40,5,3,Items.IRON_INGOT,this::transfer));
                lines.add(new DistrictBench(w,catalog,District.MOB,-20,16,4,Items.BONE,this::transfer));
                lines.add(new DistrictBench(w,catalog,District.FARM,0,3,0,Items.SUGAR_CANE,this::transfer));
                lines.add(new DistrictBench(w,catalog,District.FARM,20,7,18,Items.WHEAT,this::transfer));
                for(int r=0;r<8;r++) {
                    int j=0;
                    for(var kind:values()) if(kind.project.isEmpty()) {
                        int x=(j%3-1)*24;
                        int z=(j/3-1)*20;
                        rigs.add(new Rig(kind,r,new BlockPos(x,40+20*r,z),catalog));
                        j++;
                    }
                    // The five lessons shared with the classic manual have larger footprints.
                    // Put them on their own test floor, including the four mirrored poses.
                    int otherY=50+20*r;
                    rigs.add(new Rig(REPEAT,r,new BlockPos(0,otherY,0),catalog));
                    rigs.add(new Rig(CLOCK,r,new BlockPos(-17,otherY,-16),catalog));
                    rigs.add(new Rig(DOOR,r,new BlockPos(18,otherY,-16),catalog));
                    rigs.add(new Rig(SORT,r,new BlockPos(-17,otherY,17),catalog));
                    rigs.add(new Rig(CRAFT,r,new BlockPos(18,otherY,17),catalog));
                }
            }
            for(var rig:rigs) rig.step();
            for(var line:lines) line.step(tick);
            if(tick>=453) done=true;
        } catch(Throwable error) {
            issues.add(error.toString());
            error.printStackTrace();
            done=true;
        }
    }

    private void transfer(boolean pass,String name) { if(!pass) issues.add(name); }
    private final class Rig {
        final Lessons kind;
        final int pose;
        final Style style;
        final BlockPos base;
        final WorkshopPlan diagram;
        boolean flash;
        int swaps,frozen;
        boolean left;
        Rig(Lessons kind,int pose,BlockPos base,List<Project> catalog) {
            this.kind=kind; this.pose=pose; this.base=base;
            style=new Style(pose%4,pose>=4,WorkshopBlocks.Palette.ORIGINAL,Repeat.NONE,1,true);
            diagram=kind.design(catalog);
            for (var t:diagram.styled(style).steps) if (!t.check() && !t.air()) {
                var pos=t.pos();
                var target=base.add(pos.x(),pos.y(),pos.z());
                var state=t.state();
                if(state.isOf(REDSTONE_WIRE)) state=WorkshopBlocks.parse("redstone_wire[north=side,south=side,east=side,west=side]");
                if(state.isOf(REDSTONE_LAMP)) state=state.with(LIT,w.isReceivingRedstonePower(target));
                w.setBlockState(target,state);
            }
        }
        BlockPos p(int x,int y,int z) {
            Pos d=style.transform(new Pos(x,y,z));
            return base.add(d.x(),d.y(),d.z());
        }
        BlockState read(int x,int y,int z) { return w.getBlockState(p(x,y,z)); }
        boolean lamp(int x,int z) { return read(x,1,z).get(LIT); }
        void flip(int x,int y,int z,boolean on) { PlanFixture.switchAt(w,p(x,y,z),on); }
        void check(boolean ok,String note) {
            checks++;
            if(!ok) issues.add(kind+" rot="+pose+" "+note+" at "+tick);
        }
        private void compare(Pos at,int expected,int actual) {
            predictions++;
            if(expected!=actual) issues.add(kind+" "+at+" expected "+expected+" got "+actual+" at tick "+tick);
        }
        private int level(boolean bit) { return bit?1:0; }
        // Once the real server has settled, compare every displayed signal in
        // the test board. Test the known truth tables independently below.
        private void verifyModel(int phase,boolean a,boolean b) {
            DemoFrame demo=new DemoFrame(kind,kind==BIT?!b:a,b,false,false,false,phase>=2,32);
            for(int index:diagram.last.values()) {
                var task=diagram.at(index);
                Pos at=task.pos();
                var block=read(at.x(),at.y(),at.z());
                if(block.isOf(REDSTONE_LAMP)) compare(at,level(demo.lamp(at)),level(block.get(LIT)));
                if(block.isOf(REDSTONE_WIRE)) compare(at,demo.dust(at),block.get(POWER));
                if(block.getBlock() instanceof RedstoneTorchBlock) compare(at,level(demo.torch(at)),level(block.get(LIT)));
                if(block.getBlock() instanceof AbstractRedstoneGateBlock) compare(at,level(demo.gate(at)),level(block.get(POWERED)));
                if(block.isOf(OBSERVER)) compare(at,level(demo.pulse()),level(block.get(POWERED)));
                if(block.isOf(LEVER)) compare(at,level(demo.lever(at)),level(block.get(POWERED)));
                if(block.getBlock() instanceof PistonBlock) compare(at,(int)demo.slide(at,true),level(block.get(EXTENDED)));
                if(task.state().isOf(YELLOW_WOOL) || task.state().isOf(SLIME_BLOCK) || task.state().isOf(HONEY_BLOCK)) {
                    int dx=(int)demo.slide(at,false);
                    compare(at,1,level(read(at.x()+dx,at.y(),at.z()).isOf(task.state().getBlock())));
                }
            }
        }
        private Inventory inventory(int x,int y,int z) { return (Inventory)w.getBlockEntity(p(x,y,z)); }
        private void insert(int x,int y,int z,int slot,net.minecraft.item.Item item,int count) {
            var inv=inventory(x,y,z);
            inv.setStack(slot,new ItemStack(item,count));
            inv.markDirty();
            var point=p(x,y,z);
            w.updateComparators(point,w.getBlockState(point).getBlock());
        }
        private void clock() {
            if(tick==18) insert(2,1,0,0,Items.COBBLESTONE,4);
            if(tick<20) return;
            boolean now=read(2,2,0).isOf(REDSTONE_BLOCK);
            if(left!=now) swaps++;
            left=now;
            if(tick==146) {
                check(swaps>=2,"no swaps");
                flip(2,1,-1,true); flip(3,1,-1,true);
            }
            if(tick==156) frozen=swaps;
            if(tick==246) {
                check(frozen==swaps && !read(2,1,0).get(ENABLED) && !read(3,1,0).get(ENABLED),"not stopped");
                flip(2,1,-1,false); flip(3,1,-1,false);
            }
            if(tick==420) check(swaps>=frozen+2,"not restarted");
        }
        private void sort() {
            if(tick==18) {
                insert(0,2,0,0,Items.IRON_INGOT,41);
                for(int i=1;i<=4;i++) insert(0,2,0,i,Items.STICK,1);
            }
            if(tick==55) {
                verifyModel(0,false,false);
                check(inventory(0,2,0).count(Items.IRON_INGOT)==41,"bad filter");
                insert(0,3,0,0,Items.IRON_INGOT,1);
                insert(0,3,0,1,Items.COBBLESTONE,1);
            }
            if(tick==200) {
                check(inventory(0,0,1).count(Items.IRON_INGOT)==1,"sorted output");
                check(inventory(0,3,1).count(Items.COBBLESTONE)==1,"bypass");
                check(inventory(0,2,0).count(Items.IRON_INGOT)==41,"failed to reset");
            }
        }
        private void craft() {
            if(tick==18) insert(1,3,0,0,Items.IRON_INGOT,8);
            if(tick==120) {
                check(inventory(1,1,0).count(Items.IRON_INGOT)==8 && inventory(2,1,0).isEmpty(),"early output");
                verifyModel(1,true,false);
                insert(1,3,0,0,Items.IRON_INGOT,1);
            }
            if(tick==180) {
                check(inventory(2,1,0).count(Items.IRON_BLOCK)==1 && inventory(1,1,0).isEmpty(),"missing block");
                verifyModel(0,false,false);
                insert(1,3,0,0,Items.IRON_INGOT,9);
            }
            if(tick==325) check(inventory(2,1,0).count(Items.IRON_BLOCK)==2,"failed to repeat");
        }
        void step() {
            if(kind==CLOCK) { clock(); return; }
            if(kind==SORT) { sort(); return; }
            if(kind==CRAFT) { craft(); return; }
            if (tick==18 && kind==BIT) {
                var inv=(Inventory)w.getBlockEntity(p(0,1,0));
                inv.setStack(0,new ItemStack(Items.STONE));
            }
            if (kind==FLY) {
                if(tick==24) w.setBlockState(p(-2,2,0),GLASS.getDefaultState());
                if(tick==174) {
                    int x=-20;
                    for(int i=0;i<=9;i++) if(read(i,2,0).isOf(PISTON)) x=i;
                    check(x>=5 && x<=6 && read(9,2,0).isOf(OBSIDIAN),"stop x="+x);
                }
                return;
            }
            if(kind==OBSERVE && tick>=30 && tick<44 && lamp(2,0)) flash=true;
            if (tick<30) return;
            int phase=(tick-30)/38,age=(tick-30)%38;
            if(phase>3) return;
            boolean a=(phase&1)!=0,b=phase>=2;
            if(age==0) {
                switch(kind) {
                    case DOOR -> flip(3,3,2,a);
                    case WIRE,OBSERVE,REPEAT -> flip(0,1,0,a);
                    case NOT -> flip(0,2,0,a);
                    case COMPARE -> { flip(0,1,0,a); flip(2,1,2,b); }
                    case PUSH -> flip(-1,1,1,a);
                    case SLIME -> { flip(0,1,0,a); flip(0,1,1,b); }
                    case GATE -> { flip(-3,1,0,a); flip(3,1,0,b); }
                    case BIT -> { if(!b) flip(-1,1,0,true); else flip(1,1,1,true); }
                    case ADD -> { flip(-4,2,0,a); flip(4,2,0,b); }
                    default -> throw new AssertionError(kind);
                }
            }
            if(kind==BIT && age==10) {
                flip(-1,1,0,false); flip(1,1,1,false);
            }
            if(kind==OBSERVE && phase==1 && age<15 && lamp(2,0)) flash=true;
            if(age!=32) return;
            verifyModel(phase,a,b);
            switch(kind) {
                case DOOR -> {
                    for(int y=3;y<=4;y++) check(read(3,y,0).isAir()==a && read(4,y,0).isAir()==a
                            && read(a?2:3,y,0).isOf(STONE) && read(a?5:4,y,0).isOf(STONE),"gate");
                }
                case REPEAT -> check(lamp(19,0)==a && read(15,1,0).get(POWER)==(a?15:0),"relay");
                case WIRE -> check(read(15,1,0).get(POWER)==(a?1:0) && !lamp(17,0),"distance");
                case NOT -> check(lamp(2,0)!=a,"inverse");
                case COMPARE -> check(lamp(3,0)==(a&&!b),"subtract");
                case OBSERVE -> check(!lamp(2,0) && (phase==0 || flash),"pulse");
                case PUSH -> check(read(1,1,0).get(EXTENDED)==a && read(1,1,2).get(EXTENDED)==a,"push");
                case SLIME -> check(read(a?3:2,1,0).isOf(SLIME_BLOCK) && read(b?3:2,1,1).isOf(HONEY_BLOCK),"honey");
                case GATE -> check(lamp(0,2)==(a||b),"or");
                case BIT -> check(lamp(3,0)!=b,"memory");
                case ADD -> {
                    check(lamp(0,-6)==(a&&b),"carry");
                    check(lamp(0,3)==(a^b),"sum");
                }
            }
        }
    }
}
