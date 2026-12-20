package com.tylermessick.jjkcraft.client.spell;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.spell.blood.BloodKinds;
import com.tylermessick.jjkcraft.client.spell.flames.FlameKinds;
import com.tylermessick.jjkcraft.client.spell.idle.IdleKinds;
import com.tylermessick.jjkcraft.client.spell.limitless.LimitlessKinds;
import com.tylermessick.jjkcraft.client.spell.strawdoll.StrawDollKinds;
import com.tylermessick.jjkcraft.client.spell.tenshadows.TenShadowsKinds;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Client setup for each technique's SpellFx kinds. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TechniqueKindsBootstrap {
    private TechniqueKindsBootstrap() {}

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> {
            LimitlessKinds.register();
            TenShadowsKinds.register();
            StrawDollKinds.register();
            com.tylermessick.jjkcraft.client.spell.shrine.ShrineKinds.register();
            com.tylermessick.jjkcraft.client.spell.techb.TechBKinds.register();
            BloodKinds.register();
            FlameKinds.register();
            IdleKinds.register();
        });
    }
}
