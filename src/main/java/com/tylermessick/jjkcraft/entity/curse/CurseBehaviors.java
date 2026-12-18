package com.tylermessick.jjkcraft.entity.curse;

import java.util.HashMap;
import java.util.Map;

/** Behaviours by ai name. The world agent supplies the defaults; curse owners register their own. */
public final class CurseBehaviors {
    private CurseBehaviors() {}

    private static final Map<String, CurseBehavior> MAP = new HashMap<>();
    public static final CurseBehavior NONE = new CurseBehavior() {};

    public static void register(String ai, CurseBehavior b) {
        MAP.put(ai, b);
    }

    public static CurseBehavior get(String ai) {
        return MAP.getOrDefault(ai, NONE);
    }

    /** Called once from common setup. */
    public static void init() {
        CursesLow.register();
        CursesHigh.register();
        FingerBearer.register();
    }
}
