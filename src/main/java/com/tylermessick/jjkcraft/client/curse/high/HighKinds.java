package com.tylermessick.jjkcraft.client.curse.high;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** SpellFx kinds of the Grade 2, Grade 1 and Special curses (drawn by {@link HighDraw}). */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HighKinds {
    private HighKinds() {}

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent e) {
        e.enqueueWork(HighKinds::register);
    }

    public static void register() {
        SpellKinds.register("ch_smear", HighDraw::smear);
        SpellKinds.register("ch_rope", HighDraw::rope);
        SpellKinds.register("ch_wail", HighDraw::wail);
        SpellKinds.register("ch_pool", HighDraw::pool);
        SpellKinds.register("ch_rail", HighDraw::rails);
        SpellKinds.register("ch_train", HighDraw::train);
        SpellKinds.register("ch_derail", HighDraw::derail);
        SpellKinds.register("ch_vortex", HighDraw::vortex);
        SpellKinds.register("ch_sink", HighDraw::sink);
        SpellKinds.register("ch_bind", HighDraw::bind);
        SpellKinds.register("ch_song", HighDraw::song);
        SpellKinds.register("ch_doll", HighDraw::doll);
        SpellKinds.register("ch_fog", HighDraw::fog);
        SpellKinds.register("ch_needle", HighDraw::needle);
        SpellKinds.register("ch_thread", HighDraw::thread);
        SpellKinds.register("ch_prism_line", HighDraw::prismLine);
        SpellKinds.register("ch_shard", HighDraw::shard);
        SpellKinds.register("ch_suction", HighDraw::suction);
        SpellKinds.register("ch_burrow", HighDraw::burrow);
        SpellKinds.register("ch_shock", HighDraw::shock);
        SpellKinds.register("ch_toll", HighDraw::toll);
        SpellKinds.register("ch_hand", HighDraw::hands);
        SpellKinds.register("ch_clay", HighDraw::clay);
        SpellKinds.register("ch_clay_shell", HighDraw::clayShell);
        SpellKinds.register("ch_heat", HighDraw::heat);
        SpellKinds.register("ch_fruit", HighDraw::fruit);
        SpellKinds.register("ch_rot", HighDraw::rot);
        SpellKinds.register("ch_root", HighDraw::roots);
        SpellKinds.register("ch_spores", HighDraw::spores);
        SpellKinds.register("ch_petal", HighDraw::petal);
        SpellKinds.register("ch_beam", HighDraw::beam);
        SpellKinds.register("ch_phantom", HighDraw::phantom);
        SpellKinds.register("ch_veil", HighDraw::veil);
        SpellKinds.register("ch_gaze", HighDraw::gaze);
        SpellKinds.register("ch_rubble", HighDraw::rubble);
        SpellKinds.register("ch_phase", HighDraw::phase);
        SpellKinds.register("ch_aura", HighDraw::aura);
    }
}
