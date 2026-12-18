package com.tylermessick.jjkcraft.client.domain;

import com.tylermessick.jjkcraft.entity.domain.BarrierEntity;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/** Draws a domain barrier. Owned by the domain content agent; empty until then. */
public class BarrierRenderer extends EntityRenderer<BarrierEntity> {
    public BarrierRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public boolean shouldRender(BarrierEntity e, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public ResourceLocation getTextureLocation(BarrierEntity e) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
