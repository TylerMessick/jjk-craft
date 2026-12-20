package com.tylermessick.jjkcraft.client.boss;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.domain.ClientDomainState;
import com.tylermessick.jjkcraft.client.domain.Interiors;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.Terrain;
import com.tylermessick.jjkcraft.client.spell.blood.Vol;
import com.tylermessick.jjkcraft.client.spell.blood.WorldPaint;
import net.minecraft.client.Minecraft;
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
 * Horizon of the Captivating Skandha's interior ("jjkcraft:beach"), drawn while the local player stands in it: a bright
 * shore under an open sky. The sky is a pale-to-azure dome, a calm sea runs out to the horizon on the far side, the ground
 * round the player is pale sand with ripple lines, and the shallows' edge laps in and out. Shikigami fins cut the water.
 * The fog is a soft sea haze, nothing bright enough to wash out.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class SkandhaInterior {
    private SkandhaInterior() {}

    public static final String ID = "jjkcraft:beach";
    static final int SHAPE = -31338;
    static final int SKY_TOP = 0x3E8CC8, SKY_LOW = 0xCFE6EA, SEA = 0x1E6E84, SEA_FAR = 0x5FA6B8, SAND = 0xD8C49A, SAND_DARK = 0xB49C72, FOAM = 0xEEF8F4;

    static boolean on() {
        return Interiors.in(ID);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onFogColor(ViewportEvent.ComputeFogColor e) {
        if (!on()) return;
        float f = Interiors.fade((float) e.getPartialTick());
        e.setRed(Mth.lerp(f, e.getRed(), 0.74f));
        e.setGreen(Mth.lerp(f, e.getGreen(), 0.86f));
        e.setBlue(Mth.lerp(f, e.getBlue(), 0.9f));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onFog(ViewportEvent.RenderFog e) {
        if (!on()) return;
        float f = Interiors.fade((float) e.getPartialTick());
        e.setNearPlaneDistance(Mth.lerp(f, e.getNearPlaneDistance(), 8f));
        e.setFarPlaneDistance(Mth.lerp(f, e.getFarPlaneDistance(), 60f));
        e.setCanceled(true);
    }

    @SubscribeEvent
    static void onStage(RenderLevelStageEvent e) {
        if (!on()) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) sky(e, partial);
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) shore(e, partial);
    }

    /** Sky dome and the sea out to the horizon. */
    private static void sky(RenderLevelStageEvent e, float partial) {
        float fade = Interiors.fade(partial), t = Interiors.seconds(partial);
        Vec3 cam = e.getCamera().getPosition();
        WorldPaint.draw(e, cam, q -> {
            Vol.sphere(q, Layer.GLOW, Vec3.ZERO, 90, 24, (n, u, v) -> {
                float hi = (float) Mth.clamp(n.y * 1.4 + 0.1, 0, 1);
                return argb(fade, Pal.lerp(SKY_LOW, SKY_TOP, hi));
            });
            // the sea: a wide flat disc a little below eye level, darker near, lighter far, glinting bands
            double y = -1.2;
            for (int i = 0; i < 48; i++) {
                double a0 = Math.PI * 2 * i / 48, a1 = Math.PI * 2 * (i + 1) / 48;
                for (int r = 0; r < 6; r++) {
                    double r0 = 12 + r * 13, r1 = 12 + (r + 1) * 13;
                    int col = Pal.lerp(SEA, SEA_FAR, r / 6f);
                    q.quad(Layer.GLOW, new Vec3(Math.cos(a0) * r0, y, Math.sin(a0) * r0), new Vec3(Math.cos(a0) * r1, y, Math.sin(a0) * r1),
                            new Vec3(Math.cos(a1) * r1, y, Math.sin(a1) * r1), new Vec3(Math.cos(a1) * r0, y, Math.sin(a1) * r0), argb(0.95f * fade, col));
                }
            }
            for (int k = 0; k < 6; k++) {    // shikigami fins circling out in the water
                double a = k * Math.PI / 3 + t * 0.15 * (k % 2 == 0 ? 1 : -1), r = 18 + k * 4;
                Vec3 p = new Vec3(Math.cos(a) * r, y, Math.sin(a) * r), d = new Vec3(-Math.sin(a), 0, Math.cos(a));
                q.quad(Layer.INK, p, p.add(d.scale(0.9)), p.add(d.scale(0.2)).add(0, 1.1, 0), p.add(d.scale(-0.2)).add(0, 0.2, 0), argb(0.8f * fade, 0x0A2A34));
                q.quad(Layer.GLOW, p.add(d.scale(-0.4)), p.add(d.scale(1.4)), p.add(d.scale(1.2)).add(0, 0.05, 0), p.add(d.scale(-0.3)).add(0, 0.05, 0), argb(0.6f * fade, FOAM));
            }
        });
    }

    /** Sand round the player within the domain, ripple lines, and the lapping edge of the shallows. */
    private static void shore(RenderLevelStageEvent e, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float fade = Interiors.fade(partial), t = Interiors.seconds(partial);
        Vec3 cam = e.getCamera().getPosition();
        Vec3 c = ClientDomainState.center;
        double R = Math.max(4, ClientDomainState.radius);
        Vec3 o = new Vec3(Math.floor(cam.x), c.y, Math.floor(cam.z));
        WorldPaint.draw(e, o, q -> {
            int span = 13;
            for (int dx = -span; dx < span; dx++) {
                for (int dz = -span; dz < span; dz++) {
                    double wx = o.x + dx, wz = o.z + dz;
                    double d = Math.sqrt((wx + 0.5 - cam.x) * (wx + 0.5 - cam.x) + (wz + 0.5 - cam.z) * (wz + 0.5 - cam.z));
                    double dc = Math.sqrt((wx - c.x) * (wx - c.x) + (wz - c.z) * (wz - c.z));
                    if (d > span || dc > R) continue;
                    float near = (float) Mth.clamp(1 - d / span, 0, 1);
                    double y = Terrain.groundY(SHAPE, wx + 0.5, wz + 0.5, cam.y) - o.y + 0.03;
                    Vec3 a = new Vec3(dx, y, dz), b = new Vec3(dx + 1, y, dz), cc = new Vec3(dx + 1, y, dz + 1), dd = new Vec3(dx, y, dz + 1);
                    // the shallows come in over the outer third of the domain, lapping with the swell
                    double edge = R * (0.68 + 0.04 * Math.sin(t * 0.9 + Math.atan2(wz - c.z, wx - c.x) * 3));
                    boolean wet = dc > edge;
                    double rip = Math.sin((wx * 0.8 + wz * 0.3) * 1.6 + Math.sin(wz * 0.4) * 1.5);
                    int col = wet ? Pal.lerp(SEA_FAR, SEA, (float) Mth.clamp((dc - edge) / 4, 0, 1)) : Pal.lerp(SAND_DARK, SAND, (float) (0.6 + 0.4 * rip));
                    q.quad(Layer.GLOW, a, b, cc, dd, argb(0.92f * fade * (0.4f + 0.6f * near), col));
                    if (!wet && Math.abs(dc - edge) < 0.9)
                        q.quad(Layer.HOT, a.add(0, 0.01, 0), b.add(0, 0.01, 0), cc.add(0, 0.01, 0), dd.add(0, 0.01, 0), argb(0.25f * fade * near, FOAM));
                }
            }
        });
    }
}
