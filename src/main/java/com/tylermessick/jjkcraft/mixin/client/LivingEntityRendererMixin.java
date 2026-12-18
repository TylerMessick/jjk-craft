package com.tylermessick.jjkcraft.mixin.client;

import com.tylermessick.jjkcraft.client.fx.ClientFx;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hitstop rule: the target flashes white for one frame on a heavy hit. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "getWhiteOverlayProgress", at = @At("HEAD"), cancellable = true)
    private void jjkcraft$flash(LivingEntity entity, float partial, CallbackInfoReturnable<Float> cir) {
        float f = ClientFx.whiteFlash(entity);
        if (f > 0) cir.setReturnValue(f);
    }
}
