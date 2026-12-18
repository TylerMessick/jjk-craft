package com.tylermessick.jjkcraft.client.twoclient;

import com.tylermessick.jjkcraft.client.cast.CastKeys;
import com.tylermessick.jjkcraft.client.input.Keys;
import com.tylermessick.jjkcraft.entity.TrainingDummy;
import com.tylermessick.jjkcraft.net.TrackedState;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import static com.tylermessick.jjkcraft.client.twoclient.TwoClient.*;

/**
 * Proves the harness with what already syncs between players: B switches Infinity on, A reinforces and lands a Black
 * Flash on a training dummy (which puts A in the Zone). At three checkpoints both clients log both players' tracked
 * flags as seen from their side, and both log the Black Flash lightning and the dummy's readout as they arrive.
 * A stands at (0, -60, 0) facing the dummy at +X; B stands 4.5 blocks to the side, facing them.
 */
final class BasicsScenario implements TwoClientScenario {
    private static final String A = "smokeA", B = "smokeB";

    @Override
    public String name() {
        return "basics";
    }

    @Override
    public void script(Script s, Role role) {
        boolean a = role == Role.A;
        Minecraft mc = Minecraft.getInstance();
        s.at(0, () -> cmd("jjk awaken"));
        s.at(20, () -> {
            cmd("title @s clear");
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:limitless");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            if (a) {
                cmd("gamerule doDaylightCycle false");
                cmd("time set 6000");
                cmd("weather clear");
                cmd("kill @e[type=jjkcraft:training_dummy]");
                cmd("summon jjkcraft:training_dummy 2.6 -60 0 {Rotation:[90.0f,0.0f]}");
                cmd("tp @s 0 -60 0 -90 4");
            } else {
                cmd("tp @s 1.3 -60 -4.5 0 12");
            }
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        });
        // B: Infinity on (a tap of the Z slot); A: reinforcement on
        if (!a) {
            s.at(40, () -> CastKeys.force("z", true));
            s.at(44, () -> CastKeys.force("z", false));
        } else {
            s.at(60, () -> Keys.forceReinforce = true);
        }
        checkpoint(s, 100, "c1");
        s.expect("c1.infinity." + A, 0).expect("c1.infinity." + B, 1).expect("c1.reinforcing." + A, 1)
                .expect("c1.reinforcing." + B, 0).expect("c1.zone." + A, 0).expect("c1.zone." + B, 0);

        // A: a reinforced hit, then the attack stamp inside the window: Black Flash. Both clients are sent the lightning
        // and the dummy's readout.
        s.at(0, () -> onFx(p -> {
            Minecraft m = Minecraft.getInstance();
            if (m.level == null) return;
            if (p.kind().equals("black_flash")) {
                Entity by = m.level.getEntity(p.other()), on = m.level.getEntity(p.entity());
                String who = by instanceof Player pl ? pl.getGameProfile().getName() : String.valueOf(by);
                String what = on == null ? "?" : BuiltInRegistries.ENTITY_TYPE.getKey(on.getType()).toString();
                sync("basics.black_flash", who + ">" + what);
            } else if (p.kind().equals("dummy_bf")) {
                sync("basics.dummy_bf", fmt(p.a()) + "dmg/" + (int) p.b() + "t");
            }
        }));
        s.expect("black_flash", A + ">jjkcraft:training_dummy");
        if (a) {
            s.at(110, () -> {
                var d = mc.level.getEntitiesOfClass(TrainingDummy.class, mc.player.getBoundingBox().inflate(8));
                if (d.isEmpty()) {
                    log("TWOCLIENT FAIL no training dummy to hit");
                    return;
                }
                mc.gameMode.attack(mc.player, d.get(0));
                mc.player.swing(InteractionHand.MAIN_HAND);
            });
            s.at(112, Keys::stampAttack);
        }
        s.at(118, () -> shot("black_flash"));
        checkpoint(s, 200, "c2");
        s.expect("c2.zone." + A, 1).expect("c2.infinity." + B, 1).expect("c2.reinforcing." + A, 1);

        // A lets go of reinforcement, B switches Infinity off; A stays in the Zone (600 ticks)
        if (a) s.at(210, () -> Keys.forceReinforce = false);
        else {
            s.at(210, () -> CastKeys.force("z", true));
            s.at(214, () -> CastKeys.force("z", false));
        }
        checkpoint(s, 260, "c3");
        s.expect("c3.infinity." + B, 0).expect("c3.reinforcing." + A, 0).expect("c3.zone." + A, 1);
        s.end(280);
    }

    /** Both players' tracked flags as this client sees them, and a screenshot. */
    private static void checkpoint(Script s, int tick, String id) {
        for (String who : new String[]{A, B}) {
            s.sync(tick, id + ".infinity." + who, () -> bit(who, TrackedState.INFINITY));
            s.sync(tick, id + ".zone." + who, () -> bit(who, TrackedState.ZONE));
            s.sync(tick, id + ".reinforcing." + who, () -> bit(who, TrackedState.REINFORCING));
        }
        s.at(tick, () -> shot(id));
    }

    private static String bit(String who, int flag) {
        int f = flags(who);
        return f < 0 ? "unseen" : (f & flag) != 0 ? "1" : "0";
    }
}
