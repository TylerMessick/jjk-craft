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

    @Override
    protected void renderLayer(LivingEntityPatch<LivingEntity> patch, LivingEntity entity, RenderLayer<LivingEntity, EntityModel<LivingEntity>> layer,
                               PoseStack pose, MultiBufferSource buffers, int light, OpenMatrix4f[] poses, float bob, float yaw, float pitch,
                               float partial) {
        try {
            draw(patch, entity, pose, buffers, light, poses, partial);
        } catch (Throwable t) {
            if (FAILED.add(t.getClass().getName())) JjkCraft.LOG.error("straw doll props failed to draw", t);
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
        if ((style & SdFx.PROP_NAILS) != 0) nails(e, p, pal, glow, age, handL, fwd, partial);
        if ((style & SdFx.PROP_DOLL) != 0) doll(e, buffers, light, p, pal, glow, age, handL, yawDeg);
        if ((style & SdFx.PROP_SNAP) != 0) snap(p, pal, glow, age, handR, fwd);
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

    private void nails(LivingEntity e, Painter p, Pal pal, int glow, float age, Vec3 handL, Vec3 fwd, float partial) {
        if (age >= 3f) return;
        Vec3 up = new Vec3(0, 1, 0), right = fwd.cross(up).normalize();
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Params pr = Moves.get(e.level().registryAccess(), "nail_volley").map(Params::new).orElse(null);
        float size = pr == null ? 1f : pr.f("nail_size", 1f);
        double len = SdFx.NAIL_LEN * size * 0.8;
        Vec3 look = e.getViewVector(partial);
        Vec3 r = look.cross(up);
        r = r.lengthSqr() < 1e-6 ? right : r.normalize();
        Vec3 u = r.cross(look).normalize();
        Vec3 strike = e.getEyePosition(partial).subtract(cam)
                .add(look.scale(pr == null ? 0.85 : pr.f("strike_forward", 0.85f)))
                .add(r.scale(pr == null ? 0.22 : pr.f("strike_right", 0.22f)))
                .add(u.scale(-(pr == null ? 0.2 : pr.f("strike_down", 0.2f))));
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

    private void doll(LivingEntity e, MultiBufferSource buffers, int light, Painter p, Pal pal, int glow, float age, Vec3 handL, float yawDeg) {
        float pop = StrawDollKinds.ease(Mth.clamp(age / 2.5f, 0f, 1f));
        float ds = 0.72f * pop;
        if (ds < 0.02f) return;
        PoseStack ps = new PoseStack();
        ps.translate(handL.x, handL.y, handL.z);
        ps.mulPose(Axis.YP.rotationDegrees(-yawDeg));
        ps.translate(0, 0.02, 0.07);
        ps.scale(ds, ds, ds);
        ps.translate(-0.5, -6.5 / 16.0, -0.5);
        Matrix4f frame = new Matrix4f(ps.last().pose());
        // the doll itself, box for box as models/item/straw_doll.json (gen_straw_doll.py), straw lines along each bundle
        int straw = 0xD3A15A, strawHead = 0xDDB066, cord = 0x8E1C26, knot = 0xB07A3A;
        p.box(frame, 6.0, 0.0, 7.1, 7.8, 6.2, 8.9, straw, 2);
        p.box(frame, 8.2, 0.0, 7.1, 10.0, 6.2, 8.9, straw, 2);
        p.box(frame, 5.9, 1.0, 7.0, 7.9, 1.8, 9.0, cord, 0);
        p.box(frame, 8.1, 1.0, 7.0, 10.1, 1.8, 9.0, cord, 0);
        p.box(frame, 5.6, 6.0, 6.7, 10.4, 11.2, 9.3, straw, 4);
        p.box(frame, 5.4, 6.2, 6.5, 10.6, 7.2, 9.5, cord, 0);
        p.box(frame, 1.6, 9.0, 7.2, 14.4, 10.6, 8.8, straw, 2);
        p.box(frame, 2.6, 8.8, 7.0, 3.6, 10.8, 9.0, cord, 0);
        p.box(frame, 12.4, 8.8, 7.0, 13.4, 10.8, 9.0, cord, 0);
        p.box(frame, 6.6, 11.0, 7.1, 9.4, 11.9, 8.9, cord, 0);
        p.box(frame, 5.7, 11.8, 6.7, 10.3, 15.4, 9.3, strawHead, 4);
        p.box(frame, 6.7, 15.4, 7.4, 9.3, 16.4, 8.6, knot, 0);

        // the nail: point on the doll's back at the heart, driven through on the hammer's contact frame (5 -> 7)
        Vec3 back = at(frame, 8.0, 9.4, 6.6), front = at(frame, 8.0, 9.4, 9.4);
        Vec3 d = front.subtract(back).normalize();
        double len = SdFx.NAIL_LEN * 0.62;
        float drive = StrawDollKinds.ease(Mth.clamp((age - 5f) / 2f, 0f, 1f));
        Vec3 tip = back.add(d.scale(-0.02 + drive * len * 0.72));
        p.nail(tip, d, len, 0.62, pal.accent(), StrawDollKinds.STEEL_DARK, Math.min(1f, age / 2f));
        Vec3 head = tip.subtract(d.scale(len));

        // the strike: thorns burst back out of the nail head, the doll flares and keeps a pulse of cursed energy
        float t = age - 7f;
        if (t >= 0) {
            float ee = StrawDollKinds.ease(t / 2f), f = 1f - Mth.clamp((t - 2f) / 8f, 0f, 1f);
            Vec3[] b = Painter.basis(d);
            for (int i = 0; i < 6; i++) {
                double ang = Math.toRadians(i * 60 + 30);
                Vec3 radial = b[0].scale(Math.cos(ang)).add(b[1].scale(Math.sin(ang)));
                p.thorn(head, Painter.tilt(d.scale(-1), radial, 55), (i % 2 == 0 ? 0.55 : 0.35) * ee, 0.035, 45, glow, pal.light(), pal.dark(), f);
            }
            p.thorn(head, d.scale(-1), 0.7 * ee, 0.045, 45, glow, pal.light(), pal.dark(), f);
            if (t < 3) p.star(FxCanvas.Layer.HOT, head, 0.55 * (1 - t / 3f) + 0.1, 0.04, 45, FxCanvas.argb(0.85f, pal.light()));
            float pulse = 0.55f + 0.45f * Mth.sin(age * 0.9f);
            Vec3 heart = back.lerp(front, 0.5);
            p.glow(heart, 0.22 + 0.12 * pulse, FxCanvas.argb((0.18f + 0.22f * f) * pulse, glow));
            p.ribbon(FxCanvas.Layer.HOT, at(frame, 8, 1, 8), at(frame, 8, 16, 8), 0.035, 0.035, FxCanvas.argb(0.25f * pulse, pal.light()),
                    FxCanvas.argb(0.25f * pulse, pal.light()));
        } else if (age > 3f) {
            // the hammer is up: the doll waits, a faint glow on the nail
            p.glow(head, 0.12, FxCanvas.argb(0.25f * Mth.clamp((age - 3f) / 2f, 0, 1), glow));
        }
    }

    private static Vec3 at(Matrix4f frame, double x, double y, double z) {
        Vector3f v = frame.transformPosition(new Vector3f((float) x / 16f, (float) y / 16f, (float) z / 16f));
        return new Vec3(v.x(), v.y(), v.z());
    }

    // ---------------------------------------------------------------- hairpin: the snap

    private void snap(Painter p, Pal pal, int glow, float age, Vec3 handR, Vec3 fwd) {
        float t = age - 4f;
        if (t < -2f || t > 6f) return;
        if (t < 0) { // fingers gather cursed energy
            p.glow(handR, 0.1 + 0.05 * (t + 2), FxCanvas.argb(0.3f, glow));
            return;
        }
        float g = 1f - t / 6f;
        p.star(FxCanvas.Layer.HOT, handR, 0.45 * g + 0.08, 0.03, 15 + t * 12, FxCanvas.argb(0.85f * g, pal.light()));
        Vec3 up = new Vec3(0, 1, 0), right = fwd.cross(up).normalize();
        for (Vec3 v : new Vec3[]{up, Painter.tilt(up, right, 50), Painter.tilt(up, right, -50)}) {
            p.thorn(handR, v, 0.32 * StrawDollKinds.ease(t / 1.5f), 0.025, 45, glow, pal.light(), pal.dark(), g);
        }
    }

    /** Drops swing samples of entities no longer around. */
    public static void prune(net.minecraft.world.level.Level level) {
        SWING.keySet().removeIf(id -> level == null || level.getEntity(id) == null);
    }
}
