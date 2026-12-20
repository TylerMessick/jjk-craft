package com.tylermessick.jjkcraft.client.shrine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Malevolent Shrine's shrine, an original design built from shaded cubes (no official art copied): a stepped dark-stone
 * plinth with front stairs; four crimson pillars capped in bone; a hall whose front is a mouth gate (an upper jaw beam with
 * hanging fangs and two long canines, a lower jaw sill with fangs rising, a black maw with a faint red glow behind and
 * curved tusks at its corners); a two-tier black roof with eaves that curl up into horns and two great horns rising off
 * the ridge; and piles of skulls stacked in pyramids along the front and sides. Model space: +Z is the gate's facing,
 * Y up, the origin at the centre of the plinth on the ground. Drawn solid and depth-tested in AFTER_ENTITIES, shaded per
 * face from a fixed key light, rising out of the ground (and sinking back) by moving the whole model down.
 */
public final class ShrineProp {
    private ShrineProp() {}

    /** Blocks behind the caster's starting spot the shrine stands (its centre). */
    public static final double BEHIND = 9.5;
    static final float HEIGHT = 17f;

    /** One box: centre, half sizes, yaw (Y), pitch (local X), roll (local Z) in degrees, colour, emissive. */
    record Box(float x, float y, float z, float hx, float hy, float hz, float yaw, float pitch, float roll, int rgb, boolean glow) {}

    static final int STONE = 0x2A0D0D, STONE2 = 0x351111, FLOOR = 0x3A0B0B, PILLAR = 0x6B0F0F, PILLAR2 = 0x581010, BEAM = 0x2A0505,
            BONE = 0xE8DCC4, BONE2 = 0xCDBFA5, BONE3 = 0xB3A385, MAW = 0x050000, ROOF = 0x1A0000, ROOF2 = 0x2A0303, WALL = 0x3A0606,
            SOCKET = 0x120404, GLOWR = 0xFF2A3D;

    static final List<Box> MODEL = build();

    static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    private static void box(List<Box> m, float x, float y, float z, float w, float h, float d, int rgb) {
        m.add(new Box(x, y, z, w / 2, h / 2, d / 2, 0, 0, 0, rgb, false));
    }

