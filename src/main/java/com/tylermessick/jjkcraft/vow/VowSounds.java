package com.tylermessick.jjkcraft.vow;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sound events of the m5-e systems (vows, Deadly Sentencing domain and trial, cursed tools, the Cursed Forge). */
public final class VowSounds {
    private VowSounds() {}

    public static final DeferredRegister<SoundEvent> REG = DeferredRegister.create(Registries.SOUND_EVENT, JjkCraft.MOD_ID);

    private static DeferredHolder<SoundEvent, SoundEvent> s(String name) {
        return REG.register(name, () -> SoundEvent.createVariableRangeEvent(JjkCraft.id(name)));
    }

    public static final DeferredHolder<SoundEvent, SoundEvent> BIND = s("vow.bind");
    public static final DeferredHolder<SoundEvent, SoundEvent> BREAK = s("vow.break");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIAL_GAVEL = s("domain.ds_gavel");
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIAL_CHARGE = s("domain.ds_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> VERDICT_GUILTY = s("domain.ds_guilty");
    public static final DeferredHolder<SoundEvent, SoundEvent> VERDICT_NOT_GUILTY = s("domain.ds_not_guilty");
    public static final DeferredHolder<SoundEvent, SoundEvent> CONFISCATE = s("domain.ds_confiscate");
    public static final DeferredHolder<SoundEvent, SoundEvent> EXECUTE = s("executioners_sword.execute");
    public static final DeferredHolder<SoundEvent, SoundEvent> FORGE = s("tool.forge");
    public static final DeferredHolder<SoundEvent, SoundEvent> KAMUTOKE = s("tool.kamutoke");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHAIN = s("tool.chain");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROPE = s("tool.black_rope");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPEAR = s("tool.spear_nullify");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUL_CUT = s("tool.soul_cut");
    public static final DeferredHolder<SoundEvent, SoundEvent> JET = s("tool.dragon_bone_jet");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUNCHAKU = s("tool.nunchaku_stack");
    public static final DeferredHolder<SoundEvent, SoundEvent> PRISON_OPEN = s("tool.prison_realm_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> PRISON_SEAL = s("tool.prison_realm_seal");
    public static final DeferredHolder<SoundEvent, SoundEvent> BASKET = s("tool.basket_weave");

    public static void init(IEventBus modBus) {
        REG.register(modBus);
    }
}
