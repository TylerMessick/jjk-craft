package com.tylermessick.jjkcraft.domain;


import java.util.HashMap;
import java.util.Map;

/** Registry of sure-hit executors by name (freeze_info, free_summons, ... ). Unknown names do nothing. */
public final class SureHits {
    private SureHits() {}

    private static final Map<String, SureHit> MAP = new HashMap<>();
    public static final SureHit NONE = (d, o, p) -> {};

    public static void register(String name, SureHit s) {
        MAP.put(name, s);
    }

    public static SureHit get(String name) {
        return MAP.getOrDefault(name, NONE);
    }

    /** Called once from common setup. The domain content agent adds its executors here. */
    public static void init() {
        com.tylermessick.jjkcraft.domain.content.DomainContent.init();
    }

}
