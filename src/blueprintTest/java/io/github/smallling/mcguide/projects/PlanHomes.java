package io.github.smallling.mcguide.projects;

import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.EnchantingTableBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.fluid.Fluids;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.EnchantmentScreenHandler;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.LightType;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.capture;
import static io.github.smallling.mcguide.projects.Harbor.*;
import static net.minecraft.state.property.Properties.*;

/** Checks completed builds inside a new integrated-server flat save, including indirect effects. */
public final class PlanHomes implements Consumer<MinecraftClient> {
    private static final boolean SAMPLE=Boolean.getBoolean("mcguide.gallery");
    private static void require(boolean ok,String what) { if (!ok) throw new AssertionError("Homes "+what); }

    private static Box playerBox(BlockPos p) {
        return new Box(p.getX()+.2,p.getY(),p.getZ()+.2,p.getX()+.8,p.getY()+1.8,p.getZ()+.8);
    }

    private static void entrances(ServerWorld w) {
        var player=w.getServer().getPlayerManager().getPlayerList().getFirst();
        for (var p:DOORS) {
            var door=p.up();
            var state=w.getBlockState(door);
            var block=(DoorBlock)state.getBlock();
            block.setOpen(player,w,state,door,true);
            var route=playerBox(door).expand(0,0,1);
            require(w.isSpaceEmpty(null,route),"doorway "+door);
            block.setOpen(player,w,w.getBlockState(door),door,false);
            require(!w.isSpaceEmpty(null,route),"door didn't close "+door);
        }
        var chest=HOUSE.add(-2,1,-4);
        var inv=ChestBlock.getInventory((ChestBlock)Blocks.CHEST,w.getBlockState(chest),w,chest,false);
        require(inv!=null && inv.size()==27,"chest lid");
        require(w.getBlockState(HOUSE.add(-2,1,-3)).isOf(Blocks.RED_BED)
                && w.isSpaceEmpty(null,playerBox(HOUSE.add(-1,1,-3))),"bed");
        require(w.getBlockState(HOUSE.add(4,6,-3)).get(LIT),"flue");
        System.out.println("MCGUIDE HOME cottage doors=5 chest=27 bedSide=1 smoke=1");
    }

    private static void greenhouse(ServerWorld w) {
        int count=0, minLight=15;
        require(w.getFluidState(FARM.add(0,0,-4)).isOf(Fluids.WATER),"well");
        new PlanFixture().place(w,"glasshouse",FARM,0,c->c.tile()==Tile.FARMLAND || c.tile()==Tile.WHEAT);
        for (int x:new int[]{-3,-2,2,3}) for(int z=-7;z<=-2;z++) {
            var p=FARM.add(x,0,z);
            // Start dry so the fixture's hydrated default cannot satisfy this test.
            w.setBlockState(p,w.getBlockState(p).with(MOISTURE,0));
            w.getBlockState(p).randomTick(w,p,w.random);
            int light=w.getLightLevel(LightType.BLOCK,p.up());
            minLight=Math.min(minLight,light);
            require(w.getBlockState(p).get(MOISTURE)==7,"dry at "+p);
            require(w.getBlockState(p.up()).isOf(Blocks.WHEAT) && light>=9,"crop "+p+" light="+light);
            var crop=w.getBlockState(p.up());
            for (int n=0;n<800 && crop.get(AGE_7)<7;n++) {
                crop.randomTick(w,p.up(),w.random);
                crop=w.getBlockState(p.up());
            }
            require(crop.get(AGE_7)==7,"growth "+p);
            count++;
        }
        System.out.println("MCGUIDE HOME glasshouse hydrated="+count+" mature="+count+" minBlockLight="+minLight);
    }

    private static void storage(ServerWorld w) {
        int barrels=0,slots=0;
        for(int x:new int[]{-3,3}) for(int y=1;y<=2;y++) for(int z=-5;z<=-2;z++) {
            var at=MILL.add(x,y,z);
            var inv=(Inventory)w.getBlockEntity(at);
            require(w.getBlockState(at).isOf(Blocks.BARREL)
                    && w.isSpaceEmpty(null,playerBox(MILL.add(x>0?2:-2,1,z))),"barrel "+at);
            inv.setStack(0,new ItemStack(Items.WHEAT));
            require(inv.removeStack(0).isOf(Items.WHEAT) && inv.isEmpty(),"storage "+at);
            barrels++; slots+=inv.size();
        }
        require(slots==432,"slots "+slots);
        System.out.println("MCGUIDE HOME windmill accessible="+barrels+" slots="+slots);
    }

