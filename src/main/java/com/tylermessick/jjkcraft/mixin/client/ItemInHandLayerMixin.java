package com.tylermessick.jjkcraft.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tylermessick.jjkcraft.client.tenshadows.TenShadowsClient;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ten Shadows: a player hanging from the Nue grips its talons with both hands raised, so the vanilla held-item layer
 *  (which draws the rider while it hangs, see TsEpicFight) draws nothing in them. */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void jjkcraft$emptyHandsOnNue(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing,
                                          float limbSwingAmount, float partial, float age, float headYaw, float headPitch, CallbackInfo ci) {
        if (TenShadowsClient.hangingFromNue(entity)) ci.cancel();
    }
}
