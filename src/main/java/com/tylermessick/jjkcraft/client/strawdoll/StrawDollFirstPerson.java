package com.tylermessick.jjkcraft.client.strawdoll;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.strawdoll.StrawDollKinds;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.strawdoll.SdFx;
import com.tylermessick.jjkcraft.move.strawdoll.StrawDollMoves;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;

/**
 * The Straw Doll props in first person, drawn in the hand pass in view space (camera at the origin looking down -Z,
 * +X right, +Y up) in place of the arms and whatever is held: the hammer on a keyed path per move (wind-up, the blow
 * landing on the contact tick exactly where the move's effect starts, follow-through, out of view), its glow and
 * smear; the three nails tossed up to the strike point (Nail Volley); the doll held out to the left with the nail on its
 * back (Resonance, seen when the cinematic is off); the snap glint (Hairpin). Timing comes from the caster's prop shape
 * like the third-person layer, so both views agree.
 */
public final class StrawDollFirstPerson {
    private StrawDollFirstPerson() {}

    private static final Vec3 LEFT = new Vec3(-1, 0, 0), UP = new Vec3(0, 1, 0), FWD = new Vec3(0, 0, -1);
    /** View-space hand points: the doll's hand and the nails' fist on the left, the snapping fingers on the right. */
    private static final Vec3 DOLL_HAND = new Vec3(-0.22, -0.24, -0.8), NAIL_FIST = new Vec3(-0.34, -0.42, -0.7),
            SNAP = new Vec3(0.42, -0.36, -0.78);
    /** The doll is turned 150 degrees, its back (and the nail) toward the camera's right where the hammer comes from. */
    private static final float DOLL_SCALE = 0.5f, DOLL_YAW = 150f;
    /** The hammer model's grip, head and striking-face direction in item-model units (see gen_straw_doll.py). */
    private static final Vector3f GRIP = modelPoint(8, 2.6, 8), HEAD = modelPoint(8.2, 12.5, 8);
    private static final float SCALE = 0.68f;
    private static final float REACH = HEAD.distance(GRIP) * SCALE;

    private record Key(float t, Vec3 head, Vec3 dir, Vec3 face, boolean snap) {}

    private record Sample(double t, Vec3 head, Vec3 grip) {}

    private static final ArrayDeque<Sample> SWING = new ArrayDeque<>();

