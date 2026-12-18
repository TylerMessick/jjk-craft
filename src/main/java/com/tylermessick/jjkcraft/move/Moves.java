package com.tylermessick.jjkcraft.move;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.anim.JjkAnimations;
import com.tylermessick.jjkcraft.core.CeMath;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.data.Technique;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/** Lookups shared by the server pipeline and the client HUD: slot tables, unlocks, costs, clips and sounds. */
public final class Moves {
    private Moves() {}

    /** Technique slot keys in HUD order. Hold variants live under "<key>_hold". */
    public static final List<String> SLOTS = List.of("z", "x", "c", "v", "b");

    public static Optional<MoveDef> get(RegistryAccess access, String id) {
        ResourceLocation rl = id.contains(":") ? ResourceLocation.tryParse(id) : JjkCraft.id(id);
        if (rl == null) return Optional.empty();
        return access.registry(JjkRegistries.MOVE).flatMap(r -> r.getOptional(rl));
    }

    public static ResourceLocation key(MoveDef m) {
        return JjkCraft.id(m.id());
    }

    public static Optional<Technique> technique(RegistryAccess access, SorcererData d) {
        return JjkRegistries.technique(access, d.technique);
    }

    /** The move in a slot: the hold variant if {@code hold} and the technique has one ("v_hold"), else the base move. */
    public static Optional<MoveDef> inSlot(RegistryAccess access, SorcererData d, String slot, boolean hold) {
        Optional<Technique> t = technique(access, d);
        if (t.isEmpty()) return Optional.empty();
        if (hold) {
            String h = t.get().slots().get(slot + "_hold");
            if (h != null) {
                Optional<MoveDef> m = get(access, h);
                if (m.isPresent()) return m;
            }
        }
        String base = t.get().slots().get(slot);
        return base == null ? Optional.empty() : get(access, base);
    }

    /** The separate hold-variant move of a slot (e.g. v_hold Rabbit Escape), if the technique has one. */
    public static Optional<MoveDef> holdVariant(RegistryAccess access, SorcererData d, String slot) {
        return technique(access, d).map(t -> t.slots().get(slot + "_hold")).flatMap(id -> get(access, id));
    }

    /** True if the technique in {@code d} lists this move in its slot table. */
    public static boolean owns(RegistryAccess access, SorcererData d, MoveDef m) {
        return technique(access, d).map(t -> t.id().equals(m.technique()) && t.slots().containsValue(m.id())).orElse(false);
    }

    public static boolean unlocked(SorcererData d, MoveDef m) {
        return d.gradeIndex >= m.unlock().grade() && d.fingers >= m.unlock().fingers();
    }

    /** moveCost = move.ce * (1 - control) * vowCostMult (Build spec section 3). */
    public static float cost(SorcererData d, MoveDef m) {
        return CeMath.moveCost(m.cost().ce(), GameData.grade(d.gradeIndex).control(), 1f);
    }

    /** CE a toggle drains per tick (ce_per_s / 20, not reduced by control, like CE Reinforcement). */
    public static float drainPerTick(MoveDef m) {
        return m.cost().cePerS() / 20f;
    }

    /** Clip name from an anim id: "jjkcraft:red_charge" or "jjkcraft:biped/red_charge" -> "red_charge". */
    public static String clipName(String animId) {
        String p = animId.contains(":") ? animId.substring(animId.indexOf(':') + 1) : animId;
        return p.startsWith("biped/") ? p.substring(6) : p;
    }

    @Nullable
    public static JjkAnimations.Clip clip(MoveDef m, boolean hold) {
        String id = hold && m.anim().hold().isPresent() ? m.anim().hold().get() : m.anim().cast();
        return JjkAnimations.clip(clipName(id));
    }

    // ---------------------------------------------------------------- sounds

    /** A sound by id ("jjkcraft:blue.cast"): the registered event, or a direct holder for events only in sounds.json. */
    @Nullable
    public static Holder<SoundEvent> sound(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) return null;
        Optional<Holder.Reference<SoundEvent>> reg = BuiltInRegistries.SOUND_EVENT.getHolder(rl);
        if (reg.isPresent()) return reg.get();
        return Holder.direct(SoundEvent.createVariableRangeEvent(rl));
    }

    /** Plays a sound for everyone near {@code pos} (server side). */
    public static void play(Level level, Vec3 pos, String id, float volume, float pitch) {
        Holder<SoundEvent> s = sound(id);
        if (s == null || level.isClientSide) return;
        level.playSeededSound(null, pos.x, pos.y, pos.z, s, SoundSource.PLAYERS, volume, pitch, level.random.nextLong());
    }

    public static void play(Entity at, String id, float volume, float pitch) {
        play(at.level(), at.position().add(0, at.getBbHeight() * 0.6, 0), id, volume, pitch);
    }
}
