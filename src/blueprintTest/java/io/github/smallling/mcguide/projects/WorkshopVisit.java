package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameRules;

import java.io.IOException;
import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.*;
import static org.lwjgl.glfw.GLFW.*;

public final class WorkshopVisit implements Consumer<MinecraftClient> {
    private static final BlockPos BASE=new BlockPos(0,-60,0);
    private final ProjectsClient owner;
    private int tick,wait;
    private boolean drawn;
    private Workshop w;
    private long sampleStart;
    private String before;
    private int savedIndex;

    public WorkshopVisit() {
        owner=FabricLoader.getInstance().getEntrypoints("client", ClientModInitializer.class).stream()
                .filter(ProjectsClient.class::isInstance).map(ProjectsClient.class::cast).findFirst().orElseThrow();
        WorldRenderEvents.END.register(ctx -> { if(MinecraftClient.getInstance().currentScreen==null) drawn=true; });
        ScreenEvents.AFTER_INIT.register((mc,screen,width,height)->ScreenEvents.afterRender(screen)
                .register((s,draw,x,y,delta)->drawn=true));
    }
    private void check(boolean ok,String note) {
        if(!ok) throw new AssertionError("Workshop visit "+tick+" "+note+" "+GuideClient.currentHint());
    }
    private void key(int code) { KeyBinding.onKeyPressed(InputUtil.fromKeyCode(code,0)); }
    private void choose(MinecraftClient mc,String...keys) {
        for(String s:keys) {
            try { click(mc,s); }
            catch (Throwable e) {
                throw new AssertionError("Workshop step "+tick+" "+s+" actions "+(mc.currentScreen==null?"null":
                        mc.currentScreen.children().stream().filter(PressableWidget.class::isInstance)
                                .map(v -> ((PressableWidget)v).getMessage().getString()).toList()),e);
            }
        }
    }
    private boolean aimed(MinecraftClient mc,BlockPos p) {
        return mc.crosshairTarget instanceof BlockHitResult b && b.getType()==HitResult.Type.BLOCK
                && b.getBlockPos().equals(p) && b.getSide()==Direction.UP;
    }
    private void position(MinecraftClient mc,int x,int y,int z,double cx,double cy,double cz) {
        var server=mc.getServer();
        server.execute(()->{
            var world=server.getOverworld();
            world.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false,server);
            world.getGameRules().get(GameRules.ANNOUNCE_ADVANCEMENTS).set(false,server);
            world.setTimeOfDay(2000L);
            if(y>0) world.setBlockState(BASE.add(x,y-1,z),Blocks.GRASS_BLOCK.getDefaultState());
            server.getPlayerManager().getPlayerList().getFirst().teleport(world,x+.5,-60+y,z+.5,
                    (float)Math.toDegrees(Math.atan2(x-cx,cz-z)),
                    (float)Math.toDegrees(Math.atan2(y+1.62-cy,Math.hypot(x-cx,z-cz))));
        });
    }
    private void preview() {
        check(w.live!=null && GuideClient.showing(w.live),"workshop inactive");
        check(w.preview.drawing(w.live.display.projection())!=null,"missing texture mesh");
    }
    private void sample(MinecraftClient mc,int value) {
        var server=mc.getServer();
        server.execute(()->{
            Inventory box=(Inventory)server.getOverworld().getBlockEntity(BASE);
            box.setStack(0,new ItemStack(Items.IRON_INGOT,value));
            box.markDirty();
        });
    }
    @Override public void accept(MinecraftClient mc) {
        if(!drawn || mc.currentScreen==null && mc.isPaused()) return;
        drawn=false;
        if(mc.currentScreen instanceof WorkshopScreen screen) {
            var widgets=screen.children().stream().filter(PressableWidget.class::isInstance).map(PressableWidget.class::cast).toList();
            for(int i=0;i<widgets.size();i++) {
                var v=widgets.get(i);
                check(v.getX()>=0 && v.getRight()<=screen.width && v.getY()>=0 && v.getBottom()<=screen.height,"bounds "+v.getMessage());
                for(int j=i+1;j<widgets.size();j++) {
                    var q=widgets.get(j);
                    check(v.getRight()<=q.getX() || v.getX()>=q.getRight() || v.getY()>=q.getBottom() || v.getBottom()<=q.getY(),
                            "overlap "+v.getMessage()+" "+q.getMessage());
                }
            }
        }
        boolean ready=switch(tick) {
            case 1,60,93 -> aimed(mc,BASE.down());
            case 177 -> aimed(mc,BASE);
            case 186 -> mc.currentScreen instanceof GenericContainerScreen && w.watch.rate.count()==3;
            case 193 -> w.watch.rate.ready() && w.watch.rate.count()==8;
            default -> true;
        };
        if (!ready) {
            if(tick==193 && w.watch.rate.samples()>0 && System.nanoTime()-sampleStart<55_000_000_000L) return;
            check(++wait<300,"timeout "+mc.currentScreen+" "+mc.crosshairTarget+" "+mc.player.getPos()+
                    (w==null?"":" count="+w.watch.rate.count()+" status="+w.watch.advice("")));
            return;
        }
        wait=0;
        var server=mc.getServer();
        try {
            switch(++tick) {
                case 1 -> position(mc,0,0,3,0,0,0);
                case 3 -> pressG();
                case 8 -> choose(mc,"选择目标","修建小屋","关闭");
                case 15 -> { before=GuideClient.currentHint().id(); key(GLFW_KEY_J); }
                case 20 -> {
                    w=owner.workshop;
                    capture(mc,"workshop");
                    choose(mc,"建筑与构件 · 36 图","中世纪 · 4","十字路酒馆","标记原点");
                    check(w.draft.origin.equals(PlacementCoach.pos(BASE)),"anchor");
                }
                case 23 -> {capture(mc,"plan");choose(mc,"看剖面","转视角","切低一层","俯视");}
                case 26 -> {capture(mc,"cut");choose(mc,"返回图纸","镜像","旋转 90°","材质拼接","樱木白庭","查看图纸","投影");}
                case 30 -> {
                    check(w.live==null && w.book.recent.isEmpty(),"browsing changed progress");
                    capture(mc,"projection-controls");
                    choose(mc,"光照 · 随维度","光照 · 日景","应用投影");
                    position(mc,12,7,18,0,5,0);
                }
                case 42 -> {
                    preview(); check(w.live.sky==WorkshopRun.Sky.NIGHT && w.live.config.style().mirror(),"sky or mirror");
                    capture(mc,"night"); pressG();
                }
                case 47 -> {
                    choose(mc,"光照 · 夜景","分解 0 格");
                    check(w.draft!=w.live && w.live.sky==WorkshopRun.Sky.NIGHT && w.live.explode==0,"live preview mutated");
                    choose(mc,"应用投影");
                    position(mc,13,12,23,0,10,0);
                }
                case 57 -> {preview();check(w.live.explode==1,"explode");capture(mc,"explode");key(GLFW_KEY_H); position(mc,0,0,3,0,0,0);}
                case 61 -> {check(!w.live.view.enabled(),"hide key");key(GLFW_KEY_H);key(GLFW_KEY_J);}
                case 66 -> choose(mc,"红石学院","第 7 级  记忆与计算","二进制半加器","A  关","B  关");
                case 69 -> {
                    check(w.draft.phase().contains("10"),"adder");
                    capture(mc,"lesson");choose(mc,"排错挑战","A   把两灯相连");
                    check(!w.book.repaired.contains("ADD"),"wrong answer passed");
                    choose(mc,"B   将末端比较器切为减法","回看原理","原理演示");
                    check(w.live.origin.equals(PlacementCoach.pos(BASE)),"adder anchor");
                    position(mc,8,7,10,1.5,1,-1.5);
                }
                case 82 -> {
                    preview();check(w.book.repaired.contains("ADD") && !w.book.practiced.contains("ADD"),"lesson progress");
                    capture(mc,"motion");key(GLFW_KEY_K);
                }
                case 86 -> {check(!w.live.playing,"pause key");pressG();}
                case 90 -> {
                    choose(mc,"暂停","关闭");
                    check(w.live==null && owner.tracking==null && w.book.recent.isEmpty(),"trial committed");
                    position(mc,0,0,3,0,0,0);
                }
                case 94 -> {
                    check(GuideClient.currentHint().id().equals(before),"goal lost");
                    System.out.println("MCGUIDE WORKSHOPUI preview=night+mirror+explode lesson=adder controls=JGHK restored=1");
                    key(GLFW_KEY_B);
                }
                case 98 -> choose(mc,"实用建筑","炉边木屋","逐格建造","工坊","标记原点","开始施工");
                case 108 -> {
                    check(w.live.mode==WorkshopRun.Mode.BUILD && w.live.explode==0,"start build");
                    check(w.live.current().equals(w.live.origin.plus(w.live.task().pos())),"wrong target");
                    capture(mc,"build"); pressG();
                }
                case 111 -> {
                    choose(mc,"投影","分解 0 格");
                    check(w.live.explode==0 && w.live.mode==WorkshopRun.Mode.BUILD && w.draft.explode==1,"live site mutated");
                    choose(mc,"关闭");
                }
                case 112 -> {check(w.live.explode==0,"cancel changed site");pressG();}
                case 113 -> choose(mc,"详细做法");
                case 114 -> {
                    capture(mc,"step-detail");
                    choose(mc,"返回施工","下一步","施工助手","应用施工");
                    savedIndex=w.live.index;
                }
                case 117 -> {pressG();}
                case 121 -> {choose(mc,"备料");capture(mc,"build-menu");}
                case 124 -> {
                    capture(mc,"bill");
                    var screen=(WorkshopScreen)mc.currentScreen;
                    var line=screen.children().stream().filter(PressableWidget.class::isInstance).map(PressableWidget.class::cast)
                            .filter(b->b.getMessage().getString().contains("  ·  ")).findFirst().orElseThrow();
                    line.onPress();
                    choose(mc,"追踪补给");
                }
                case 128 -> {check(w.live.mode==WorkshopRun.Mode.GATHER,"detour");key(GLFW_KEY_K);}
                case 133 -> {
                    check(w.live.mode==WorkshopRun.Mode.BUILD && w.live.index==savedIndex,"return");
                    pressG();
                }
                case 138 -> {
                    choose(mc,"排障","现场勘查");
                }
                case 149 -> {check(w.live.mode==WorkshopRun.Mode.DIAGNOSE && !w.live.audit.faults().isEmpty(),"missing scan");pressG();}
                case 153 -> {
                    capture(mc,"audit");
                    choose(mc,"暂停","主页","施工记录");
                    check(w.book.recent.size()==1 && w.book.recent.getFirst().index()==savedIndex,"bookmark");
                    w.resume(w.book.recent.getFirst());
                    check(w.draft.index==savedIndex,"resume");
                    choose(mc,"关闭");
                    System.out.println("MCGUIDE WORKSHOPUI handoff=classic book=1 gather=return audit=missing");
                    server.execute(()->server.getOverworld().setBlockState(BASE,Blocks.CHEST.getDefaultState()));
                    sample(mc,3);
                    position(mc,0,0,3,0,.85,0);
                }
                case 177 -> { }
                case 178 -> key(GLFW_KEY_J);
                case 181 -> {
                    choose(mc,"本地图纸","记录角 A","记录角 B","开始采集");
                }
                case 184 -> {
                    check(w.capture.complete() && w.capture.size()==1,"selection");
                    key(GLFW_KEY_J);
                }
                case 185 -> {
                    choose(mc,"本地图纸","载入选区","保存分享","保存 .schem","保存 .litematic","主页","产量监测","绑定输出箱","关闭");
                    check(w.files.list().size()==2 && w.watch.bound.equals(BASE),"export and bind");
                }
                case 186 -> {
                    check(aimed(mc,BASE),"chest target");
                    mc.interactionManager.interactBlock(mc.player,Hand.MAIN_HAND,(BlockHitResult)mc.crosshairTarget);
                }
                case 187 -> {
                    check(w.watch.rate.count()==3 && w.watch.rate.net()==0,"baseline");
                    sampleStart=System.nanoTime();
                    sample(mc,8);
                }
                case 194 -> {
                    check(w.watch.rate.net()==5 && w.watch.rate.rate()>0 && w.watch.rate.removed()==0,"growth");
                    mc.player.closeHandledScreen();
                }
                case 198 -> key(GLFW_KEY_J);
                case 201 -> choose(mc,"产量监测","设置目标");
                case 203 -> {
                    choose(mc,"600","应用目标");
                    check(w.watch.goal()==600 && w.watch.rate.ready() && w.watch.rate.gaps()==0,"settings reset timer");
                }
                case 206 -> {
                    capture(mc,"rate");choose(mc,"结束监测","关闭");
                    System.out.println("MCGUIDE WORKSHOPUI corners=2 exports=2 chest=3+5 observed=30s");
                }
                case 210 -> pressG();
                case 214 -> {
                    checkHandbook(mc,before);
                    dismiss(mc);
                    System.out.println("MCGUIDE WORKSHOPUI PASS");
                    mc.scheduleStop();
                }
            }
        } catch(IOException ex) { throw new AssertionError(ex); }
    }
}
