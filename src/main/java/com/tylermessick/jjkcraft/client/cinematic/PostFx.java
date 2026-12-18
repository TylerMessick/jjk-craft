package com.tylermessick.jjkcraft.client.cinematic;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.cinematic.CinematicData;
import com.tylermessick.jjkcraft.config.JjkConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.util.Mth;

/**
 * One post chain (jjkcraft:shaders/post/cinematic.json) driven by uniforms: saturation, keepHue (one or two hues kept
 * while the rest desaturates; keep_hues takes up to two), invert with black outlines, chromatic split, radial blur, vignette, white flash.
 * Letterbox and titles are drawn by CinematicOverlay. Values come from the cinematic's post track.
 */
public final class PostFx {
    private PostFx() {}

    private static PostChain chain;
    private static boolean failed;
    private static int w, h;

    // current track state (held between keyframes, numbers ease over 0.12 s)
    static float saturation = 1, keepAmount, keepR, keepG, keepB, keep2Amount, keep2R, keep2G, keep2B, chromatic, radial, vignette, letterbox;
    static float invertUntil = -1, flashUntil = -1;

    public static void reset() {
        saturation = 1;
        keepAmount = keep2Amount = chromatic = radial = vignette = letterbox = 0;
        invertUntil = flashUntil = -1;
    }

    public static float letterbox() {
        return letterbox;
    }

    /** Evaluates the post track at time t (seconds into the full timeline). */
    static void evaluate(CinematicData d, float t) {
        float sat = 1, keep = 0, chrom = 0, rad = 0, vig = 0, lb = 0;
        float kr = 0, kg = 0, kb = 0, keep2 = 0, k2r = 0, k2g = 0, k2b = 0;
        float frameS = 1f / 20f;
        for (JsonObject k : d.post()) {
            float kt = k.get("t").getAsFloat();
            if (kt > t) break;
            float f = Mth.clamp((t - kt) / 0.12f, 0, 1);
            if (k.has("saturation")) sat = Mth.lerp(f, sat, k.get("saturation").getAsFloat());
            if (k.has("chromatic")) chrom = Mth.lerp(f, chrom, k.get("chromatic").getAsFloat());
            if (k.has("radial_blur")) rad = Mth.lerp(f, rad, k.get("radial_blur").getAsFloat());
            if (k.has("vignette")) vig = Mth.lerp(f, vig, k.get("vignette").getAsFloat());
            if (k.has("letterbox")) lb = Mth.lerp(f, lb, k.get("letterbox").getAsFloat());
            if (k.has("keep_hues")) {
                JsonArray hues = k.getAsJsonArray("keep_hues");
                keep = hues.isEmpty() ? 0 : 1;
                keep2 = hues.size() > 1 ? 1 : 0;
                if (!hues.isEmpty()) {
                    int rgb = Integer.parseInt(hues.get(0).getAsString().substring(1), 16);
                    kr = ((rgb >> 16) & 255) / 255f; kg = ((rgb >> 8) & 255) / 255f; kb = (rgb & 255) / 255f;
                }
                if (hues.size() > 1) {
                    int rgb = Integer.parseInt(hues.get(1).getAsString().substring(1), 16);
                    k2r = ((rgb >> 16) & 255) / 255f; k2g = ((rgb >> 8) & 255) / 255f; k2b = (rgb & 255) / 255f;
                }
            }
            if (k.has("invert_frames") && t - kt < k.get("invert_frames").getAsInt() * frameS) invertUntil = kt + k.get("invert_frames").getAsInt() * frameS;
            if (k.has("flash_white_frames") && t - kt < k.get("flash_white_frames").getAsInt() * frameS) flashUntil = kt + k.get("flash_white_frames").getAsInt() * frameS;
        }
        saturation = sat; keepAmount = keep; keepR = kr; keepG = kg; keepB = kb;
        keep2Amount = keep2; keep2R = k2r; keep2G = k2g; keep2B = k2b;
        chromatic = chrom; radial = rad; vignette = vig; letterbox = lb;
    }

    /** Runs the post pass for this frame, if a cinematic is playing. Call right after the level renders. */
    public static void process(float partial) {
        if (!CinematicDirector.active()) {
            letterbox = 0;
            return;
        }
        float t = CinematicDirector.time(partial);
        evaluate(CinematicDirector.data(), t);
        if (!CinematicDirector.locked()) {
            // bystanders: no camera takeover and a softer grade
            chromatic *= 0.4f;
            radial *= 0.3f;
            letterbox = 0;
        }
        boolean reduced = JjkConfig.CLIENT_SPEC.isLoaded() && JjkConfig.REDUCED_FLASHING.get();
        float invert = !reduced && t <= invertUntil ? 1 : 0;
        float flash = !reduced && t <= flashUntil ? 1 : 0;
        if (reduced) chromatic *= 0.5f;
        PostChain c = chain();
        if (c == null) return;
        c.setUniform("Saturation", saturation);
        c.setUniform("KeepAmount", keepAmount);
        c.setUniform("KeepR", keepR);
        c.setUniform("KeepG", keepG);
        c.setUniform("KeepB", keepB);
        c.setUniform("Keep2Amount", keep2Amount);
        c.setUniform("Keep2R", keep2R);
        c.setUniform("Keep2G", keep2G);
        c.setUniform("Keep2B", keep2B);
        c.setUniform("Invert", invert);
        c.setUniform("Chromatic", chromatic);
        c.setUniform("RadialBlur", radial);
        c.setUniform("Vignette", vignette);
        c.setUniform("Flash", flash);
        c.process(partial);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
    }

    private static PostChain chain() {
        if (failed) return null;
        Minecraft mc = Minecraft.getInstance();
        int ww = mc.getWindow().getWidth(), hh = mc.getWindow().getHeight();
        if (chain == null) {
            try {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), mc.getMainRenderTarget(),
                        JjkCraft.id("shaders/post/cinematic.json"));
                chain.resize(ww, hh);
                w = ww;
                h = hh;
                JjkCraft.LOG.info("Cinematic post chain loaded");
            } catch (Exception e) {
                failed = true;
                JjkCraft.LOG.error("Cinematic post chain failed to load", e);
                return null;
            }
        } else if (ww != w || hh != h) {
            chain.resize(ww, hh);
            w = ww;
            h = hh;
        }
        return chain;
    }

    public static void reload() {
        if (chain != null) chain.close();
        chain = null;
        failed = false;
    }
}
