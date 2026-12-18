package com.tylermessick.jjkcraft.client.handsign;

import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import software.bernie.geckolib.util.RenderUtil;

/** One playing hand sign: its own GeckoLib instance, so every caster's sign starts from frame 0. Client only. */
public final class HandSignAnimatable implements GeoAnimatable {
    final String clip;
    float alpha = 1f;
    private final RawAnimation anim;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    HandSignAnimatable(String clip) {
        this.clip = clip;
        this.anim = RawAnimation.begin().thenPlay(clip);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "sign", 0, state -> state.setAndContinue(anim)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public double getTick(Object object) {
        return RenderUtil.getCurrentTick();
    }
}
