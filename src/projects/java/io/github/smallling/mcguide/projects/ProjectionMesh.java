package io.github.smallling.mcguide.projects;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BellBlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.github.smallling.mcguide.projects.Projection.Ink;

/** One client-side mesh. All vertices stay relative to the blueprint origin. */
final class ProjectionMesh implements AutoCloseable {
    private final ProjectionBlocks blocks;
    private final List<Batch> batches = new ArrayList<>();
    private final BufferAllocator indices = new BufferAllocator(4096);
    private Vec3d sortedFrom;
    private boolean compiled;
    private record Batch(RenderLayer layer, VertexBuffer vertices, BuiltBuffer.SortState sorting) {}

    ProjectionMesh(ProjectionBlocks blocks) { this.blocks = blocks; }

    boolean update(MinecraftClient mc, Vec3d camera, boolean appearanceOnly) {
        var model = blocks.projection;
        boolean changed = blocks.light(appearanceOnly) || !compiled;
        for (var piece : blocks.pieces) {
            var c = piece.cell;
            double x = camera.x - piece.pos.getX(), y = camera.y - piece.pos.getY(), z = camera.z - piece.pos.getZ();
            // Never paint over the camera when walking into a virtual block.
            boolean outside = x < -.15 || x > 1.15 || y < -.15 || y > 1.15 || z < -.15 || z > 1.15;
            Ink ink = appearanceOnly ? Ink.PLAN : model.ink(c);
            boolean visible = outside && model.includes(c.offset.y()) && (ink == Ink.PLAN || ink == Ink.MISSING)
                    && c.distanceSquared(camera.x,camera.y,camera.z) <= blocks.visualRange * blocks.visualRange;
            if (visible != piece.visible) {
                piece.visible = visible;
                changed = true;
            }
        }
        Vec3d local = camera.subtract(model.origin.x(),model.origin.y(),model.origin.z());
        if (changed) compile(mc,local);
        else if (sortedFrom.squaredDistanceTo(local) > 1) {
            // Water and stained glass can change order without rebuilding the opaque mesh.
            for (var batch : batches) {
                if (batch.sorting == null) continue;
                batch.vertices.bind();
                try { batch.vertices.uploadIndexBuffer(batch.sorting.sortAndStore(indices,sorter(local))); }
                finally { VertexBuffer.unbind(); }
            }
            sortedFrom = local;
        }
        return !batches.isEmpty() || blocks.pieces.stream().anyMatch(p->p.dynamic && p.visible);
    }

    private static VertexSorter sorter(Vec3d eye) {
        return VertexSorter.byDistance((float)eye.x,(float)eye.y,(float)eye.z);
    }

    private void compile(MinecraftClient mc, Vec3d local) {
        clear();
        var manager = mc.getBlockRenderManager();
        var random = Random.create(0);
        var matrices = new MatrixStack();
        try (var buffers = new Layers()) {
            for (var piece : blocks.pieces) {
                if (!piece.visible || piece.dynamic) continue;
                var state = piece.state;
                var offset = piece.cell.offset;
                matrices.push();
                matrices.translate(offset.x(),offset.y(),offset.z());
                if (state.getRenderType() == BlockRenderType.MODEL) {
                    var layer = RenderLayers.getBlockLayer(state);
                    manager.renderBlock(state,piece.pos,blocks,matrices,buffers.getBuffer(layer),true,random);
                }
                if (!state.getFluidState().isEmpty()) {
                    var fluid = state.getFluidState();
                    var out = buffers.getBuffer(RenderLayers.getFluidLayer(fluid));
                    manager.renderFluid(piece.pos,blocks,new Liquid(out,piece.pos,offset),state,fluid);
                }
                furniture(mc,state,piece.pos,matrices,buffers);
                matrices.pop();
            }
            buffers.upload(batches,local);
        }
        sortedFrom = local;
        compiled = true;
    }

