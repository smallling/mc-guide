package io.github.smallling.mcguide.projects;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;

import static io.github.smallling.mcguide.projects.Projection.*;

/** Sorted translucent color quads with world depth testing and no depth writes.
 * Uses only the plan and tick samples. No world queries, texture uploads or global GL state. */
final class ProjectionRenderer {
    private final Projection model;
    private final MatrixStack.Entry matrix;
    private final VertexConsumer buffer;
    private final float eyeX, eyeY, eyeZ;
    private final int alpha;
    private final boolean edges;

    private ProjectionRenderer(WorldRenderContext context, Projection model, VertexConsumer vertices, boolean edges) {
        this.model=model;
        var camera=context.camera().getPos();
        // Subtract in double precision before converting, even at the world border.
        eyeX=(float)(camera.x-model.origin.x());
        eyeY=(float)(camera.y-model.origin.y());
        eyeZ=(float)(camera.z-model.origin.z());
        alpha=switch(model.view().intensity()) { case 0 -> 64; case 2 -> 183; default -> 125; };
        matrix=context.matrixStack().peek();
        buffer=vertices;
        this.edges=edges;
    }

    // Textured construction uses very thin guides only at close range. Draw into the
    // preview depth buffer so a seam cannot show through the other side of a house.
    static void seams(WorldRenderContext context, Projection model, BufferAllocator scratch) {
        var layer=RenderLayer.getDebugStructureQuads();
        var vertices=new BufferBuilder(scratch,layer.getDrawMode(),layer.getVertexFormat());
        var renderer=new ProjectionRenderer(context,model,vertices,true);
        var camera=context.camera().getPos();
        for (var cell:model.cells) {
            if (cell.air || cell.distanceSquared(camera.x,camera.y,camera.z)>100) continue;
            var ink=model.ink(cell);
            if (ink==Ink.MISSING || ink==Ink.PLAN) renderer.draw(cell,ink);
        }
        var data=vertices.endNullable();
        if (data!=null) layer.draw(data);
    }

    static void draw(WorldRenderContext context, Projection model, boolean errorsOnly, VertexConsumerProvider buffers) {
        var camera=context.camera().getPos();
        var renderer = new ProjectionRenderer(context,model,buffers.getBuffer(RenderLayer.getDebugStructureQuads()),false);
        for (var cell:model.cells) {
            if (!model.includes(cell.offset.y()) || cell.distanceSquared(camera.x,camera.y,camera.z)>RANGE*RANGE) continue;
            var ink=model.ink(cell);
            if (ink!=Ink.HIDE && (!errorsOnly || ink==Ink.ERROR)) renderer.draw(cell,ink);
        }
    }

    private void draw(Cell cell, Ink ink) {
        float x=cell.offset.x()-eyeX, y=cell.offset.y()-eyeY, z=cell.offset.z()-eyeZ;
        // Do not tint the entire view when the player steps inside the virtual wall.
        if (x<.15f && x>-1.15f && y<.15f && y>-1.15f && z<.15f && z>-1.15f) return;
        if (ink==Ink.ERROR) {
            if (x>0) cross(0,x-.009f,y,z);
            if (x<-1) cross(0,x+1.009f,y,z);
            if (y>0) cross(1,y-.009f,x,z);
            if (y<-1) cross(1,y+1.009f,x,z);
            if (z>0) cross(2,z-.009f,x,y);
            if (z<-1) cross(2,z+1.009f,x,y);
            return;
        }
        boolean missing=ink==Ink.MISSING;
        for (int n=0;n<cell.parts.size();n++) {
            Part part=cell.parts.get(n);
            float inset=edges?-.003f:part.full()?.001f:.002f;
            float x0=part.x()-eyeX+inset, x1=part.x1()-eyeX-inset;
            float y0=part.y()-eyeY+inset, y1=part.y1()-eyeY-inset;
            float z0=part.z()-eyeZ+inset, z1=part.z1()-eyeZ-inset;
            int a=part.surface()==PlanModel.WINDOW ? alpha*2/3 : alpha;
            int color=tint(part,missing);
            if (part.surface()==PlanModel.LIT) a=Math.min(246,alpha+74);
            if (x0>0 && open(cell,part,0)) face(0,x0,y0,z0,y1,z1,shade(color,a,.69f),missing);
            if (x1<0 && open(cell,part,1)) face(0,x1,y0,z0,y1,z1,shade(color,a,.69f),missing);
            if (y0>0 && open(cell,part,2)) face(1,y0,x0,z0,x1,z1,shade(color,a,.63f),missing);
            if (y1<0 && open(cell,part,3)) face(1,y1,x0,z0,x1,z1,shade(color,a,1.26f),missing);
            if (z0>0 && open(cell,part,4)) face(2,z0,x0,y0,x1,y1,shade(color,a,.94f),missing);
            if (z1<0 && open(cell,part,5)) face(2,z1,x0,y0,x1,y1,shade(color,a,.94f),missing);
        }
    }

