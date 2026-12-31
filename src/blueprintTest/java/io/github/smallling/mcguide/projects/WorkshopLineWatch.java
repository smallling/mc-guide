package io.github.smallling.mcguide.projects;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeverBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.LightType;

import java.util.*;
import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.capture;
import static io.github.smallling.mcguide.client.SmokeClient.click;
import static net.minecraft.state.property.Properties.POWERED;

/** End-to-end meter test. Only the smoke JAR contains the site fixture. A normal
 * server spawns and kills golems, moves the drops and crafts the output. Compare
 * the player's open-barrel counter to the server independently for ten minutes. */
public final class WorkshopLineWatch implements Consumer<MinecraftClient> {
    private static final BlockPos BASE=new BlockPos(-16,190,0);
    private static final BlockPos BIN=BASE.add(36,-8,4), FILTER=BASE.add(19,-2,3), LEVER=BASE.add(-6,1,-2);
    private final ProjectsClient owner;
    private final List<VillagerEntity> villagers=new ArrayList<>();
    private final Set<UUID> slept=new HashSet<>(),golems=new HashSet<>();
    private volatile MinecraftServer server;
    private volatile Throwable failure;
    private volatile boolean positioned,baseline,complete;
    private volatile int finalBlocks;
    private int stage,warmup,run=-1,shaded;
    private ServerWorld world;
    private ZombieEntity zombie;

    public WorkshopLineWatch() {
        owner=FabricLoader.getInstance().getEntrypoints("client",ClientModInitializer.class).stream()
                .filter(ProjectsClient.class::isInstance).map(ProjectsClient.class::cast).findFirst().orElseThrow();
        ServerTickEvents.END_SERVER_TICK.register(this::serverTick);
    }
    private static void require(boolean ok,String reason) { if(!ok) throw new AssertionError(reason); }
    private Inventory inventory(BlockPos at) { return (Inventory)world.getBlockEntity(at); }
    private void site(MinecraftServer current) {
        world=current.getOverworld();
        current.setDifficulty(Difficulty.NORMAL,true);
        world.setTimeOfDay(12900);
        new PlanFixture().build(world,"panic",BASE);
        var plan=District.IRON.design(Project.load(),0,false).styled(WorkshopPlan.Style.DEFAULT);
        String alreadyPlaced=plan.zones.getFirst().name()+" / ";
        for(var task:plan.steps) {
            if(task.check() || task.section().startsWith(alreadyPlaced)) continue;
            var p=task.pos();
            world.setBlockState(BASE.add(p.x(),p.y(),p.z()),task.state());
        }
        require(world.getBlockState(BIN).isOf(Blocks.BARREL) && inventory(BIN).isEmpty(),"warehouse");
        var filter=inventory(FILTER);
        filter.setStack(0,new ItemStack(Items.IRON_INGOT,41));
        for(int i=1;i<5;i++) {
            var item=new ItemStack(Items.STICK);
            item.set(DataComponentTypes.CUSTOM_NAME,Text.literal("filter"));
            filter.setStack(i,item);
        }
        filter.markDirty();
        world.updateComparators(FILTER,Blocks.HOPPER);
        current.getPlayerManager().getPlayerList().getFirst().teleport(world,
                BIN.getX()+.5,BIN.getY(),BIN.getZ()+2.5,180,29);
        positioned=true;
    }
    private void populate() {
        zombie=new ZombieEntity(world);
        zombie.refreshPositionAndAngles(BASE.getX()+.5,BASE.getY()+3,BASE.getZ()-4.5,0,0);
        zombie.setCustomName(Text.literal("Workshop trial"));
        zombie.setPersistent();
        require(world.spawnEntity(zombie),"zombie");
        for(int x=-1;x<=1;x++) {
            var v=new VillagerEntity(EntityType.VILLAGER,world);
            v.refreshPositionAndAngles(BASE.getX()+x+.5,BASE.getY()+3,BASE.getZ()-1.5,0,0);
            require(world.spawnEntity(v),"villager");
            villagers.add(v);
        }
    }
    private void serverTick(MinecraftServer current) {
        if(current!=server || failure!=null || complete) return;
        try {
            if(world==null) { site(current);return; }
            if(run<0) {
                require(++warmup<2600,"unable to warm up "+slept.size()+" "+baseline);
                if(villagers.isEmpty()) {
                    var eyes=BASE.add(0,4,-5);
                    shaded=world.getLightLevel(LightType.SKY,eyes.up())==0 &&
                            world.getLightLevel(LightType.SKY,eyes)<15?shaded+1:0;
                    if(shaded>=2) populate();
                    return;
                }
                for(var v:villagers) if(v.isSleeping()) slept.add(v.getUuid());
                if(!baseline || slept.size()<3 || warmup<120) return;
                require(inventory(BIN).isEmpty() && inventory(FILTER).count(Items.IRON_INGOT)==41,"baseline inventory");
                world.setTimeOfDay(0); // end the prepared first night before the measurement
                var lever=world.getBlockState(LEVER);
                require(!lever.get(POWERED),"shutter already powered");
                ((LeverBlock)lever.getBlock()).togglePower(lever,world,LEVER,null);
                System.out.println("MCGUIDE LINEWATCH slept=3 filter=41 warehouse=0");
                run=0;
                return;
            }
            run++;
            if(run%10==0) {
                for(var e:world.getEntitiesByType(EntityType.IRON_GOLEM, Entity::isAlive)) golems.add(e.getUuid());
                require(zombie.isAlive() && !zombie.isOnFire() && villagers.stream().allMatch(Entity::isAlive),"residents");
            }
            if(run%1200==0) {
                int iron=inventory(BIN).count(Items.IRON_BLOCK);
                System.out.println("MCGUIDE LINEWATCH minute="+run/1200+" golems="+golems.size()+" blocks="+iron);
                if(run==12000) {
                    require(golems.size()>=3 && iron>0,"no automatic output");
                    finalBlocks=iron;
                    complete=true;
                }
            }
        } catch(Throwable t) { failure=t; }
    }