    public static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, true, RenderHandEvent.class, StrawDollFirstPerson::onRenderHand);
    }

    private static Vector3f modelPoint(double x, double y, double z) {
        double c = Math.cos(Math.toRadians(-45)), s = Math.sin(Math.toRadians(-45));
        double hx = x - 8, hy = y - 8;
        return new Vector3f((float) (8 + hx * c - hy * s) / 16f, (float) (8 + hx * s + hy * c) / 16f, (float) z / 16f);
    }

    private static void onRenderHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer pl = mc.player;
        if (pl == null || !mc.options.getCameraType().isFirstPerson()) return;
        SpellFx prop = StrawDollProps.findProp(pl);
        if (prop == null) return;
        int style = prop.style();
        boolean onlySnap = (style & (SdFx.PROP_HAMMER | SdFx.PROP_NAILS | SdFx.PROP_DOLL)) == 0;
        // the props take the place of the arms and of anything held; a bare snap keeps the empty right arm
        boolean keepArm = onlySnap && e.getHand() == InteractionHand.MAIN_HAND && pl.getMainHandItem().isEmpty() && !e.isCanceled();
        if (!keepArm) e.setCanceled(true);
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        try {
            draw(mc, pl, prop, e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight(), e.getPartialTick());
            StrawDollProps.fpFrames++;
        } catch (Throwable t) {
            StrawDollProps.reportFailure(t);
        }
    }

    private static void draw(Minecraft mc, LocalPlayer pl, SpellFx prop, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers,
                             int light, float partial) {
        int style = prop.style(), move = SdFx.move(style);
        float age = prop.tickCount + partial;
        Pal pal = Pal.of(StrawDollMoves.TECHNIQUE);
        int glow = StrawDollKinds.glowOf(pal);
        Matrix4f view = new Matrix4f(pose.last().pose());
        Painter p = new Painter(new Matrix4f(view), buffers, Vec3.ZERO, light, LEFT, UP);
        if ((style & SdFx.PROP_DOLL) != 0) StrawDollProps.doll(p, pal, glow, age, DOLL_HAND, DOLL_YAW, DOLL_SCALE, 0.5f);
        if ((style & SdFx.PROP_NAILS) != 0) {
            float[] np = StrawDollProps.nailParams(pl);
            StrawDollProps.nails(p, pal, glow, age, NAIL_FIST, FWD, FWD, Vec3.ZERO, np);
        }
        if ((style & SdFx.PROP_SNAP) != 0) StrawDollProps.snap(p, pal, glow, age, SNAP, FWD, 0.45);
        if ((style & SdFx.PROP_HAMMER) != 0) hammer(mc, pl, pose, buffers, light, p, pal, glow, move, age, partial);
    }

    // ---------------------------------------------------------------- the hammer

    /** Where the blow lands on the contact tick, per move: the nails' strike point, the nail in the doll, the target. */
    private static Key[] keys(int move, LocalPlayer pl) {
        Vec3 face = new Vec3(-0.25, -0.55, -0.8);
        switch (move) {
            case SdFx.MOVE_VOLLEY -> {
                float[] np = StrawDollProps.nailParams(pl);
                Vec3 strike = new Vec3(np[1], -np[2], -np[0]);
                return new Key[]{
                        new Key(0f, new Vec3(0.66, -0.5, -0.66), new Vec3(0.2, 0.9, 0.35), face, false),
                        new Key(1.8f, new Vec3(0.5, 0.1, -0.56), new Vec3(0.15, 0.92, 0.36), new Vec3(0, -0.3, -1), false),
                        new Key(3f, strike.add(0.03, 0.02, 0.02), strike.subtract(0.5, -0.5, -0.74).normalize(), face, true),
                        new Key(4.5f, strike.add(-0.06, -0.14, 0.0), new Vec3(-0.45, 0.55, -0.25), face, false),
                        new Key(11f, new Vec3(0.45, -0.95, -0.6), new Vec3(0.1, 0.7, -0.3), face, false)};
            }
            case SdFx.MOVE_RESONANCE -> {
                // the nail head on the doll's back (DOLL_HAND, DOLL_YAW, DOLL_SCALE): the blow drives it along its axis
                Vec3 nail = new Vec3(-0.171, -0.129, -0.716);
                Vec3 drive = new Vec3(-0.5, -0.1, -0.86);
                Vec3 struck = new Vec3(-0.55, 0.55, -0.6);
                return new Key[]{
                        new Key(0f, new Vec3(0.66, -0.55, -0.66), new Vec3(0.2, 0.9, 0.35), face, false),
                        new Key(3.5f, new Vec3(0.48, 0.32, -0.66), new Vec3(0.15, 0.97, 0.15), drive, false),
                        new Key(5.8f, new Vec3(0.46, 0.36, -0.64), new Vec3(0.18, 0.97, 0.16), drive, false),
                        new Key(7f, nail.add(0.02, 0.03, 0.02), struck, drive, true),
                        new Key(9f, nail.add(0.05, 0.09, 0.04), struck, drive, false),
                        new Key(14f, new Vec3(0.5, -0.95, -0.6), new Vec3(0.1, 0.7, -0.3), face, false)};
            }
            case SdFx.MOVE_SLAM -> {
                Vec3 rise = new Vec3(-0.3, 0.75, -0.2);
                return new Key[]{
                        new Key(0f, new Vec3(0.62, -0.42, -0.62), new Vec3(0.3, 0.85, 0.4), rise, false),
                        new Key(5.6f, new Vec3(0.58, -0.36, -0.55), new Vec3(0.6, -0.15, 0.55), rise, false),
                        new Key(7f, new Vec3(0.04, -0.06, -0.95), new Vec3(-0.31, 0.39, -0.2), rise, true),
                        new Key(9f, new Vec3(-0.22, 0.3, -0.8), new Vec3(-0.35, 0.8, -0.1), rise, false),
                        new Key(17f, new Vec3(0.4, -0.95, -0.6), new Vec3(0.1, 0.7, -0.3), rise, false)};
            }
            default -> {
                return null;
            }
        }
    }

    private static void hammer(Minecraft mc, LocalPlayer pl, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
                               Painter p, Pal pal, int glow, int move, float age, float partial) {
        Key[] ks = keys(move, pl);
        if (ks == null) return;
        int i = 0;
        while (i + 1 < ks.length && ks[i + 1].t() <= age) i++;
        Key a = ks[i], b = i + 1 < ks.length ? ks[i + 1] : ks[i];
        float f = b == a ? 0f : Mth.clamp((age - a.t()) / (b.t() - a.t()), 0f, 1f);
        // the blow itself accelerates into the contact frame; everything else eases
        f = b.snap() ? f * f : StrawDollKinds.ease(f);
        Vec3 head = a.head().lerp(b.head(), f);
        Vec3 dir = a.dir().normalize().lerp(b.dir().normalize(), f).normalize();
        Vec3 face = a.face().normalize().lerp(b.face().normalize(), f);
        Vec3 grip = head.subtract(dir.scale(REACH));

        // the item model, placed so its grip, handle and striking face sit on the keyed path; the first-person display
        // transform it is drawn with is undone first so the model's own grip lands on our point
        Matrix4f place = placement(grip, dir, face);
        Matrix4f disp = new Matrix4f().translate(1.13f / 16f, 3.2f / 16f, 1.13f / 16f)
                .rotate(new Quaternionf().rotationXYZ(0, -90 * Mth.DEG_TO_RAD, 25 * Mth.DEG_TO_RAD)).scale(0.68f);
        Matrix4f net = new Matrix4f(place).translate(0.5f, 0.5f, 0.5f).mul(disp.invert(new Matrix4f()));
        pose.pushPose();
        pose.mulPose(net);
        ItemStack stack = new ItemStack(StrawDollMoves.HAMMER.get());
        mc.getEntityRenderDispatcher().getItemInHandRenderer().renderItem(pl, stack, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, false, pose, buffers, light);
        pose.popPose();

        int contact = move == SdFx.MOVE_VOLLEY ? 3 : 7;
        float charge = move == SdFx.MOVE_VOLLEY ? Mth.clamp(age / 3f, 0f, 1f) : Mth.clamp((age - 1f) / 6f, 0f, 1f);
        float after = Mth.clamp((age - contact) / 6f, 0f, 1f);
        float k = age < contact ? charge * (move == SdFx.MOVE_SLAM ? 0.75f : 0.45f) : (1f - after);
        if (k > 0.02f) {
            p.glow(head, 0.1 + 0.14 * k, FxCanvas.argb(0.3f * k, glow));
            p.star(FxCanvas.Layer.HOT, head, 0.06 + 0.16 * k * (age >= contact && age < contact + 2 ? 1.6 : 1), 0.012, age * 7,
                    FxCanvas.argb(0.75f * k, pal.light()));
        }

        // the smear: the surface swept between fist and head over the last ticks of the blow
        double now = pl.level().getGameTime() + partial;
        if (SWING.isEmpty() || now - SWING.peekLast().t() > 1e-3) SWING.addLast(new Sample(now, head, grip));
        while (!SWING.isEmpty() && (now - SWING.peekFirst().t() > 3.0 || now < SWING.peekFirst().t())) SWING.pollFirst();
        if (age < contact - 1.6f || age > contact + 3f) return;
        float span = 1.4f;
        Sample prev = null;
        for (Sample sm : SWING) {
            if (prev != null) {
                float a0 = Math.max(0f, 1f - (float) ((now - prev.t()) / span)), a1 = 1f - (float) ((now - sm.t()) / span);
                if (a1 > 0 && prev.head().distanceToSqr(sm.head()) > 1e-5) {
                    Vec3 g0 = prev.head().lerp(prev.grip(), 0.7), g1 = sm.head().lerp(sm.grip(), 0.7);
                    p.quad(FxCanvas.Layer.GLOW, g0, prev.head(), sm.head(), g1, FxCanvas.argb(0f, glow), FxCanvas.argb(0.2f * a0, glow),
                            FxCanvas.argb(0.2f * a1, glow), FxCanvas.argb(0f, glow));
                    p.ribbon(FxCanvas.Layer.HOT, prev.head(), sm.head(), 0.025 * a0, 0.025 * a1, FxCanvas.argb(0.55f * a0, pal.light()),
                            FxCanvas.argb(0.55f * a1, pal.light()));
                }
            }
            prev = sm;
        }
    }

    /**
     * Item-model space (0..1 block, before the renderer's -0.5 shift) to view space: the model's grip goes to
     * {@code grip}, its handle axis along {@code dir}, its striking face toward {@code face}, at {@link #SCALE}.
     */
    private static Matrix4f placement(Vec3 grip, Vec3 dir, Vec3 face) {
        Vector3f gm = new Vector3f(GRIP), hm = new Vector3f(HEAD);
        Vector3f am = hm.sub(gm, new Vector3f()).normalize();
        Vector3f fm = new Vector3f(-0.70710677f, 0.70710677f, 0f);
        fm.sub(new Vector3f(am).mul(fm.dot(am))).normalize();
        Vector3f nm = new Vector3f(am).cross(fm);
        Vector3f d = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z).normalize();
        Vector3f fc = new Vector3f((float) face.x, (float) face.y, (float) face.z);
        fc.sub(new Vector3f(d).mul(fc.dot(d)));
        if (fc.lengthSquared() < 1e-6f) fc.set(0, 0, -1).sub(new Vector3f(d).mul(-d.z));
        fc.normalize();
        Vector3f n = new Vector3f(d).cross(fc);
        Matrix3f target = new Matrix3f().setColumn(0, d).setColumn(1, fc).setColumn(2, n);
        Matrix3f model = new Matrix3f().setColumn(0, am).setColumn(1, fm).setColumn(2, nm);
        Matrix3f rot = target.mul(model.transpose(new Matrix3f()), new Matrix3f());
        Vector3f off = rot.transform(new Vector3f(gm).mul(SCALE));
        return new Matrix4f().translation((float) grip.x - off.x, (float) grip.y - off.y, (float) grip.z - off.z)
                .mul(new Matrix4f().set(rot)).scale(SCALE);
    }
}
