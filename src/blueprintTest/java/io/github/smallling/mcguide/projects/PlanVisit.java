package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.client.GuideClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.EnchantmentScreenHandler;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;

import static io.github.smallling.mcguide.client.SmokeClient.*;
import static io.github.smallling.mcguide.projects.Harbor.*;

/** A survival player opens the finished buildings, after construction or in a copy of the ZIP. */
public final class PlanVisit implements Consumer<MinecraftClient> {
    private int tick, waiting;
    private static final BlockPos CROP=FARM.add(2,1,-2), BARREL=MILL.add(3,1,-3), TABLE=BOOK.add(0,1,-4);

    @Override public void accept(MinecraftClient mc) {
        if (walk(mc)) {
            System.out.println("MCGUIDE HOMEVISIT PASS survival=1 growth=7 empty=27 level=30 spent=0");
            mc.scheduleStop();
        }
    }

    private static void menu() { KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_B,0)); }
    private static void select(MinecraftClient mc,String... actions) { for(var s:actions) click(mc,s); }

    private void require(boolean ok,String what) {
        if (!ok) throw new AssertionError("Visit t="+tick+" "+what+" "+GuideClient.currentHint());
    }
    private void expect(String id) {
        require(GuideClient.currentHint()!=null && GuideClient.currentHint().id().equals(id),"expected "+id);
    }
    private void aim(MinecraftClient mc,BlockPos from,float yaw,float pitch) {
        var server=mc.getServer();
        server.execute(()->server.getPlayerManager().getPlayerList().getFirst().teleport(server.getOverworld(),
                from.getX()+.5,from.getY(),from.getZ()+.5,yaw,pitch));
    }
    private static boolean target(MinecraftClient mc,BlockPos p) {
        return mc.crosshairTarget instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK
                && hit.getBlockPos().equals(p);
    }
    private void open(MinecraftClient mc,BlockPos p) {
        require(target(mc,p) && mc.interactionManager.interactBlock(mc.player,Hand.MAIN_HAND,
                (BlockHitResult)mc.crosshairTarget).isAccepted(),"use "+p);
    }
    private void swap(MinecraftClient mc) {
        mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId,0,0,SlotActionType.SWAP,mc.player);
    }

    boolean walk(MinecraftClient mc) {
        if (mc.currentScreen==null && mc.isPaused()) return false;
        var handler=mc.player.currentScreenHandler;
        boolean ready=switch(tick) {
            case 1 -> mc.player.isAlive() && mc.interactionManager.getCurrentGameMode()==GameMode.SURVIVAL;
            case 23 -> target(mc,CROP);
            case 91 -> target(mc,BARREL);
            case 122 -> handler instanceof GenericContainerScreenHandler;
            case 161 -> target(mc,TABLE) && mc.player.getMainHandStack().isOf(Items.BOOK);
            case 197 -> handler instanceof EnchantmentScreenHandler;
            case 209 -> handler instanceof EnchantmentScreenHandler e && e.enchantmentPower[2]==30;
            case 223 -> mc.player.getMainHandStack().isOf(Items.BOOK) && handler.getSlot(0).getStack().isEmpty();
            default -> true;
        };
        if (!ready) {
            require(++waiting<320,"Not ready "+mc.player.getPos()+" "+mc.currentScreen+" "+mc.crosshairTarget);
            return false;
        }
        waiting=0;
        switch (++tick) {
            case 1 -> require(mc.player.squaredDistanceTo(START.getX()+.5,Y,START.getZ()+.5)<25,"spawn "+mc.player.getPos());
            case 3 -> {
                capture(mc,"arrival");
                pressG();
            }
            case 12 -> select(mc,"选择目标","修建小屋","关闭");
            case 23 -> { expect("build.plan"); aim(mc,CROP.west(),-90,48); }
            case 29 -> menu();
            case 37 -> select(mc,"实用建筑","拱顶温室","追踪工程");
            case 59 -> {
                expect("work.glasshouse.site");
                require(GuideClient.currentHint().action().contains("小麦成熟"),"harvest");
                capture(mc,"growth");
                pressG();
            }
            case 70 -> click(mc,"暂停追踪");
            case 91 -> { expect("build.plan"); aim(mc,BARREL.west(3),-90,20); }
            case 97 -> menu();
            case 105 -> select(mc,"实用建筑","风车仓库","追踪工程");
            case 122 -> { expect("work.windmill.site"); open(mc,BARREL); }
            case 133 -> {
                String label=HomeReader.storage((GenericContainerScreenHandler)handler);
                require(label.contains("27 / 27"),label);
                capture(mc,"open-barrel");
                mc.player.closeHandledScreen();
            }
            case 143 -> pressG();
            case 151 -> click(mc,"暂停追踪");
            case 161 -> {
                expect("build.plan");
                inventory(mc,new ItemStack(Items.BOOK));
                aim(mc,TABLE.south(2),180,28);
            }
            case 168 -> menu();
            case 177 -> select(mc,"实用建筑","附魔书阁","追踪工程");
            case 197 -> { expect("work.library.site"); open(mc,TABLE); }
            case 209 -> swap(mc);
            case 222 -> {
                String label=HomeReader.enchanting((EnchantmentScreenHandler)handler);
                require(label.contains("要求 30 级"),label);
                capture(mc,"level-30");
                swap(mc);
            }
            case 232 -> mc.player.closeHandledScreen();
            case 244 -> pressG();
            case 253 -> click(mc,"暂停追踪");
            case 271 -> {
                expect("build.plan");
                require(mc.player.getMainHandStack().isOf(Items.BOOK) && mc.player.experienceLevel==0,"book or XP changed");
                System.out.println("MCGUIDE HOME visit survival=1 mature=1 slots=27 level=30 spent=0 resumes=3");
                return true;
            }
        }
        return false;
    }
}
