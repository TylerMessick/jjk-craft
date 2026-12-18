package com.tylermessick.jjkcraft.client.spell.idle;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.domain.ClientDomainState;
import com.tylermessick.jjkcraft.client.domain.Interiors;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.blood.Vol;
import com.tylermessick.jjkcraft.client.spell.blood.WorldPaint;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

import static com.tylermessick.jjkcraft.client.spell.blood.Vol.argb;

/**
 * Self-Embodiment of Perfection's interior ("jjkcraft:hands_ribcage"): a giant ribcage of hands closing overhead. Twelve
 * colossal forearms rise from the edge of the domain and arch inward like ribs, each ending in an open hand whose
 * fingers curl over the centre; over the first second and a half they close from upright to the cage. Wrists are bound
 * by stitched seams that seep soul cyan; the sky is a dim dark-flesh vault and a low reddish fog hangs inside.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class PerfectionInterior {
    private PerfectionInterior() {}

    public static final String ID = "jjkcraft:hands_ribcage";
    static final int RIBS = 12;

    static boolean on() {
        return Interiors.in(ID);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onFogColor(ViewportEvent.ComputeFogColor e) {
        if (!on()) return;
        float f = Interiors.fade((float) e.getPartialTick());
        e.setRed(Mth.lerp(f, e.getRed(), 0.16f));
        e.setGreen(Mth.lerp(f, e.getGreen(), 0.07f));
        e.setBlue(Mth.lerp(f, e.getBlue(), 0.08f));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onFog(ViewportEvent.RenderFog e) {
        if (!on()) return;
        float f = Interiors.fade((float) e.getPartialTick());
        e.setNearPlaneDistance(Mth.lerp(f, e.getNearPlaneDistance(), 6f));
        e.setFarPlaneDistance(Mth.lerp(f, e.getFarPlaneDistance(), 48f));
        e.setCanceled(true);
    }

    @SubscribeEvent
    static void onStage(RenderLevelStageEvent e) {
        if (!on()) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) sky(e, partial);
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) cage(e, partial);
    }

    private static void sky(RenderLevelStageEvent e, float partial) {
        float fade = Interiors.fade(partial);
        WorldPaint.draw(e, e.getCamera().getPosition(), q -> Vol.sphere(q, Layer.GLOW, Vec3.ZERO, 80, 24, (n, u, v) ->
                argb(fade, Pal.lerp(0x1A0A0C, 0x4A2026, (float) Mth.clamp(0.5 - n.y * 0.6, 0, 1)))));
    }

    static Vol.Paint skin(float a) {
        return (n, u, v) -> argb(a, Pal.lerp(0x6A3A32, 0xD4A08C, Vol.lit(n, 0.25f)));
    }

    private static void cage(RenderLevelStageEvent e, float partial) {
        float fade = Interiors.fade(partial), age = Interiors.age(partial), t = Interiors.seconds(partial);
        double R = Math.max(6, ClientDomainState.radius);
        float close = Mth.clamp(age / 30f, 0, 1);
        close = 1 - (1 - close) * (1 - close) * (1 - close);
        float c0 = close;
        WorldPaint.draw(e, ClientDomainState.center, q -> {
            for (int i = 0; i < RIBS; i++) {
                double a = Math.PI * 2 * i / RIBS + 0.13;
                Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a)), side = new Vec3(-Math.sin(a), 0, Math.cos(a));
                double breathe = 0.02 * Math.sin(t * 0.8 + i);
                // the rib bends from upright (open) to arched over the centre (closed)
                double lean = Math.toRadians(8 + 62 * c0) + breathe;
                int segs = 9;
                Vec3[] pts = new Vec3[segs + 1];
                double[] rad = new double[segs + 1];
                double len = R * 1.05, w = R * 0.07;
                for (int k = 0; k <= segs; k++) {
                    double u = k / (double) segs;
                    double ang = lean * u * u * 1.4;
                    Vec3 dir = new Vec3(0, Math.cos(ang), 0).add(out.scale(-Math.sin(ang)));
                    pts[k] = k == 0 ? out.scale(R * 0.98).add(0, -1, 0) : pts[k - 1].add(dir.scale(len / segs));
                    rad[k] = w * (1.15 - 0.35 * u) * (1 + 0.08 * Math.sin(u * 9 + i));
                }
                Vol.tube(q, Layer.GLOW, pts, rad, 9, skin(fade));
                // the wrist seam and its cyan seep
                Vec3 wrist = pts[segs];
                Vec3 fwd = pts[segs].subtract(pts[segs - 1]).normalize();
                Vol.torus(q, Layer.GLOW, wrist.subtract(fwd.scale(w * 0.6)), fwd, rad[segs] * 1.02, w * 0.12, 16, 4, 0, (n, u, v) -> argb(fade, IdleKinds.STITCH));
                Vol.torus(q, Layer.HOT, wrist.subtract(fwd.scale(w * 0.6)), fwd, rad[segs] * 1.1, w * 0.06, 16, 3, 0, (n, u, v) -> argb(0.45f * fade, IdleKinds.SOUL));
                // the hand: a broad palm and four fingers curling over the centre, the thumb to one side
                Vec3 palmUp = fwd.cross(side).normalize();
                Vec3 palm = wrist.add(fwd.scale(w * 2.2));
                Vol.ellipsoid(q, Layer.GLOW, palm, fwd.scale(1.3), side.scale(1.25), palmUp.scale(0.45), w * 1.6, 14, skin(fade));
                for (int f = 0; f < 5; f++) {
                    boolean thumb = f == 4;
                    double sx = thumb ? 1.6 : -0.9 + f * 0.6;
                    Vec3 root = palm.add(side.scale(sx * w)).add(fwd.scale(thumb ? -w * 0.6 : w * 1.8));
                    Vec3 dir = thumb ? side.scale(1).add(fwd.scale(0.6)).normalize() : fwd;
                    double curl = Math.toRadians(thumb ? 20 + 30 * c0 : 15 + 55 * c0 + 6 * Math.sin(t * 0.6 + f + i));
                    double fl = w * (thumb ? 1.6 : 2.2 + (f == 1 || f == 2 ? 0.4 : 0));
                    Vec3[] fp = new Vec3[4];
                    double[] fr = new double[4];
                    fp[0] = root;
                    Vec3 d = dir;
                    for (int s = 1; s < 4; s++) {
                        d = Vol.rot(d, side, -curl / 3 * (thumb ? 0.5 : 1)).normalize();
                        d = d.subtract(palmUp.scale(Math.sin(curl / 3) * 0.6)).normalize();
                        fp[s] = fp[s - 1].add(d.scale(fl / 3));
                    }
                    for (int s = 0; s < 4; s++) fr[s] = w * (thumb ? 0.42 : 0.36) * (1 - s * 0.18);
                    Vol.tube(q, Layer.GLOW, fp, fr, 7, skin(fade));
                    Vol.sphere(q, Layer.GLOW, fp[3], fr[3] * 0.9, 6, (n, u, v) -> argb(fade, Pal.lerp(0x9C8E74, 0xE4D8C0, Vol.lit(n, 0.4f))));
                }
            }
            // a faint cyan glow pooled under the cage's crown
            Vol.blob(q, Layer.HOT, new Vec3(0, R * 0.55, 0), R * 0.35, argb(0.08f * fade * c0, IdleKinds.SOUL), argb(0, IdleKinds.SOUL_D), 16, 0.2f, 3);
        });
    }
}
