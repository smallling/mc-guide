package io.github.smallling.mcguide.projects;

import net.minecraft.block.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;

import java.util.ArrayList;
import java.util.List;

import static io.github.smallling.mcguide.projects.PlanModel.*;

/** A clickable orthographic miniature. Only generated on an explicit menu view change. */
final class WorkshopSketch implements AutoCloseable {
    private final int x,y;
    private final HomeDrawing image;
    private final Identifier texture;
    private final MinecraftClient client;

    WorkshopSketch(MinecraftClient client, WorkshopRun run,int x,int y,int width,int height,int orbit,int cut,boolean above) {
        this.client=client;
        this.x=x; this.y=y;
        var pieces=new ArrayList<int[]>();
        var model=run.real;
        var blocks=new ProjectionBlocks(model.projection(),client.world,model.states(),true);
        for(var part:blocks.pieces) {
            var state=part.state;
            int paint=state.getMapColor(blocks,part.pos).color;
            int material=PLAIN;
            var name=WorkshopBlocks.id(state);
            if(name.contains("glass")) { material=WINDOW; paint=0x90c7cf; }
            else if(name.contains("leaves")) { material=GREEN; paint=name.contains("cherry")?0xef9bb5:0x659449; }
            else if(state.getLuminance()>6) { material=LIT; paint=0xffc666; }
            else if(state.isOf(Blocks.WATER)) { material=POOL; paint=0x2e99ba; }
            else if(name.contains("log")) material=LOG;
            else if(name.contains("planks")) material=WOOD;
            else if(state.isOf(Blocks.REDSTONE_WIRE)) paint=0xe44132;
            else if (paint==0) paint=0x8e9f9c;
            var boxes=state.getOutlineShape(blocks,part.pos).getBoundingBoxes();
            if (boxes.isEmpty() || boxes.size()>18) boxes=List.of(new Box(0,0,0,1,1,1));
            var at=part.cell.offset;
            for(var b:boxes) {
                pieces.add(new int[]{part.cell.step,at.x()*16+u(b.minX),at.y()*16+u(b.minY),at.z()*16+u(b.minZ),
                        Math.max(1,u(b.maxX-b.minX)),Math.max(1,u(b.maxY-b.minY)),Math.max(1,u(b.maxZ-b.minZ)),paint,material});
            }
        }
        image=new HomeDrawing(pieces,width*2,height*2,orbit,cut,above);
        var pixels=new NativeImage(image.w,image.h,false);
        for(int j=0;j<image.h;j++) for(int i=0;i<image.w;i++) {
            int rgb=image.pixels[j*image.w+i];
            pixels.setColor(i,j,(rgb&0xff00ff00) | (rgb&255)<<16 | (rgb>>16&255));
        }
        texture=client.getTextureManager().registerDynamicTexture("mcguide_workshop",new NativeImageBackedTexture(pixels));
    }

    private static int u(double n) { return (int)Math.round(16*n); }
    int step(double mx,double my) { return image.step((int)Math.floor((mx-x)*2),(int)Math.floor((my-y)*2)); }
    void render(DrawContext ctx) {
        ctx.fill(x-2,y-2,x+image.w/2+2,y+image.h/2+2,0xff183c36);
        var matrices=ctx.getMatrices();
        matrices.push();
        matrices.scale(.5f,.5f,1f);
        ctx.drawTexture(texture,x*2,y*2,0f,0f,image.w,image.h,image.w,image.h);
        matrices.pop();
    }
    @Override public void close() { client.getTextureManager().destroyTexture(texture); }
}
