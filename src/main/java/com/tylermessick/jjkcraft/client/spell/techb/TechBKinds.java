package com.tylermessick.jjkcraft.client.spell.techb;

/** Client setup for the M5-b techniques' SpellFx kinds (Cursed Speech, Ratio, Boogie Woogie, Cursed Spirit Manipulation). */
public final class TechBKinds {
    private TechBKinds() {}

    public static void register() {
        SpeechKinds.register();
        RatioKinds.register();
        BoogieKinds.register();
        CsmKinds.register();
    }
}
