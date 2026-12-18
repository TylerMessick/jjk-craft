package com.tylermessick.jjkcraft.client.fx;

import com.tylermessick.jjkcraft.config.JjkConfig;
import net.minecraft.util.Mth;

/** Trauma-based camera shake: offset = trauma^2 * noise, trauma decays per second. */
public final class Shake {
    private Shake() {}

    private static float trauma;
    private static float decay = 1.5f;
    private static long lastNanos = System.nanoTime();

    public static void add(float amount) {
        add(amount, 1.5f);
    }

    public static void add(float amount, float decayPerSecond) {
        trauma = Math.min(1f, trauma + amount);
        decay = decayPerSecond;
    }

    /** Returns {yaw, pitch, roll} offsets in degrees for this frame. */
    public static float[] sample(float time) {
        long n = System.nanoTime();
        float dt = Math.min(0.1f, (n - lastNanos) / 1e9f);
        lastNanos = n;
        trauma = Math.max(0f, trauma - decay * dt);
        float scale = JjkConfig.CLIENT_SPEC.isLoaded() ? JjkConfig.SCREEN_SHAKE_SCALE.get().floatValue() : 1f;
        float s = trauma * trauma * scale;
        if (s <= 0) return new float[]{0, 0, 0};
        return new float[]{
                6f * s * (Mth.sin(time * 1.9f) * 0.6f + Mth.sin(time * 4.7f + 1f) * 0.4f),
                4f * s * (Mth.sin(time * 2.3f + 2f) * 0.6f + Mth.sin(time * 5.3f + 3f) * 0.4f),
                5f * s * Mth.sin(time * 3.1f + 4f)};
    }
}