    private static void power(ServerWorld w) {
        var table=BOOK.add(0,1,-4);
        require(w.getBlockState(table).isOf(Blocks.ENCHANTING_TABLE),"table");
        long power=EnchantingTableBlock.POWER_PROVIDER_OFFSETS.stream()
                .filter(p->EnchantingTableBlock.canAccessPowerProvider(w,table,p)).count();
        var player=w.getServer().getPlayerManager().getPlayerList().getFirst();
        var handler=new EnchantmentScreenHandler(42,player.getInventory(),ScreenHandlerContext.create(w,table));
        handler.getSlot(0).setStack(new ItemStack(Items.BOOK));
        int top=handler.enchantmentPower[2];
        require(power==15 && top==30,"book power="+power+" option="+top);
        handler.getSlot(0).setStack(ItemStack.EMPTY);
        System.out.println("MCGUIDE HOME library active="+power+" level="+top);
    }

    private static void channel(ServerWorld w) {
        int water=0;
        for(int x=-2;x<=2;x++) for(int z=3;z<=10;z++) for(int y=-1;y<=0;y++) {
            require(w.getFluidState(DOCK.add(x,y,z)).isOf(Fluids.WATER),"channel depth at "+x+","+z);
            water++;
        }
        for (int x:new int[]{-3,3}) {
            var pier=playerBox(DOCK.add(x,1,2)).stretch(0,0,8);
            require(w.isSpaceEmpty(null,pier),"pier blocked on "+x);
        }
        // Translate a real boat collision box, first inward and then out through both beams.
        for (int lane=-1;lane<=1;lane++) {
            // Stop the centre 3/4 of a block short of shore. A Java boat is 1.375 blocks wide.
            var boat=new BoatEntity(w,DOCK.getX()+.5+lane,DOCK.getY()+.62,DOCK.getZ()+11.75);
            for(int direction:new int[]{-1,1}) for(int i=0;i<32;i++) {
                var target=boat.getPos().add(0,0,direction*.25);
                boat.move(MovementType.SELF,new Vec3d(0,0,direction*.25));
                require(boat.squaredDistanceTo(target)<.0001 && w.isSpaceEmpty(boat,boat.getBoundingBox().stretch(0,1.15,0)),
                        "boat clearance "+boat.getPos());
            }
        }
        System.out.println("MCGUIDE HOME boathouse water="+water+" lanes=3 boatMoves=192");
    }

    private static void climb(ServerWorld w) {
        var witness=new ZombieEntity(w); // Unspawned human-width living entity, checks vanilla climbability.
        for(int y=1;y<=15;y++) {
            var at=TOWER.add(0,y,-6);
            witness.setPosition(Vec3d.ofBottomCenter(at));
            require(witness.isClimbing() && w.isSpaceEmpty(null,playerBox(at)),"ladder "+y);
        }
        for(int x:new int[]{-1,1}) {
            var exit=TOWER.add(x,15,-6);
            require(w.isSpaceEmpty(null,playerBox(exit)) && w.getBlockState(exit.down()).isSolidBlock(w,exit.down()),"exit");
        }
        var core=TOWER.add(0,16,-3);
        require(w.getLightLevel(LightType.BLOCK,core)==15,"lamp");
        System.out.println("MCGUIDE HOME lighthouse climbable=15 exits=2 lamp=15");
    }

