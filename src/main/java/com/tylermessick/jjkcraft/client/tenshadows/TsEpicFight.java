package com.tylermessick.jjkcraft.client.tenshadows;

import com.tylermessick.jjkcraft.entity.tenshadows.Nue;
import yesman.epicfight.api.client.event.EpicFightClientEventHooks;

/**
 * Epic Fight hook for Ten Shadows (loaded only when Epic Fight is): a player hanging from the Nue is drawn with the
 * vanilla model, which gets the hanging pose from {@link TenShadowsClient#hangPose}. Epic Fight's own model keeps its
 * riding motion over any clip played on a passenger, so the hang would not show on it. Same hook Epic Fight's own
 * PlayerAnimator compat uses to hand a player back to the vanilla model.
 */
final class TsEpicFight {
    private TsEpicFight() {}

    static void register() {
        EpicFightClientEventHooks.Render.VALIDATE_PLAYER_MODEL_TO_RENDER.registerEvent(e -> {
            if (e.getPlayerPatch().getOriginal().getVehicle() instanceof Nue) e.setShouldRender(false);
        });
    }
}