    // Reveal cut faces when a layer is hidden, eliminate internal faces of adjacent opaque cubes.
    private boolean open(Cell cell, Part part, int side) {
        if (!part.full() || cell.next[side]==null) return true;
        var neighbor=model.ink(cell.next[side]);
        return neighbor==Ink.HIDE || neighbor==Ink.ERROR;
    }

    private static int tint(Part part, boolean missing) {
        int rgb=part.color();
        if (part.surface()==PlanModel.LIT) return rgb;
        // Keep the material palette readable. Mint identifies confirmed gaps, blue identifies the plan.
        int r=rgb>>16&255, g=rgb>>8&255, b=rgb&255;
        if (missing) return ((r*3+15)/4<<16) | ((g*3+210)/4<<8) | (b*3+190)/4;
        return ((r*3+30)/4<<16) | ((g*3+155)/4<<8) | (b*3+242)/4;
    }

    private static int shade(int rgb, int alpha, float scale) {
        return alpha<<24 | Math.min(255,(int)((rgb>>16&255)*scale))<<16 |
                Math.min(255,(int)((rgb>>8&255)*scale))<<8 | Math.min(255,(int)((rgb&255)*scale));
    }

    private void face(int axis,float pos,float u,float v,float endU,float endV,int color,boolean missing) {
        if (!edges) quad(axis,pos,u,v,endU,endV,color);
        if (endU-u<.22f || endV-v<.16f) return;
        float width=Math.clamp(Math.abs(pos)*.002f,.014f,.042f);
        if (edges) width=Math.min(.018f,width);
        int edge=missing ? (Math.min(255,alpha+85)<<24 | 0x4effd6) : (alpha<<24 | 0x81dcff);
        if (edges) edge=missing?0xc337ffbc:0x788ddfff;
        // A thin seam on each visible face makes individual placements legible.
        if (axis==0) quad(axis,pos,endU-width,v,endU,endV,edge);
        else quad(axis,pos,u,endV-width,endU,endV,edge);
        if (axis==0) quad(axis,pos,u,v,endU,v+width,edge);
        else quad(axis,pos,u,v,u+width,endV,edge);
    }

    private void cross(int axis,float pos,float u,float v) {
        quad(axis,pos,u,v,u+1,v+1,0x7aff392f);
        int color=0xfaff6245;
        for (int s=0;s<2;s++) {
            float a=v+(s==0?.16f:.84f), b=v+(s==0?.84f:.16f);
            vertex(axis,pos,u+.11f,a,color); vertex(axis,pos,u+.21f,a,color);
            vertex(axis,pos,u+.89f,b,color); vertex(axis,pos,u+.79f,b,color);
        }
    }

    private void quad(int axis,float pos,float u,float v,float endU,float endV,int color) {
        vertex(axis,pos,u,v,color); vertex(axis,pos,endU,v,color);
        vertex(axis,pos,endU,endV,color); vertex(axis,pos,u,endV,color);
    }

    private void vertex(int axis,float pos,float u,float v,int color) {
        buffer.vertex(matrix,axis==0?pos:u,axis==0?u:axis==1?pos:v,axis==2?pos:v).color(color);
    }
}
