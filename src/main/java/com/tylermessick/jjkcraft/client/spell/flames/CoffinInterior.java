package com.tylermessick.jjkcraft.client.spell.flames;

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
 * Coffin of the Iron Mountain's interior ("jjkcraft:volcano"), drawn while the local player stands in it: the inside of a
 * volcano. The sky is a dark vault of rock lit red from below, ash fog closes the view to 10 blocks (fog colour of
 * smouldering ash), the ground near the player is a lava floor (crust plates and glowing channels laid on the terrain,
 * fading into the fog), embers rise and dark ash falls around the camera. Nothing burns to white: lava sits under the
 * HOT cap and the fog does the rest.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class CoffinInterior {
    private CoffinInterior() {}

    public static final String ID = "jjkcraft:volcano";
    static final int SHAPE = -31337;

    static boolean on() {
        return Interiors.in(ID);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onFogColor(ViewportEvent.ComputeFogColor e) {
        if (!on()) return;
        float f = Interiors.fade((float) e.getPartialTick());
        e.setRed(Mth.lerp(f, e.getRed(), 0.2f));
        e.setGreen(Mth.lerp(f, e.getGreen(), 0.075f));
        e.setBlue(Mth.lerp(f, e.getBlue(), 0.04f));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onFog(ViewportEvent.RenderFog e) {
        if (!on()) return;
        float f = Interiors.fade((float) e.getPartialTick());
        e.setNearPlaneDistance(Mth.lerp(f, e.getNearPlaneDistance(), 0.5f));
        e.setFarPlaneDistance(Mth.lerp(f, e.getFarPlaneDistance(), 11f));
        e.setCanceled(true);
    }

    @SubscribeEvent
    static void onStage(RenderLevelStageEvent e) {
        if (!on()) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) sky(e, partial);
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) floor(e, partial);
    }

    /** The vault: a dome of dark rock, glowing seams low on the walls, around the camera. */
    private static void sky(RenderLevelStageEvent e, float partial) {
        float fade = Interiors.fade(partial);
        Vec3 cam = e.getCamera().getPosition();
        WorldPaint.draw(e, cam, q -> {
            Vol.sphere(q, Layer.GLOW, Vec3.ZERO, 80, 24, (n, u, v) -> {
                float low = (float) Mth.clamp(1 - (n.y + 0.2) * 1.6, 0, 1);
                return argb(fade, Pal.lerp(0x140806, 0x5A1A08, low));
            });
        });
    }

    /** Lava floor near the camera, sampled on the ground, fading out by the fog line; embers and ash around. */
    private static void floor(RenderLevelStageEvent e, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float fade = Interiors.fade(partial), t = Interiors.seconds(partial);
        Vec3 cam = e.getCamera().getPosition();
        Vec3 c = ClientDomainState.center;
        double R = Math.max(4, ClientDomainState.radius);
        Vec3 o = new Vec3(Math.floor(cam.x), c.y, Math.floor(cam.z));
        WorldPaint.draw(e, o, q -> {
            int span = 11;
            for (int dx = -span; dx < span; dx++) {
                for (int dz = -span; dz < span; dz++) {
                    double wx = o.x + dx, wz = o.z + dz;
                    double d = Math.sqrt((wx + 0.5 - cam.x) * (wx + 0.5 - cam.x) + (wz + 0.5 - cam.z) * (wz + 0.5 - cam.z));
                    if (d > span || (wx - c.x) * (wx - c.x) + (wz - c.z) * (wz - c.z) > R * R) continue;
                    float near = (float) Mth.clamp(1 - d / span, 0, 1);
                    double y = Terrain.groundY(SHAPE, wx + 0.5, wz + 0.5, cam.y) - o.y + 0.03;
                    Vec3 a = new Vec3(dx, y, dz), b = new Vec3(dx + 1, y, dz), cc = new Vec3(dx + 1, y, dz + 1), dd = new Vec3(dx, y, dz + 1);
                    double nse = Math.sin(wx * 0.9 + t * 0.4) * Math.cos(wz * 0.7 - t * 0.3) + 0.6 * Math.sin(wx * 0.37 - wz * 0.53 + t * 0.7);
                    boolean channel = nse > 0.25;
                    int col = channel ? FlameKinds.fire((float) Mth.clamp(0.35 - nse * 0.2, 0.05, 0.6)) : Pal.lerp(FlameKinds.CHAR, FlameKinds.CRUST, (float) (0.5 + 0.5 * nse));
                    q.quad(Layer.GLOW, a, b, cc, dd, argb(0.92f * fade * (0.35f + 0.65f * near), col));
                    if (channel) q.quad(Layer.HOT, a.add(0, 0.01, 0), b.add(0, 0.01, 0), cc.add(0, 0.01, 0), dd.add(0, 0.01, 0), argb(0.3f * fade * near, FlameKinds.ORANGE));
                }
            }
            // embers rising and ash falling, on fixed tracks around the camera
            java.util.Random rnd = new java.util.Random(77);
            Vec3 camRel = cam.subtract(o);
            for (int i = 0; i < 70; i++) {
                double ox = rnd.nextDouble() * 16 - 8, oz = rnd.nextDouble() * 16 - 8;
                boolean ember = i % 3 == 0;
                double sp = ember ? 0.5 + rnd.nextDouble() : -(0.25 + rnd.nextDouble() * 0.3);
                double y = ((rnd.nextDouble() * 10 + t * sp) % 10 + 10) % 10 - 3;
                Vec3 p = camRel.add(ox + Math.sin(t * 0.7 + i) * 0.4, y, oz + Math.cos(t * 0.6 + i) * 0.4);
                if (ember) Vol.blob(q, Layer.HOT, p, 0.06, argb(0.75f * fade, FlameKinds.YELLOW), argb(0, FlameKinds.ORANGE), 6, 0, i);
                else Vol.blob(q, Layer.INK, p, 0.07, argb(0.7f * fade, FlameKinds.SOOT), argb(0.2f * fade, FlameKinds.ASH), 5, 0.3f, i);
            }
        });
    }
}
