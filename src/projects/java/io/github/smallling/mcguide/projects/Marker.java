package io.github.smallling.mcguide.projects;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** One depth-tested outline and a direction arrow. Use the vanilla pass when no projection is shown. */
final class Marker {
    private Marker() {}

    static void draw(WorldRenderContext context, Tracking active, VertexConsumerProvider buffers) {
        Blueprint.Pos position;
        Blueprint.Face direction;
        if (active.build != null) {
            position = active.build.position();
            direction = active.build.face();
        } else {
            if (active.site.origin == null || active.survey == null) return;
            int turns = active.site.turns;
            var piece = active.survey.plan().steps().get(active.marker);
            position = active.site.origin.plus(piece.offset(turns));
            direction = piece.face(turns);
        }
        var pos = SiteReader.block(position);
        Vec3d camera = context.camera().getPos();
        Vec3d center = Vec3d.ofCenter(pos).subtract(camera);
        if (center.lengthSquared() > 110) return;
        boolean focus = active.build != null && active.build.projection != null;
        var vertices = buffers.getBuffer(focus ? PreviewLayer.MARKER : RenderLayer.getLines());
        MatrixStack matrices = context.matrixStack();
        boolean adjust = active.build != null && active.build.reading.problem();
        WorldRenderer.drawBox(matrices, vertices, new Box(pos).expand(.006).offset(camera.negate()),
                adjust || focus ? 1f : .43f, adjust ? .49f : focus ? .83f : 1f, adjust ? .32f : focus ? .26f : .76f, 1f);
        if (direction == null) return;
        var offset = direction.offset;
        Vec3d dir = new Vec3d(offset.x(), offset.y(), offset.z());
        // Keep arrows on the sides of the target cell. The outlet may already touch a solid block.
        Vec3d first = offset.y() == 0 ? new Vec3d(0, 1, 0) : new Vec3d(1, 0, 0);
        Vec3d other = dir.crossProduct(first);
        for (Vec3d face : new Vec3d[]{first, first.negate(), other, other.negate()}) {
            if (face.dotProduct(center) >= -.5) continue;
            Vec3d middle = center.add(face.multiply(.51));
            Vec3d side = dir.crossProduct(face).multiply(.14);
            Vec3d tip = middle.add(dir.multiply(.32)), base = tip.subtract(dir.multiply(.2));
            line(matrices.peek(), vertices, middle.subtract(dir.multiply(.32)), tip);
            line(matrices.peek(), vertices, base.add(side), tip);
            line(matrices.peek(), vertices, base.subtract(side), tip);
        }
    }

    private static void line(MatrixStack.Entry matrix, VertexConsumer buffer, Vec3d a, Vec3d b) {
        Vec3d normal = b.subtract(a).normalize();
        for (Vec3d v : new Vec3d[]{a, b})
            buffer.vertex(matrix, (float)v.x, (float)v.y, (float)v.z).color(255, 212, 123, 255)
                    .normal(matrix, (float)normal.x, (float)normal.y, (float)normal.z);
    }
}
