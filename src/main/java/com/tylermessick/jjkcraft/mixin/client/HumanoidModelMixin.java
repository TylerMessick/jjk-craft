package com.tylermessick.jjkcraft.mixin.client;

import com.tylermessick.jjkcraft.client.tenshadows.TenShadowsClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ten Shadows: a player hanging from the Nue gets the hanging pose on the vanilla model (Epic Fight's own model plays
 *  the nue_hang clip). Runs before PlayerModel copies the limbs onto its sleeves and trousers. */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void jjkcraft$nueHang(T entity, float limbSwing, float limbSwingAmount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        TenShadowsClient.hangPose((HumanoidModel<?>) (Object) this, entity, age);
    }
}
