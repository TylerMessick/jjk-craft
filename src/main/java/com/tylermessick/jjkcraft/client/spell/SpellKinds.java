package com.tylermessick.jjkcraft.client.spell;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;

/**
 * SpellFx kind -> draw function. Move code adds its kinds without touching this class, from a client setup listener:
 * <pre>{@code
 * @EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
 * final class LimitlessFx {
 *     @SubscribeEvent
 *     static void setup(FMLClientSetupEvent e) {
 *         SpellKinds.register("blue_orb", (fx, c) -> c.orb(FxCanvas.ORIGIN, c.size(), c.pal.light(), c.pal.mid(), c.fade()));
 *     }
 * }
 * }</pre>
 * Built-in kinds any move can use: "orb", "beam", "ring", "spark". An unknown kind draws a small palette orb (and logs
 * once), so a missing registration shows up in screenshots instead of crashing.
 */
public final class SpellKinds {
    private SpellKinds() {}

    private static final Map<String, SpellDraw> KINDS = new ConcurrentHashMap<>();
    private static final Set<String> WARNED = new HashSet<>();

    static {
        // size = radius
        register("orb", (fx, c) -> c.orb(FxCanvas.ORIGIN, c.size(), c.pal.light(), c.pal.mid(), c.fade()));
        // from the shape along its aim for len blocks (or to its target), size = radius
        register("beam", (fx, c) -> {
            Vec3 t = fx.target();
            Vec3 end = t != null ? t.subtract(c.world) : c.fwd().scale(c.len());
            c.beam(FxCanvas.ORIGIN, end, c.size(), c.pal.light(), c.pal.mid(), c.fade());
        });
        // a ground ring of radius size that hugs the terrain and expands a little over its life
        register("ring", (fx, c) -> {
            float r = c.size() * (0.85f + 0.15f * c.progress());
            c.ring(FxCanvas.Layer.GLOW, FxCanvas.ORIGIN, r, 0.35f, 40, argb(0.55f * c.fade(), c.pal.mid()), true);
            c.ring(FxCanvas.Layer.HOT, FxCanvas.ORIGIN, r, 0.12f, 40, argb(0.6f * c.fade(), c.pal.light()), true);
        });
        // a burst of streaks flying out from the shape, seeded by its id so every client draws the same burst
        register("spark", (fx, c) -> {
            java.util.Random rnd = new java.util.Random(fx.getId() * 9973L);
            float p = c.progress() > 0 ? c.progress() : Math.min(1f, c.age / 10f);
            int n = 10 + Math.round(c.size() * 6);
            for (int i = 0; i < n; i++) {
                Vec3 d = new Vec3(rnd.nextGaussian(), rnd.nextGaussian() * 0.6 + 0.3, rnd.nextGaussian()).normalize();
                float reach = c.size() * (0.6f + rnd.nextFloat() * 0.8f);
                Vec3 a = d.scale(reach * p * 0.6), b = d.scale(reach * p);
                c.ribbon(FxCanvas.Layer.HOT, a, b, 0.07f, 0.01f, argb((1 - p) * 0.8f, c.pal.light()), argb(0f, c.pal.mid()));
            }
        });
    }

    /** Registers (or replaces) the draw function for {@code kind}. */
    public static void register(String kind, SpellDraw draw) {
        KINDS.put(kind, draw);
    }

    public static boolean has(String kind) {
        return KINDS.containsKey(kind);
    }

    static SpellDraw get(String kind) {
        SpellDraw d = KINDS.get(kind);
        if (d != null) return d;
        if (WARNED.add(kind)) JjkCraft.LOG.warn("SpellFx kind '{}' has no draw function registered; drawing a palette orb", kind);
        return FALLBACK;
    }

    private static final SpellDraw FALLBACK = (SpellFx fx, FxCanvas c) ->
            c.orb(FxCanvas.ORIGIN, Math.max(0.2f, c.size() * 0.5f), c.pal.light(), c.pal.mid(), c.fade() * 0.8f);
}
