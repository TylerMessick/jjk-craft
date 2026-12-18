package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;
import java.util.Map;

/**
 * Sound events of the Grade 4 and Grade 3 curses (tools/sound/curses_low.py): curse.&lt;id&gt;.ambient / attack / hurt /
 * death for each, plus the signature extras. CurseEntity plays ambient, hurt and death by these names when registered.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class CurseLowSounds {
    private CurseLowSounds() {}

    public static final List<String> CURSES = List.of("fly_head", "crawling_mouth", "grass_lurker", "jar_head", "lamp_moth",
            "drain_eye", "roppongi_lump", "hospital_hand", "stair_crawler", "bus_stop_mother", "mirror_twin", "school_bell");
    static final Map<String, List<String>> EXTRA = Map.of("jar_head", List.of("shatter"), "drain_eye", List.of("glare"),
            "roppongi_lump", List.of("split"), "bus_stop_mother", List.of("wail"), "mirror_twin", List.of("reflect"),
            "school_bell", List.of("toll"));

    @SubscribeEvent
    static void register(RegisterEvent e) {
        e.register(Registries.SOUND_EVENT, helper -> {
            for (String c : CURSES) {
                for (String l : List.of("ambient", "attack", "hurt", "death")) reg(helper, c, l);
                for (String l : EXTRA.getOrDefault(c, List.of())) reg(helper, c, l);
            }
        });
    }

    private static void reg(RegisterEvent.RegisterHelper<SoundEvent> helper, String c, String l) {
        ResourceLocation id = JjkCraft.id("curse." + c + "." + l);
        helper.register(id, SoundEvent.createVariableRangeEvent(id));
    }
}
