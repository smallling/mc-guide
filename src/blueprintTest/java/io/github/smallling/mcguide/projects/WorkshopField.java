package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.HopperScreenHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameRules;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.capture;
import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopBlocks.parse;
import static io.github.smallling.mcguide.projects.WorkshopRun.Mode;

/** Inject mistakes into a disposable server, run the normal client sight checks, fix
 * the real blocks and then mask a wrong hopper with a wall to check occlusion. */
public final class WorkshopField implements Consumer<MinecraftClient> {
    private static final Pos ORIGIN=new Pos(0,-60,0);
    private static final String CROSS="redstone_wire[north=side,east=side,south=side,west=side]";
    private final ProjectsClient owner;
    private Workshop w;
    private WorkshopRun run;
    private final Map<Pos,BlockState> rig=new LinkedHashMap<>();
    private int stage,tick;
    private CompletableFuture<Void> job;

    public WorkshopField() {
        owner=FabricLoader.getInstance().getEntrypoints("client",ClientModInitializer.class).stream()
                .filter(ProjectsClient.class::isInstance).map(ProjectsClient.class::cast).findFirst().orElseThrow();
    }
    private BlockPos at(int x) { return new BlockPos(x,-60,0); }
    private void teleport(MinecraftServer server,int x,int y,int z,float pitch) {
        server.getPlayerManager().getPlayerList().getFirst().teleport(server.getOverworld(),x+.5,-60+y,z+.5,180,pitch);
    }
    private void prepare(MinecraftClient mc) throws IOException {
        var server=mc.getServer();
        w=owner.workshop(mc);
        rig.put(new Pos(-4,0,0),parse("hopper[facing=east]"));
        rig.put(new Pos(-3,0,0),parse("comparator[facing=west]"));
        rig.put(new Pos(-1,0,0),parse("repeater[facing=south,delay=3]"));
        rig.put(new Pos(1,0,0),parse("comparator[facing=west,mode=subtract]"));
        rig.put(new Pos(3,0,0),parse(CROSS));
        rig.put(new Pos(5,0,0),parse(CROSS));
        var drawing=PlanFiles.drawing("capture","检修台","逐一校正",rig);
        String file=w.files.write(drawing,"检修台",List.of(),false);
        w.select(WorkshopBook.Config.of("file:"+file));
        w.change(w.draft.config,ORIGIN,0);
        run=w.draft;
        require(run.plan.last.keySet().equals(rig.keySet()),"position after export");
        job=server.submit(()->{
            var world=server.getOverworld();
            world.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false,server);
            world.setTimeOfDay(2000);
            world.setBlockState(at(0).south(5).up(2),Blocks.STONE.getDefaultState());
            teleport(server,0,3,5,40);
            world.setBlockState(at(-4),parse("hopper[facing=down]"));
            world.setBlockState(at(-3),parse("comparator[facing=west]"));
            world.setBlockState(at(-1),parse("repeater[facing=south]"));
            world.setBlockState(at(-1).north(),Blocks.REDSTONE_BLOCK.getDefaultState());
            world.setBlockState(at(1),parse("comparator[facing=west]"));
            world.setBlockState(at(3),Blocks.REDSTONE_WIRE.getDefaultState());
        });
    }
    private void require(boolean ok,String note) {
        if(!ok) throw new AssertionError("Survey "+stage+" "+note+(run==null?"":" issues="+run.audit.faults()+" "+run.audit.tips()));
    }
    private boolean issue(int x,String detail) {
        return run.audit.faults().stream().anyMatch(f->f.pos().x()==x && f.label().contains(detail));
    }
    private void inventory(MinecraftServer server,boolean full) {
        var container=(Inventory)server.getOverworld().getBlockEntity(at(-4));
        container.setStack(0,new ItemStack(Items.IRON_INGOT,41));
        for(int i=1;i<5;i++) {
            var item=new ItemStack(Items.STICK);
            if(full) item.set(DataComponentTypes.CUSTOM_NAME,Text.literal("test-filter"));
            container.setStack(i,item);
        }
        container.markDirty();
    }
    private void verifyCoach(MinecraftClient mc) {
        var stand=new Pos(-4,-60,1);
        var task=new WorkshopPlan.Task(stand,parse("stone"),"","","",null);
        var c=PlacementCoach.advise(mc,task,stand,WorkshopProbe.read(mc,task,stand));
        require(c.mount()!=null && c.foot()!=null,"stand "+c);
        var high=stand.plus(new Pos(0,3,0));
        var tall=PlacementCoach.advise(mc,task,high,WorkshopProbe.read(mc,task,high));
        require(tall.supports().size()==3 && tall.supports().getFirst().equals(stand),"temporary column "+tall);
        var danger=PlacementCoach.advise(mc,task,PlacementCoach.pos(mc.player.getBlockPos()),
                WorkshopProbe.read(mc,task,PlacementCoach.pos(mc.player.getBlockPos())));
        require(danger.danger().contains("窒息"),"occupied "+danger);
    }
    @Override public void accept(MinecraftClient mc) {
        if(job!=null) {
            if(!job.isDone()) return;
            job.join();job=null;
            tick=0;
        }
        var server=mc.getServer();
        require(++tick<400,"timeout at "+mc.player.getPos()+" "+mc.crosshairTarget+" panel="+(run==null?"":run.audit.recentBox()));
        try {
            switch(stage) {
                case 0 -> prepare(mc);
                case 1 -> {
                    if(tick<25 || mc.player.getBlockY()!=-57) return;
                    w.attach(Mode.DIAGNOSE);
                }
                case 2 -> {
                    if(tick<60 || !GuideClient.showing(run)) return;
                    require(issue(-4,"出口") && issue(-1,"档") && issue(1,"减法"),"orientation");
                    require(issue(3,"点状") && issue(5,"断点"),"dust");
                    require(issue(-1,"串电"),"external power");
                    capture(mc,"faults");
                    run.confirm(mc);
                    require(run.selected!=null,"navigate");
                    System.out.println("MCGUIDE SURVEY errors=hopper+delay+mode+dot+wire+external");
                    job=server.submit(()->{
                        var world=server.getOverworld();
                        world.setBlockState(at(-1).north(),Blocks.AIR.getDefaultState());
                        rig.forEach((p,s)->world.setBlockState(SiteReader.block(ORIGIN.plus(p)),s));
                    });
                }
                case 3 -> {
                    if(tick<70) return;
                    require(run.audit.faults().isEmpty() && run.selected==null,"stale findings");
                    for(int i:run.plan.last.values()) require(run.real.projection().matched(i),"unverified "+run.plan.at(i));
                    capture(mc,"repaired");
                    job=server.submit(()->{
                        var world=server.getOverworld();
                        world.setBlockState(at(-4),parse("hopper[facing=down]"));
                        for(int x=-6;x<=-1;x++) for(int y=0;y<4;y++)
                            world.setBlockState(at(x).south().up(y),Blocks.STONE.getDefaultState());
                    });
                }
                case 4 -> {
                    if(tick<66) return;
                    require(!issue(-4,"出口") && !run.real.projection().matched(run.plan.last.get(new Pos(-4,0,0))),"wall leak");
                    System.out.println("MCGUIDE SURVEY repairs=6 occluded=unknown");
                    job=server.submit(()->{
                        var world=server.getOverworld();
                        for(int x=-6;x<=-1;x++) for(int y=0;y<4;y++)
                            world.setBlockState(at(x).south().up(y),Blocks.AIR.getDefaultState());
                        world.setBlockState(at(-4),parse("hopper[facing=east]"));
                        inventory(server,false);
                        teleport(server,-4,0,3,15);
                    });
                }
                case 5 -> {
                    if(tick<20 || !(mc.crosshairTarget instanceof BlockHitResult h) ||
                            h.getType()!=HitResult.Type.BLOCK || !h.getBlockPos().equals(at(-4))) return;
                    require(run.audit.recentBox().isBlank(),"unopened container");
                    mc.interactionManager.interactBlock(mc.player,Hand.MAIN_HAND,h);
                }
                case 6 -> {
                    if(!(mc.player.currentScreenHandler instanceof HopperScreenHandler)
                            || !run.audit.recentBox().contains("改名")) return;
                    job=server.submit(()->inventory(server,true));
                }
                case 7 -> {
                    if(!run.audit.recentBox().contains("配比相符")) return;
                    mc.player.closeHandledScreen();
                    System.out.println("MCGUIDE SURVEY filter=manual+renamed+41");
                }
                case 8 -> {
                    if(tick<5) return;
                    verifyCoach(mc);
                    PlacementChecks.run(mc);
                    w.stop();
                    System.out.println("MCGUIDE SURVEY stand=1 supports=3 occupied=warn");
                    var test=PlanFiles.drawing("capture","补料","",Map.of(WorkshopPlan.ZERO,parse("gold_block")));
                    String file=w.files.write(test,"补料",List.of(),true);
                    w.select(WorkshopBook.Config.of("file:"+file));
                    w.change(w.draft.config,new Pos(-4,-60,1),0);
                    run=w.draft;
                    run.autoSupply=true;
                    w.attach(Mode.BUILD);
                }
                case 9 -> {
                    if(run.mode!=Mode.GATHER) return;
                    require(run.collecting.item()==Items.GOLD_BLOCK && run.index==0,"wrong supply");
                    run.confirm(mc);
                    require(run.mode==Mode.BUILD,"supply skip");
                }
                case 10 -> {
                    if(tick<24) return;
                    require(run.mode==Mode.BUILD,"repeated reminder");
                    w.attach(Mode.GATHER);
                    job=server.submit(()->{
                        var inv=server.getPlayerManager().getPlayerList().getFirst().getInventory();
                        inv.insertStack(new ItemStack(Items.GOLD_BLOCK));
                    });
                }
                case 11 -> {
                    if(run.mode!=Mode.BUILD || tick<18) return;
                    require(run.index==0 && run.current().equals(new Pos(-4,-60,1)),"lost return");
                    require(mc.world.getBlockState(at(-4).south()).isAir(),"placed without consent");
                    System.out.println("MCGUIDE SURVEY supply=missing+skip+restock+return");
                    job=server.submit(()->teleport(server,-4,0,3,39));
                }
                case 12 -> {
                    if(tick<12 || !(mc.crosshairTarget instanceof BlockHitResult h)
                            || h.getType()!=HitResult.Type.BLOCK || !h.getBlockPos().equals(at(-4).south().down())) return;
                    require(mc.player.getMainHandStack().isOf(Items.GOLD_BLOCK),"held material");
                    require(run.index==0 && h.getBlockPos().equals(run.coach.mount()) && h.getSide()==run.coach.side(),
                            "wrong suggested face "+run.coach);
                    var action=mc.interactionManager.interactBlock(mc.player,Hand.MAIN_HAND,h);
                    require(action.isAccepted(),"normal use rejected");
                    var reading=WorkshopProbe.read(mc,run.task(),run.current());
                    require(reading.state()==BuildProbe.State.PENDING,"predicted placement accepted early "+reading);
                    run.confirm(mc);
                    require(run.index==0,"manual skip of pending block");
                }
                case 13 -> {
                    if(run.index==0) return;
                    require(run.index==1 && run.task().check(),"went past a manual check");
                    require(mc.player.getMainHandStack().isEmpty(),"no survival cost");
                    job=server.submit(()->require(server.getOverworld().getBlockState(at(-4).south()).isOf(Blocks.GOLD_BLOCK),
                            "server did not receive block"));
                }
                case 14 -> {
                    if(tick<12) return;
                    require(run.index==1 && run.task().check(),"auto accepted the manual check");
                    System.out.println("MCGUIDE SURVEY hand=1 pending=1 server=gold_block advanced=1 stopped=manual");
                    net.minecraft.client.option.KeyBinding.onKeyPressed(net.minecraft.client.util.InputUtil.fromKeyCode(
                            org.lwjgl.glfw.GLFW.GLFW_KEY_K,0));
                }
                case 15 -> {
                    if(tick<16) return;
                    require(w.live==null && w.book.recent.getFirst().accepted(),"finish not saved");
                    w.resume(w.book.recent.getFirst());
                    require(w.draft.accepted && w.draft.task().check(),"manual audit not restored");
                    System.out.println("MCGUIDE SURVEY accepted=manual restored=1");
                    System.out.println("MCGUIDE SURVEY PASS");
                    mc.scheduleStop();
                }
            }
            stage++;
            tick=0;
        } catch(IOException ex) { throw new AssertionError(ex); }
    }
}
