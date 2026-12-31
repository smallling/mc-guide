package io.github.smallling.mcguide.projects;

import net.minecraft.block.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.GameRules;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static io.github.smallling.mcguide.projects.WorkshopPlan.*;

/** Real vanilla support checks, in construction order, followed by neighbour checks.
 * No player save is used. The fixture is cleared and rebuilt above an empty flat world. */
public final class WorkshopStructures implements Consumer<MinecraftClient> {
    private static final BlockPos START=new BlockPos(0,40,0);
    private static final int FLAGS=Block.FORCE_STATE | Block.NOTIFY_LISTENERS;
    private final List<String> issues=new ArrayList<>();
    private int index,count,tests;
    private CompletableFuture<Void> job;
    private void check(WorkshopPlan plan,Task task,String problem) {
        issues.add(plan.id+" "+task.pos()+" "+WorkshopBlocks.id(task.state())+" "+problem);
    }
    private void assemble(ServerWorld w,WorkshopPlan plan) {
        List<BlockPos> placed=new ArrayList<>();
        for(var task:plan.steps) {
            if(task.check() || task.air()) continue;
            var pos=START.add(SiteReader.block(task.pos()));
            var state=task.state();
            if(!state.canPlaceAt(w,pos)) check(plan,task,"cannot place in order");
            if(state.getBlock() instanceof FallingBlock && FallingBlock.canFallThrough(w.getBlockState(pos.down())))
                check(plan,task,"falling");
            w.setBlockState(pos,state,FLAGS);
            placed.add(pos);
            count++;
        }
        for(int i:plan.last.values()) {
            var task=plan.at(i);
            if(task.air()) continue;
            var pos=START.add(SiteReader.block(task.pos()));
            BlockState state=w.getBlockState(pos);
            if(!state.isOf(task.state().getBlock())) check(plan,task,"changed");
            if(!state.canPlaceAt(w,pos)) check(plan,task,"unsupported");
            for(var face:Direction.values()) {
                var beside=pos.offset(face);
                var result=state.getStateForNeighborUpdate(face,w.getBlockState(beside),w,pos,beside);
                if(result.isAir()) { check(plan,task,"detaches on "+face); break; }
            }
        }
        for(var pos:placed) w.setBlockState(pos,Blocks.AIR.getDefaultState(),FLAGS);
        tests++;
    }
    @Override public void accept(MinecraftClient mc) {
        if(job!=null) {
            if(!job.isDone()) return;
            job.join(); job=null;
        }
        if(index==Architecture.values().length) {
            issues.forEach(v->System.out.println("STRUCTURE ISSUE "+v));
            if(!issues.isEmpty()) throw new AssertionError("Structure failures "+issues.size());
            System.out.println("MCGUIDE STRUCTURES PASS designs="+index+" builds="+tests+" placed="+count);
            index++; mc.scheduleStop(); return;
        }
        if(index>Architecture.values().length) return;
        var design=Architecture.values()[index++];
        var server=mc.getServer();
        job=server.submit(()->{
            var w=server.getOverworld();
            if(design==Architecture.KEEP) w.getGameRules().get(GameRules.DO_TILE_DROPS).set(false,server);
            var plan=design.design(Architecture.Shape.DEFAULT);
            assemble(w,plan.styled(Style.DEFAULT));
            assemble(w,plan.styled(Style.DEFAULT.reflect().rotate().paint(design.recommended).order()));
            if(design==Architecture.ROOF) for(var shape:Architecture.Roof.values())
                assemble(w,design.design(new Architecture.Shape(shape,10,5)).styled(Style.DEFAULT));
        });
    }
}