    private static List<Box> build() {
        List<Box> m = new ArrayList<>();
        // plinth: three steps and the front stairs
        box(m, 0, 0.3f, 0, 15, 0.6f, 14, STONE);
        box(m, 0, 0.9f, -0.3f, 13, 0.6f, 12, STONE2);
        box(m, 0, 1.45f, -0.5f, 11, 0.5f, 10, FLOOR);
        for (int s = 0; s < 3; s++) box(m, 0, 0.3f + 0.4f * s, 7.4f - 0.6f * s, 5.2f, 0.4f, 0.6f, s % 2 == 0 ? STONE2 : STONE);
        // pillars with bone rings at the foot and the head
        float[][] pil = {{-4.2f, -4.2f}, {4.2f, -4.2f}, {-4.2f, 3.4f}, {4.2f, 3.4f}};
        for (float[] p : pil) {
            box(m, p[0], 4.7f, p[1], 0.9f, 6.0f, 0.9f, PILLAR);
            box(m, p[0], 1.85f, p[1], 1.15f, 0.3f, 1.15f, BONE2);
            box(m, p[0], 7.55f, p[1], 1.15f, 0.3f, 1.15f, BONE2);
            box(m, p[0], 4.7f, p[1] + 0.47f, 0.5f, 5.0f, 0.06f, PILLAR2);
        }
        // the hall: back wall, side walls, a lintel beam all round
        box(m, 0, 4.7f, -4.4f, 7.6f, 6.0f, 0.4f, WALL);
        box(m, -4.4f, 3.6f, -0.4f, 0.35f, 3.8f, 7.2f, WALL);
        box(m, 4.4f, 3.6f, -0.4f, 0.35f, 3.8f, 7.2f, WALL);
        box(m, 0, 7.95f, -0.4f, 9.6f, 0.5f, 8.6f, BEAM);
        // the mouth gate: upper jaw, its fangs and canines; lower jaw, its fangs; the maw behind
        box(m, 0, 6.55f, 3.75f, 8.0f, 0.9f, 0.9f, BEAM);
        box(m, 0, 6.05f, 4.1f, 7.6f, 0.18f, 0.3f, BONE2);
        for (int i = 0; i < 9; i++) {
            float x = -3.2f + 0.8f * i;
            boolean canine = i == 1 || i == 7;
            float len = canine ? 1.7f : 0.75f + 0.25f * (i % 2);
            box(m, x, 5.95f - len * 0.3f, 4.05f, 0.42f, len * 0.6f, 0.36f, BONE);
            box(m, x, 5.95f - len * 0.75f, 4.05f, 0.24f, len * 0.35f, 0.22f, BONE2);
            box(m, x, 5.95f - len * 0.97f, 4.05f, 0.1f, len * 0.12f, 0.1f, BONE3);
        }
        box(m, 0, 2.05f, 3.85f, 7.6f, 0.5f, 0.8f, BEAM);
        box(m, 0, 2.34f, 4.15f, 7.0f, 0.12f, 0.28f, BONE2);
        for (int i = 0; i < 8; i++) {
            float x = -2.8f + 0.8f * i;
            float len = 0.55f + 0.2f * ((i + 1) % 2);
            box(m, x, 2.4f + len * 0.3f, 4.05f, 0.36f, len * 0.6f, 0.32f, BONE);
            box(m, x, 2.4f + len * 0.72f, 4.05f, 0.18f, len * 0.3f, 0.18f, BONE2);
        }
        box(m, 0, 4.2f, 3.0f, 6.6f, 3.6f, 0.2f, MAW);
        m.add(new Box(0, 4.2f, 2.88f, 2.6f, 1.2f, 0.02f, 0, 0, 0, 0x3A0000, true));
        // tusks curving out and up from the gate's corners
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            float x = 3.9f * sgn, y = 2.2f, z = 4.3f;
            float ang = 0;
            for (int k = 0; k < 5; k++) {
                float w = 0.5f - 0.08f * k;
                ang += 14;
                float rad = (float) Math.toRadians(ang);
                x += sgn * 0.32f * Mth.cos(rad);
                y += 0.38f + 0.1f * k;
                m.add(new Box(x, y, z + 0.08f * k, w / 2, 0.32f, w / 2, 0, 0, -sgn * ang, k < 3 ? BONE : BONE2, false));
            }
        }
        // roof tier one: the wide slab, bone trim, eaves curling up into horns at the four corners
        box(m, 0, 8.45f, -0.4f, 13.5f, 0.5f, 11.5f, ROOF);
        box(m, 0, 8.2f, -0.4f, 13.7f, 0.12f, 11.7f, BONE3);
        float[][] corners = {{-6.6f, -6.0f}, {6.6f, -6.0f}, {-6.6f, 5.2f}, {6.6f, 5.2f}};
        for (float[] cr : corners) {
            float sx = Math.signum(cr[0]), sz = Math.signum(cr[1]);
            float x = cr[0], y = 8.5f, z = cr[1];
            float yaw = (float) Math.toDegrees(Math.atan2(sx, sz));
            for (int k = 0; k < 5; k++) {
                float w = 0.9f - 0.15f * k;
                x += sx * 0.28f; z += sz * 0.28f; y += 0.12f + 0.18f * k;
                m.add(new Box(x, y, z, w / 2, 0.22f, 0.45f, yaw, -18f * k, 0, k == 4 ? BONE : ROOF2, false));
            }
        }
        // roof tier two: stepped, narrowing
        box(m, 0, 9.0f, -0.4f, 9.6f, 0.6f, 8.4f, ROOF2);
        box(m, 0, 9.6f, -0.4f, 7.4f, 0.6f, 6.4f, ROOF);
        box(m, 0, 10.2f, -0.4f, 5.4f, 0.6f, 4.2f, ROOF2);
        box(m, 0, 10.7f, -0.4f, 6.2f, 0.4f, 0.8f, BONE3);
        // the great horns off the ridge: out, then up, tapering to a point
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            float x = 2.6f * sgn, y = 10.9f, z = -0.4f;
            float ang = 10;
            for (int k = 0; k < 8; k++) {
                float w = 0.85f - 0.09f * k;
                ang += 9.5f;
                float rad = (float) Math.toRadians(ang);
                x += sgn * 0.55f * Mth.cos(rad);
                y += 0.55f * Mth.sin(rad) + 0.1f;
                m.add(new Box(x, y, z, w / 2, 0.42f, w / 2, 0, 0, -sgn * (90 - ang), k < 2 ? ROOF2 : k < 6 ? BONE : BONE2, false));
            }
        }
        // skull piles: pyramids of skulls (3x3, 2x2, 1), along the front and the sides
        float[][] piles = {{-6.8f, 6.0f, 10}, {6.8f, 6.0f, -10}, {-3.6f, 7.4f, 4}, {3.6f, 7.4f, -6}, {-8.2f, -1.5f, 80}, {8.2f, -1.5f, -80}};
        int sk = 0;
        for (float[] p : piles) {
            for (int layer = 0; layer < 3; layer++) {
                int n = 3 - layer;
                for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
                    float ox = (i - (n - 1) / 2f) * 0.56f, oz = (j - (n - 1) / 2f) * 0.56f;
                    float yaw = p[2] + 9 * Mth.sin(sk * 2.3f);
                    float rad = (float) Math.toRadians(p[2]);
                    float wx = p[0] + ox * Mth.cos(rad) + oz * Mth.sin(rad), wz = p[1] - ox * Mth.sin(rad) + oz * Mth.cos(rad);
                    skull(m, wx, 0.27f + layer * 0.5f, wz, yaw, sk++);
                }
            }
        }
        return m;
    }

    private static void skull(List<Box> m, float x, float y, float z, float yaw, int n) {
        int c = n % 3 == 0 ? BONE2 : BONE;
        float r = (float) Math.toRadians(yaw);
        float fx = Mth.sin(r), fz = Mth.cos(r), rx = Mth.cos(r), rz = -Mth.sin(r);
        m.add(new Box(x, y + 0.03f, z, 0.24f, 0.22f, 0.25f, yaw, 0, 0, c, false));
        m.add(new Box(x + fx * 0.06f, y - 0.2f, z + fz * 0.06f, 0.17f, 0.06f, 0.18f, yaw, 0, 0, BONE3, false));
        for (int s = -1; s <= 1; s += 2) {
            m.add(new Box(x + fx * 0.25f + rx * 0.1f * s, y + 0.05f, z + fz * 0.25f + rz * 0.1f * s, 0.065f, 0.06f, 0.02f, yaw, 0, 0, SOCKET, false));
        }
    }

    // ---------------------------------------------------------------- drawing

    private static VertexBuffer vb;
    static final Vector3f LIGHT = new Vector3f(0.35f, 1f, 0.55f).normalize();

    static void render(RenderLevelStageEvent e, Vec3 origin, float yawDeg, float rise, float age) {
        Vec3 cam = e.getCamera().getPosition();
        float drop = (1 - rise) * HEIGHT;
        Matrix3f turn = new Matrix3f().rotateY((float) Math.toRadians(yawDeg));
        float pulse = 0.6f + 0.4f * Mth.sin(age * 0.15f);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float ox = (float) (origin.x - cam.x), oy = (float) (origin.y - cam.y) - drop, oz = (float) (origin.z - cam.z);
        Vector3f[] cs = new Vector3f[8];
        for (int i = 0; i < 8; i++) cs[i] = new Vector3f();
        Vector3f nrm = new Vector3f();
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        // face normals in box space: -X, +X, -Y, +Y, -Z, +Z (corner bit 1 = x, 2 = y, 4 = z)
        float[][] fn = {{0, 0, -1}, {0, 0, 1}, {0, -1, 0}, {0, 1, 0}, {-1, 0, 0}, {1, 0, 0}};
        for (Box bx : MODEL) {
            Matrix3f r = new Matrix3f(turn).rotateY((float) Math.toRadians(bx.yaw())).rotateX((float) Math.toRadians(bx.pitch()))
                    .rotateZ((float) Math.toRadians(bx.roll()));
            Vector3f c = turn.transform(new Vector3f(bx.x(), bx.y(), bx.z()));
            for (int i = 0; i < 8; i++) {
                cs[i].set((i & 1) == 0 ? -bx.hx() : bx.hx(), (i & 2) == 0 ? -bx.hy() : bx.hy(), (i & 4) == 0 ? -bx.hz() : bx.hz());
                r.transform(cs[i]).add(c).add(ox, oy, oz);
            }
            float cr = ((bx.rgb() >> 16) & 255) / 255f, cg = ((bx.rgb() >> 8) & 255) / 255f, cb = (bx.rgb() & 255) / 255f;
            for (int f = 0; f < 6; f++) {
                // faces as corner indices: z-, z+, y-, y+, x-, x+
                r.transform(nrm.set(fn[f][0], fn[f][1], fn[f][2]));
                float shade = bx.glow() ? pulse : 0.42f + 0.5f * Math.max(0, nrm.dot(LIGHT)) + 0.08f * Math.max(0, nrm.y);
                float k = bx.glow() ? 1 : shade;
                int[] q = faces[f];
                for (int v : q) b.addVertex(cs[v].x, cs[v].y, cs[v].z).setColor(Math.min(1, cr * k), Math.min(1, cg * k), Math.min(1, cb * k), 1f);
            }
        }
        MeshData md = b.build();
        if (md != null) {
            if (vb == null) vb = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
            vb.bind();
            vb.upload(md);
            vb.drawWithShader(new Matrix4f(e.getModelViewMatrix()), e.getProjectionMatrix(), GameRenderer.getPositionColorShader());
            VertexBuffer.unbind();
        }
        RenderSystem.enableCull();
    }
}
