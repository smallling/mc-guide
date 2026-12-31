package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;

import java.io.IOException;
import java.nio.file.Files;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import com.google.gson.Gson;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.capture;
import static io.github.smallling.mcguide.projects.WorkshopBook.Config;

/** Independent rendering trial for every workshop family, with the same scene captured
 * twice and the projection hidden on the second exposure. */
public final class WorkshopGallery implements Consumer<MinecraftClient> {
    private final ProjectsClient owner;
    private final boolean motion=Boolean.getBoolean("mcguide.motion");
    private final List<String> scenes=new ArrayList<>();
    private int stage,tick,index,rendered;
    private final List<Entry> catalog=new ArrayList<>();
    private record Material(String key,String label,int count,String hint) {}
    private record Entry(String id,String title,String family,String description,String check,
                         int width,int depth,int height,int blocks,int steps,int components,
                         List<Material> supplies,List<String> zones,List<String> observations) {}
    private Workshop work;
    private WorkshopRun run;
    private Vec3d feet;
    private BlockPos stand;
    private NativeImage on;
    private CompletableFuture<Void> job;
    private String name;
    private long started;

    public WorkshopGallery() {
        owner=FabricLoader.getInstance().getEntrypoints("client",ClientModInitializer.class).stream()
                .filter(ProjectsClient.class::isInstance).map(ProjectsClient.class::cast).findFirst().orElseThrow();
        WorldRenderEvents.END.register(ctx -> rendered++);
        if(!motion) {
            for(var a:Architecture.values()) scenes.add(a.id());
            for(var d:District.values()) scenes.add(d.id());
        }
        for(var l:Lessons.values()) scenes.add(l.id());
    }
    private void require(boolean ok,String reason) { if(!ok) throw new AssertionError("Gallery "+name+" "+reason); }

