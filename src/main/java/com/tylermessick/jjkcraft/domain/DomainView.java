package com.tylermessick.jjkcraft.domain;

import com.tylermessick.jjkcraft.data.DomainDef;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** What a sure-hit executor may read about a running domain. Implemented by the domain core's instance class. */
public interface DomainView {
    DomainDef def();

    LivingEntity owner();

    /** The level the domain runs in now (the instance cell in jjkcraft:domain once BUILDING, the world for open types). */
    ServerLevel level();

    Vec3 center();

    float radius();

    long startTick();

    long endTick();

    /** Living occupants other than the owner. */
    List<LivingEntity> occupants();
}