    // Some vanilla blocks have no baked block quads. Use their client models without
    // attaching anything to a world, opening a container or advancing animations.
    private void furniture(MinecraftClient mc, BlockState state, BlockPos pos, MatrixStack matrices,
                                  VertexConsumerProvider buffers) {
        if (!state.hasBlockEntity()) return;
        int light = WorldRenderer.getLightmapCoordinates(blocks,state,pos), overlay = OverlayTexture.DEFAULT_UV;
        var dispatcher = mc.getBlockEntityRenderDispatcher();
        if (state.isOf(Blocks.CHEST)) {
            // A detached chest is rendered facing south by the vanilla item renderer.
            matrices.translate(.5f,0,.5f);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-state.get(Properties.HORIZONTAL_FACING).asRotation()));
            matrices.translate(-.5f,0,-.5f);
            dispatcher.renderEntity(new ChestBlockEntity(pos,state),matrices,buffers,light,overlay);
        } else if (state.getBlock() instanceof net.minecraft.block.BedBlock bed) {
            // Render exactly one half, including when the other half is already built.
            boolean head = state.get(Properties.BED_PART) == BedPart.HEAD;
            var model = mc.getEntityModelLoader().getModelPart(head ? EntityModelLayers.BED_HEAD : EntityModelLayers.BED_FOOT);
            var sprite = TexturedRenderLayers.BED_TEXTURES[bed.getColor().getId()];
            matrices.translate(0,9/16f,0);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90));
            matrices.translate(.5f,.5f,.5f);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180 + state.get(Properties.HORIZONTAL_FACING).asRotation()));
            matrices.translate(-.5f,-.5f,-.5f);
            model.render(matrices,sprite.getVertexConsumer(buffers,RenderLayer::getEntitySolid),light,overlay);
        } else if (state.getBlock() instanceof net.minecraft.block.WallSignBlock || state.getBlock() instanceof net.minecraft.block.SignBlock) {
            dispatcher.renderEntity(new SignBlockEntity(pos,state),matrices,buffers,light,overlay);
        } else if (state.isOf(Blocks.BELL)) {
            dispatcher.renderEntity(new BellBlockEntity(pos,state),matrices,buffers,light,overlay);
        }
    }

    void draw(MatrixStack matrices, Vec3d camera) {
        var origin = blocks.projection.origin;
        var transform = new Matrix4f(RenderSystem.getModelViewMatrix())
                .mul(matrices.peek().getPositionMatrix())
                .translate((float)(origin.x()-camera.x),(float)(origin.y()-camera.y),(float)(origin.z()-camera.z));
        for (var batch : batches) {
            batch.layer.startDrawing();
            try {
                batch.vertices.bind();
                batch.vertices.draw(transform,RenderSystem.getProjectionMatrix(),RenderSystem.getShader());
            } finally {
                VertexBuffer.unbind();
                batch.layer.endDrawing();
            }
        }
    }

    private void clear() {
        for (var batch : batches) batch.vertices.close();
        batches.clear();
        compiled = false;
    }

    @Override public void close() { clear(); indices.close(); }

    /** A private builder per actual atlas/layer keeps the client's shared buffers untouched. */
    private static final class Layers implements VertexConsumerProvider, AutoCloseable {
        private record Buffer(BufferAllocator memory, BufferBuilder builder) {
            Buffer(BufferAllocator memory, RenderLayer layer) {
                this(memory,new BufferBuilder(memory,layer.getDrawMode(),layer.getVertexFormat()));
            }
        }
        private final Map<RenderLayer,Buffer> buffers = new LinkedHashMap<>();

        @Override public VertexConsumer getBuffer(RenderLayer layer) {
            // The regular translucent terrain layer redirects to the world's transparency
            // target on Fabulous. Keep these faces in our own preview instead.
            if (layer == RenderLayer.getTranslucent()) layer = PreviewLayer.GLASS;
            return buffers.computeIfAbsent(layer,key -> new Buffer(new BufferAllocator(16384),key)).builder;
        }

        void upload(List<Batch> batches, Vec3d local) {
            for (var entry : buffers.entrySet()) {
                var layer = entry.getKey();
                var data = entry.getValue();
                var built = data.builder.endNullable();
                if (built == null) continue;
                var order = layer.isTranslucent() ? built.sortQuads(data.memory,sorter(local)) : null;
                var vertices = new VertexBuffer(VertexBuffer.Usage.STATIC);
                batches.add(new Batch(layer,vertices,order));
                vertices.bind();
                try { vertices.upload(built); }
                finally { VertexBuffer.unbind(); }
            }
            batches.sort(Comparator.comparing(batch -> batch.layer.isTranslucent()));
        }

        @Override public void close() { buffers.values().forEach(buffer -> buffer.memory.close()); }
    }

    /** FluidRenderer emits section-local coordinates even when invoked on a BlockRenderView. */
    private record Liquid(VertexConsumer out, int dx, int dy, int dz) implements VertexConsumer {
        Liquid(VertexConsumer out, BlockPos pos, Blueprint.Pos offset) {
            this(out,offset.x()-(pos.getX()&15),offset.y()-(pos.getY()&15),offset.z()-(pos.getZ()&15));
        }
        @Override public VertexConsumer vertex(float x,float y,float z) { out.vertex(x+dx,y+dy,z+dz); return this; }
        @Override public VertexConsumer color(int r,int g,int b,int a) { out.color(r,g,b,a); return this; }
        @Override public VertexConsumer texture(float u,float v) { out.texture(u,v); return this; }
        @Override public VertexConsumer light(int u,int v) { out.light(u,v); return this; }
        @Override public VertexConsumer overlay(int u,int v) { out.overlay(u,v); return this; }
        @Override public VertexConsumer normal(float x,float y,float z) { out.normal(x,y,z); return this; }
    }
}
