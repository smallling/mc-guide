package io.github.smallling.mcguide.projects;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.*;
import net.minecraft.block.enums.PistonType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.Lessons.*;
import static io.github.smallling.mcguide.projects.MotionGuide.Channel;
import static io.github.smallling.mcguide.projects.WorkshopBlocks.facing;
import static net.minecraft.state.property.Properties.*;

/** Small moving subset of a preview. Reuse the same vanilla models, depth buffer and
 * light view as the fixed mesh. No rerender of the building on animation ticks. */
final class DemoModels {
    private record Part(ProjectionBlocks.Piece piece,Pos local) {}
    private final List<Part> parts=new ArrayList<>();
    private final ProjectionBlocks blocks;
    private final WorkshopRun run;
    private final Lessons lesson;
    private final Random random=Random.create(0);

    DemoModels(WorkshopRun run,ProjectionBlocks blocks) {
        this.run=run; this.blocks=blocks;
        lesson=run.lesson!=null?run.lesson:switch(run.plan.id) {
            case "piston" -> DOOR;
            case "clock" -> CLOCK;
            case "repeater" -> REPEAT;
            default -> null;
        };
        if(lesson==null) return;
        for(var piece:blocks.pieces) {
            var s=piece.state;
            if(s.getRenderType()!=BlockRenderType.MODEL) continue;
            Pos local=run.author(run.plan.at(piece.cell.step).pos());
            boolean move=run.channel.shows(Channel.PISTON) && switch(lesson) {
                case PUSH,SLIME -> local.x()>=1 && local.y()==1;
                case DOOR -> local.z()==0 && (local.y()==3 || local.y()==4)
                        && (local.x()==1 || local.x()==2 || local.x()==5 || local.x()==6);
                case CLOCK -> local.y()==2 && (s.isOf(Blocks.REDSTONE_BLOCK) || s.getBlock() instanceof PistonBlock);
                case FLY -> local.y()==2 && !s.isOf(Blocks.OBSIDIAN);
                default -> false;
            };
            boolean signal=run.channel.shows(Channel.POWER) && (s.isOf(Blocks.REDSTONE_LAMP)
                    || s.getBlock() instanceof RedstoneTorchBlock || s.isOf(Blocks.REDSTONE_WIRE)
                    || s.isOf(Blocks.REPEATER) || s.isOf(Blocks.COMPARATOR)
                    || lesson==OBSERVE && s.isOf(Blocks.OBSERVER) || s.isOf(Blocks.STONE_BUTTON));
            if(move || signal || s.isOf(Blocks.LEVER) && (run.channel.shows(Channel.POWER) || drivesPistons())) {
                piece.dynamic=true;
                parts.add(new Part(piece,local));
            }
        }
    }

    boolean drivesPistons() {
        return run.channel.shows(Channel.PISTON) && (lesson==SLIME || lesson==PUSH || lesson==DOOR
                || lesson==CLOCK || lesson==FLY);
    }

    private static double ease(double t) {
        double v=Math.clamp(t,0,1);
        return v*v*(3-2*v);
    }

    private Vec3d east() {
        var dir=run.config.style().transform(new Pos(1,0,0));
        return new Vec3d(dir.x(),0,dir.z());
    }
    void render(WorldRenderContext ctx,BufferAllocator scratch) {
        if(parts.isEmpty()) return;
        var camera=ctx.camera().getPos();
        var stack=ctx.matrixStack();
        var out=VertexConsumerProvider.immediate(scratch);
        var axis=east();
        double t=run.time(ctx);
        DemoFrame frame=run.frame(lesson,t);
        double shift=frame.clockSide();
        for(var part:parts) {
            var piece=part.piece;
            if(!piece.visible) continue;
            var pos=part.local;
            var state=piece.state;
            Vec3d offset=Vec3d.ZERO;
            double extension=0;
            if(state.isOf(Blocks.REDSTONE_LAMP)) state=state.with(LIT,frame.lamp(pos));
            else if(state.isOf(Blocks.LEVER)) state=state.with(POWERED,frame.lever(pos));
            else if(state.getBlock() instanceof RedstoneTorchBlock) state=state.with(LIT,frame.torch(pos));
            else if(state.isOf(Blocks.REDSTONE_WIRE)) state=state.with(POWER,frame.dust(pos));
            else if(state.getBlock() instanceof AbstractRedstoneGateBlock) state=state.with(POWERED,frame.gate(pos));
            else if(state.isOf(Blocks.OBSERVER) && lesson==OBSERVE) state=state.with(POWERED,frame.pulse());
            else if(state.isOf(Blocks.STONE_BUTTON))
                state=state.with(POWERED,lesson==BIT && frame.pulse() && (pos.x()<0)==frame.a());
            else if(lesson==FLY) {
                double beats=frame.flight();
                double step=Math.min(6,Math.floor(beats/40));
                boolean front=pos.x()>0;
                double push=step>=6?0:ease((beats%40)/10);
                double pull=step>=6?0:ease((beats%40-20)/10);
                offset=axis.multiply(step+(front?push:pull));
                if(state.getBlock() instanceof PistonBlock)
                    extension=(front?ease((beats%40-10)/8):1-ease((beats%40-10)/8))*(push-pull);
            } else if(lesson==CLOCK) {
                if(state.isOf(Blocks.REDSTONE_BLOCK)) offset=axis.multiply(-shift);
                else if(state.getBlock() instanceof PistonBlock) extension=pos.x()==1?1-shift:shift;
            } else {
                if(state.getBlock() instanceof PistonBlock) extension=frame.slide(pos,true);
                else offset=axis.multiply((lesson==DOOR && pos.x()>3?-1:1)*frame.slide(pos,false));
            }
            if(state.getBlock() instanceof PistonBlock) {
                state=state.with(EXTENDED,extension>.02);
                if(extension>.02) {
                    Direction face=facing(state);
                    var head=Blocks.PISTON_HEAD.getDefaultState().with(FACING,face)
                            .with(PISTON_TYPE,state.isOf(Blocks.STICKY_PISTON)?PistonType.STICKY:PistonType.DEFAULT)
                            .with(SHORT,extension<.5);
                    draw(stack,out,piece,head,camera,offset.add(Vec3d.of(face.getVector()).multiply(extension)));
                }
            }
            draw(stack,out,piece,state,camera,offset);
        }
        out.draw();
    }

    private void draw(MatrixStack stack,VertexConsumerProvider out,ProjectionBlocks.Piece piece,
                      BlockState state,Vec3d camera,Vec3d delta) {
        Vec3d at=Vec3d.of(piece.pos).add(delta).subtract(camera);
        if(Math.abs(at.x+.5)<.61 && Math.abs(at.y+.5)<.61 && Math.abs(at.z+.5)<.61) return;
        var layer=RenderLayers.getBlockLayer(state);
        if(layer==RenderLayer.getTranslucent()) layer=PreviewLayer.GLASS;
        stack.push();
        try {
            stack.translate(at.x,at.y,at.z);
            MinecraftClient.getInstance().getBlockRenderManager().renderBlock(state,piece.pos,blocks,stack,out.getBuffer(layer),false,random);
        } finally { stack.pop(); }
    }
}
