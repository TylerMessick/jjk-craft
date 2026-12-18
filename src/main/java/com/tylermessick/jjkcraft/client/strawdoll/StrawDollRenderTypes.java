package com.tylermessick.jjkcraft.client.strawdoll;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/**
 * An opaque, depth-writing, unsorted colour type for the solid Straw Doll props (the doll's straw and cords). The FX
 * types write no depth and sort their quads on upload, so near-coplanar pieces (a cord wrapped a fraction of a pixel
 * proud of the straw) were drawn in centroid order and the straw covered most of the cords.
 */
final class StrawDollRenderTypes extends RenderType {
    private StrawDollRenderTypes(String n, VertexFormat f, VertexFormat.Mode m, int s, boolean a, boolean b, Runnable x, Runnable y) {
        super(n, f, m, s, a, b, x, y);
    }

    static final RenderType SOLID = create("jjkcraft_straw_doll_solid", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 14,
            false, false, CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_DEPTH_WRITE)
                    .createCompositeState(false));
}
