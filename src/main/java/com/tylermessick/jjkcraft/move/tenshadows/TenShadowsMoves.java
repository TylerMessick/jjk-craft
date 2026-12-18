package com.tylermessick.jjkcraft.move.tenshadows;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.entity.tenshadows.Shikigami;
import com.tylermessick.jjkcraft.entity.tenshadows.TsEntities;
import com.tylermessick.jjkcraft.move.Executors;
import com.tylermessick.jjkcraft.move.Hit;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * TenShadows technique: everything server/common for its moves. init() runs in the mod constructor (own DeferredRegisters,
 * mod-bus listeners); register() runs in common setup (Executors.register calls).
 */
public final class TenShadowsMoves {
    private TenShadowsMoves() {}

    /** A destroyed shikigami comes back after one in-game day (unless canon_permadeath). */
    public static final long DAY_T = 24000;

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, JjkCraft.MOD_ID);
    public static final Supplier<AttachmentType<ShadowData>> DATA = ATTACHMENTS.register("ten_shadows",
            () -> AttachmentType.serializable(ShadowData::new).copyOnDeath().build());

    public static void init(IEventBus modBus) {
        TsEntities.init(modBus);
        ATTACHMENTS.register(modBus);
    }

    public static void register() {
        Executors.register("summon", SummonExec::new);
        Executors.register("tongue_pull", TonguePullExec::new);
        Executors.register("flood_wave", FloodWaveExec::new);
        Executors.register("decoy_swarm", DecoySwarmExec::new);
        Executors.register("shadow_travel", ShadowTravelExec::new);
        // nothing hits from inside the shadow
        Hit.addBlocker(h -> h.attacker() instanceof Player p && ShadowTravel.submerged(p));
    }

    /**
     * How many of each shikigami one summon brings up for this caster (Chimera Shadow Garden: 2 while inside). Set by the
     * domain content; Rabbit Escape's swarm and a Nue that carries the caster are never doubled.
     */
    public static java.util.function.ToIntFunction<net.minecraft.world.entity.LivingEntity> SUMMON_COPIES = c -> 1;

    public static ShadowData data(Player p) {
        return p.getData(DATA);
    }

    public static boolean permadeath() {
        return JjkConfig.SERVER_SPEC.isLoaded() && JjkConfig.CANON_PERMADEATH.get();
    }

    /** A shikigami was destroyed in a fight: gone for one in-game day (or for good with canon_permadeath). */
    public static void markDestroyed(Player owner, String id, Shikigami s) {
        ShadowData d = data(owner);
        long until = permadeath() ? ShadowData.FOREVER : owner.level().getGameTime() + DAY_T;
        d.destroyedUntil.put(id, until);
        if ("divine_dog_totality".equals(id)) {
            // Totality carries both dogs: when it falls, the dogs are gone with it
            d.destroyedUntil.put("divine_dog_white", until);
            d.destroyedUntil.put("divine_dog_black", until);
            d.totality = false;
        }
        if (owner instanceof ServerPlayer sp) {
            Component name = Component.translatable("entity.jjkcraft." + id);
            sp.displayClientMessage(Component.translatable(permadeath() ? "jjkcraft.ten_shadows.destroyed_forever" : "jjkcraft.ten_shadows.destroyed", name)
                    .withStyle(ChatFormatting.DARK_PURPLE), true);
        }
    }
}
