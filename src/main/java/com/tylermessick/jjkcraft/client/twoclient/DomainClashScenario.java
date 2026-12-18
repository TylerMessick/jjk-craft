package com.tylermessick.jjkcraft.client.twoclient;

import com.tylermessick.jjkcraft.client.domain.ClientClash;
import com.tylermessick.jjkcraft.client.domain.ClientDomainState;
import com.tylermessick.jjkcraft.client.domain.DomainClient;
import com.tylermessick.jjkcraft.domain.DomainInstance;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import static com.tylermessick.jjkcraft.client.twoclient.TwoClient.*;

/**
 * M3 exit test: a two-player Domain Clash resolves the same on both clients. A (Special, mastery 5: refinement 23)
 * and B (Grade 1: refinement 16) both expand Unlimited Void 3 ticks apart, 8 blocks from each other, and both press
 * every beat (DomainClient.autoClash). A wins whatever a dropped beat or two does to the bar, so the result is
 * expected; both clients log the result as it arrives, then A's domain as each sees it (B is inside it), then both
 * back in the overworld after A ends it.
 */
final class DomainClashScenario implements TwoClientScenario {
    private static final String A = "smokeA", B = "smokeB";

    @Override
    public String name() {
        return "clash";
    }

    @Override
    public void script(Script s, Role role) {
        boolean a = role == Role.A;
        Minecraft mc = Minecraft.getInstance();
        s.at(0, () -> {
            cmd("jjk domain endall");
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:limitless");
            cmd(a ? "jjk debug grade 5" : "jjk debug grade 4");
            cmd("jjk debug ce 100");
            cmd("jjk debug burnout 0");
            cmd("jjk domain mastery " + (a ? 5 : 0));
            cmd(a ? "tp @s 0 -60 0 -90 4" : "tp @s 8 -60 0 90 4");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            DomainClient.autoClash = true;
            DomainClient.autoClashOffset = 0;
            ClientClash.RESULTS.clear();
        });
        s.at(10, () -> cmd("jjk debug ce 100"));
        // both expand: A first, B 3 ticks later (inside 120t and within both radii: a clash)
        s.at(40, () -> {
            if (a) DomainClient.forceHold = true;
        });
        s.at(43, () -> {
            if (!a) DomainClient.forceHold = true;
        });
        s.at(70, () -> shot("clash_running"));
        s.sync(70, "running", () -> ClientClash.running() ? "1" : "0");
        s.sync(70, "sides", () -> {
            var st = ClientClash.state();
            return st == null ? "none" : name(st.aCaster()) + "|" + name(st.bCaster()) + "|" + st.aRefinement() + "|" + st.bRefinement();
        });
        s.expect("running", "1");
        s.expect("sides", A + "|" + B + "|23|16");
        // the result is logged on arrival by ClientClash (SYNC clash.result=<winner>), and again here
        s.expect("result", A);
        s.sync(200, "winner", () -> {
            var st = ClientClash.state();
            if (st == null || st.winner() < 0) return "none";
            return st.winner() == 2 ? "tie" : name(st.winner() == 0 ? st.aCaster() : st.bCaster());
        });
        s.expect("winner", A);
        s.at(200, () -> shot("clash_result"));
        // A's domain built with B inside: both in the domain dimension, both see A as its owner
        s.at(232, () -> {
            DomainClient.forceHold = false;
            DomainClient.autoClash = false;
        });
        s.sync(240, "inside", () -> mc.level.dimension().location() + " " + DomainInstance.phaseName(ClientDomainState.phase)
                + " " + ClientDomainState.domainId + " owner=" + name(ClientDomainState.ownerEntityId));
        s.expect("inside", "jjkcraft:domain ACTIVE unlimited_void owner=" + A);
        s.at(240, () -> shot("inside_winner_domain"));
        s.at(250, () -> {
            if (a) cmd("jjk domain end");
        });
        s.sync(320, "after", () -> mc.level.dimension().location() + " " + DomainInstance.phaseName(ClientDomainState.phase));
        s.expect("after", "minecraft:overworld NONE");
        s.at(320, () -> {
            cmd("jjk debug burnout 0");
            cmd("jjk domain mastery 0");
        });
        s.end(340);
    }

    private static String name(int entityId) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(entityId);
        return e instanceof Player p ? p.getGameProfile().getName() : e == null ? "unseen" : e.getType().toShortString();
    }
}
