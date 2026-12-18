package com.tylermessick.jjkcraft.entity.curse;

import java.util.HashMap;
import java.util.Map;

/**
 * Behaviours by ai name. The world agent supplies the defaults ({@link CurseMelee}: "melee_basic", "swarm_nip");
 * curse owners register their own. An ai name nobody registered falls back to "melee_basic", so a curse always fights;
 * "none" is an inert curse.
 */
public final class CurseBehaviors {
    private CurseBehaviors() {}

    private static final Map<String, CurseBehavior> MAP = new HashMap<>();
    public static final CurseBehavior NONE = new CurseBehavior() {};

    public static void register(String ai, CurseBehavior b) {
        MAP.put(ai, b);
    }

    public static CurseBehavior get(String ai) {
        if ("none".equals(ai)) return NONE;
        CurseBehavior b = MAP.get(ai);
        return b != null ? b : MAP.getOrDefault(CurseMelee.MELEE_BASIC, NONE);
    }

    public static boolean has(String ai) {
        return MAP.containsKey(ai);
    }

    /** Called once from mod construction: defaults first so owners may replace them. */
    public static void init() {
        CurseMelee.register();
        CursesLow.register();
        CursesHigh.register();
        FingerBearer.register();
    }
}
