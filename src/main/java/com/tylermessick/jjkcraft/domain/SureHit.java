package com.tylermessick.jjkcraft.domain;

import com.google.gson.JsonElement;
import net.minecraft.world.entity.LivingEntity;

import java.util.Map;

/**
 * A domain's sure-hit (domain.sure_hit.executor). The core calls start once at ACTIVE, apply every interval_t for each
 * occupant that no counter blocks, tick every tick, and stop at COLLAPSE (undo anything still applied).
 */
public interface SureHit {
    default void start(DomainView d, Map<String, JsonElement> params) {}

    void apply(DomainView d, LivingEntity occupant, Map<String, JsonElement> params);

    default void tick(DomainView d, Map<String, JsonElement> params) {}

    default void stop(DomainView d, Map<String, JsonElement> params) {}
}
