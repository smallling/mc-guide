package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.*;
import static net.minecraft.state.property.Properties.*;

/** Exercise the real menus, picking a visible stair on a rotated, not yet marked construction. */
public final class PlanHomeField implements Consumer<MinecraftClient> {
    private static final BlockPos BASE=new BlockPos(0,80,0);
    private static final BlockPos ROOF=BASE.add(2,4,4); // (4,4,-2) rotated once clockwise
    private final ProjectsClient owner;
    private List<Project> homes;
    private int tick, waiting, step;
    private boolean rendered;

    public PlanHomeField() {
        owner=FabricLoader.getInstance().getEntrypoints("client",ClientModInitializer.class).stream()
                .filter(ProjectsClient.class::isInstance).map(ProjectsClient.class::cast).findFirst().orElseThrow();
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->ScreenEvents.afterRender(screen)
                .register((s,draw,x,y,delta)->rendered=true));
    }

    private void require(boolean ok,String detail) {
        if(!ok) throw new AssertionError("HomeField t="+tick+" "+detail+" "+GuideClient.currentHint());
    }
    private void menu() { KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_B,0)); }
    private void choose(MinecraftClient mc,String... steps) { for(var label:steps) click(mc,label); }
    private void survival() {
        var hint=GuideClient.currentHint();
        require(owner.tracking==null && hint!=null && hint.id().equals("build.plan"),"survival");
    }
    private static boolean aimed(MinecraftClient mc, BlockPos support) {
        return mc.crosshairTarget instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK
                && hit.getSide()==Direction.UP && hit.getBlockPos().equals(support);
    }

    private void setup(MinecraftClient mc) {
        inventory(mc,new ItemStack(Items.SPRUCE_STAIRS,3));
        var server=mc.getServer();
        server.execute(()->{
            var w=server.getOverworld();
            for(int x=-3;x<=7;x++) for(int z=-5;z<=9;z++) w.setBlockState(BASE.add(x,-1,z),Blocks.STONE.getDefaultState());
            server.getPlayerManager().getPlayerList().getFirst().teleport(w,.5,80,-2.5,0,28.4f);
        });
    }

    private void pick(MinecraftClient mc) {
        require(mc.currentScreen instanceof HomeScreen,"preview");
        int sw=mc.currentScreen.width,sh=mc.currentScreen.height;
        int w=Math.min(sw-12,546),h=Math.min(sh-12,372);
        var plan=BuildPlan.create(homes.getFirst(),false);
        var frame=new HomeDrawing(HomeModel.build(plan),2*(w-24),2*(h-112),0,plan.max().y(),false);
        for(int x=2;x<frame.w-2;x+=2) for(int y=2;y<frame.h-2;y+=2) {
            int i=frame.step(x,y);
            if(i<0 || plan.at(i).tile()!=Tile.ROOF || !plan.at(i).at().equals(new Blueprint.Pos(4,4,-2))) continue;
            step=i;
            require(mc.currentScreen.mouseClicked((sw-w)/2+12+x/2,(sh-h)/2+55+y/2,0)
                    && mc.currentScreen instanceof BuildScreen,"model hit");
            return;
        }
        throw new AssertionError("Missing visible stair");
    }

    private void roof(MinecraftClient mc) {
        var server=mc.getServer();
        server.execute(()->{
            var w=server.getOverworld();
            w.setBlockState(ROOF.down(),Blocks.STONE.getDefaultState());
            w.setBlockState(ROOF.south(3).down(),Blocks.STONE.getDefaultState());
            w.setBlockState(ROOF,Blocks.SPRUCE_STAIRS.getDefaultState()
                    .with(HORIZONTAL_FACING,Direction.SOUTH).with(BLOCK_HALF,BlockHalf.TOP));
            server.getPlayerManager().getPlayerList().getFirst().teleport(w,2.5,84,7.5,180,28.4f);
        });
    }

    private void expect(String word) {
        var hint=GuideClient.currentHint();
        require(hint!=null && hint.id().equals("work.cottage.block."+step)
                && hint.action().contains(word),"expected '"+word+"' at step "+step);
    }
    private void place(MinecraftClient mc) {
        var run=owner.tracking.build;
        require(aimed(mc,ROOF.down()) && mc.interactionManager.interactBlock(mc.player,Hand.MAIN_HAND,
                (BlockHitResult)mc.crosshairTarget).isAccepted(),"place stair");
        run.update(mc,owner.tracking.project,"");
        require(run.mark().index()==step && run.reading.state()==BuildProbe.State.PENDING,"premature step");
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    @Override public void accept(MinecraftClient mc) {
        if (mc.currentScreen!=null && !rendered || mc.currentScreen==null && mc.isPaused()) return;
        rendered=false;
        boolean ready=switch (tick) {
            case 1 -> aimed(mc,BASE.down());
            case 104 -> mc.world.getBlockState(ROOF).isOf(Blocks.SPRUCE_STAIRS) && mc.player.squaredDistanceTo(2.5,84,7.5)<.03;
            case 127 -> mc.world.getBlockState(ROOF).get(BLOCK_HALF)==BlockHalf.BOTTOM;
            case 148 -> mc.world.getBlockState(ROOF).isAir() && aimed(mc,ROOF.down()) && mc.player.getMainHandStack().isOf(Items.SPRUCE_STAIRS);
            case 169 -> mc.world.getBlockState(ROOF).isOf(Blocks.SPRUCE_STAIRS)
                    && mc.world.getBlockState(ROOF).get(HORIZONTAL_FACING)==Direction.NORTH;
            default -> true;
        };
        if (!ready) {
            require(++waiting<400,"waiting "+mc.currentScreen+" "+mc.crosshairTarget+" "+mc.player.getPos());
            return;
        }
        waiting=0;
        var server=mc.getServer();
        tick++;
        if(tick>=28 && tick<76) {
            int n=(tick-28)/8;
            var project=homes.get(n);
            switch((tick-28)%8) {
                case 0 -> choose(mc,project.name(),"看成品");
                case 1 -> capture(mc,"front-"+project.id());
                case 2,3,4 -> click(mc,"转视角");
                case 5 -> choose(mc,"转视角","降低一层","升高一层","看室内");
                case 6 -> capture(mc,"inside-"+project.id());
                case 7 -> {
                    choose(mc,"完整外观","材料清单","返回逐格","工程指南","目录");
                    require(owner.book.get(project,0).construction==null && owner.tracking==null,"browsing writes");
                    System.out.println("MCGUIDE HOMEFIELD preview "+project.id()+" views=4 interior=1 unchanged=1");
                }
            }
            return;
        }
        switch (tick) {
            case 1 -> setup(mc);
            case 3 -> pressG();
            case 9 -> choose(mc,"选择目标","修建小屋","关闭");
            case 19 -> { survival(); menu(); }
            case 24 -> {
                homes=owner.catalog.stream().filter(Project::home).toList();
                require(homes.size()==6,"catalog");
                click(mc,"实用建筑");
            }
            case 26 -> {
                for(var child:mc.currentScreen.children()) if(child instanceof PressableWidget b)
                    require(mc.textRenderer.getWidth(b.getMessage())<=b.getWidth()-6,"label clipped "+b.getMessage());
                capture(mc,"directory");
            }
            case 77 -> click(mc,"关闭");
            case 84 -> { survival(); menu(); }
            case 89 -> choose(mc,"实用建筑","炉边木屋","逐格建造","右转 90°","看成品");
            case 92 -> pick(mc);
            case 95 -> {
                capture(mc,"chosen");
                click(mc,"标记并追踪");
            }
            case 104 -> {
                require(owner.tracking!=null && owner.tracking.build!=null,"tracking");
                var run=owner.tracking.build;
                require(run.mark().turns()==1 && run.mark().index()==step && SiteReader.block(run.position()).equals(ROOF),"rotated hit");
                System.out.println("MCGUIDE HOMEFIELD picked roof turns=1 step="+step);
                roof(mc);
            }
            case 126 -> {
                expect("倒置");
                System.out.println("MCGUIDE HOMEFIELD upside-down");
                capture(mc,"upside-down");
                server.execute(()->server.getOverworld().setBlockState(ROOF,Blocks.SPRUCE_STAIRS.getDefaultState()
                        .with(HORIZONTAL_FACING,Direction.SOUTH)));
            }
            case 147 -> {
                expect("升向北");
                System.out.println("MCGUIDE HOMEFIELD wrong-direction");
                capture(mc,"wrong-slope");
                server.execute(()->server.getOverworld().setBlockState(ROOF,Blocks.AIR.getDefaultState()));
            }
            case 168 -> {
                place(mc);
                System.out.println("MCGUIDE HOMEFIELD pending");
            }
            case 190 -> {
                step++;
                expect("楼梯");
                capture(mc,"corrected");
                System.out.println("MCGUIDE HOMEFIELD advanced step="+step);
                menu();
            }
            case 196 -> choose(mc,"看成品","看室内","转视角","关闭");
            case 206 -> {
                expect("楼梯");
                pressG();
            }
            case 214 -> click(mc,"暂停追踪");
            case 234 -> {
                survival();
                var saved=owner.book.get(homes.getFirst(),0).construction;
                require(saved!=null && saved.index()==step && saved.turns()==1,"saved cursor");
                System.out.println("MCGUIDE HOMEFIELD PASS previews=6 angles=24 interiors=6 picked=1 corrections=2 placed=1 restored=1");
                mc.scheduleStop();
            }
        }
    }
}
