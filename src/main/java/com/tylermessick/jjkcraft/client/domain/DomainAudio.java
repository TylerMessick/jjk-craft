package com.tylermessick.jjkcraft.client.domain;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.domain.content.DomainSounds;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.domain.BarrierEntity;
import com.tylermessick.jjkcraft.net.S2CDomainState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Domain sound on the client: each interior's ambience loop while you are in it (Unlimited Void's choir-like pad; the
 * garden's drips and low liquid hum near its floor), and the barrier's positional cues from its synced state: the ink
 * rush when it starts to close, a crack each time it loses a chunk of hp, the shatter on collapse.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class DomainAudio {
    private DomainAudio() {}

    private static Loop voidLoop, inkLoop;

    private record Seen(int phase, float hp) {}

    private static final Map<Integer, Seen> BARRIERS = new HashMap<>();

    static final class Loop extends AbstractTickableSoundInstance {
        private final BooleanSupplier on;
        private float level;

        Loop(SoundEvent ev, BooleanSupplier on) {
            super(ev, SoundSource.AMBIENT, RandomSource.create());
            this.on = on;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01f;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public void tick() {
            level += on.getAsBoolean() ? 0.06f : -0.08f;
            level = Math.max(0, Math.min(1, level));
            volume = Math.max(0.001f, level * 0.8f);
            if (level <= 0 && !on.getAsBoolean()) stop();
        }
    }

    static boolean nearInk() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return false;
        if (Interiors.in(Interiors.INK)) return true;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof SpellFx fx && "csg_floor".equals(fx.kind()) && fx.style() == 0
                    && e.distanceToSqr(mc.player) < (fx.size() + 4) * (fx.size() + 4)) return true;
        }
        return false;
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            BARRIERS.clear();
            return;
        }
        var sm = mc.getSoundManager();
        if (Interiors.in(Interiors.VOID) && (voidLoop == null || !sm.isActive(voidLoop))) {
            voidLoop = new Loop(DomainSounds.UV_AMBIENCE.value(), () -> Interiors.in(Interiors.VOID));
            sm.play(voidLoop);
        }
        if (nearInk() && (inkLoop == null || !sm.isActive(inkLoop))) {
            inkLoop = new Loop(DomainSounds.CSG_AMBIENCE.value(), DomainAudio::nearInk);
            sm.play(inkLoop);
        }
        Map<Integer, Seen> now = new HashMap<>();
        for (Entity en : mc.level.entitiesForRendering()) {
            if (!(en instanceof BarrierEntity b) || b.inner()) continue;
            Seen was = BARRIERS.get(b.getId());
            Seen is = new Seen(b.phase(), b.hpFraction());
            now.put(b.getId(), is);
            if (was == null) {
                if (is.phase == S2CDomainState.BUILDING) at(b, DomainSounds.BARRIER_CLOSE.value(), 1.4f, 1f);
                continue;
            }
            if (is.phase != was.phase) {
                if (is.phase == S2CDomainState.BUILDING) at(b, DomainSounds.BARRIER_CLOSE.value(), 1.4f, 1f);
                if (is.phase == S2CDomainState.COLLAPSE) at(b, DomainSounds.BARRIER_SHATTER.value(), 2.0f, 1f);
            }
            if (was.hp - is.hp >= 0.08f) at(b, DomainSounds.BARRIER_CRACK.value(), 1.2f, 0.9f + 0.3f * is.hp);
        }
        BARRIERS.clear();
        BARRIERS.putAll(now);
    }

    private static void at(Entity e, SoundEvent ev, float vol, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        // a barrier is big: play from the nearest point of the shell, not its centre underground
        var p = mc.player.position();
        var c = e.position();
        var d = p.subtract(c);
        double r = e instanceof BarrierEntity b ? b.radius() : 0;
        var at = d.lengthSqr() < 1e-4 ? c : c.add(d.normalize().scale(Math.min(r, d.length())));
        mc.getSoundManager().play(new SimpleSoundInstance(ev, SoundSource.PLAYERS, vol, pitch, RandomSource.create(), at.x, at.y, at.z));
    }
}
