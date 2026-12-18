package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.cast.CastClient;
import com.tylermessick.jjkcraft.client.domain.ClientClash;
import com.tylermessick.jjkcraft.client.domain.ClientDomainState;
import com.tylermessick.jjkcraft.client.domain.DomainClient;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.entity.domain.BarrierEntity;
import com.tylermessick.jjkcraft.net.S2CDomainState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * Domain core section (m3-core): Unlimited Void expanded with the real key (hold G) at yaw 0 and at yaw 135 over
 * marked terrain with a dummy and a pig caught inside; the barrier seen and hit from outside (a dummy's domain) and
 * broken; collapse and return to the entry spots; burnout on the technique bar and the gem; Chimera Shadow Garden in
 * place; a clash against a server-driven dummy caster pressed on the beat. Shots are 7x_dom_* and 8x_dom_*.
 */
final class SmokeDomains {
    private SmokeDomains() {}

    /** The arena: flat ground far from the other sections, with coloured posts and a stepped mound to read the copy. */
    static final int AX = 300, AZ = 0, GY = -60;
    private static final Vec3[] entry = new Vec3[3];

    static void scene(Minecraft mc) {
        add(10, () -> {
            cmd("jjk domain endall");
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:limitless");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("jjk debug burnout 0");
            cmd("time set 6000");
            cmd("difficulty peaceful");
            cmd("tp @s " + AX + " " + GY + " " + AZ + " 0 6");
        });
        add(10, () -> {
            // the arena: posts at known offsets, a stepped mound ahead, a wall behind
            cmd("fill " + (AX - 30) + " " + GY + " " + (AZ - 30) + " " + (AX + 30) + " " + (GY + 12) + " " + (AZ + 30) + " minecraft:air");
            for (int i = 0; i < 4; i++)
                cmd("fill " + (AX - 3 + i) + " " + (GY + i) + " " + (AZ + 7 + i) + " " + (AX + 3 - i) + " " + (GY + i) + " " + (AZ + 12) + " minecraft:mossy_cobblestone");
            cmd("fill " + (AX + 8) + " " + GY + " " + (AZ - 2) + " " + (AX + 8) + " " + (GY + 3) + " " + (AZ + 2) + " minecraft:red_wool");
            cmd("fill " + (AX - 8) + " " + GY + " " + (AZ - 2) + " " + (AX - 8) + " " + (GY + 3) + " " + (AZ + 2) + " minecraft:blue_wool");
            cmd("fill " + (AX - 1) + " " + GY + " " + (AZ - 9) + " " + (AX + 1) + " " + (GY + 5) + " " + (AZ - 9) + " minecraft:gold_block");
            cmd("kill @e[type=minecraft:pig]");
            cmd("kill @e[type=jjkcraft:training_dummy]");
        });
        add(10, () -> {
            cmd("summon jjkcraft:training_dummy " + (AX + 0.5) + " " + GY + " " + (AZ + 4.5) + " {Rotation:[180.0f,0.0f]}");
            cmd("summon minecraft:pig " + (AX + 4.5) + " " + GY + " " + (AZ + 3.5) + " {NoAI:1b,Rotation:[120.0f,0.0f]}");
            cmd("summon minecraft:pig " + (AX + 40.5) + " " + GY + " " + (AZ + 0.5) + " {NoAI:1b}");
            mc.options.setCameraType(FRONT);
        });
        add(20, () -> {
            entry[0] = mc.player.position();
            log("SMOKE dom: gem before cast, ce " + mc.player.getData(ModAttachments.SORCERER).ce);
            shot("70_dom_gem_castable");
        });
        expand(mc, "71", "yaw0", FRONT);
        add(10, () -> {
            mc.options.setCameraType(FP);
            cmd("jjk domain time 40");
        });
        add(70, () -> {
            boolean back = mc.level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD);
            double off = entry[0] == null ? -1 : mc.player.position().distanceTo(entry[0]);
            log(back && off < 1.5 ? "SMOKE dom: returned to entry (off " + String.format("%.2f", off) + ")"
                    : "SMOKE FAIL dom: not returned (dim " + mc.level.dimension().location() + ", off " + off + ")");
            int pigs = mc.level.getEntitiesOfClass(net.minecraft.world.entity.animal.Pig.class, mc.player.getBoundingBox().inflate(12)).size();
            log("SMOKE dom: pigs near the entry after collapse " + pigs);
            shot("72_dom_returned_burnout");
        });
        add(4, () -> {
            boolean burnt = mc.player.getData(ModAttachments.SORCERER).burnedOut(mc.level.getGameTime());
            log(burnt ? "SMOKE dom: burnout after collapse" : "SMOKE FAIL dom: no burnout after collapse");
        });
        // a refused cast during burnout
        add(2, () -> com.tylermessick.jjkcraft.client.cast.CastKeys.force("x", true));
        add(2, () -> com.tylermessick.jjkcraft.client.cast.CastKeys.force("x", false));
        add(10, () -> {
            var rej = CastClient.REJECTED;
            log(!rej.isEmpty() && rej.get(rej.size() - 1).endsWith("BURNOUT") ? "SMOKE refused ok " + rej.get(rej.size() - 1)
                    : "SMOKE FAIL dom: Blue during burnout was not refused with BURNOUT: " + rej);
            shot("73_dom_burnout_refused");
        });

        // ---- the same expansion at an angle, standing on the mound's slope
        add(6, () -> {
            cmd("jjk debug burnout 0");
            cmd("jjk debug ce 100");
            cmd("tp @s " + (AX + 0.5) + " " + (GY + 1) + " " + (AZ + 7.5) + " 135 10");
        });
        add(10, () -> entry[1] = mc.player.position());
        expand(mc, "74", "yaw135", BACK);
        add(4, () -> cmd("jjk domain end"));
        add(40, () -> {
            double off = entry[1] == null ? -1 : mc.player.position().distanceTo(entry[1]);
            log(off >= 0 && off < 1.5 ? "SMOKE dom: angled cast returned (off " + String.format("%.2f", off) + ")" : "SMOKE FAIL dom: angled cast not returned, off " + off);
            cmd("jjk debug burnout 0");
        });

        // ---- the barrier from outside: a dummy expands Unlimited Void 22 blocks away; walk up, hit it, break it
        add(4, () -> {
            cmd("tp @s " + (AX + 0.5) + " " + GY + " " + (AZ - 22.5) + " 0 0");
            mc.options.setCameraType(FP);
        });
        add(6, () -> cmd("jjk domain dummy unlimited_void 4 " + (AX + 0.5) + " " + GY + " " + (AZ + 0.5) + " 180"));
        add(8, () -> shot("75_dom_barrier_building_outside"));
        add(30, () -> {
            BarrierEntity b = barrier(mc, false);
            log(b != null ? "SMOKE dom: outer barrier seen, r " + b.radius() + " phase " + b.phase() : "SMOKE FAIL dom: no outer barrier in the world");
            shot("76_dom_barrier_outside");
        });
        add(4, () -> {
            BarrierEntity b = barrier(mc, false);
            if (b == null) return;
            // just outside the shell, looking at its centre
            Vec3 c = b.position();
            double r = b.radius() + 1.4;
            cmd("tp @s " + c.x + " " + GY + " " + (c.z - r) + " 0 10");
        });
        for (int i = 0; i < 3; i++) {
            add(12, () -> {
                boolean hit = DomainClient.swingAtBarrier();
                mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                log(hit ? "SMOKE dom: swing hit the barrier" : "SMOKE FAIL dom: swing missed the barrier");
            });
        }
        add(4, () -> {
            BarrierEntity b = barrier(mc, false);
            log(b != null && b.hpFraction() < 1f ? "SMOKE dom: barrier hp " + String.format("%.3f", b.hpFraction()) : "SMOKE FAIL dom: barrier took no damage");
            shot("77_dom_barrier_hit");
        });
        add(2, () -> cmd("jjk domain barrier outer 200"));
        add(3, () -> shot("78_dom_barrier_broken"));
        add(30, () -> {
            log(barrier(mc, false) == null ? "SMOKE dom: barrier gone after breaking" : "SMOKE FAIL dom: barrier still there");
            cmd("kill @e[type=jjkcraft:training_dummy]");
        });

        // ---- Chimera Shadow Garden: incomplete, in place, no barrier
        add(6, () -> {
            cmd("jjk technique jjkcraft:ten_shadows");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("jjk debug burnout 0");
            cmd("tp @s " + AX + " " + GY + " " + AZ + " -40 12");
            cmd("summon jjkcraft:training_dummy " + (AX - 3.5) + " " + GY + " " + (AZ + 5.5) + " {Rotation:[140.0f,0.0f]}");
            mc.options.setCameraType(BACK);
        });
        add(10, () -> DomainClient.forceHold = true);
        add(6, () -> shot("79_dom_csg_sign"));
        add(16, () -> {
            DomainClient.forceHold = false;
            log("SMOKE dom: CSG phase " + phaseName() + " in " + mc.level.dimension().location());
            if (ClientDomainState.phase < S2CDomainState.BUILDING) log("SMOKE FAIL dom: Chimera Shadow Garden did not expand");
        });
        add(24, () -> shot("80_dom_csg_active"));
        add(4, () -> cmd("jjk domain end"));
        add(30, () -> {
            cmd("kill @e[type=jjkcraft:training_dummy]");
            cmd("jjk technique jjkcraft:limitless");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("jjk debug burnout 0");
        });

        // ---- clash: the player expands, a Grade 3 dummy counter-expands 10 blocks away 3 ticks later
        add(6, () -> {
            cmd("tp @s " + AX + " " + GY + " " + (AZ - 5) + " 0 4");
            mc.options.setCameraType(FP);
            DomainClient.autoClash = true;
            DomainClient.autoClashOffset = 0;
        });
        add(3, () -> DomainClient.forceHold = true);
        add(4, () -> cmd("jjk domain dummy unlimited_void 1 " + (AX + 0.5) + " " + GY + " " + (AZ + 5.5) + " 180"));
        add(14, () -> {
            log(ClientClash.running() ? "SMOKE dom: clash started" : "SMOKE FAIL dom: no clash started");
            shot("81_dom_clash_start");
        });
        add(27, () -> shot("82_dom_clash_mid"));
        add(6, () -> shot("83_dom_clash_beat"));
        // wait for the result (the edge, or the timeout at beat 12 + 9t), shoot it 3 ticks after it lands
        boolean[] resultShot = new boolean[1];
        for (int i = 0; i < 24; i++) {
            add(4, () -> {
                var s = ClientClash.state();
                if (resultShot[0] || s == null || s.winner() < 0) return;
                if (mc.level.getGameTime() - ClientClash.endedAt < 3) return;
                resultShot[0] = true;
                log("SMOKE dom: clash presses " + DomainClient.clashPresses + " results " + ClientClash.RESULTS);
                shot("84_dom_clash_result");
            });
        }
        add(2, () -> {
            if (!resultShot[0]) log("SMOKE FAIL dom: clash did not resolve, state " + ClientClash.state());
        });
        add(30, () -> {
            DomainClient.forceHold = false;
            DomainClient.autoClash = false;
            log("SMOKE dom: after the clash phase " + phaseName() + " in " + mc.level.dimension().location());
            shot("85_dom_clash_winner_inside");
        });
        add(4, () -> cmd("jjk domain endall"));
        add(40, () -> {
            cmd("kill @e[type=jjkcraft:training_dummy]");
            cmd("kill @e[type=minecraft:pig]");
            cmd("jjk debug burnout 0");
            cmd("time set 13000");
            log("SMOKE dom: section done, in " + mc.level.dimension().location());
        });
    }

    /** Holds G through the cast, shoots the sign, the build and the inside; checks the move started and the cell. */
    private static void expand(Minecraft mc, String n, String tag, net.minecraft.client.CameraType cam) {
        int[] before = new int[1];
        add(2, () -> {
            mc.options.setCameraType(cam);
            before[0] = CastClient.startedCount;
            DomainClient.forceHold = true;
            log("SMOKE dom: hold G (" + tag + ", yaw " + Math.round(mc.player.getYRot()) + ")");
        });
        add(6, () -> shot(n + "a_dom_sign_" + tag));
        add(10, () -> {
            boolean ok = CastClient.startedCount > before[0] && "domain_expansion".equals(CastClient.lastStarted);
            log(ok ? "SMOKE cast ok domain_expansion" : "SMOKE FAIL dom: domain_expansion did not start; refusals " + CastClient.REJECTED);
            shot(n + "b_dom_building_" + tag);
        });
        add(24, () -> {
            DomainClient.forceHold = false;
            boolean inCell = mc.level.dimension().location().toString().equals("jjkcraft:domain");
            log((inCell ? "SMOKE dom: inside the domain cell at " : "SMOKE FAIL dom: not in the domain dimension at ")
                    + mc.player.blockPosition() + " phase " + phaseName());
            shot(n + "c_dom_active_" + tag);
        });
        add(4, () -> {
            mc.options.setCameraType(FP);
            int caught = 0;
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof com.tylermessick.jjkcraft.entity.TrainingDummy || e instanceof net.minecraft.world.entity.animal.Pig) caught++;
            }
            log("SMOKE dom: caught with the caster " + caught);
            shot(n + "d_dom_inside_fp_" + tag);
        });
    }

    private static BarrierEntity barrier(Minecraft mc, boolean inner) {
        for (Entity e : mc.level.entitiesForRendering()) if (e instanceof BarrierEntity b && b.inner() == inner) return b;
        return null;
    }

    private static String phaseName() {
        return com.tylermessick.jjkcraft.domain.DomainInstance.phaseName(ClientDomainState.phase);
    }
}
