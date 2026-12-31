package io.github.smallling.mcguide.projects;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import static io.github.smallling.mcguide.projects.WorkshopBlocks.*;
import static net.minecraft.util.math.Direction.*;

/** Compare the coach's mouse point and player's orientation to the real placement
 * methods in the disposable survey world, without making any placement packets. */
final class PlacementChecks {
    private final MinecraftClient mc;
    private final BlockPos ground=new BlockPos(3,-61,4);
    private final BlockPos beam=new BlockPos(0,-58,5);
    private int count;

    private PlacementChecks(MinecraftClient mc) { this.mc=mc; }
    static void run(MinecraftClient mc) {
        var checks=new PlacementChecks(mc);
        float yaw=mc.player.getYaw(),pitch=mc.player.getPitch();
        try { checks.checkAll(); }
        finally { mc.player.setYaw(yaw); mc.player.setPitch(pitch); }
        System.out.println("MCGUIDE SURVEY vanilla-poses="+checks.count);
    }

    private void checkAll() {
        for(Direction f:Direction.Type.HORIZONTAL) {
            String d="facing="+f.asString();
            for(String block:new String[]{"lever[face=floor,","stone_button[face=floor,","repeater[","comparator[",
                    "white_bed[part=foot,","oak_door[hinge=left,","oak_door[hinge=right,","oak_stairs[half=bottom,",
                    "piston[","observer[","dropper[","barrel[","chest[","oak_fence_gate[","anvil["})
                check(block+d+"]",ground,UP);
            for(String block:new String[]{"lever[face=wall,","stone_button[face=wall,","ladder[","wall_torch[",
                    "oak_trapdoor[half=top,","oak_trapdoor[half=bottom,","lightning_rod["})
                check(block+d+"]",beam,f);
            check("hopper["+d+"]",beam,f.getOpposite());
            check("lever[face=ceiling,"+d+"]",beam,DOWN);
            check("oak_stairs[half=top,"+d+"]",beam,DOWN);
            check("oak_log[axis="+f.getAxis().asString()+"]",beam,f);
            check("stone_slab[type=top]",beam,f);
            check("stone_slab[type=bottom]",beam,f);
        }
        for(Direction f:new Direction[]{UP,DOWN}) {
            for(String kind:new String[]{"piston","observer","dispenser","barrel"})
                check(kind+"[facing="+f.asString()+"]",ground,UP);
            check("oak_log[axis=y]",f==UP?ground:beam,f);
        }
        check("lantern[hanging=true]",beam,DOWN);
        check("lantern[hanging=false]",ground,UP);
        check("hopper[facing=down]",ground,UP);
        for(String name:new String[]{"stone_slab[type=top]","oak_stairs[half=top]","oak_log[axis=x]",
                "hopper[facing=north]","ladder[facing=south]","lantern[hanging=true]"})
            if(WorkshopProbe.acceptsFace(parse(name),UP)) throw new AssertionError("Invalid click on top surface "+name);
    }

    private void check(String name,BlockPos mount,Direction side) {
        BlockState wanted=parse(name);
        if(!WorkshopProbe.acceptsFace(wanted,side)) throw new AssertionError("Wrong click side "+name);
        var p=mount.offset(side);
        var stand=WorkshopProbe.standSide(wanted);
        var look=stand==null?NORTH:stand.getOpposite();
        mc.player.setYaw(look.asRotation());
        mc.player.setPitch(look==UP?-90:look==DOWN?90:0);
        var hit=new BlockHitResult(PlacementCoach.aim(mount,side,wanted),side,mount,false);
        var context=new ItemPlacementContext(mc.player,Hand.MAIN_HAND,new ItemStack(item(wanted)),hit);
        var actual=wanted.getBlock().getPlacementState(context);
        if(!context.getBlockPos().equals(p) || actual==null
                || WorkshopProbe.compare(mc.world,p,actual,wanted).state()!=BuildProbe.State.FIT)
            throw new AssertionError("Expected "+name+" from "+stand+" via "+side+" got "+actual+" on "+mc.world.getBlockState(mount));
        count++;
    }
}
