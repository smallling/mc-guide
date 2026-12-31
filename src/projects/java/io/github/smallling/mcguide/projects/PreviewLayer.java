package io.github.smallling.mcguide.projects;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import java.util.List;
import java.util.OptionalDouble;

/** Vanilla shading without the Fabulous redirects to targets that are already composited. */
final class PreviewLayer extends RenderLayer {
    static final PreviewLayer GLASS = new PreviewLayer("glass", VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL,
            VertexFormat.DrawMode.QUADS, true, List.of(MIPMAP_BLOCK_ATLAS_TEXTURE, TRANSLUCENT_PROGRAM,
            TRANSLUCENT_TRANSPARENCY, LEQUAL_DEPTH_TEST, ENABLE_CULLING, ENABLE_LIGHTMAP));
    static final PreviewLayer MARKER = new PreviewLayer("marker", VertexFormats.LINES, VertexFormat.DrawMode.LINES,
            false, List.of(LINES_PROGRAM, new LineWidth(OptionalDouble.empty()), VIEW_OFFSET_Z_LAYERING,
            TRANSLUCENT_TRANSPARENCY, LEQUAL_DEPTH_TEST, DISABLE_CULLING, COLOR_MASK));

    private PreviewLayer(String name, VertexFormat format, VertexFormat.DrawMode mode, boolean sort, List<RenderPhase> phases) {
        super("mcguide_preview_" + name, format, mode, DEFAULT_BUFFER_SIZE, false, sort,
                () -> phases.forEach(RenderPhase::startDrawing), () -> phases.forEach(RenderPhase::endDrawing));
    }
}
