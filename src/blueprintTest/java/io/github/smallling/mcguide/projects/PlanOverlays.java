package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.capture;
import static io.github.smallling.mcguide.projects.Harbor.*;

/** Render every actual drawing in a survival test world. Compare a central region of two
 * consecutive frames at the same viewpoint with the overlay enabled and disabled. */
public final class PlanOverlays implements Consumer<MinecraftClient> {
    private final ProjectsClient owner;
    private final List<Scene> scenes=new ArrayList<>();
    private record Scene(Project project, boolean xp, BuildPlan plan, BuildMark mark, Vec3d feet,
                         float yaw, float pitch, int fov, long time, String name) {}
    private int stage, index, ticks, rendered, settled;
    private Scene scene;
    private CompletableFuture<Void> job;
    private NativeImage reference;
    private PlanTextures texture;
    private ProjectionBlocks drawing;
    private BlockPos stand;

    public PlanOverlays() {
        owner=FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
                .filter(ProjectsClient.class::isInstance).map(ProjectsClient.class::cast).findFirst().orElseThrow();
        WorldRenderEvents.END.register(ctx->rendered++);
    }

    private static void require(boolean ok,String reason) {
        if (!ok) throw new AssertionError("Overlays "+reason);
    }

    private void add(Project p,boolean xp,BlockPos anchor,int turns,double x,double y,double z,
                     double dx,double dy,double dz,int fov,long time,String name) {
        var plan=BuildPlan.create(p,xp);
        var mark=BuildMark.at(new Blueprint.Pos(anchor.getX(),anchor.getY(),anchor.getZ()),turns,0,xp);
        var feet=Vec3d.ofBottomCenter(anchor).add(x+dx,dy,z+dz);
        scenes.add(new Scene(p,xp,plan,mark,feet,(float)Math.toDegrees(Math.atan2(dx,-dz)),
                (float)Math.toDegrees(Math.atan2(dy+1.62-y,Math.hypot(dx,dz))),fov,time,name));
    }

    private void prepare() {
        for(var p:owner.catalog) {
            switch (p.id()) {
                case "cottage" -> add(p,false,HOUSE,0,0,3.8,-2,7,6,13,51,2000,p.id());
                case "glasshouse" -> add(p,false,FARM,0,0,3.2,-3.5,7.5,6,13,51,2500,p.id());
                case "windmill" -> add(p,false,MILL,0,0,8,-3,8,10,23,57,2300,p.id());
                case "boathouse" -> add(p,false,DOCK,0,0,3,5,9,6,13,49,1300,p.id());
                case "library" -> add(p,false,BOOK,0,0,6.4,-4,-9,8,17,51,1600,p.id());
                case "lighthouse" -> add(p,false,TOWER,0,0,10.6,-4,13,12,26,55,12800,p.id());
                default -> {
                    for (int variant=0;variant<=(p.id().equals("natural")?1:0);variant++) {
                        var plan=BuildPlan.create(p,variant==1);
                        int turn=scenes.size()%4;
                        var a=plan.min().turn(turn);
                        var b=plan.max().turn(turn);
                        double x=(a.x()+b.x())/2.0, z=(a.z()+b.z())/2.0;
                        double y=(a.y()+b.y()+1)/2.0;
                        double span=Math.max(Math.abs(a.x()-b.x()),Math.max(Math.abs(a.z()-b.z()),b.y()-a.y()))+1;
                        add(p,variant==1,new BlockPos(0,40,0),turn,x,y,z,.61*span,Math.ceil(y+.45*span),
                                Math.max(4,span*1.28),51,3800,p.id()+(variant==1?"_xp":""));
                    }
                }
            }
        }
        require(scenes.size()==36,"catalog");
    }

    private void position(ServerWorld world) {
        if (stand!=null) world.setBlockState(stand,Blocks.AIR.getDefaultState());
        var v=scene.feet;
        stand=BlockPos.ofFloored(v).down();
        world.setBlockState(stand,Blocks.BARRIER.getDefaultState());
        world.setTimeOfDay(scene.time);
        world.getServer().getPlayerManager().getPlayerList().getFirst()
                .teleport(world,v.x,v.y,v.z,scene.yaw,scene.pitch);
    }

    // Teleporting down to the village can leave distant sections missing even
    // after the nearest blocks are ready. Wait for actual terrain work to settle
    // before recording either side of an architectural comparison.
    private boolean terrain(MinecraftClient mc, int minTicks, int minFrames) {
        require(ticks<480,"terrain timeout "+scene.name);
        if (ticks<minTicks || rendered<minFrames || !mc.worldRenderer.isTerrainRenderComplete()) {
            settled=0;
            return false;
        }
        return ++settled>=4;
    }

    private void start() {
        var site=owner.book.get(scene.project,0);
        site.construction=scene.project.home()?null:scene.mark;
        site.view(ProjectionView.DEFAULT.enabled(true));
        var active=new Tracking(owner,scene.project,0,site,null);
        active.build=scene.project.home()?BuildRun.trial(scene.plan,scene.mark,site.view())
                :new BuildRun(scene.plan,site,owner.book);
        require(owner.start(active),"attach "+scene.name);
    }

