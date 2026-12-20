package com.tylermessick.jjkcraft.move;

import com.tylermessick.jjkcraft.move.boogie.BoogieMoves;
import com.tylermessick.jjkcraft.move.csm.CsmMoves;
import com.tylermessick.jjkcraft.move.blood.BloodMoves;
import com.tylermessick.jjkcraft.move.flames.FlameMoves;
import com.tylermessick.jjkcraft.move.idle.IdleMoves;
import com.tylermessick.jjkcraft.move.limitless.LimitlessMoves;
import com.tylermessick.jjkcraft.move.ratio.RatioMoves;
import com.tylermessick.jjkcraft.move.speech.SpeechMoves;
import com.tylermessick.jjkcraft.move.strawdoll.StrawDollMoves;
import com.tylermessick.jjkcraft.move.tenshadows.TenShadowsMoves;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/** One entry point per technique package, so techniques are built independently. */
public final class TechniqueBootstrap {
    private TechniqueBootstrap() {}

    public static void init(IEventBus modBus) {
        LimitlessMoves.init(modBus);
        TenShadowsMoves.init(modBus);
        StrawDollMoves.init(modBus);
        com.tylermessick.jjkcraft.move.shrine.ShrineMoves.init(modBus);
        SpeechMoves.init(modBus);
        RatioMoves.init(modBus);
        BoogieMoves.init(modBus);
        CsmMoves.init(modBus);
        BloodMoves.init(modBus);
        FlameMoves.init(modBus);
        IdleMoves.init(modBus);
        modBus.addListener(FMLCommonSetupEvent.class, e -> e.enqueueWork(() -> {
            LimitlessMoves.register();
            TenShadowsMoves.register();
            StrawDollMoves.register();
            com.tylermessick.jjkcraft.move.shrine.ShrineMoves.register();
            SpeechMoves.register();
            RatioMoves.register();
            BoogieMoves.register();
            CsmMoves.register();
            BloodMoves.register();
            FlameMoves.register();
            IdleMoves.register();
        }));
    }
}
