package com.tylermessick.jjkcraft.client.domain;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * Drawing with the domain shaders: meshes built once into GPU buffers (the unit sphere of the barrier, the sky box), and
 * per-frame geometry sent through one reusable dynamic buffer, always with explicit model-view and projection matrices
 * so a draw never depends on what the level renderer left on the render system's matrix stack.
 */
final class DomainDraw {
    private DomainDraw() {}

    private static VertexBuffer sphere, skyBox, dynamic;

    /** A unit UV sphere (positions only), 48 x 32. */
    static VertexBuffer sphere() {
        if (sphere == null) {
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            int seg = 48, rings = 32;
            for (int j = 0; j < rings; j++) {
                double t0 = Math.PI * j / rings - Math.PI / 2, t1 = Math.PI * (j + 1) / rings - Math.PI / 2;
                for (int i = 0; i < seg; i++) {
                    double a0 = 2 * Math.PI * i / seg, a1 = 2 * Math.PI * (i + 1) / seg;
                    v(b, a0, t0); v(b, a1, t0); v(b, a1, t1); v(b, a0, t1);
                }
            }
            sphere = upload(b.buildOrThrow(), VertexBuffer.Usage.STATIC);
        }
        return sphere;
    }

    private static void v(BufferBuilder b, double a, double t) {
        b.addVertex((float) (Math.cos(t) * Math.cos(a)), (float) Math.sin(t), (float) (Math.cos(t) * Math.sin(a)));
    }

    /** A cube of half-size 10 around the origin, faces inward: the sky's dome (positions are the view directions). */
    static VertexBuffer skyBox() {
        if (skyBox == null) {
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            float s = 10;
            float[][] f = {
                    {-s, -s, -s, s, -s, -s, s, s, -s, -s, s, -s}, {-s, -s, s, -s, s, s, s, s, s, s, -s, s},
                    {-s, -s, -s, -s, s, -s, -s, s, s, -s, -s, s}, {s, -s, -s, s, -s, s, s, s, s, s, s, -s},
                    {-s, s, -s, s, s, -s, s, s, s, -s, s, s}, {-s, -s, -s, -s, -s, s, s, -s, s, s, -s, -s}};
            for (float[] q : f) for (int i = 0; i < 4; i++) b.addVertex(q[i * 3], q[i * 3 + 1], q[i * 3 + 2]);
            skyBox = upload(b.buildOrThrow(), VertexBuffer.Usage.STATIC);
        }
        return skyBox;
    }

    static VertexBuffer upload(MeshData mesh, VertexBuffer.Usage usage) {
        VertexBuffer vb = new VertexBuffer(usage);
        vb.bind();
        vb.upload(mesh);
        VertexBuffer.unbind();
        return vb;
    }

    /** Draws a static buffer with a shader. */
    static void draw(VertexBuffer vb, Matrix4f modelView, Matrix4f proj, @Nullable ShaderInstance shader) {
        if (shader == null) return;
        vb.bind();
        vb.drawWithShader(modelView, proj, shader);
        VertexBuffer.unbind();
    }

    /** Draws per-frame geometry through the shared dynamic buffer; empty builders draw nothing. */
    static void drawNow(BufferBuilder b, Matrix4f modelView, Matrix4f proj, @Nullable ShaderInstance shader) {
        MeshData mesh = b.build();
        if (mesh == null) return;
        if (shader == null) {
            mesh.close();
            return;
        }
        if (dynamic == null) dynamic = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        dynamic.bind();
        dynamic.upload(mesh);
        dynamic.drawWithShader(modelView, proj, shader);
        VertexBuffer.unbind();
    }

    /** Blending for translucent shader draws: straight alpha, depth tested, no depth writes, both faces. */
    static void translucent() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
    }

    static void restore() {
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }

    static void set(@Nullable ShaderInstance s, String name, float v) {
        if (s != null) s.safeGetUniform(name).set(v);
    }

    static void set(@Nullable ShaderInstance s, String name, float x, float y, float z) {
        if (s != null) s.safeGetUniform(name).set(x, y, z);
    }
}