    @Override public void accept(MinecraftClient mc) {
        if(failure!=null) throw new AssertionError("Production fixture",failure);
        if(server==null) {
            mc.options.getMaxFps().setValue(10);
            server=mc.getServer();
        }
        if(!positioned) return;
        if(stage==0) {
            if(!(mc.crosshairTarget instanceof BlockHitResult hit)
                    || hit.getType()!=HitResult.Type.BLOCK || !hit.getBlockPos().equals(BIN)) return;
            owner.workshop(mc).open(null,false);
            click(mc,"产量监测");
            click(mc,"绑定输出箱");
            click(mc,"品种 全部物品");
            click(mc,"品种 铁锭");
            click(mc,"关闭");
            require(owner.workshop.watch.product().equals("铁块"),"item selection");
            mc.interactionManager.interactBlock(mc.player,Hand.MAIN_HAND,hit);
            stage++;
            return;
        }
        var meter=owner.workshop.watch.rate;
        if(stage==1) {
            if(!(mc.currentScreen instanceof GenericContainerScreen) || meter.samples()<2) return;
            require(meter.count()==0,"unexpected output before starting");
            baseline=true;
            stage++;
        }
        if(stage==2) {
            require(mc.currentScreen instanceof GenericContainerScreen,"lost warehouse screen");
            if(!complete || meter.sampled()<600_000 || meter.count()!=finalBlocks) return;
            require(meter.net()==finalBlocks && meter.removed()==0 && meter.gaps()==0,"net does not match server");
            require(meter.ready() && meter.samples()>=400,"insufficient meter data");
            System.out.printf(Locale.ROOT,"MCGUIDE LINEWATCH measured=%d net=%d ms=%d samples=%d gaps=0 rate=%.2f%n",
                    meter.count(),meter.net(),meter.sampled(),meter.samples(),meter.rate());
            mc.player.closeHandledScreen();
            owner.workshop.open(null,false);
            click(mc,"产量监测");
            stage++;
            return;
        }
        if(stage>=3 && ++stage==10) {
            capture(mc,"linewatch");
            System.out.println("MCGUIDE LINEWATCH PASS");
            mc.scheduleStop();
        }
    }
}
