package com.tylermessick.jjkcraft.move.speech;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.move.Executors;
import com.tylermessick.jjkcraft.move.techb.TechB;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Cursed Speech: commands spoken through the mouth seal, paid for in CE and Throat Strain ({@link Speech}).
 * Don't Move (root), Blast Away (12-block shove), Get Crushed (12 HP + slowness in 4 blocks), Sleep (mobs sleep 5 s,
 * players black out 1.5 s), Explode (24 HP in 6 blocks, cutscene). No domain.
 */
public final class SpeechMoves {
    private SpeechMoves() {}

    public static final String TECHNIQUE = "cursed_speech";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(JjkCraft.MOD_ID);
    public static final DeferredItem<ThroatSyrupItem> THROAT_SYRUP = ITEMS.register("throat_syrup",
            () -> new ThroatSyrupItem(new Item.Properties().stacksTo(16)));

    /** Mobs put to sleep by the Sleep command -> game time they wake; a hit wakes them early. */
    static final Map<UUID, Long> SLEEPING = new HashMap<>();

    public static void init(IEventBus modBus) {
        TechB.init(modBus);
        ITEMS.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey().equals(ModRegistries.TAB.getKey())) e.accept(THROAT_SYRUP.get());
        });
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, e -> {
            if (e.getEntity() instanceof ServerPlayer sp) {
                Speech.tick(sp);
                if (sp.tickCount % 20 == 0) TechB.sync(sp, false);
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer sp) TechB.sync(sp, true);
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> TechB.forget(e.getEntity().getUUID()));
        // a sleeping mob wakes when it is hit
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, e -> {
            if (SLEEPING.isEmpty() || e.getEntity().level().isClientSide) return;
            Long until = SLEEPING.remove(e.getEntity().getUUID());
            if (until != null && until > e.getEntity().level().getGameTime()) Freeze.release(e.getEntity());
        });
    }

    public static void register() {
        Executors.register("command_cone", () -> new Command(false));
        Executors.register("command_area", () -> new Command(true));
    }
}
