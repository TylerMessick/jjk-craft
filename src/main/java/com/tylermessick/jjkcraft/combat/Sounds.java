package com.tylermessick.jjkcraft.combat;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Original sound design: every event here is a sounds.json entry with our own .ogg files (tools/sound/gen.py). */
public final class Sounds {
    private Sounds() {}

    public static final DeferredRegister<SoundEvent> REG = DeferredRegister.create(Registries.SOUND_EVENT, JjkCraft.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> REINFORCE_ON = reg("reinforce.on");
    public static final DeferredHolder<SoundEvent, SoundEvent> REINFORCE_LOOP = reg("reinforce.loop");
    public static final DeferredHolder<SoundEvent, SoundEvent> REINFORCE_HIT = reg("reinforce.hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> VOICE_REINFORCE = reg("voice.ce_reinforcement");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLACK_FLASH_CRACK = reg("black_flash.crack");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLACK_FLASH_THUNDER = reg("black_flash.thunder");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLACK_FLASH_TAIL = reg("black_flash.tail");
    public static final DeferredHolder<SoundEvent, SoundEvent> ZONE_ENTER = reg("zone.enter");
    public static final DeferredHolder<SoundEvent, SoundEvent> DUMMY_HIT = reg("dummy.hit");

    private static DeferredHolder<SoundEvent, SoundEvent> reg(String name) {
        return REG.register(name, () -> SoundEvent.createVariableRangeEvent(JjkCraft.id(name)));
    }

    public static void play(Entity at, DeferredHolder<SoundEvent, SoundEvent> s, SoundSource src, float vol, float pitch) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), s.value(), src, vol, pitch);
    }
}
