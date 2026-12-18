package com.tylermessick.jjkcraft.client.spell.tenshadows;

import com.tylermessick.jjkcraft.client.spell.SpellKinds;

/** TenShadows technique: client-only drawing (SpellKinds.register calls), run in client setup. */
public final class TenShadowsKinds {
    private TenShadowsKinds() {}

    public static void register() {
        SpellKinds.register("ts_pool", TsDraw::pool);
        SpellKinds.register("ts_emerge", TsDraw::emerge);
        SpellKinds.register("dog_bite", TsDraw::bite);
        SpellKinds.register("nue_arc", TsDraw::nueArc);
        SpellKinds.register("nue_strike", TsDraw::nueStrike);
        SpellKinds.register("toad_bind", TsDraw::bind);
        SpellKinds.register("flood_wave", TsDraw::flood);
        SpellKinds.register("elephant_stomp", TsDraw::stomp);
        SpellKinds.register("st_pool", TsDraw::stPool);
        SpellKinds.register("st_rise", TsDraw::stRise);
    }
}
