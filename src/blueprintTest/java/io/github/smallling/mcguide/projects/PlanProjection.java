package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameRules;

import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.*;
import static org.lwjgl.glfw.GLFW.*;

/** Only loaded by the disposable test client. Use the real menus, keybindings and frame buffer. */
public final class PlanProjection implements Consumer<MinecraftClient> {
    private static final BlockPos BASE = new BlockPos(0,-60,0);
    private static final BlockPos WRONG = BASE.east(2);
    private final ProjectsClient owner;
    private int tick, waiting, trial, goalAge;
    private boolean rendered;
    private BuildRun run;
    private BuildMark initial;
    private ProjectionBlocks beforeReload;
    private NativeImage floor;
    private java.util.concurrent.CompletableFuture<Void> reload;

    public PlanProjection() {
        owner=FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
                .filter(ProjectsClient.class::isInstance).map(ProjectsClient.class::cast).findFirst().orElseThrow();
        WorldRenderEvents.END.register(ctx->{ if(MinecraftClient.getInstance().currentScreen==null) rendered=true; });
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->ScreenEvents.afterRender(screen)
                .register((s,draw,x,y,delta)->rendered=true));
    }

    private void require(boolean ok,String message) {
        if(!ok) throw new AssertionError("Projection t="+tick+" "+message+" "+GuideClient.currentHint());
    }
    private static void key(int code) { KeyBinding.onKeyPressed(InputUtil.fromKeyCode(code,0)); }
    private static void choose(MinecraftClient mc, String... labels) {
        for (String label:labels) click(mc,label);
    }
    private void checkMenu(MinecraftClient mc) {
        for(var child:mc.currentScreen.children()) if(child instanceof PressableWidget b)
            require(mc.textRenderer.getWidth(b.getMessage())<=b.getWidth()-6,"clipped "+b.getMessage());
    }
    private static boolean aimed(MinecraftClient mc) {
        return mc.crosshairTarget instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK
                && hit.getSide()==Direction.UP && hit.getBlockPos().equals(BASE.down());
    }
    private static void origin(MinecraftClient mc) {
        var server=mc.getServer();
        mc.options.getFov().setValue(70);
        server.execute(()->server.getPlayerManager().getPlayerList().getFirst().teleport(server.getOverworld(),
                .5,-60,3.5,180,28.4f));
    }
    private static void setup(MinecraftClient mc) {
        var server=mc.getServer();
        server.execute(()->{
            var w=server.getOverworld();
            w.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false,server);
            w.getGameRules().get(GameRules.ANNOUNCE_ADVANCEMENTS).set(false,server);
            w.setTimeOfDay(2500);
        });
        origin(mc);
    }
    private static void stock(MinecraftClient mc) {
        inventory(mc,new ItemStack(Items.COBBLESTONE,19),new ItemStack(Items.OAK_PLANKS,32),
                new ItemStack(Items.SPRUCE_STAIRS,64),new ItemStack(Items.SPRUCE_LOG,25),new ItemStack(Items.SPRUCE_WOOD,9));
        var server=mc.getServer();
        server.execute(()->{
            var player=server.getPlayerManager().getPlayerList().getFirst();
            player.setStackInHand(Hand.OFF_HAND,new ItemStack(Items.SPRUCE_PLANKS,21));
            player.currentScreenHandler.sendContentUpdates();
        });
    }
    private static void view(MinecraftClient mc,int dx,int y,int dz,double lookY,int fov,long time) {
        var server=mc.getServer();
        mc.options.getFov().setValue(fov);
        server.execute(()->{
            var w=server.getOverworld();
            w.setTimeOfDay(time);
            var player=server.getPlayerManager().getPlayerList().getFirst();
            w.setBlockState(BASE.add(dx,y-1,dz),Blocks.GRASS_BLOCK.getDefaultState());
            player.teleport(w,dx+.5,-60+y,dz+.5,(float)Math.toDegrees(Math.atan2(dx,-dz-2)),
                    (float)Math.toDegrees(Math.atan2(y+1.62-lookY,Math.hypot(dx,dz+2))));
        });
    }
    private void checkRunningStates(MinecraftClient mc) {
        var b=new BuildPlan.Builder("running");
        b.begin("检查","施工中的净空和耕地");
        b.put(0,0,0,Tile.AIR);
        b.put(1,0,0,Tile.FARMLAND);
        b.check(0,1,0,"完成","确认");
        var plan=b.finish();
        var water=Blocks.WATER.getDefaultState();
        var source=BuildProbe.compare(mc.world,BASE,water,plan.at(0),0);
        var flow=BuildProbe.compare(mc.world,BASE,water.with(net.minecraft.block.FluidBlock.LEVEL,6),plan.at(0),0);
        var lit=BuildProbe.compare(mc.world,BASE,Blocks.NETHER_PORTAL.getDefaultState(),plan.at(0),0);
        var soil=BuildProbe.compare(mc.world,BASE,Blocks.GRASS_BLOCK.getDefaultState(),plan.at(1),0);
        require(source.problem() && source.detail()==BuildProbe.Detail.NORMAL,"water source must be removed");
        require(flow.problem() && flow.detail()==BuildProbe.Detail.FLOW,"waterway detail");
        require(lit.problem() && lit.detail()==BuildProbe.Detail.PORTAL,"portal detail");
        require(soil.problem() && soil.detail()==BuildProbe.Detail.TILL,"soil detail");
    }

    private Projection.Counts counts() { return run.projection.counts(run.view(),run.mark().index()); }

    // On a slow renderer hundreds of client ticks can pass between two camera positions.
    // The survival HUD fades after 1,900 unchanged ticks. Always check the actual G page.
    private void openRestoredGoal(MinecraftClient mc) {
        require(owner.tracking==null && mc.currentScreen==null && !mc.options.hudHidden,"tracking still active");
        int elapsed=mc.player.age-goalAge;
        var hud=GuideClient.currentHint();
        require(hud==null ? elapsed>1900 : hud.id().equals("build.plan"),"restored HUD at "+elapsed);
        System.out.println("MCGUIDE RESTORED elapsed="+elapsed+" visible="+(hud!=null));
        pressG();
    }

    private void trial(MinecraftClient mc) {
        switch(++trial) {
            case 5 -> {
                require(owner.tracking.build.trialStart!=null && owner.tracking.site.construction==null,"trial created site");
                var preview=owner.tracking.build;
                require(preview.appearanceOnly() && preview.aim==null && !preview.view().simple(),"default appearance");
                pressG();
            }
            case 10 -> {
                checkMenu(mc);
                choose(mc,"向北一格","向西一格","升高一格","右转 90°","简化色块","淡显","现场核对");
                var preview=owner.tracking.build;
                require(!preview.appearanceOnly() && preview.view().simple() && preview.view().intensity()==0,"simple trial");
                choose(mc,"方块材质","高亮","现场核对");
                require(preview.appearanceOnly() && !preview.view().simple() && preview.view().intensity()==2,"bright trial");
            }
            case 13 -> {
                capture(mc,"preview");
                click(mc,"继续试摆");
                view(mc,-12,5,8,4.45,52,2900);
            }
            case 20 -> {
                var run=owner.tracking.build;
                require(SiteReader.block(run.mark().origin()).equals(BASE.north().west().up())
                        && run.mark().turns()==1 && run.mark().index()==0,"trial offset");
                require(run.projection.origin.equals(run.mark().origin()) && owner.tracking.site.construction==null,"trial saved");
                var hud=GuideClient.currentHint();
                require(hud!=null && hud.id().equals("work.cottage.preview"),"trial HUD");
                require(owner.preview.drawing(run.projection)!=null && run.aim==null,"texture preview missing");
                capture(mc,"trial");
                pressG();
            }
            case 24 -> {
                choose(mc,"向东一格","向南一格","降低一格","取消试摆");
                origin(mc);
            }
            case 32 -> {
                var house=owner.catalog.stream().filter(p->p.id().equals("cottage")).findFirst().orElseThrow();
                require(owner.book.get(house,0).construction==null,"cancel changed book");
                require(owner.book.get(house,0).view().equals(ProjectionView.DEFAULT),"trial wrote display options");
                openRestoredGoal(mc);
            }
            case 35 -> {
                checkHandbook(mc,"build.plan");
                dismiss(mc);
                key(GLFW_KEY_B);
            }
            case 39 -> choose(mc,"实用建筑","炉边木屋","逐格建造","全息投影","试摆位置");
            case 45 -> pressG();
            case 52 -> choose(mc,"升高一格","右转 90°","恢复原位","确认开工");
            case 62 -> {
                require(owner.tracking.build.trialStart==null && owner.tracking.site.construction!=null,"trial not committed");
                System.out.println("MCGUIDE PROJECTION trial=move+turn cancel=clean restore=1 commit=1");
            }
        }
    }

    // A successful mesh upload does not guarantee the final post-processed frame
    // contains the floor. Compare with H off and look for both kinds of guide.
    private void visibleFloor(MinecraftClient mc) {
        try (var on=floor; var off=ScreenshotRecorder.takeScreenshot(mc.getFramebuffer())) {
            int w=on.getWidth(),h=on.getHeight(),changed=0,mint=0,red=0;
            for (int y=h/4;y<3*h/4;y+=2) for (int x=w/5;x<4*w/5;x+=2) {
                if (Math.abs(x-w/2)<w/5 && Math.abs(y-h/2)<80) continue;
                int a=on.getColor(x,y), b=off.getColor(x,y);
                int r=a&255, g=a>>8&255, blue=a>>16&255;
                int delta=Math.abs(r-(b&255))+Math.abs(g-(b>>8&255))+Math.abs(blue-(b>>16&255));
                if (delta<55) continue;
                changed++;
                if (g>160 && g>r+50 && blue>115) mint++;
                if (r>207 && r>g+80 && blue<125) red++;
            }
            require(changed>w*h/200 && mint>24 && red>12,
                    "invisible projection or guides "+changed+" mint="+mint+" red="+red);
        }
        floor=null;
    }

    @Override public void accept(MinecraftClient mc) {
        if (reload!=null) {
            if (!reload.isDone() || mc.getOverlay()!=null) return;
            reload.join();
            reload=null;
            rendered=false;
        }
        if (!rendered || mc.currentScreen==null && mc.isPaused()) return;
        rendered=false;
        if (tick==29 && trial<69) { trial(mc); return; }
        boolean ready=switch(tick) {
            case 1, 223 -> aimed(mc);
            default -> true;
        };
        if (!ready) {
            require(++waiting<400,"waiting "+mc.currentScreen+" "+mc.crosshairTarget+" "+mc.player.getPos());
            return;
        }
        waiting=0;
        var server=mc.getServer();
        switch(++tick) {
            case 1 -> {
                if (mc.getWindow().getWidth()<=1000) {
                    mc.options.getGuiScale().setValue(3);
                    mc.onResolutionChanged();
                }
                checkRunningStates(mc);
                setup(mc);
            }
            case 3 -> pressG();
            case 9 -> {
                choose(mc,"选择目标","修建小屋","关闭");
                goalAge=mc.player.age;
            }
            case 20 -> key(GLFW_KEY_B);
            case 26 -> choose(mc,"实用建筑","炉边木屋","逐格建造","全息投影");
            case 29 -> {
                checkMenu(mc);
                require(owner.tracking==null,"preview began tracking");
                capture(mc,"menu");
                click(mc,"试摆位置");
            }
            case 38 -> {
                run=owner.tracking.build;
                initial=run.mark();
                require(initial.index()==0 && SiteReader.block(initial.origin()).equals(BASE)
                        && run.projection!=null,"anchor");
                view(mc,8,4,12,3.8,49,2200);
            }
            case 66 -> {
                capture(mc,"whole");
                beforeReload=owner.preview.drawing(run.projection);
                require(beforeReload!=null && !run.view().simple(),"textures not enabled");
                reload=mc.reloadResources();
            }
            case 73 -> {
                var refreshed=owner.preview.drawing(run.projection);
                require(refreshed!=null && refreshed!=beforeReload && run.mark().equals(initial),"stale reload");
                beforeReload=null;
                System.out.println("MCGUIDE PROJECTION textures=vanilla opacity=3 survey=toggle cancel=clean reload=1");
                view(mc,6,4,12,3.8,49,13100);
            }
            case 85 -> {
                capture(mc,"evening");
                stock(mc);
                server.execute(()->{
                    var w=server.getOverworld();
                    w.setBlockState(WRONG,Blocks.BRICKS.getDefaultState());
                    w.setBlockState(BASE.west(),Blocks.COBBLESTONE.getDefaultState());
                });
                view(mc,3,4,5,.95,63,2800);
                pressG();
            }
            case 92 -> choose(mc,"全息投影","单层投影","高亮","应用投影");
            case 120 -> {
                capture(mc,"layer");
                floor=ScreenshotRecorder.takeScreenshot(mc.getFramebuffer());
                require(run.aim!=null && run.aim.index()!=0 && run.aim.caption().contains("随身 32"),
                        "floor crosshair "+run.aim);
                var n=counts();
                require(run.projection.height()==0 && n.wrong()==1 && n.matching()==1 && n.missing()>15,"layer "+n);
                System.out.println("MCGUIDE PROJECTION layer=0 correct=1 wrong=1 missing=visible");
                pressG();
            }
            case 125 -> click(mc,"全息投影");
            case 128 -> {
                capture(mc,"inspect");
                choose(mc,"查看准星","全息投影","查看错格","全息投影","只看错误","应用投影");
                require(run.mark().equals(initial),"inspection moved cursor");
            }
            case 146 -> {
                capture(mc,"error");
                pressG();
            }
            case 151 -> {
                choose(mc,"全息投影","只看缺错","应用投影");
            }
            case 155 -> key(GLFW_KEY_RIGHT_BRACKET);
            case 164 -> {
                require(run.projection.height()==1 && counts().wrong()==0,"higher");
                capture(mc,"one");
                key(GLFW_KEY_LEFT_BRACKET);
            }
            case 181 -> {
                require(run.projection.height()==0 && counts().wrong()==1 && run.mark().equals(initial),"lower");
                key(GLFW_KEY_H);
            }
            case 186 -> {
                require(run.projection==null && owner.tracking.build==run,"toggle off");
                capture(mc,"off");
                visibleFloor(mc);
                key(GLFW_KEY_H);
            }
            case 206 -> {
                require(run.projection!=null && run.view().filter()==ProjectionView.Filter.DIFFERENCES,"toggle on");
                pressG();
            }
            case 210 -> {
                click(mc,"材料清单");
                var rows=PackList.calculate(run.plan,0,null,run.projection,PackList.read(mc.player.getInventory()));
                require(rows.contains(new PackList.Row(Tile.FIR,28,0,21))
                        && rows.contains(new PackList.Row(Tile.COBBLE,25,1,19)),"bill "+rows);
            }
            case 213 -> {
                checkMenu(mc);
                capture(mc,"bill");
                choose(mc,"单层 Y0","只看缺口");
            }
            case 216 -> {
                capture(mc,"short");
                choose(mc,"全息投影","跟随步骤","显示图纸","标准","简化色块","方块材质","应用投影");
                origin(mc);
            }
            case 224 -> {
                require(mc.interactionManager.interactBlock(mc.player,Hand.MAIN_HAND,
                        (BlockHitResult)mc.crosshairTarget).isAccepted(),"place first");
                run.survey(mc,owner.preview.drawing(run.projection));
                require(!run.projection.matched(0) && run.mark().equals(initial),"predicted placement");
                mc.player.swingHand(Hand.MAIN_HAND);
            }
            case 255 -> {
                require(run.mark().index()>0 && run.projection.matched(0),"confirmed placement");
                capture(mc,"placed");
                System.out.println("MCGUIDE PROJECTION keys=3 filters=3 stock=main+offhand pending=1 confirmed=1");
                server.execute(()->server.getPlayerManager().getPlayerList().getFirst().teleport(
                        server.getOverworld(),2.5,-60,3.5,180,20.5f));
            }
            case 275 -> {
                require(run.aim!=null && run.aim.error() && run.aim.index()==counts().firstError(),"direct error "+run.aim);
                capture(mc,"target");
                server.execute(()->{
                    var world=server.getOverworld();
                    for(int y=0;y<3;y++) world.setBlockState(WRONG.south().up(y),Blocks.STONE.getDefaultState());
                });
            }
            case 294 -> {
                var behind=run.projection.at(new Blueprint.Pos(2,-60,0));
                require(run.projection.reading(behind).state()==BuildProbe.State.HIDDEN
                        && (run.aim==null || run.aim.index()!=behind.step),"saw behind wall");
                capture(mc,"hidden");
                mc.options.hudHidden=true;
                key(GLFW_KEY_H);
            }
            case 301 -> {
                require(run.projection!=null && !GuideClient.showing(owner.tracking),"hidden hud processed key");
                capture(mc,"hud-off");
                mc.options.hudHidden=false;
                pressG();
            }
            case 309 -> choose(mc,"全息投影","逐层累积","升高一层","准星提示","应用投影");
            case 324 -> {
                require(run.projection.height()==1 && run.projection.includes(0) && !run.projection.includes(2)
                        && !run.view().labels() && run.aim==null,"cut");
                capture(mc,"cut");
                System.out.println("MCGUIDE PROJECTION aim=material+error blocked=1 hudHidden=1 labelsOff=1");
                pressG();
            }
            case 330 -> choose(mc,"全息投影","关闭投影");
            case 341 -> {
                require(owner.tracking.build==run && run.projection==null,"disable");
                pressG();
            }
            case 346 -> click(mc,"暂停追踪");
            case 362 -> openRestoredGoal(mc);
            case 366 -> {
                checkHandbook(mc,"build.plan");
                dismiss(mc);
                System.out.println("MCGUIDE PROJECTION handbook=build.plan after=cancel+pause");
                System.out.println("MCGUIDE PROJECTION PASS modes=4 controls=3 restored=1");
                mc.scheduleStop();
            }
        }
    }
}
