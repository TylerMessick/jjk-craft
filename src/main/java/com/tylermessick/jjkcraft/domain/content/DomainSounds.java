package com.tylermessick.jjkcraft.domain.content;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;

/**
 * Sound events of the domain content (tools/sound/gen.py, "domains" block): expansion casts, the barrier closing,
 * cracking and shattering, each interior's ambience loop, the sure-hit pulses, and empty voice slots.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class DomainSounds {
    private DomainSounds() {}

    static final List<String> NAMES = List.of(
            "domain.uv_cast", "domain.uv_swell", "domain.uv_chime", "domain.uv_ambience", "domain.uv_pulse",
            "domain.csg_cast", "domain.csg_swell", "domain.csg_ambience", "domain.csg_pulse",
            "domain.barrier_close", "domain.barrier_crack", "domain.barrier_shatter",
            "voice.domain_unlimited_void", "voice.domain_chimera_shadow_garden");

    public static final DeferredHolder<SoundEvent, SoundEvent> UV_CAST = h("domain.uv_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> UV_SWELL = h("domain.uv_swell");
    public static final DeferredHolder<SoundEvent, SoundEvent> UV_CHIME = h("domain.uv_chime");
    public static final DeferredHolder<SoundEvent, SoundEvent> UV_AMBIENCE = h("domain.uv_ambience");
    public static final DeferredHolder<SoundEvent, SoundEvent> UV_PULSE = h("domain.uv_pulse");
    public static final DeferredHolder<SoundEvent, SoundEvent> CSG_CAST = h("domain.csg_cast");
    public static final DeferredHolder<SoundEvent, SoundEvent> CSG_SWELL = h("domain.csg_swell");
    public static final DeferredHolder<SoundEvent, SoundEvent> CSG_AMBIENCE = h("domain.csg_ambience");
    public static final DeferredHolder<SoundEvent, SoundEvent> CSG_PULSE = h("domain.csg_pulse");
    public static final DeferredHolder<SoundEvent, SoundEvent> BARRIER_CLOSE = h("domain.barrier_close");
    public static final DeferredHolder<SoundEvent, SoundEvent> BARRIER_CRACK = h("domain.barrier_crack");
    public static final DeferredHolder<SoundEvent, SoundEvent> BARRIER_SHATTER = h("domain.barrier_shatter");

    private static DeferredHolder<SoundEvent, SoundEvent> h(String name) {
        return DeferredHolder.create(Registries.SOUND_EVENT, JjkCraft.id(name));
    }

    @SubscribeEvent
    static void register(RegisterEvent e) {
        e.register(Registries.SOUND_EVENT, helper -> {
            for (String n : NAMES) {
                ResourceLocation id = JjkCraft.id(n);
                helper.register(id, SoundEvent.createVariableRangeEvent(id));
            }
        });
    }
}
