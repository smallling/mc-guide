package io.github.smallling.mcguide.projects;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;

import static io.github.smallling.mcguide.client.GuideUi.*;
import static io.github.smallling.mcguide.projects.Projection.*;

/** The reticle can explain another cell without moving the step being followed. */
record ProjectionAim(int index, String caption, boolean error) {
    private static Cell at(Projection model, BlockPos pos) {
        var cell=model.at(new Blueprint.Pos(pos.getX(),pos.getY(),pos.getZ()));
        return cell!=null && model.includes(cell.offset.y()) ? cell : null;
    }

    static Cell pick(MinecraftClient mc, Projection model, ProjectionBlocks drawing) {
        if (!model.view().labels() || !mc.options.getPerspective().isFirstPerson()
                || mc.getCameraEntity()!=mc.player) return null;
        var eye=mc.player.getEyePos();
        var hit=mc.player.raycast(10,1,false);
        var stop=hit.getPos();
        // Prefer a real, misaligned block under the crosshair, even through a row of ghost cells.
        Cell real=hit instanceof BlockHitResult block && hit.getType()==HitResult.Type.BLOCK
                ? at(model,block.getBlockPos()) : null;
        return first(model,eye,stop,real,drawing);
    }

    static Cell first(Projection model, Vec3d eye, Vec3d stop, Cell real) {
        return first(model,eye,stop,real,null);
    }

    static Cell first(Projection model, Vec3d eye, Vec3d stop, Cell real, ProjectionBlocks drawing) {
        if (real!=null && model.reading(real).problem()) return real;
        if (model.view().filter()==ProjectionView.Filter.ERRORS) return real;
        var from=eye.subtract(model.origin.x(),model.origin.y(),model.origin.z());
        var to=stop.subtract(model.origin.x(),model.origin.y(),model.origin.z());
        // Traverse only the drawing up to the first physical obstruction. Stair voids, doorways
        // and the gap above a slab must not intercept a block visible behind them.
        return BlockView.raycast(eye,stop,model,(projection,pos)->{
            var cell=at(projection,pos);
            if (cell==null || cell.air || cell.distanceSquared(eye.x,eye.y,eye.z)>100
                    || projection.matched(cell.step)) return null;
            // Vanilla's outline includes connected panes, stair corners, and the open
            // center of hoppers. Query only the plan, up to the first obstruction.
            if (drawing != null) {
                var state=drawing.planned(pos);
                var outline=state.getOutlineShape(drawing,pos);
                if (outline.isEmpty() && !state.getFluidState().isEmpty())
                    outline=state.getFluidState().getShape(drawing,pos);
                return outline.raycast(eye,stop,pos)!=null ? cell : null;
            }
            for (var part:cell.parts) {
                var shape=new Box(part.x(),part.y(),part.z(),part.x1(),part.y1(),part.z1());
                if (shape.raycast(from,to).isPresent()) return cell;
            }
            return null;
        }, projection->real);
    }

    static ProjectionAim describe(MinecraftClient mc, BuildRun run, Cell target) {
        if (target==null) return null;
        var model=run.projection;
        var ink=model.ink(target);
        if (ink!=Ink.ERROR && ink!=Ink.MISSING) return null;
        var step=run.plan.at(target.step);
        String text="准星 · 第 "+(target.step+1)+" 步  "+step.title(run.mark().turns());
        if (ink==Ink.ERROR) text+="  ·  "+model.reading(target).note();
        else if (!step.tile().material.isEmpty()) {
            int qty=0;
            for(var stack:PackList.read(mc.player.getInventory()).entrySet())
                if (PackList.accepts(step.tile(),stack.getKey())) qty+=stack.getValue();
            text+="  ·  随身 "+qty;
        }
        return new ProjectionAim(target.step,text,ink==Ink.ERROR);
    }

    void draw(DrawContext ctx, MinecraftClient mc) {
        var font=mc.textRenderer;
        int w=ctx.getScaledWindowWidth(), h=ctx.getScaledWindowHeight();
        if (w<260 || h<200 || mc.getDebugHud().shouldShowDebugHud()) return;
        String label=fit(font,caption,w-42);
        int len=font.getWidth(label), x=(w-len)/2, y=h/2+19;
        ctx.fill(x-6,y-4,x+len+6,y+13,0xd0102925);
        ctx.fill(x-6,y-4,x-4,y+13,error?RED:GREEN);
        ctx.drawText(font,label,x,y,error?RED:WHITE,false);
    }
}
