package com.tylermessick.jjkcraft.domain.content;

import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.domain.DomainView;
import com.tylermessick.jjkcraft.domain.SureHit;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Chimera Shadow Garden, "free_summons" (an incomplete domain: no sure-hit on anyone). While the caster stands in their
 * own garden, its floor is all shadow: Ten Shadows summons cost no CE and no cooldown and bring up {@code duplicate}
 * (2) of each shikigami, and Shadow Travel works anywhere in range whatever the light, with no drain when
 * free_shadow_travel is set. Hooks into the cast pipeline and the Ten Shadows code are set once by {@link DomainContent}.
 */
public final class FreeSummons implements SureHit {
    public static final String NAME = "free_summons";
    /** Ten Shadows executors that bring a shikigami up. */
    static final Set<String> SUMMON_EXECUTORS = Set.of("summon", "tongue_pull", "flood_wave", "decoy_swarm");

    record Garden(DomainView view, int copies, boolean freeTravel, SpellFx floor) {}

    /** Ticks the ink takes to draw back when the garden ends (client InkFloor.RECEDE_T plus a margin). */
    static final int RECEDE_T = 14;

    static final Map<DomainView, Garden> ACTIVE = new IdentityHashMap<>();

    @Override
    public void start(DomainView d, Map<String, JsonElement> params) {
        int copies = Math.max(1, FreezeInfo.i(params, "duplicate", 2));
        JsonElement ft = params.get("free_shadow_travel");
        boolean free = ft == null || !ft.isJsonPrimitive() || ft.getAsBoolean();
        // the floor everyone nearby sees: a "csg_floor" shape at the centre (size = radius), drawn by the client's InkFloor
        SpellFx floor = SpellFx.create(d.level(), "csg_floor", "ten_shadows", d.center());
        floor.setSize(d.radius()).setOwner(d.owner()).setLife((int) Math.max(200, d.endTick() - d.startTick() + 60));
        d.level().addFreshEntity(floor);
        ACTIVE.put(d, new Garden(d, copies, free, floor));
    }

    @Override
    public void apply(DomainView d, LivingEntity occupant, Map<String, JsonElement> params) {
        // no sure-hit: the garden only serves its caster
    }

    @Override
    public void tick(DomainView d, Map<String, JsonElement> params) {
        Garden g = ACTIVE.get(d);
        LivingEntity o = d.owner();
        if (g == null || o == null) return;
        long now = d.level().getGameTime();
        // the floor breathes: a soft ink swell under the caster every 2 s
        if ((now - d.startTick()) % 40 == 0 && inside(g, o)) {
            d.level().playSound(null, o.getX(), o.getY(), o.getZ(), DomainSounds.CSG_PULSE.value(), SoundSource.PLAYERS, 0.5f,
                    0.9f + 0.2f * (float) Math.sin(now * 0.37));
        }
    }

    @Override
    public void stop(DomainView d, Map<String, JsonElement> params) {
        Garden g = ACTIVE.remove(d);
        if (g != null) recede(g.floor);
    }

    /** The ink draws back into the centre, then the shape goes. */
    static void recede(SpellFx floor) {
        if (floor == null || floor.isRemoved()) return;
        floor.setStyle(1).setLen(floor.tickCount).setLife(floor.tickCount + RECEDE_T);
    }

    static boolean inside(Garden g, Entity e) {
        DomainView v = g.view;
        if (e.level() != v.level()) return false;
        Vec3 c = v.center();
        double dx = e.getX() - c.x, dz = e.getZ() - c.z;
        return dx * dx + dz * dz <= (double) v.radius() * v.radius() && Math.abs(e.getY() - c.y) <= v.radius();
    }

    /** The caster's own garden they stand in now, or null. */
    static Garden gardenOf(LivingEntity caster) {
        for (Garden g : ACTIVE.values()) if (g.view.owner() == caster && inside(g, caster)) return g;
        return null;
    }

    static boolean free(LivingEntity caster, MoveDef m) {
        if (!"ten_shadows".equals(m.technique()) && !m.technique().endsWith(":ten_shadows")) return false;
        Garden g = gardenOf(caster);
        if (g == null) return false;
        return SUMMON_EXECUTORS.contains(m.executor()) || ("shadow_travel".equals(m.executor()) && g.freeTravel);
    }

    static int copies(LivingEntity caster) {
        Garden g = gardenOf(caster);
        return g == null ? 1 : g.copies;
    }

    /** Ground inside any running garden (its floor is shadow whatever the light). */
    static boolean shadowFloor(Level level, BlockPos pos) {
        for (Garden g : ACTIVE.values()) {
            DomainView v = g.view;
            if (v.level() != level) continue;
            Vec3 c = v.center();
            double dx = pos.getX() + 0.5 - c.x, dz = pos.getZ() + 0.5 - c.z;
            if (dx * dx + dz * dz <= (double) v.radius() * v.radius() && Math.abs(pos.getY() - c.y) <= v.radius()) return true;
        }
        return false;
    }

    static List<DomainView> views() {
        return new ArrayList<>(ACTIVE.keySet());
    }

    static void clearAll() {
        for (Garden g : ACTIVE.values()) if (g.floor != null && !g.floor.isRemoved()) g.floor.discard();
        ACTIVE.clear();
    }
}
