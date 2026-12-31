package io.github.smallling.mcguide.projects;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.render.*;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.text.Text;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Draw the building against a private copy of the terrain depth, then blend it once.
 * Overlapping roofs stay translucent without showing furniture through solid walls.
 * The preview never writes depth to the real scene.
 */
final class TexturePreview implements AutoCloseable {
    private Projection current;
    private ProjectionMesh mesh;
    private ProjectionBlocks blocks;
    private boolean drawn;
    private SimpleFramebuffer target;
    private BufferAllocator scratch;
    private Object resourceGeneration;
    private boolean failed;
    private boolean fancy, ambient;

    void retain(Projection wanted) {
        if (current != null && (wanted != current || mesh != null && current.view().simple())) close();
    }

    ProjectionBlocks drawing(Projection model) {
        return drawn && current == model ? blocks : null;
    }

    interface Overlay {
        ProjectionBlocks blocks(MinecraftClient mc);
        default void motion(WorldRenderContext context,BufferAllocator scratch) {}
        void lines(WorldRenderContext context,VertexConsumerProvider buffers,boolean textured);
    }

    void draw(WorldRenderContext context, Tracking active) {
        draw(context,active.build.projection,active.build.appearanceOnly(),new Overlay() {
            @Override public ProjectionBlocks blocks(MinecraftClient mc) {
                return new ProjectionBlocks(active.build.projection,mc.world);
            }
            @Override public void lines(WorldRenderContext ctx,VertexConsumerProvider buffers,boolean textured) {
                var run=active.build;
                ProjectionRenderer.draw(ctx,run.projection,textured,buffers);
                if (active.marker>=0 && run.projection.includes(run.cell().at().y())
                        && (run.view().filter()!=ProjectionView.Filter.ERRORS || run.reading.problem()))
                    Marker.draw(ctx,active,buffers);
            }
        },true);
    }

    void draw(WorldRenderContext context,Projection model,boolean appearanceOnly,Overlay overlay,boolean classic) {
        drawn = false;
        var mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        retain(model);
        var resources = mc.getBakedModelManager().getMissingModel();
        if (resources != resourceGeneration || fancy != MinecraftClient.isFancyGraphicsOrBetter()
                || ambient != MinecraftClient.isAmbientOcclusionEnabled()) close();
        if (current == null) {
            current = model;
            resourceGeneration = resources;
            fancy = MinecraftClient.isFancyGraphicsOrBetter();
            ambient = MinecraftClient.isAmbientOcclusionEnabled();
            scratch = new BufferAllocator(16384);
        }

        var main = mc.getFramebuffer();
        // Fabulous replaces main's depth with a fullscreen quad during its final
        // combine. The translucent target retains terrain depth, including water.
        var depth = context.advancedTranslucency() ? context.worldRenderer().getTranslucentFramebuffer() : main;
        // Never redirect a third-party renderer's writes from an unfamiliar target.
        if (failed || depth == null || !depth.useDepthAttachment || depth.textureWidth<=0 || depth.textureHeight<=0
                || depth.textureWidth!=main.textureWidth || depth.textureHeight!=main.textureHeight
                || GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)!=main.fbo) {
            guides(context,overlay,false);
            return;
        }
        boolean textured = !model.view().simple();
        try {
            if (textured) {
                if (mesh == null) {
                    blocks = overlay.blocks(mc);
                    mesh = new ProjectionMesh(blocks);
                }
                var camera = context.camera().getPos();
                if (mesh.update(mc,camera,appearanceOnly)) {
                    pass(main,depth,model.view().opacity(appearanceOnly),()->{
                        mesh.draw(context.matrixStack(),camera);
                        overlay.motion(context,scratch);
                        if (!appearanceOnly && classic) ProjectionRenderer.seams(context,model,scratch);
                    });
                    drawn = true;
                }
                if (appearanceOnly && classic) return;
            }
            // Keep red crosses and the current placement legible at every opacity.
            if (depth==main) guides(context,overlay,textured);
            else pass(main,depth,255,()->guides(context,overlay,textured));
        } catch (RuntimeException | LinkageError error) {
            release();
            failed = true;
            scratch = new BufferAllocator(16384);
            System.getLogger("mcguide_projects").log(System.Logger.Level.WARNING,
                    "Falling back to the diagram for this projection.",error);
            if (mc.player != null) mc.player.sendMessage(Text.literal("材质投影暂不可用，已切换简图。"),true);
            guides(context,overlay,false);
        }
    }

    private void guides(WorldRenderContext context, Overlay overlay, boolean textured) {
        var buffers = VertexConsumerProvider.immediate(scratch);
        overlay.lines(context,buffers,textured);
        buffers.draw();
    }

    private void pass(Framebuffer main, Framebuffer depth, int opacity, Runnable render) {
        var shader = RenderSystem.getShader();
        int texture = RenderSystem.getShaderTexture(0);
        try {
            if (target == null || target.textureWidth != main.textureWidth || target.textureHeight != main.textureHeight) {
                if (target != null) { target.delete(); target = null; }
                target = new SimpleFramebuffer(main.textureWidth,main.textureHeight,true,MinecraftClient.IS_SYSTEM_MAC);
                target.setClearColor(0,0,0,0);
            }
            target.clear(MinecraftClient.IS_SYSTEM_MAC);
            target.copyDepthFrom(depth);
            target.beginWrite(false);
            render.run();
            main.beginWrite(false);
            composite(opacity);
        } finally {
            main.beginWrite(false);
            RenderSystem.setShaderTexture(0,texture);
            RenderSystem.setShader(()->shader);
        }
    }

    private void composite(int opacity) {
        var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var order = RenderSystem.getVertexSorting();
        var view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        try {
            view.identity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(new Matrix4f(),VertexSorter.BY_Z);
            RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
            RenderSystem.setShaderTexture(0,target.getColorAttachment());
            RenderSystem.enableBlend();
            // The terrain translucency pass already multiplied the glass/water RGB
            // by its alpha on our transparent background. Apply only the user's opacity.
            RenderSystem.blendFunc(GL11.GL_ONE,GL11.GL_ONE_MINUS_SRC_ALPHA);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            var quad = new BufferBuilder(scratch,VertexFormat.DrawMode.QUADS,VertexFormats.POSITION_TEXTURE_COLOR);
            int color = opacity * 0x01010101;
            quad.vertex(-1,-1,0).texture(0,0).color(color);
            quad.vertex( 1,-1,0).texture(1,0).color(color);
            quad.vertex( 1, 1,0).texture(1,1).color(color);
            quad.vertex(-1, 1,0).texture(0,1).color(color);
            BufferRenderer.drawWithGlobalProgram(quad.end());
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.setProjectionMatrix(projection,order);
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private void release() {
        blocks = null;
        drawn = false;
        if (mesh != null) { mesh.close(); mesh = null; }
        if (target != null) { target.delete(); target = null; }
        if (scratch != null) { scratch.close(); scratch = null; }
    }

    @Override public void close() {
        release();
        failed = false;
        current = null;
        resourceGeneration = null;
    }
}
