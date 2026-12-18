package com.tylermessick.jjkcraft.client.counters;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.ClientNet;
import com.tylermessick.jjkcraft.client.cast.CastClient;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.input.Keys;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.net.C2SToggleState;
import com.tylermessick.jjkcraft.net.TrackedState;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Counter keys (Design tab defaults): N = Simple Domain, Left Alt + N = Domain Amplification; H held = Reverse Cursed
 * Technique (looking at an ally at Special = output RCT), H tapped = cleanse, Left Alt + H = clear burnout.
 * Tap or hold on H is decided by hold time like the technique keys (hold_threshold_t, default 6 ticks): released
 * sooner it is a tap, held that long it starts healing and stops on release.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class CounterKeys {
    private CounterKeys() {}

    // smoke scene: simulated keys (pressed edges are read once)
    private static boolean forceN, forceH, forceAlt;

    private static boolean nWas, hWas;
    private static int hHeld = -1;
    private static boolean hAlt, rctSent;

    /** Simulates a key for the smoke scene: "n", "h" or "alt". */
    public static void force(String key, boolean down) {
        switch (key) {
            case "n" -> forceN = down;
            case "h" -> forceH = down;
            case "alt" -> forceAlt = down;
            default -> {}
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) {
            nWas = hWas = rctSent = false;
            hHeld = -1;
            return;
        }
        SorcererData d = mc.player.getData(ModAttachments.SORCERER);
        noteStates(mc, d);
        // Simple Domain: no sprinting at 1 block per second (the server enforces it too)
        if (d.simpleDomainOn && mc.player.isSprinting()) mc.player.setSprinting(false);

        boolean free = mc.screen == null && !CinematicDirector.locked() && d.origin.hasCe();
        boolean alt = Keys.REINFORCE.isDown() || forceAlt;
        boolean n = free && (Keys.SIMPLE_DOMAIN.isDown() || forceN);
        boolean h = free && (Keys.RCT.isDown() || forceH);

        if (n && !nWas) send(alt ? C2SToggleState.AMPLIFICATION : C2SToggleState.SIMPLE_DOMAIN, true);
        nWas = n;

        if (h && !hWas) {
            hHeld = 0;
            hAlt = alt;
            if (hAlt) send(C2SToggleState.BURNOUT_CLEAR, true);
        } else if (h && hHeld >= 0) {
            hHeld++;
            if (!hAlt && !rctSent && hHeld >= JjkConfig.holdThreshold()) {
                rctSent = true;
                send(C2SToggleState.RCT, true);
            }
        }
        if (!h && hWas) {
            if (!hAlt) {
                if (rctSent) send(C2SToggleState.RCT, false);
                else send(C2SToggleState.RCT_CLEANSE, true);
            }
            rctSent = false;
            hHeld = -1;
        }
        hWas = h;
    }

    private static void send(int state, boolean on) {
        PacketDistributor.sendToServer(new C2SToggleState(state, on));
    }

    private static boolean sawSd, sawAmp, sawRct;

    /** Marks the counter moves as cast for the smoke scene's every-move check once the server shows them running. */
    private static void noteStates(Minecraft mc, SorcererData d) {
        if (d.simpleDomainOn && !sawSd) {
            sawSd = true;
            CastClient.STARTED.add("simple_domain");
        }
        if (d.amplificationOn && !sawAmp) {
            sawAmp = true;
            CastClient.STARTED.add("domain_amplification");
        }
        TrackedState ts = ClientNet.tracked(mc.player.getId());
        if (ts != null && (ts.flags() & TrackedState.RCT) != 0 && !sawRct) {
            sawRct = true;
            CastClient.STARTED.add("rct_heal");
        }
    }
}
