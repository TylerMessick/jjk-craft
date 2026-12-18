package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.cast.CastClient;
import com.tylermessick.jjkcraft.client.counters.CounterKeys;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.TrainingDummy;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * Counters section (m3-counters): Simple Domain, Domain Amplification, Reverse Cursed Technique. Shots 70-73.
 * The field and the films are seen from the front, at an angle, from the side (a camera stand: the view moves to an
 * invisible armor stand looking at the player, so the player is seen whole) and on a half-step slope; the reactions
 * are staged with /jjk debug counter (an arrow into the field, a training dummy standing in it, a technique strike from
 * the dummy, Infinity on the dummy, a tamed wolf to heal).
 */
final class SmokeCounters {
    private SmokeCounters() {}

    static final double X = 60, Y = -60, Z = 0;

    static void scene(Minecraft mc) {
        add(4, () -> {
            log("SMOKE counters: begin");
            cmd("kill @e[type=jjkcraft:training_dummy]");
            cmd("clear @s jjkcraft:remnant");
            cmd("tp @e[type=!minecraft:player,type=!jjkcraft:spell_fx,distance=..64] 0 -250 0");
            // a clean pad with a half-step slope rising toward +Z beside it (slab, block, slab, block ...)
            cmd("fill 52 -61 -10 72 -61 14 minecraft:grass_block");
            cmd("fill 52 -60 -10 72 -50 14 minecraft:air");
            for (int i = 0; i < 6; i++) {
                int z = 6 + i;
                int full = i / 2;
                if (full > 0) cmd("fill 55 -60 " + z + " 65 " + (-61 + full) + " " + z + " minecraft:stone_bricks");
                if (i % 2 == 0) cmd("fill 55 " + (-60 + full) + " " + z + " 65 " + (-60 + full) + " " + z + " minecraft:stone_brick_slab");
                else cmd("fill 55 " + (-60 + full) + " " + z + " 65 " + (-60 + full) + " " + z + " minecraft:stone_bricks");
            }
            cmd("jjk reset");
            cmd("time set 13000");
            cmd("jjk technique jjkcraft:limitless");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("jjk debug burnout 0");
            cmd("tp @s " + X + " " + Y + " " + Z + " -90 6");
            mc.options.setCameraType(FRONT);
        });
        add(16, () -> log("SMOKE counters: CE " + data(mc).ce));

        // ------------------------------------------------------------ Simple Domain
        Vec3 c0 = new Vec3(X, Y, Z);
        Vec3 front34 = new Vec3(X + 3.4, Y + 2.1, Z + 2.0), side = new Vec3(X - 0.3, Y + 1.0, Z + 4.4);
        Vec3 far = new Vec3(X + 15.5, Y + 6.0, Z + 12.5), back = new Vec3(X - 3.2, Y + 2.0, Z - 1.2);
        cam(mc, front34, c0.add(0, 0.5, 0));
        press("n", false);
        add(2, () -> shot("70a_sd_open"));
        add(12, () -> {
            check(data(mc).simpleDomainOn, "simple domain on");
            log("SMOKE counters: simple domain speed attribute " + mc.player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
            shot("70b_sd_front34");
        });
        uncam(mc);
        cam(mc, side, c0.add(0, 0.6, 0));
        add(2, () -> shot("70c_sd_side"));
        uncam(mc);
        cam(mc, far, c0.add(0, 0.6, 0));
        add(2, () -> shot("70d_sd_far20"));
        uncam(mc);
        add(2, () -> { mc.options.setCameraType(BACK); mc.player.setXRot(28); mc.player.xRotO = 28; });
        add(4, () -> shot("70e_sd_back_hud"));
        add(2, () -> { mc.options.setCameraType(FP); mc.player.setXRot(58); mc.player.xRotO = 58; });
        add(4, () -> shot("70f_sd_first_person"));
        add(2, () -> { mc.player.setXRot(6); mc.player.xRotO = 6; });
        // an arrow fired into the field: struck away at its edge
        cam(mc, new Vec3(X + 1.8, Y + 1.5, Z + 4.6), c0.add(1.8, 0.9, 0));
        add(2, () -> cmd("summon minecraft:arrow " + (X + 6.5) + " " + (Y + 1.3) + " " + (Z + 0.1) + " {Motion:[-1.1d,0.0d,0.0d],NoGravity:1b}"));
        add(4, () -> shot("70g_sd_arrow_struck"));
        add(3, () -> shot("70h_sd_arrow_after"));
        uncam(mc);
        // a training dummy standing in the field: the edge lights toward it, a ripple at its feet
        add(2, () -> cmd("summon jjkcraft:training_dummy " + (X + 1.3) + " " + Y + " " + (Z - 0.9) + " {Rotation:[90.0f,0.0f]}"));
        cam(mc, front34, c0.add(0.4, 0.5, -0.3));
        add(6, () -> shot("70i_sd_intruder"));
        // a technique projectile from the dummy: cut in half at the edge (a mob's hit is nothing on peaceful: easy)
        add(1, () -> { cmd("difficulty easy"); cmd("jjk debug counter strike blue 4"); });
        add(3, () -> { shot("70j_sd_cut"); cmd("difficulty peaceful"); });
        uncam(mc);
        add(8, () -> cmd("kill @e[type=jjkcraft:training_dummy]"));
        // on the half-step slope: the field drapes over the slabs and blocks
        add(4, () -> cmd("tp @s " + X + " " + (Y + 1) + " " + (Z + 8.5) + " -90 6"));
        cam(mc, new Vec3(X + 3.2, Y + 3.0, Z + 6.0), new Vec3(X, Y + 1.2, Z + 8.5));
        add(6, () -> shot("70k_sd_slope_front34"));
        uncam(mc);
        cam(mc, new Vec3(X + 4.6, Y + 2.2, Z + 8.5), new Vec3(X, Y + 1.3, Z + 8.5));
        add(2, () -> shot("70l_sd_slope_side"));
        uncam(mc);
        // daylight readability
        add(2, () -> { cmd("time set 6000"); cmd("tp @s " + X + " " + Y + " " + Z + " -90 6"); });
        cam(mc, front34, c0.add(0, 0.5, 0));
        add(6, () -> shot("70m_sd_day"));
        uncam(mc);
        cam(mc, far, c0.add(0, 0.6, 0));
        add(2, () -> shot("70n_sd_day_far20"));
        uncam(mc);
        add(2, () -> cmd("time set 13000"));
        // off: the field folds in
        cam(mc, front34, c0.add(0, 0.5, 0));
        press("n", false);
        add(2, () -> shot("70o_sd_close"));
        uncam(mc);
        add(8, () -> check(!data(mc).simpleDomainOn, "simple domain off"));

        // ------------------------------------------------------------ Domain Amplification
        Vec3 near34 = new Vec3(X + 2.4, Y + 1.7, Z + 1.3), chest = c0.add(0, 1.0, 0);
        add(2, () -> cmd("jjk debug ce 100"));
        cam(mc, near34, chest);
        press("n", true);
        add(3, () -> shot("71a_amp_coat"));
        add(12, () -> { check(data(mc).amplificationOn, "amplification on"); shot("71b_amp_front34"); });
        uncam(mc);
        cam(mc, new Vec3(X - 0.2, Y + 1.5, Z + 3.0), chest);
        add(2, () -> shot("71c_amp_side"));
        uncam(mc);
        cam(mc, back, chest);
        add(2, () -> shot("71d_amp_back"));
        uncam(mc);
        cam(mc, far, chest);
        add(2, () -> shot("71e_amp_far20"));
        uncam(mc);
        add(2, () -> { mc.options.setCameraType(BACK); mc.player.setXRot(10); mc.player.xRotO = 10; });
        add(4, () -> shot("71f_amp_back_hud"));
        // a technique strike from a dummy beside the player: nullified on the body
        add(2, () -> cmd("summon jjkcraft:training_dummy " + (X + 2.2) + " " + Y + " " + (Z + 2.4) + " {Rotation:[135.0f,0.0f]}"));
        cam(mc, new Vec3(X + 3.4, Y + 1.8, Z - 1.6), c0.add(0.6, 1.0, 0.6));
        float[] hp = new float[1];
        add(4, () -> { hp[0] = mc.player.getHealth(); cmd("jjk debug counter strike blue 6"); });
        add(2, () -> shot("71g_amp_nullify"));
        add(4, () -> {
            check(mc.player.getHealth() >= hp[0], "amplification nullified the technique strike (hp " + hp[0] + " -> " + mc.player.getHealth() + ")");
            shot("71h_amp_nullify_after");
        });
        uncam(mc);
        // Infinity on the dummy: an amplified blow goes through it, a plain one does not
        add(2, () -> {
            cmd("jjk debug counter infinity_dummy");
            cmd("tp @s " + (X + 2.2) + " " + Y + " " + (Z + 0.6) + " 0 10");
        });
        add(10, () -> {
            mc.options.setCameraType(BACK);
            attack(mc);
        });
        add(4, () -> shot("71i_amp_through_infinity"));
        press("n", true);
        add(10, () -> { check(!data(mc).amplificationOn, "amplification off"); attack(mc); });
        add(4, () -> shot("71j_infinity_stops_plain_blow"));
        add(10, () -> {
            cmd("kill @e[type=jjkcraft:training_dummy]");
            cmd("tp @s " + X + " " + Y + " " + Z + " -90 6");
            mc.options.setCameraType(FRONT);
        });

        // ------------------------------------------------------------ Reverse Cursed Technique
        float[] h0 = new float[1];
        add(4, () -> { cmd("jjk debug ce 100"); cmd("jjk debug counter health 6"); });
        cam(mc, near34, chest);
        add(1, () -> { h0[0] = mc.player.getHealth(); CounterKeys.force("h", true); });
        when(() -> rctShown(mc), 40, () -> log("SMOKE counters ok: RCT glow shown"), "RCT glow never showed");
        add(8, () -> {
            log("SMOKE counters diag: rct glow k " + com.tylermessick.jjkcraft.client.counters.CounterFx.lastRctK + ", limbs "
                    + com.tylermessick.jjkcraft.client.counters.CounterFx.lastRctSegs + ", cinematic " + com.tylermessick.jjkcraft.client.cinematic.CinematicDirector.active()
                    + ", camera " + mc.getCameraEntity());
            shot("72a_rct_front34");
        });
        uncam(mc);
        cam(mc, new Vec3(X - 0.2, Y + 1.5, Z + 3.0), chest);
        add(2, () -> shot("72b_rct_side"));
        uncam(mc);
        cam(mc, far, chest);
        add(2, () -> shot("72c_rct_far20"));
        uncam(mc);
        add(2, () -> { mc.options.setCameraType(BACK); mc.player.setXRot(10); mc.player.xRotO = 10; });
        add(4, () -> {
            check(mc.player.getHealth() > h0[0] + 1, "RCT healed from " + h0[0] + " to " + mc.player.getHealth());
            shot("72d_rct_back_hud");
            CounterKeys.force("h", false);
        });
        // fatigue lock
        add(6, () -> { cmd("jjk debug counter fatigue 59"); cmd("jjk debug counter health 6"); });
        cam(mc, near34, chest);
        add(1, () -> CounterKeys.force("h", true));
        when(() -> data(mc).rctLockUntil > mc.level.getGameTime(), 70,
                () -> { log("SMOKE counters ok: RCT locked at fatigue " + data(mc).rctFatigue); }, "RCT never locked");
        add(4, () -> shot("72e_rct_lock"));
        add(2, () -> CounterKeys.force("h", false));
        uncam(mc);
        add(2, () -> mc.options.setCameraType(BACK));
        add(6, () -> shot("72f_rct_lock_hud"));
        add(2, () -> cmd("jjk debug counter fatigue 0"));
        // cleanse (tap H)
        add(4, () -> {
            cmd("effect give @s minecraft:poison 30 1");
            cmd("effect give @s minecraft:slowness 30 1");
            cmd("effect give @s minecraft:wither 30 0");
            cmd("jjk debug ce 100");
        });
        cam(mc, near34, chest);
        add(2, () -> CounterKeys.force("h", true));
        add(2, () -> CounterKeys.force("h", false));
        add(5, () -> shot("72g_rct_cleanse"));
        add(8, () -> {
            check(!mc.player.hasEffect(MobEffects.POISON) && !mc.player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                    && !mc.player.hasEffect(MobEffects.WITHER), "cleanse removed poison, slowness, wither");
            shot("72h_rct_cleanse_end");
        });
        // burnout clear (Left Alt + H)
        add(2, () -> { cmd("jjk debug burnout 600"); cmd("jjk debug ce 100"); });
        add(6, () -> { CounterKeys.force("alt", true); CounterKeys.force("h", true); });
        add(2, () -> { CounterKeys.force("h", false); CounterKeys.force("alt", false); });
        add(4, () -> shot("72i_rct_reset"));
        uncam(mc);
        add(8, () -> check(data(mc).burnoutUntil <= mc.level.getGameTime() + 2, "burnout cleared"));
        // output RCT on a tamed wolf in front
        float[] w0 = new float[1];
        add(4, () -> { cmd("jjk debug ce 100"); cmd("jjk debug counter ally"); });
        add(8, () -> {
            Wolf w = wolf(mc);
            if (w == null) {
                log("SMOKE FAIL counters: no ally wolf");
                return;
            }
            w0[0] = w.getHealth();
            Vec3 c = w.position().add(0, w.getBbHeight() * 0.5, 0);
            Vec3 eye = mc.player.getEyePosition();
            float pitch = (float) -Math.toDegrees(Math.atan2(c.y - eye.y, Math.hypot(c.x - eye.x, c.z - eye.z)));
            mc.player.setXRot(pitch);
            mc.player.xRotO = pitch;
            CounterKeys.force("h", true);
        });
        cam(mc, new Vec3(X + 1.2, Y + 1.6, Z + 3.6), c0.add(1.1, 0.7, 0));
        add(10, () -> shot("72j_rct_ally_side"));
        uncam(mc);
        add(2, () -> mc.options.setCameraType(BACK));
        add(4, () -> shot("72k_rct_ally_back"));
        add(4, () -> {
            Wolf w = wolf(mc);
            check(w != null && w.getHealth() > w0[0], "output RCT healed the ally from " + w0[0] + " to " + (w == null ? -1 : w.getHealth()));
            CounterKeys.force("h", false);
        });
        add(4, () -> cmd("kill @e[type=minecraft:wolf]"));

        // ------------------------------------------------------------ refusal under the unlock grade
        int[] rej = new int[1];
        add(2, () -> { cmd("jjk debug grade 0"); rej[0] = CastClient.REJECTED.size(); });
        press("n", false);
        add(8, () -> {
            var r = CastClient.REJECTED;
            check(r.size() > rej[0] && r.get(r.size() - 1).equals("n:simple_domain:LOCKED"), "Simple Domain refused at Grade 4: " + r);
        });

        // leave the scene as the next section expects it
        add(4, () -> {
            CounterKeys.force("h", false);
            CounterKeys.force("n", false);
            CounterKeys.force("alt", false);
            mc.options.setCameraType(FP);
            mc.options.hideGui = false;
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:limitless");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("effect clear @s");
            cmd("time set 13000");
            cmd("tp @s 20 -60 0 -90 0");
            log("SMOKE counters: end");
        });
    }

    /** Runs {@code act} on the first tick (of {@code max}) that {@code cond} holds; logs a failure if it never does. */
    static void when(java.util.function.BooleanSupplier cond, int max, Runnable act, String fail) {
        boolean[] done = {false};
        for (int k = 0; k < max; k++) {
            add(1, () -> {
                if (!done[0] && cond.getAsBoolean()) {
                    done[0] = true;
                    act.run();
                }
            });
        }
        add(0, () -> {
            if (!done[0]) log("SMOKE FAIL counters: " + fail);
        });
    }

    static boolean rctShown(Minecraft mc) {
        var ts = com.tylermessick.jjkcraft.client.ClientNet.tracked(mc.player.getId());
        return ts != null && (ts.flags() & com.tylermessick.jjkcraft.net.TrackedState.RCT) != 0;
    }

    static SorcererData data(Minecraft mc) {
        return mc.player.getData(ModAttachments.SORCERER);
    }

    static void check(boolean ok, String what) {
        log(ok ? "SMOKE counters ok: " + what : "SMOKE FAIL counters: " + what);
    }

    /** Taps N (with Left Alt for Amplification) for two ticks. */
    static void press(String key, boolean alt) {
        add(2, () -> { if (alt) CounterKeys.force("alt", true); CounterKeys.force(key, true); });
        add(1, () -> { CounterKeys.force(key, false); CounterKeys.force("alt", false); });
    }

    static void attack(Minecraft mc) {
        List<TrainingDummy> l = mc.level.getEntitiesOfClass(TrainingDummy.class, mc.player.getBoundingBox().inflate(6));
        if (l.isEmpty()) {
            log("SMOKE FAIL counters: no dummy to hit");
            return;
        }
        mc.gameMode.attack(mc.player, l.get(0));
        mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    static Wolf wolf(Minecraft mc) {
        List<Wolf> l = mc.level.getEntitiesOfClass(Wolf.class, mc.player.getBoundingBox().inflate(6));
        return l.isEmpty() ? null : l.get(0);
    }

    /**
     * Moves the view to an invisible armor stand at (x, y, z) looking at {@code at}: the player is drawn whole, seen from
     * there. The stand is summoned with its facing; the view switches once the client has it.
     */
    static void standCam(Minecraft mc, double x, double y, double z, Vec3 at) {
        double dx = at.x - x, dy = at.y - y, dz = at.z - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        add(3, () -> cmd(String.format(java.util.Locale.ROOT,
                "summon minecraft:armor_stand %.3f %.3f %.3f {Invisible:1b,Marker:1b,NoGravity:1b,Tags:[\"jjk_cam\"],Rotation:[%.2ff,%.2ff]}",
                x, y, z, yaw, pitch)));
        add(1, () -> {
            List<ArmorStand> l = mc.level.getEntitiesOfClass(ArmorStand.class, new AABB(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1));
            ArmorStand st = l.stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(x, y, z))).orElse(null);
            if (st == null) {
                log("SMOKE FAIL counters: camera stand not found");
                return;
            }
            st.setYRot(yaw);
            st.yRotO = yaw;
            st.setXRot(pitch);
            st.xRotO = pitch;
            mc.options.setCameraType(FP);
            mc.setCameraEntity(st);
        });
    }

    static void endCam(Minecraft mc) {
        add(1, () -> {
            mc.setCameraEntity(mc.player);
            cmd("kill @e[type=minecraft:armor_stand,tag=jjk_cam]");
        });
    }

    /** A clean view from a stand at {@code pos} looking at {@code at}: HUD hidden. */
    static void cam(Minecraft mc, Vec3 pos, Vec3 at) {
        standCam(mc, pos.x, pos.y, pos.z, at);
        add(1, () -> mc.options.hideGui = true);
    }

    static void uncam(Minecraft mc) {
        endCam(mc);
        add(1, () -> mc.options.hideGui = false);
    }
}