    private void next(MinecraftClient mc) {
        String id=scenes.get(index);
        name=id.replace(':','-');
        var server=mc.getServer();
        try {
            work.select(Config.of(id));
            var b=work.draft.plan.box;
            work.change(work.draft.config,new Blueprint.Pos(0,-60-b.min().y(),0),0);
            run=work.draft;
            run.arrows=false;
            run.channel=MotionGuide.Channel.STILL;
            if(motion) {
                run.channel=switch(run.lesson) {
                    case PUSH,SLIME,DOOR,CLOCK,FLY -> MotionGuide.Channel.ALL;
                    case SORT,CRAFT -> MotionGuide.Channel.GOODS;
                    default -> MotionGuide.Channel.POWER;
                };
                run.playing=false;
                run.clock=run.lesson==Lessons.OBSERVE?2:run.lesson==Lessons.CLOCK?0:3;
            }
            run.sky=WorkshopRun.Sky.DAY;
            run.view=run.view.labels(false).intensity(2);
            var center=new Vec3d((b.min().x()+b.max().x()+1)/2.0,-60+b.height()*.46,(b.min().z()+b.max().z()+1)/2.0);
            double breadth=Math.max(b.depth(),b.width());
            double angle=id.startsWith("lesson:")?.19:.58;
            double elevation=id.startsWith("lesson:")?.83:id.startsWith("base:")?.64:b.height()>breadth*1.3?.22:.42;
            double distance=Math.max(5,.93*b.height()+.67*breadth*Math.cos(elevation)+.35*breadth*Math.sin(elevation));
            if(id.startsWith("base:")) distance=Math.min(78,distance);
            if(id.startsWith("lesson:")) distance=Math.max(5,breadth*1.08);
            var offset=new Vec3d(Math.sin(angle)*Math.cos(elevation),Math.sin(elevation),Math.cos(angle)*Math.cos(elevation)).multiply(distance);
            var camera=center.add(offset);
            feet=new Vec3d(camera.x,Math.max(-60,Math.ceil(camera.y-1.62)),camera.z);
            var delta=feet.add(0,1.62,0).subtract(center);
            mc.options.getFov().setValue(id.startsWith("base:")?72:53);
            job=server.submit(()->{
                var world=server.getOverworld();
                world.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false,server);
                world.getGameRules().get(GameRules.ANNOUNCE_ADVANCEMENTS).set(false,server);
                world.setTimeOfDay(2200);
                if(index==0) {
                    // Keep roaming animals and the player's hand out of the comparison area.
                    world.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(false,server);
                    world.getEntitiesByClass(net.minecraft.entity.mob.MobEntity.class,
                                    new net.minecraft.util.math.Box(-88,-64,-88,88,100,88),e->true)
                            .forEach(net.minecraft.entity.Entity::discard);
                    server.getPlayerManager().getPlayerList().getFirst().addStatusEffect(
                            new net.minecraft.entity.effect.StatusEffectInstance(
                                    net.minecraft.entity.effect.StatusEffects.INVISIBILITY,100000,0,false,false,false));
                }
                if(stand!=null && stand.getY()>-61) world.setBlockState(stand,Blocks.AIR.getDefaultState());
                stand=BlockPos.ofFloored(feet).down();
                if(stand.getY()>-61) world.setBlockState(stand,Blocks.GRASS_BLOCK.getDefaultState());
                server.getPlayerManager().getPlayerList().getFirst().teleport(world,feet.x,feet.y,feet.z,
                        (float)Math.toDegrees(Math.atan2(delta.x,-delta.z)),
                        (float)Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z))));
            });
        } catch(IOException ex) { throw new AssertionError(ex); }
    }
    private void catalogEntry() {
        var plan=run.plan;
        var b=plan.box;
        String group=run.lesson!=null?"第 "+run.lesson.level+" 级 · "+Lessons.LEVELS.get(run.lesson.level-1):
                name.startsWith("base-")?"基地规划":Architecture.valueOf(name.substring(4).toUpperCase(Locale.ROOT)).group;
        String acceptance=run.lesson!=null?run.lesson.practice:plan.steps.reversed().stream()
                .filter(WorkshopPlan.Task::check).findFirst().map(t->t.label()+"。"+t.tip()).orElse("");
        var materials=plan.supplies(0,null,Map.of(),i->false).stream()
                .map(s->new Material(s.key(),s.name(),s.need(),SupplyHints.get(s.item()))).toList();
        var modules=plan.zones.stream().map(zone->zone.name()+" · "+zone.bounds().size()).toList();
        List<String> observations=new ArrayList<>();
        if(run.lesson!=null) for(int i=0;i<(run.lesson.two()?4:2);i++) {
            boolean a=(i&1)>0,second=i>=2;
            observations.add("A "+(a?1:0)+(run.lesson.two()?"   B "+(second?1:0):"")+"    "+run.lesson.output(a,second,0));
        }
        catalog.add(new Entry(name,plan.name,group,plan.note,acceptance,b.width(),b.depth(),b.height(),
                plan.solids,plan.steps.size(),plan.circuits,materials,modules,observations));
    }

    // Save a second, compressed copy of the same framebuffer for the offline guide.
    private void snapshot(MinecraftClient mc,String key) {
        capture(mc,key);
        var dir=mc.runDirectory.toPath().resolve("captures");
        try {
            var png=ImageIO.read(dir.resolve(key+".png").toFile());
            var rgb=new BufferedImage(png.getWidth(),png.getHeight(),BufferedImage.TYPE_INT_RGB);
            var g=rgb.createGraphics();
            try { g.drawImage(png,0,0,null); } finally { g.dispose(); }
            if(!ImageIO.write(rgb,"jpg",dir.resolve(key+".jpg").toFile())) throw new IOException("JPEG encoder unavailable");
        } catch(IOException e) { throw new AssertionError(e); }
    }

    private void compare(MinecraftClient mc) {
        try(var off=ScreenshotRecorder.takeScreenshot(mc.getFramebuffer());var reference=on) {
            int w=off.getWidth(),h=off.getHeight(),changed=0;
            int stride=motion?1:3;
            for(int y=h/6;y<5*h/6;y+=stride) for(int x=w/10;x<w*9/10;x+=stride) {
                if(!motion && Math.abs(x-w/2)<46 && Math.abs(y-h/2)<56) continue;
                int a=reference.getColor(x,y),b=off.getColor(x,y);
                if(Math.abs((a&255)-(b&255))+Math.abs((a>>8&255)-(b>>8&255))+Math.abs((a>>16&255)-(b>>16&255))>48)
                    changed++;
            }
            require(changed>=(motion?20:160),"few visible pixels "+changed);
            System.out.println("MCGUIDE "+(motion?"MOTION":"GALLERY3")+" "+name+" blocks="+run.plan.solids+" visible="+changed);
        }
    }

    @Override public void accept(MinecraftClient mc) {
        if (job!=null) {
            if(!job.isDone()) return;
            job.join(); job=null; rendered=0; tick=0;
        }
        switch(stage) {
            case 0 -> { work=owner.workshop(mc); stage++; }
            case 1 -> {
                if(index==scenes.size()) {
                    if(!motion) try {
                        Files.writeString(mc.runDirectory.toPath().resolve("workshop-index.json"),new Gson().toJson(catalog));
                    } catch(IOException e) { throw new AssertionError(e); }
                    System.out.println(motion?"MCGUIDE MOTION PASS pairs=15":"MCGUIDE GALLERY3 PASS architecture=36 bases=5 courses=15");
                    mc.scheduleStop(); stage=5; return;
                }
                next(mc);
                stage++;
            }
            case 2 -> {
                require(++tick<800,"waiting for camera "+feet+" "+mc.player.getPos());
                if(mc.player.getPos().squaredDistanceTo(feet)>.12 || rendered<5) return;
                work.attach(WorkshopRun.Mode.PREVIEW);
                tick=rendered=0; stage++;
                started=System.nanoTime();
            }
            case 3 -> {
                require(++tick<600,"preview timeout");
                if(!GuideClient.showing(run) || rendered<(index==0?45:6)) return;
                var drawing=work.preview.drawing(run.display.projection());
                require(drawing!=null && drawing.pieces.size()==run.plan.solids,"mesh");
                System.out.println("GALLERY3_TIME "+name+" frames="+rendered+" ms="+(System.nanoTime()-started)/1_000_000);
                snapshot(mc,name);
                if(!motion) catalogEntry();
                on=ScreenshotRecorder.takeScreenshot(mc.getFramebuffer());
                if(motion) {
                    run.clock=switch(run.lesson) {
                        case FLY -> 138;
                        case CLOCK -> 20;
                        case OBSERVE -> 26;
                        case SORT,CRAFT -> 13;
                        default -> 54;
                    };
                } else mc.options.hudHidden=true;
                rendered=0;stage++;
            }
            case 4 -> {
                if(rendered<2) return;
                if(motion) {
                    require(GuideClient.showing(run) && !run.playing && work.preview.drawing(run.display.projection())!=null,"pose");
                    snapshot(mc,name+"-next");
                } else require(!GuideClient.showing(run),"F1");
                compare(mc);
                work.stop();
                mc.options.hudHidden=false;
                index++;stage=1;
            }
        }
    }
}
