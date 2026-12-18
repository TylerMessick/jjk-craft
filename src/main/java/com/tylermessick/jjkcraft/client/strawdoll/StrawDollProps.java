package com.tylermessick.jjkcraft.client.strawdoll;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.strawdoll.StrawDollKinds;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Params;
import com.tylermessick.jjkcraft.move.strawdoll.SdFx;
import com.tylermessick.jjkcraft.move.strawdoll.StrawDollMoves;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.utils.math.MathUtils;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.events.engine.RenderEngine;
import yesman.epicfight.client.renderer.patched.item.RenderItemBase;
import yesman.epicfight.client.renderer.patched.layer.PatchedLayer;
import yesman.epicfight.model.armature.HumanoidArmature;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Straw Doll hand props, drawn as an Epic Fight layer on the player so they ride the animated arms: the hammer in
 * the right hand (rendered exactly like a held tool, through Epic Fight's own item correction), its cursed-energy
 * glow and a smear swept between hammer head and fist along the real swing; three nails in the left fist that are
 * tossed up to the strike point (Nail Volley); the straw doll in the left hand with the nail driven through its back
 * (Resonance); a finger-snap glint (Hairpin). Which props and from when comes from the caster's {@link SdFx#PROP}
 * shape, so every client sees the same thing at the same tick.
 */
public final class StrawDollProps extends PatchedLayer<LivingEntity, LivingEntityPatch<LivingEntity>, EntityModel<LivingEntity>,
        RenderLayer<LivingEntity, EntityModel<LivingEntity>>> {

    /** Hammer model: element centre of the head before the -45 degree turn about (8, 8, 8) (gen_straw_doll.py). */
    private static final float HEAD_X = 8.2f, HEAD_Y = 12.5f, HEAD_Z = 8f;
    private static final Set<String> FAILED = new HashSet<>();

    private record Sample(double t, Vec3 head, Vec3 grip) {}

    private static final Map<Integer, ArrayDeque<Sample>> SWING = new HashMap<>();
    /** Last drawn hand positions of the local player, in its body frame {right, up, forward} (smoke-scene diagnostics). */
    public static volatile Vec3 debugHandL = Vec3.ZERO, debugHandR = Vec3.ZERO;
    /** Frames the first-person props were drawn (smoke-scene diagnostics). */
    public static volatile int fpFrames;

    @Override
    protected void renderLayer(LivingEntityPatch<LivingEntity> patch, LivingEntity entity, RenderLayer<LivingEntity, EntityModel<LivingEntity>> layer,
                               PoseStack pose, MultiBufferSource buffers, int light, OpenMatrix4f[] poses, float bob, float yaw, float pitch,
                               float partial) {
        try {
            draw(patch, entity, pose, buffers, light, poses, partial);
        } catch (Throwable t) {
            reportFailure(t);
        }
    }

    static void reportFailure(Throwable t) {
        if (FAILED.add(t.getClass().getName())) JjkCraft.LOG.error("straw doll props failed to draw", t);
    }

    /**
     * True while a Straw Doll cast shows its props on {@code e}: the held items are not drawn then (the hammer takes
     * the right hand, the doll or nails the left). Used by PatchedItemInHandLayerMixin.
     */
    public static boolean hidesHeldItems(LivingEntity e) {
        try {
            return e != null && e.level() != null && findProp(e) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    static SpellFx findProp(LivingEntity e) {
        List<SpellFx> l = e.level().getEntitiesOfClass(SpellFx.class, e.getBoundingBox().inflate(1.0),
                f -> f.followId() == e.getId() && SdFx.PROP.equals(f.kind()));
        SpellFx best = null;
        for (SpellFx f : l) if (best == null || f.tickCount < best.tickCount) best = f;
        return best;
    }

    private static Vec3 jointPos(PoseStack pose, OpenMatrix4f[] poses, Joint j) {
        pose.pushPose();
        MathUtils.mulStack(pose, poses[j.getId()]);
        Vector3f v = pose.last().pose().transformPosition(new Vector3f());
        pose.popPose();
        return new Vec3(v.x(), v.y(), v.z());
    }

    private void draw(LivingEntityPatch<LivingEntity> patch, LivingEntity e, PoseStack pose, MultiBufferSource buffers, int light,
                      OpenMatrix4f[] poses, float partial) {
        SpellFx prop = findProp(e);
        if (prop == null || !(patch.getArmature() instanceof HumanoidArmature arm)) return;
        Minecraft mc = Minecraft.getInstance();
        int style = prop.style(), move = SdFx.move(style);
        float age = prop.tickCount + partial;
        Pal pal = Pal.of(StrawDollMoves.TECHNIQUE);
        int glow = StrawDollKinds.glowOf(pal);
        Painter p = new Painter(new Matrix4f(), buffers, Vec3.ZERO, light);
        Vec3 handR = jointPos(pose, poses, arm.handR), handL = jointPos(pose, poses, arm.handL);
        float yawDeg = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
        Vec3 fwd = new Vec3(-Mth.sin(yawDeg * Mth.DEG_TO_RAD), 0, Mth.cos(yawDeg * Mth.DEG_TO_RAD));
        if (e == mc.player) {
            Vec3 feet = e.getPosition(partial).subtract(mc.gameRenderer.getMainCamera().getPosition());
            Vec3 right = fwd.cross(new Vec3(0, 1, 0));
            Vec3 l = handL.subtract(feet), r = handR.subtract(feet);
            debugHandL = new Vec3(l.dot(right), l.y, l.dot(fwd));
            debugHandR = new Vec3(r.dot(right), r.y, r.dot(fwd));
        }

        if ((style & SdFx.PROP_HAMMER) != 0) hammer(patch, e, pose, buffers, light, poses, partial, p, pal, glow, move, age, handR);
        if ((style & SdFx.PROP_NAILS) != 0) {
            Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
            nails(p, pal, glow, age, handL, fwd, e.getViewVector(partial), e.getEyePosition(partial).subtract(cam), nailParams(e));
        }
        if ((style & SdFx.PROP_DOLL) != 0) doll(p, pal, glow, age, handL, yawDeg, 0.52f, 1f);
        if ((style & SdFx.PROP_SNAP) != 0) snap(p, pal, glow, age, handR, fwd, 1.0);
    }

    // ---------------------------------------------------------------- hammer

    private void hammer(LivingEntityPatch<LivingEntity> patch, LivingEntity e, PoseStack pose, MultiBufferSource buffers, int light,
                        OpenMatrix4f[] poses, float partial, Painter p, Pal pal, int glow, int move, float age, Vec3 handR) {
        ItemStack stack = new ItemStack(StrawDollMoves.HAMMER.get());
        RenderItemBase rib = RenderEngine.getInstance().getItemRenderer(stack);
        OpenMatrix4f corr = rib.getCorrectionMatrix(patch, InteractionHand.MAIN_HAND, poses);
        pose.pushPose();
        MathUtils.mulStack(pose, corr);
        Matrix4f grip = new Matrix4f(pose.last().pose());
        Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer()
                .renderItem(e, stack, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, pose, buffers, light);
        pose.popPose();

        // the head in the same frame the item model was drawn in: handheld third-person transform, then -0.5
        Matrix4f m = new Matrix4f(grip)
                .translate(0, 4f / 16f, 0.5f / 16f)
                .rotate(new Quaternionf().rotationXYZ(0, -90 * Mth.DEG_TO_RAD, 55 * Mth.DEG_TO_RAD))
                .scale(0.85f)
                .translate(-0.5f, -0.5f, -0.5f);
        double c = Math.cos(Math.toRadians(-45)), s = Math.sin(Math.toRadians(-45));
        double hx = HEAD_X - 8, hy = HEAD_Y - 8;
        Vector3f headV = m.transformPosition(new Vector3f((float) (8 + hx * c - hy * s) / 16f, (float) (8 + hx * s + hy * c) / 16f, HEAD_Z / 16f));
        Vec3 head = new Vec3(headV.x(), headV.y(), headV.z());

        // cursed energy gathers in the head through the wind-up and flares on the blow
        int contact = switch (move) {
            case SdFx.MOVE_VOLLEY -> 3;
            case SdFx.MOVE_RESONANCE, SdFx.MOVE_SLAM -> 7;
            default -> 0;
        };
        float charge = move == SdFx.MOVE_VOLLEY ? Mth.clamp(age / 3f, 0f, 1f) : Mth.clamp((age - 1f) / 6f, 0f, 1f);
        float after = Mth.clamp((age - contact) / 6f, 0f, 1f);
        float k = age < contact ? charge * (move == SdFx.MOVE_SLAM ? 0.75f : 0.45f) : (1f - after);
        if (k > 0.02f) {
            p.glow(head, 0.22 + 0.25 * k, FxCanvas.argb(0.32f * k, glow));
            p.star(FxCanvas.Layer.HOT, head, 0.12 + 0.3 * k * (age >= contact && age < contact + 2 ? 1.6 : 1), 0.025, age * 7,
                    FxCanvas.argb(0.75f * k, pal.light()));
        }

        // the smear: the surface the hammer sweeps between fist and head over the last ticks of the swing
        double now = e.level().getGameTime() + partial;
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        ArrayDeque<Sample> q = SWING.computeIfAbsent(e.getId(), x -> new ArrayDeque<>());
        if (q.isEmpty() || now - q.peekLast().t() > 1e-3) q.addLast(new Sample(now, head.add(cam), handR.add(cam)));
        while (!q.isEmpty() && now - q.peekFirst().t() > 3.0) q.pollFirst();
        float[] win = switch (move) {
            case SdFx.MOVE_VOLLEY -> new float[]{1.6f, 5f};
            case SdFx.MOVE_SLAM -> new float[]{4.5f, 10f};
            case SdFx.MOVE_RESONANCE -> new float[]{4.5f, 10f};
            default -> null;
        };
        if (win == null || age < win[0] || age > win[1]) return;
        float span = 2.4f;
        Sample prev = null;
        for (Iterator<Sample> it = q.iterator(); it.hasNext(); ) {
            Sample sm = it.next();
            if (prev != null) {
                float a0 = 1f - (float) ((now - prev.t()) / span), a1 = 1f - (float) ((now - sm.t()) / span);
                if (a1 > 0 && prev.head().distanceToSqr(sm.head()) > 1e-5) {
                    a0 = Math.max(0, a0);
                    Vec3 h0 = prev.head().subtract(cam), h1 = sm.head().subtract(cam);
                    Vec3 g0 = h0.lerp(prev.grip().subtract(cam), 0.75), g1 = h1.lerp(sm.grip().subtract(cam), 0.75);
                    p.quad(FxCanvas.Layer.GLOW, g0, h0, h1, g1, FxCanvas.argb(0f, glow), FxCanvas.argb(0.42f * a0, glow),
                            FxCanvas.argb(0.42f * a1, glow), FxCanvas.argb(0f, glow));
                    p.ribbon(FxCanvas.Layer.HOT, h0, h1, 0.1 * a0, 0.1 * a1, FxCanvas.argb(0.7f * a0, pal.light()), FxCanvas.argb(0.7f * a1, pal.light()));
                }
            }
            prev = sm;
        }
    }

    // ---------------------------------------------------------------- nail volley: three nails in the fist, then the toss

    /** Nail Volley's tuning: {strike_forward, strike_right, strike_down, nail_size}. */
    static float[] nailParams(LivingEntity e) {
        Params pr = Moves.get(e.level().registryAccess(), "nail_volley").map(Params::new).orElse(null);
        return pr == null ? new float[]{0.85f, 0.22f, 0.2f, 1f}
                : new float[]{pr.f("strike_forward", 0.85f), pr.f("strike_right", 0.22f), pr.f("strike_down", 0.2f), pr.f("nail_size", 1f)};
    }

    /**
     * Three nails in the left fist, tossed up to the strike point in front of the face on tick 2..3 where the hammer
     * meets them. {@code fwd} is the body's forward, {@code look} the view direction, {@code eye} the eye position, all
     * in the painter's coordinates (camera-relative world, or view space in first person).
     */
    static void nails(Painter p, Pal pal, int glow, float age, Vec3 handL, Vec3 fwd, Vec3 look, Vec3 eye, float[] np) {
        if (age >= 3f) return;
        Vec3 up = new Vec3(0, 1, 0), right = fwd.cross(up).normalize();
        float size = np[3];
        double len = SdFx.NAIL_LEN * size * 0.8;
        Vec3 r = look.cross(up);
        r = r.lengthSqr() < 1e-6 ? right : r.normalize();
        Vec3 u = r.cross(look).normalize();
        Vec3 strike = eye.add(look.scale(np[0])).add(r.scale(np[1])).add(u.scale(-np[2]));
        float toss = Mth.clamp((age - 2f), 0f, 1f);
        for (int i = -1; i <= 1; i++) {
            Vec3 held = Painter.tilt(Painter.tilt(up, fwd, 35), right, i * 14);
            Vec3 tipHeld = handL.add(held.scale(len * 0.75)).add(right.scale(i * 0.03));
            Vec3 tipStrike = strike.add(r.scale(i * 0.2));
            Vec3 tip, dir;
            if (toss <= 0) {
                tip = tipHeld;
                dir = held;
            } else {
                tip = tipHeld.lerp(tipStrike, StrawDollKinds.ease(toss)).add(0, 0.35 * Math.sin(Math.PI * toss), 0);
                dir = held.lerp(look, toss).normalize();
            }
            p.nail(tip, dir, len, size * 0.85, pal.accent(), StrawDollKinds.STEEL_DARK, 1f);
            if (age > 1f) p.ribbon(FxCanvas.Layer.GLOW, tip, tip.subtract(dir.scale(len)), 0.08, 0.1, FxCanvas.argb(0.3f * Mth.clamp(age - 1f, 0, 1), glow),
                    FxCanvas.argb(0.2f, glow));
        }
    }

    // ---------------------------------------------------------------- resonance: the doll and the nail

    /**
     * The straw doll in the left hand, facing away from the caster (yaw {@code yawDeg}), {@code scale} blocks per doll:
     * bundled straw with crimson cord bound round the ankles, waist, wrists and neck, a cord-tied topknot and straw
     * splaying from every cut end. Drawn opaque with depth so the bindings sit on the straw from every side.
     */
    static void doll(Painter p, Pal pal, int glow, float age, Vec3 handL, float yawDeg, float scale, float fxScale) {
        float pop = StrawDollKinds.ease(Mth.clamp(age / 2.5f, 0f, 1f));
        float ds = scale * pop;
        if (ds < 0.02f) return;
        PoseStack ps = new PoseStack();
        ps.translate(handL.x, handL.y, handL.z);
        ps.mulPose(Axis.YP.rotationDegrees(-yawDeg));
        ps.translate(0, 0.02, 0.07);
        ps.scale(ds, ds, ds);
        ps.translate(-0.5, -6.5 / 16.0, -0.5);
        Matrix4f frame = new Matrix4f(ps.last().pose());
        int straw = 0xD9A75E, strawDark = 0xB88844, strawHead = 0xE2B86C, cord = 0xB3202E, cordDark = 0x7E1420;
        p.solid(true);
        // straw: legs, body, neck, the arm bundle through the shoulders, head, topknot
        p.box(frame, 6.0, 0.0, 7.1, 7.8, 6.4, 8.9, straw, 2);
        p.box(frame, 8.2, 0.0, 7.1, 10.0, 6.4, 8.9, straw, 2);
        p.box(frame, 5.6, 6.0, 6.7, 10.4, 11.2, 9.3, straw, 4);
        p.box(frame, 6.8, 11.0, 7.2, 9.2, 12.0, 8.8, strawDark, 2);
        p.box(frame, 1.6, 9.0, 7.2, 14.4, 10.6, 8.8, straw, 2);
        p.box(frame, 5.7, 11.8, 6.7, 10.3, 15.4, 9.3, strawHead, 4);
        p.box(frame, 7.0, 15.4, 7.5, 9.0, 16.6, 8.5, strawDark, 2);
        // the bindings: a full wrap of cord standing well proud of the straw, darker on the lower turn
        p.box(frame, 5.6, 1.1, 6.7, 8.2, 2.1, 9.3, cord, 0);
        p.box(frame, 7.8, 1.1, 6.7, 10.4, 2.1, 9.3, cord, 0);
        p.box(frame, 5.2, 6.5, 6.3, 10.8, 7.7, 9.7, cord, 0);
        p.box(frame, 5.3, 7.7, 6.4, 10.7, 8.1, 9.6, cordDark, 0);
        p.box(frame, 2.4, 8.6, 6.8, 3.7, 11.0, 9.2, cord, 0);
        p.box(frame, 12.3, 8.6, 6.8, 13.6, 11.0, 9.2, cord, 0);
        p.box(frame, 6.4, 11.1, 6.8, 9.6, 12.0, 9.2, cord, 0);
        p.box(frame, 6.7, 15.5, 7.2, 9.3, 16.1, 8.8, cord, 0);
        // straw splaying out of the cut ends: hands, feet and the top of the knot
        splay(p, frame, new Vec3(1.6, 9.8, 8.0), new Vec3(-1, 0, 0), straw);
        splay(p, frame, new Vec3(14.4, 9.8, 8.0), new Vec3(1, 0, 0), straw);
        splay(p, frame, new Vec3(6.9, 0.0, 8.0), new Vec3(0, -1, 0), straw);
        splay(p, frame, new Vec3(9.1, 0.0, 8.0), new Vec3(0, -1, 0), straw);
        splay(p, frame, new Vec3(8.0, 16.6, 8.0), new Vec3(0, 1, 0), strawHead);
        p.solid(false);

        // the nail: point on the doll's back at the heart, driven through on the hammer's contact frame (5 -> 7)
        Vec3 back = at(frame, 8.0, 9.4, 6.6), front = at(frame, 8.0, 9.4, 9.4);
        Vec3 d = front.subtract(back).normalize();
        double len = SdFx.NAIL_LEN * 0.62 * (scale / 0.52f);
        float drive = StrawDollKinds.ease(Mth.clamp((age - 5f) / 2f, 0f, 1f));
        Vec3 tip = back.add(d.scale(-0.02 + drive * len * 0.72));
        p.nail(tip, d, len, 0.62 * (scale / 0.52f), pal.accent(), StrawDollKinds.STEEL_DARK, Math.min(1f, age / 2f));
        Vec3 head = tip.subtract(d.scale(len));

        // the strike: thorns burst back out of the nail head, the doll flares and keeps a pulse of cursed energy
        float t = age - 7f;
        double ks = scale / 0.52 * fxScale;
        if (t >= 0) {
            float ee = StrawDollKinds.ease(t / 2f), f = 1f - Mth.clamp((t - 2f) / 8f, 0f, 1f);
            Vec3[] b = Painter.basis(d);
            for (int i = 0; i < 6; i++) {
                double ang = Math.toRadians(i * 60 + 30);
                Vec3 radial = b[0].scale(Math.cos(ang)).add(b[1].scale(Math.sin(ang)));
                p.thorn(head, Painter.tilt(d.scale(-1), radial, 55), (i % 2 == 0 ? 0.55 : 0.35) * ee * ks, 0.035 * ks, 45, glow, pal.light(), pal.dark(), f);
            }
            p.thorn(head, d.scale(-1), 0.7 * ee * ks, 0.045 * ks, 45, glow, pal.light(), pal.dark(), f);
            if (t < 3) p.star(FxCanvas.Layer.HOT, head, (0.55 * (1 - t / 3f) + 0.1) * ks, 0.04 * ks, 45, FxCanvas.argb(0.85f, pal.light()));
            float pulse = 0.55f + 0.45f * Mth.sin(age * 0.9f);
            Vec3 heart = back.lerp(front, 0.5);
            p.glow(heart, (0.22 + 0.12 * pulse) * ks, FxCanvas.argb((0.18f + 0.22f * f) * pulse, glow));
            p.ribbon(FxCanvas.Layer.HOT, at(frame, 8, 1, 8), at(frame, 8, 16, 8), 0.035, 0.035, FxCanvas.argb(0.25f * pulse, pal.light()),
                    FxCanvas.argb(0.25f * pulse, pal.light()));
        } else if (age > 3f) {
            // the hammer is up: the doll waits, a faint glow on the nail
            p.glow(head, 0.12 * ks, FxCanvas.argb(0.25f * Mth.clamp((age - 3f) / 2f, 0, 1), glow));
        }
    }

    /** Five short straws fanning out of a bundle's cut end at {@code c} (model pixels) along {@code out}. */
    private static void splay(Painter p, Matrix4f frame, Vec3 c, Vec3 out, int col) {
        Vec3 side = Math.abs(out.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0), depth = new Vec3(0, 0, 1);
        double[][] fan = {{-0.55, 0.2, 1.5}, {-0.25, -0.35, 1.9}, {0.0, 0.3, 2.2}, {0.3, -0.25, 1.8}, {0.6, 0.15, 1.4}};
        for (double[] f : fan) {
            Vec3 base = c.add(side.scale(f[0] * 1.4)).add(depth.scale(f[1] * 1.2));
            Vec3 dir = out.add(side.scale(f[0] * 0.9)).add(depth.scale(f[1] * 0.7)).normalize();
            Vec3 tip = base.add(dir.scale(f[2]));
            Vec3 a = at(frame, base.x, base.y, base.z), b = at(frame, tip.x, tip.y, tip.z);
            double hw = a.distanceTo(at(frame, base.x + 0.32, base.y, base.z));
            p.prism(FxCanvas.Layer.GLOW, a, b, hw, col, 1f);
        }
    }

    private static Vec3 at(Matrix4f frame, double x, double y, double z) {
        Vector3f v = frame.transformPosition(new Vector3f((float) x / 16f, (float) y / 16f, (float) z / 16f));
        return new Vec3(v.x(), v.y(), v.z());
    }

    // ---------------------------------------------------------------- hairpin: the snap

    static void snap(Painter p, Pal pal, int glow, float age, Vec3 handR, Vec3 fwd, double k) {
        float t = age - 4f;
        if (t < -2f || t > 6f) return;
        if (t < 0) { // fingers gather cursed energy
            p.glow(handR, (0.1 + 0.05 * (t + 2)) * k, FxCanvas.argb(0.3f, glow));
            return;
        }
        float g = 1f - t / 6f;
        p.star(FxCanvas.Layer.HOT, handR, (0.45 * g + 0.08) * k, 0.03 * k, 15 + t * 12, FxCanvas.argb(0.85f * g, pal.light()));
        Vec3 up = new Vec3(0, 1, 0), right = fwd.cross(up).normalize();
        for (Vec3 v : new Vec3[]{up, Painter.tilt(up, right, 50), Painter.tilt(up, right, -50)}) {
            p.thorn(handR, v, 0.32 * k * StrawDollKinds.ease(t / 1.5f), 0.025 * k, 45, glow, pal.light(), pal.dark(), g);
        }
    }

    /** Drops swing samples of entities no longer around. */
    public static void prune(net.minecraft.world.level.Level level) {
        SWING.keySet().removeIf(id -> level == null || level.getEntity(id) == null);
    }
}