    private void compare(MinecraftClient mc) {
        try(var image=ScreenshotRecorder.takeScreenshot(mc.getFramebuffer())) {
            int w=image.getWidth(),h=image.getHeight(),changed=0;
            for (int y=h/5;y<h*3/4;y+=3) for (int x=w/5;x<w*4/5;x+=3) {
                if (Math.abs(x-w/2)<26 && Math.abs(y-h/2)<70) continue;
                int on=reference.getColor(x,y), off=image.getColor(x,y);
                int delta=Math.abs((on&255)-(off&255))+Math.abs((on>>8&255)-(off>>8&255))
                        +Math.abs((on>>16&255)-(off>>16&255));
                if (delta>36) changed++;
            }
            require(changed>w*h/2000,scene.name+" too few projected pixels "+changed);
            System.out.println("MCGUIDE OVERLAYS frame "+scene.name+" turn="+scene.mark.turns()+" sampled="+changed);
        } finally { if (texture==null) reference.close(); }
    }

    private void build(ServerWorld world) {
        var pos=SiteReader.block(scene.mark.origin());
        var fixture=new PlanFixture();
        if (scene.name.equals("glasshouse"))
            fixture.place(world,scene.name,pos,0,c->c.tile()!=Tile.FARMLAND && c.tile()!=Tile.WHEAT);
        else fixture.build(world,scene.name,pos);
        new Harbor(world).connect(pos);
    }

    @Override public void accept(MinecraftClient mc) {
        var server=mc.getServer();
        if (job!=null) {
            if (!job.isDone()) return;
            job.join();
            job=null;
            ticks=rendered=0;
        }
        switch(stage) {
            case 0 -> {
                owner.open(null);
                mc.setScreen(null);
                prepare();
                PlanTextures.shapes(mc);
                var tiles=java.util.EnumSet.noneOf(Tile.class);
                int cells=0;
                for (var view:scenes) cells+=PlanTextures.check(mc,view.plan,view.xp,tiles);
                System.out.println("MCGUIDE OVERLAYS models headings="+scenes.size()*4+" cells="+cells+" tiles="+tiles.size());
                job=server.submit(()->new Harbor(server.getOverworld()).landscape());
                stage++;
            }
            case 1 -> {
                if (index==scenes.size()) {
                    require(owner.tracking==null,"last project");
                    System.out.println("MCGUIDE OVERLAYS PASS drawings=36 pairs=36 homes=6");
                    stage=11;
                    mc.scheduleStop();
                    return;
                }
                scene=scenes.get(index);
                mc.options.getFov().setValue(scene.fov);
                job=server.submit(()->position(server.getOverworld()));
                stage++;
            }
            case 2 -> {
                require(++ticks<400,"camera "+scene.name+" "+mc.player.getPos()+" "+scene.feet);
                if (mc.player.getPos().squaredDistanceTo(scene.feet)>.04 || rendered<4) return;
                mc.options.hudHidden=false;
                start();
                ticks=rendered=0;
                stage++;
            }
            case 3 -> {
                ticks++;
                if (scene.project.home()) {
                    boolean first=scene.name.equals("cottage");
                    if (!terrain(mc,first?70:29,first?40:12)) return;
                } else if (ticks<8 || rendered<4) return;
                require(owner.tracking!=null && GuideClient.showing(owner.tracking)
                        && owner.tracking.build.projection!=null,"not showing "+scene.name);
                drawing=owner.preview.drawing(owner.tracking.build.projection);
                require(drawing!=null,"texture pipeline did not draw "+scene.name);
                if (scene.project.home() || List.of("trade_hall","smelter","creeper","rail_station","social").contains(scene.name))
                    capture(mc,scene.name);
                reference=ScreenshotRecorder.takeScreenshot(mc.getFramebuffer());
                if (scene.project.home()) texture=new PlanTextures(mc,scene.name,reference,owner.tracking.build.view().opacity(true));
                mc.options.hudHidden=true;
                rendered=0;
                stage++;
            }
            case 4 -> {
                if (rendered<2) return;
                require(!GuideClient.showing(owner.tracking),"hud hidden");
                compare(mc);
                mc.options.hudHidden=false;
                if (texture==null) {
                    owner.stop();
                    index++;
                    stage=1;
                } else {
                    var run=owner.tracking.build;
                    ticks=rendered=0;
                    if (scene.name.equals("cottage")) {
                        run.view(run.view().intensity(0));
                        stage=9;
                    } else {
                        run.view(run.view().simple(true));
                        stage=5;
                    }
                }
            }
            case 9, 10 -> {
                if (++ticks<5 || rendered<3) return;
                var run=owner.tracking.build;
                require(owner.preview.drawing(run.projection)==drawing,"opacity rebuilt the model");
                texture.intensity(mc,run.view().intensity());
                if (stage==9) {
                    run.view(run.view().intensity(2));
                    stage=10;
                } else {
                    run.view(run.view().intensity(1).simple(true));
                    stage=5;
                }
                ticks=rendered=0;
            }
            case 5 -> {
                if (++ticks<6 || rendered<4) return;
                require(owner.preview.drawing(owner.tracking.build.projection)==null,"simple mode left textured mesh");
                capture(mc,scene.name+"-simple");
                owner.stop();
                ticks=rendered=0;
                stage++;
            }
            case 6 -> {
                if (++ticks<6 || rendered<4) return;
                texture.site(mc);
                job=server.submit(()->build(server.getOverworld()));
                stage++;
            }
            case 7 -> {
                if (++ticks<22 || rendered<10) return;
                if (scene.name.equals("glasshouse")) job=server.submit(()->new PlanFixture().place(
                        server.getOverworld(),scene.name,FARM,0,c->c.tile()==Tile.FARMLAND || c.tile()==Tile.WHEAT));
                ticks=rendered=0;
                stage++;
            }
            case 8 -> {
                ticks++;
                if (!terrain(mc,24,10)) return;
                capture(mc,scene.name+"-built");
                try { texture.compare(mc,drawing); }
                finally { texture.close(); }
                texture=null;
                drawing=null;
                index++;
                stage=1;
            }
        }
    }
}
