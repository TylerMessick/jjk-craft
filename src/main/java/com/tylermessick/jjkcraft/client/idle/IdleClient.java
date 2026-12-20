package com.tylermessick.jjkcraft.client.idle;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.idle.IdleEntities;
import com.tylermessick.jjkcraft.move.idle.ItFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Idle Transfiguration client: GeckoLib renderers for the Transfigured Human and the Soul Isomer, and Body Repel's
 * wing glide for the local player (the client moves its own player): while the it_form wings follow it and it falls,
 * the fall is held to a slow glide that drifts forward.
 */
public final class IdleClient {
    private IdleClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> {
            e.registerEntityRenderer(IdleEntities.TRANSFIGURED_HUMAN.get(), TransfiguredHumanRenderer::new);
            e.registerEntityRenderer(IdleEntities.SOUL_ISOMER.get(), SoulIsomerRenderer::new);
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> glide());
    }

    static final double GLIDE_FALL = 0.06;

    private static void glide() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || p.onGround() || p.isInWater() || p.getAbilities().flying) return;
        boolean wings = false;
        for (SpellFx fx : mc.level.getEntitiesOfClass(SpellFx.class, p.getBoundingBox().inflate(2))) {
            if (ItFx.FORM.equals(fx.kind()) && fx.style() == 2 && fx.followId() == p.getId()) { wings = true; break; }
        }
        if (!wings) return;
        Vec3 v = p.getDeltaMovement();
        if (v.y < -GLIDE_FALL) {
            Vec3 fwd = Vec3.directionFromRotation(0, p.getYRot()).scale(0.035);
            p.setDeltaMovement(v.x * 0.98 + fwd.x, -GLIDE_FALL, v.z * 0.98 + fwd.z);
        }
    }

    static {
        JjkCraft.LOG.debug("idle transfiguration client loaded");
    }
}
