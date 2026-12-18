package com.tylermessick.jjkcraft.client.spell;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tylermessick.jjkcraft.client.fx.FxRenderTypes;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What a {@link SpellDraw} draws with. One coordinate space: world-aligned block offsets from the shape's rendered
 * position ({@link #ORIGIN}). {@link #fwd()}, {@link #right()}, {@link #up()} are the shape's aim frame from
 * {@code Fx.aim} (yaw = atan2(dx, dz); a +Z model turns by +yaw), so "3 blocks along the aim" is {@code fwd().scale(3)}.
 *
 * <p>Layers: {@link Layer#GLOW} translucent colour, {@link Layer#INK} translucent dark (draw over glow for ink and
 * cores), {@link Layer#HOT} additive. Readability rules (Build spec section 8) are enforced here: HOT colours are capped
 * below white so bloom never washes out, and no helper draws screen-filling mists; keep clouds small and translucent,
 * never use vanilla LARGE_SMOKE, and keep domes or shells out of the caster's view.
 */
public final class FxCanvas {
    public enum Layer { GLOW, INK, HOT }

    public static final Vec3 ORIGIN = Vec3.ZERO;
    /** HOT colours are scaled so their brightest channel stays at or under this, and alpha under {@link #HOT_MAX_A}. */
    public static final float HOT_MAX = 0.82f, HOT_MAX_A = 0.8f;

    public final SpellFx fx;
    public final Pal pal;
    public final float partial;
    /** Ticks since the shape spawned, with partial tick. */
    public final float age;
    public final Camera camera;
    /** The camera position relative to the shape. */
    public final Vec3 cam;
    /** The shape's rendered world position (for ground sampling). */
    public final Vec3 world;
    public final int light;
    private final Matrix4f m;
    private final MultiBufferSource buffers;
    private final Vec3 fwd, right, up;
    private final Vector3f camLeft, camUp;

    FxCanvas(SpellFx fx, PoseStack pose, MultiBufferSource buffers, float partial, Camera camera, Vec3 world, int light) {
        this.fx = fx;
        this.pal = Pal.of(fx.technique());
        this.partial = partial;
        this.age = fx.tickCount + partial;
        this.camera = camera;
        this.world = world;
        this.cam = camera.getPosition().subtract(world);
        this.light = light;
        this.m = pose.last().pose();
        this.buffers = buffers;
        // the aim frame is the columns of Ry(+yaw) * Rx(pitch): a model built facing +Z, turned exactly as a renderer
        // using Axis.YP.rotationDegrees(yaw) then Axis.XP.rotationDegrees(pitch) would turn it
        double y = Math.toRadians(fx.aimYaw()), pt = Math.toRadians(fx.aimPitch());
        this.right = new Vec3(Math.cos(y), 0, -Math.sin(y));
        this.up = new Vec3(Math.sin(y) * Math.sin(pt), Math.cos(pt), Math.cos(y) * Math.sin(pt));
        this.fwd = new Vec3(Math.sin(y) * Math.cos(pt), -Math.sin(pt), Math.cos(y) * Math.cos(pt));
        this.camLeft = new Vector3f(camera.getLeftVector());
        this.camUp = new Vector3f(camera.getUpVector());
    }

    // ---------------------------------------------------------------- frame and timing

    public Vec3 fwd() { return fwd; }
    /** Where the model's +X points after the aim turn (for yaw 0 that is world +X). */
    public Vec3 right() { return right; }
    public Vec3 up() { return up; }
    public float size() { return fx.size(); }
    public float len() { return fx.len(); }
    public int style() { return fx.style(); }

    /** Offset in the aim frame, i.e. a point of a +Z-facing model turned by the aim: x = model +X, y up, z forward. */
    public Vec3 local(double x, double y, double z) {
        return right.scale(x).add(up.scale(y)).add(fwd.scale(z));
    }

    /** 0..1 progress through the shape's life (0 if it has none). */
    public float progress() {
        int life = fx.life();
        return life <= 0 ? 0f : Mth.clamp(age / life, 0f, 1f);
    }

    /** Fade-in over 3 ticks and fade-out over the last 5 ticks of life. */
    public float fade() {
        float in = Mth.clamp(age / 3f, 0f, 1f);
        int life = fx.life();
        float out = life <= 0 ? 1f : Mth.clamp((life - age) / 5f, 0f, 1f);
        return in * out;
    }

    /** Ground height offset under a point (world-aligned offset from the shape), cached per shape. */
    public float groundDy(Vec3 off) {
        return Terrain.dy(fx.getId(), world.x + off.x, world.z + off.z, world.y + off.y);
    }

    /** Snaps an offset down (or up) onto the ground, plus {@code lift} blocks. */
    public Vec3 onGround(Vec3 off, float lift) {
        return new Vec3(off.x, off.y + groundDy(off) + lift, off.z);
    }

    // ---------------------------------------------------------------- colours

    public static int argb(float a, int rgb) {
        return ((int) (Mth.clamp(a, 0f, 1f) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    // ---------------------------------------------------------------- primitives

    private VertexConsumer vc(Layer l) {
        RenderType t = switch (l) {
            case GLOW -> FxRenderTypes.GLOW;
            case INK -> FxRenderTypes.INK;
            case HOT -> FxRenderTypes.HOT;
        };
        return buffers.getBuffer(t);
    }

    private void v(VertexConsumer vc, Vec3 p, float r, float g, float b, float a) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);
    }

    /** One quad (both sides draw; FX types do not cull). */
    public void quad(Layer l, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int argb) {
        float al = ((argb >>> 24) & 255) / 255f;
        float r = Pal.r(argb), g = Pal.g(argb), bl = Pal.b(argb);
        if (l == Layer.HOT) {
            float mx = Math.max(r, Math.max(g, bl));
            if (mx > HOT_MAX) { float k = HOT_MAX / mx; r *= k; g *= k; bl *= k; }
            al = Math.min(al, HOT_MAX_A);
        }
        if (al <= 0.003f) return;
        VertexConsumer vc = vc(l);
        v(vc, a, r, g, bl, al);
        v(vc, b, r, g, bl, al);
        v(vc, c, r, g, bl, al);
        v(vc, d, r, g, bl, al);
    }

    /** A camera-facing square of half-size {@code half} at {@code at}, rotated {@code rollDeg} in the view plane. */
    public void billboard(Layer l, Vec3 at, float half, float rollDeg, int argb) {
        float cr = Mth.cos(rollDeg * Mth.DEG_TO_RAD), sr = Mth.sin(rollDeg * Mth.DEG_TO_RAD);
        Vec3 L = new Vec3(camLeft.x(), camLeft.y(), camLeft.z()), U = new Vec3(camUp.x(), camUp.y(), camUp.z());
        Vec3 a = L.scale(cr).add(U.scale(sr)).scale(half);
        Vec3 b = U.scale(cr).subtract(L.scale(sr)).scale(half);
        quad(l, at.subtract(a).subtract(b), at.add(a).subtract(b), at.add(a).add(b), at.subtract(a).add(b), argb);
    }

    /** A camera-facing strip from {@code a} to {@code b}, {@code width} wide. */
    public void ribbon(Layer l, Vec3 a, Vec3 b, float width, int argb) {
        ribbon(l, a, b, width, width, argb, argb);
    }

    /** A tapering camera-facing strip: width and colour blend from the {@code a} end to the {@code b} end. */
    public void ribbon(Layer l, Vec3 a, Vec3 b, float wa, float wb, int argbA, int argbB) {
        Vec3 dir = b.subtract(a);
        Vec3 mid = a.add(b).scale(0.5);
        Vec3 side = dir.cross(cam.subtract(mid));
        if (side.lengthSqr() < 1e-8) return;
        side = side.normalize();
        Vec3 sa = side.scale(wa / 2), sb = side.scale(wb / 2);
        if (argbA == argbB) {
            quad(l, a.subtract(sa), a.add(sa), b.add(sb), b.subtract(sb), argbA);
            return;
        }
        float ra = Pal.r(argbA), ga = Pal.g(argbA), ba = Pal.b(argbA), aa = ((argbA >>> 24) & 255) / 255f;
        float rb = Pal.r(argbB), gb = Pal.g(argbB), bb = Pal.b(argbB), ab = ((argbB >>> 24) & 255) / 255f;
        if (l == Layer.HOT) { aa = Math.min(aa, HOT_MAX_A); ab = Math.min(ab, HOT_MAX_A); }
        VertexConsumer vc = vc(l);
        v(vc, a.subtract(sa), ra, ga, ba, aa);
        v(vc, a.add(sa), ra, ga, ba, aa);
        v(vc, b.add(sb), rb, gb, bb, ab);
        v(vc, b.subtract(sb), rb, gb, bb, ab);
    }

    /** A flat ring in the XZ plane around {@code center}; with {@code ground} each point hugs the terrain. */
    public void ring(Layer l, Vec3 center, float radius, float width, int segments, int argb, boolean ground) {
        Vec3 prevIn = null, prevOut = null;
        for (int i = 0; i <= segments; i++) {
            double t = i * Math.PI * 2 / segments;
            double cx = Math.cos(t), cz = Math.sin(t);
            Vec3 in = center.add(cx * (radius - width / 2), 0, cz * (radius - width / 2));
            Vec3 out = center.add(cx * (radius + width / 2), 0, cz * (radius + width / 2));
            if (ground) {
                in = onGround(in, 0.03f);
                out = onGround(out, 0.03f);
            }
            if (prevIn != null) quad(l, prevIn, prevOut, out, in, argb);
            prevIn = in;
            prevOut = out;
        }
    }

    /** A glowing ball: a hot core and soft palette shells, all camera-facing. */
    public void orb(Vec3 at, float radius, int core, int glow, float alpha) {
        billboard(Layer.GLOW, at, radius * 1.9f, age * 2f, argb(alpha * 0.18f, glow));
        billboard(Layer.GLOW, at, radius * 1.35f, -age * 3f, argb(alpha * 0.35f, glow));
        billboard(Layer.GLOW, at, radius, age * 5f, argb(alpha * 0.75f, glow));
        billboard(Layer.HOT, at, radius * 0.6f, 45f, argb(alpha * 0.7f, core));
    }

    /** A straight beam from {@code a} to {@code b}: hot core and two glow sheaths. */
    public void beam(Vec3 a, Vec3 b, float radius, int core, int glow, float alpha) {
        ribbon(Layer.GLOW, a, b, radius * 2.6f, argb(alpha * 0.22f, glow));
        ribbon(Layer.GLOW, a, b, radius * 1.6f, argb(alpha * 0.5f, glow));
        ribbon(Layer.HOT, a, b, radius * 0.7f, argb(alpha * 0.75f, core));
    }

    /** An axis-aligned box from {@code min} to {@code max} (six faces). */
    public void cube(Layer l, Vec3 min, Vec3 max, int argb) {
        double x0 = min.x, y0 = min.y, z0 = min.z, x1 = max.x, y1 = max.y, z1 = max.z;
        quad(l, new Vec3(x0, y0, z0), new Vec3(x1, y0, z0), new Vec3(x1, y1, z0), new Vec3(x0, y1, z0), argb);
        quad(l, new Vec3(x0, y0, z1), new Vec3(x0, y1, z1), new Vec3(x1, y1, z1), new Vec3(x1, y0, z1), argb);
        quad(l, new Vec3(x0, y0, z0), new Vec3(x0, y1, z0), new Vec3(x0, y1, z1), new Vec3(x0, y0, z1), argb);
        quad(l, new Vec3(x1, y0, z0), new Vec3(x1, y0, z1), new Vec3(x1, y1, z1), new Vec3(x1, y1, z0), argb);
        quad(l, new Vec3(x0, y1, z0), new Vec3(x1, y1, z0), new Vec3(x1, y1, z1), new Vec3(x0, y1, z1), argb);
        quad(l, new Vec3(x0, y0, z0), new Vec3(x0, y0, z1), new Vec3(x1, y0, z1), new Vec3(x1, y0, z0), argb);
    }
}
