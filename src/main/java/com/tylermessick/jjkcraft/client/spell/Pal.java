package com.tylermessick.jjkcraft.client.spell;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.data.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/**
 * A technique palette {dark, mid, light, accent} as RGB ints, from the technique JSON (Build spec section 8:
 * Pal.of(technique)). Unknown techniques get the base cursed-energy palette. Colour helpers return 0xRRGGBB.
 */
public record Pal(int dark, int mid, int light, int accent) {
    /** Base cursed energy (Design tab): blue-black with a darker core than edge. */
    public static final Pal BASE = new Pal(0x1B1F3B, 0x3A5BFF, 0x9DB4FF, 0xDCE6FF);

    private static final Map<String, Pal> CACHE = new HashMap<>();

    /** The palette of a technique id ("limitless" or "jjkcraft:limitless") from the client's synced registry. */
    public static Pal of(String technique) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? BASE : of(mc.level.registryAccess(), technique);
    }

    public static Pal of(RegistryAccess access, String technique) {
        if (technique == null || technique.isEmpty()) return BASE;
        return CACHE.computeIfAbsent(technique, t -> {
            String path = t.contains(":") ? t.substring(t.indexOf(':') + 1) : t;
            return JjkRegistries.technique(access, JjkCraft.id(path)).map(x -> from(x.palette())).orElse(BASE);
        });
    }

    public static Pal from(Palette p) {
        return new Pal(p.darkRgb(), p.midRgb(), p.lightRgb(), p.accentRgb());
    }

    /** Forget cached palettes (on logout / datapack reload). */
    public static void clearCache() {
        CACHE.clear();
    }

    public static float r(int rgb) { return ((rgb >> 16) & 255) / 255f; }
    public static float g(int rgb) { return ((rgb >> 8) & 255) / 255f; }
    public static float b(int rgb) { return (rgb & 255) / 255f; }

    /** Linear blend of two colours. */
    public static int lerp(int a, int b, float t) {
        t = Mth.clamp(t, 0f, 1f);
        int r = (int) Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) Mth.lerp(t, a & 255, b & 255);
        return (r << 16) | (g << 8) | bl;
    }

    /** Scales a colour's brightness (0..1 darkens, >1 brightens, clamped). */
    public static int shade(int c, float k) {
        int r = Mth.clamp((int) (((c >> 16) & 255) * k), 0, 255);
        int g = Mth.clamp((int) (((c >> 8) & 255) * k), 0, 255);
        int b = Mth.clamp((int) ((c & 255) * k), 0, 255);
        return (r << 16) | (g << 8) | b;
    }
}
