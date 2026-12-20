package com.tylermessick.jjkcraft.client.sentencing;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.move.sentencing.SentencingMoves;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import yesman.epicfight.api.client.event.EpicFightClientEventHooks;
import yesman.epicfight.client.renderer.patched.entity.PatchedEntityRenderer;
import yesman.epicfight.client.renderer.patched.entity.PatchedLivingEntityRenderer;

/** Client wiring of Deadly Sentencing: Judgeman's renderer, the hand props layer, the SpellFx kinds; the court is in TrialClient/Courtroom. */
public final class SentencingClient {
    private SentencingClient() {}

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void init(IEventBus modBus) {
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, e -> e.registerEntityRenderer(SentencingMoves.JUDGEMAN.get(), JudgemanRenderer::new));
        modBus.addListener(FMLClientSetupEvent.class, e -> e.enqueueWork(SentencingKinds::register));
        EpicFightClientEventHooks.Registry.MODIFY_PATCHED_ENTITY.registerEvent(event -> {
            try {
                PatchedEntityRenderer r = event.get(EntityType.PLAYER);
                if (r instanceof PatchedLivingEntityRenderer plr) plr.addCustomLayer((GavelProps) new GavelProps());
            } catch (Throwable t) {
                JjkCraft.LOG.error("could not add the Deadly Sentencing prop layer to Epic Fight's player renderer", t);
            }
        });
        TrialClient.init();
    }
}