    private record Shot(String id, BlockPos base, double centerY,double centerZ,
                        double dx,double dy,double dz,int fov,int time) {
        Vec3d eye() { return Vec3d.ofBottomCenter(base).add(dx,centerY+dy,centerZ+dz); }
        void frame(ServerWorld world) {
            world.setTimeOfDay(time);
            var player=world.getServer().getPlayerManager().getPlayerList().getFirst();
            var v=eye();
            player.teleport(world,v.x,v.y-player.getEyeHeight(player.getPose()),v.z,
                    (float)Math.toDegrees(Math.atan2(dx,-dz)), (float)Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz))));
        }
    }
    private static final List<Shot> SCENES=List.of(
            new Shot("cottage",HOUSE,3.9,-2,6.5,1.2,11.6,49,1700),
            new Shot("glasshouse",FARM,3.25,-3.5,7.2,4.1,11.5,51,2500),
            new Shot("windmill",MILL,8.4,-3,7.9,5.5,20.5,56,2300),
            new Shot("boathouse",DOCK,3,5,8.7,3.3,12,49,1300),
            new Shot("library",BOOK,6.4,-4,-8.5,2.9,15.5,53,1600),
            new Shot("lighthouse",TOWER,10.4,-4,13,4,23,56,1600),
            new Shot("harbor",START,5,-4,12.5,26,55,50,1800),
            new Shot("night",START,5,-4,10,20,55,50,12550),
            new Shot("books",BOOK,1.75,-4,0,1.25,3.28,87,14000),
            new Shot("harvest",FARM,1.7,-4.8,0,1.6,4.1,84,13500),
            new Shot("store",MILL,1.9,-3.8,0,1,3.18,86,2200),
            new Shot("port",DOCK,2.1,4,.4,.3,11,57,12450),
            new Shot("beacon",TOWER,10.4,-4,16,1,21,56,13200),
            new Shot("porch",HOUSE,3.25,-2,4.6,.9,12.5,49,12500),
            new Shot("workshop",HOUSE,1.95,-2.85,0,.37,2.4,92,12400),
            new Shot("balcony",TOWER,13,-8,-1,3.62,8,69,9000)
    );

    private Harbor harbor;
    private PlanVisit visit;
    private CompletableFuture<Void> task;
    private int stage, tick, index, waits;
    @Override public void accept(MinecraftClient mc) {
        if (task!=null) {
            if (!task.isDone()) return;
            task.join();
            task=null; tick=0;
        }
        var server=mc.getServer();
        var w=server.getOverworld();
        switch(stage) {
            case 0 -> {
                mc.options.hudHidden=true;
                task=server.submit(()->{
                    var player=server.getPlayerManager().getPlayerList().getFirst();
                    player.changeGameMode(GameMode.SPECTATOR);
                    player.teleport(w,-.5,Y+19,3.5,180,40);
                    harbor=new Harbor(w);
                    harbor.build();
                });
                stage++;
            }
            case 1 -> {
                if(++tick<60) return;
                task=server.submit(()->{
                    entrances(w);
                    greenhouse(w);
                    storage(w);
                    power(w);
                    channel(w);
                    climb(w);
                    var boat=new BoatEntity(w,DOCK.getX()+.12,Y+.6,DOCK.getZ()+6.5);
                    boat.setVariant(BoatEntity.Type.SPRUCE);
                    boat.setYaw(175);
                    require(w.spawnEntity(boat),"boat");
                });
                stage++;
            }
            case 2 -> {
                if(index==(SAMPLE?SCENES.size():6)) {
                    task=server.submit(()->{
                        harbor.labels();
                        w.setTimeOfDay(2200);
                        w.setSpawnPos(START,160);
                        var rules=w.getGameRules();
                        rules.get(GameRules.SPAWN_RADIUS).set(0,server);
                        rules.get(GameRules.RANDOM_TICK_SPEED).set(3,server);
                        var player=server.getPlayerManager().getPlayerList().getFirst();
                        player.teleport(w,START.getX()+.5,Y+.1,START.getZ()+.5,160,0);
                        // B is deliberately available only to a living survival player.
                        player.changeGameMode(GameMode.SURVIVAL);
                    });
                    stage+=2;
                    return;
                }
                var shot=SCENES.get(index);
                mc.options.getFov().setValue(shot.fov);
                task=server.submit(()->shot.frame(w));
                stage++;
            }
            case 3 -> {
                var shot=SCENES.get(index);
                if (mc.player.getEyePos().squaredDistanceTo(shot.eye())>.16) {
                    require(++waits<360,"stalled "+shot.id+" pos="+mc.player.getEyePos()+" want="+shot.eye());
                    return;
                }
                waits=0;
                if(++tick<(SAMPLE?(index==0?76:43):24)) return;
                capture(mc,shot.id);
                System.out.println("MCGUIDE HOME captured "+shot.id);
                index++; tick=0; stage--;
            }
            case 4 -> {
                if(++tick<25) return;
                stage++;
                if (!SAMPLE) {
                    mc.options.hudHidden=false;
                    mc.options.getFov().setValue(70);
                    visit=new PlanVisit();
                    return;
                }
                complete(mc);
            }
            case 5 -> {
                if(visit==null || !visit.walk(mc)) return;
                stage++;
                complete(mc);
            }
        }
    }
    private void complete(MinecraftClient mc) {
        System.out.println("MCGUIDE HOMES PASS builds=6 hydrated=24 slots=432 power=30 lanes=3 ladder=15");
        mc.scheduleStop();
    }
}
