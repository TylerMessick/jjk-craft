package com.tylermessick.jjkcraft.move.shrine;

import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.domain.DomainView;
import com.tylermessick.jjkcraft.domain.SureHit;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.TerrainChange;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Malevolent Shrine's sure-hit (executor "shrine_slashes", open domain, no barrier): Dismantle and Cleave on everything in
 * range, without pause. Every {@code interval_t} each occupant takes its share of {@code damage_per_s} (against players
 * from a player: {@code pvp_damage_per_s}, and only within {@code pvp_radius}). The storm is a fixed rhythm the client
 * draws from the same numbers: every {@link Sr#STORM_EVERY} ticks one long cut crosses the domain along a golden-angle
 * chord ({@link Sr#stormChord}), so the ground is diced into an even lattice of grooves; the middle of each chord is
 * shredded into the terrain (soft blocks up to {@code shred_hardness}, {@code shred_per_cut} each, {@code shred_max} in
 * all, rolled back by the terrain mode). The slashes start once the expansion cinematic has released everyone. When the
 * domain ends, an owner with {@code auto_fuga_fingers}+ fingers looses a Fuga at the nearest occupant.
 *
 * <p>The domain fx ({@link Sr#DOMAIN}) carries: size = radius, style = storm start age + 1 (0 before), len = age the
 * collapse began (0 while standing), dir = the owner's facing at the cast (the shrine rises behind them).
 */
public final class ShrineDomain implements SureHit {
    public static final String NAME = "shrine_slashes";

    private static final class Run {
        SpellFx fx;
        int stormStart = -1, lastChord = -1, shredded;
    }

    private static final Map<DomainView, Run> RUNS = new IdentityHashMap<>();

    @Override
    public void start(DomainView d, Map<String, JsonElement> params) {
        Run r = new Run();
        LivingEntity owner = d.owner();
        ServerLevel level = d.level();
        Vec3 facing = Fx.flat(owner.getLookAngle());
        r.fx = SpellFx.create(level, Sr.DOMAIN, "shrine", d.center());
        r.fx.setOwner(owner);
        r.fx.setSize(d.radius()).setLife(0).setStyle(0).setLen(0).setDir(facing);
        level.addFreshEntity(r.fx);
        Owned.add(owner.getUUID(), r.fx);
        RUNS.put(d, r);
    }

    private static float p(Map<String, JsonElement> params, String k, float def) {
        JsonElement e = params.get(k);
        return e == null ? def : e.getAsFloat();
    }

    private static boolean held(DomainView d) {
        return CinematicLock.isActive(d.owner());
    }

    @Override
    public void apply(DomainView d, LivingEntity o, Map<String, JsonElement> params) {
        Run r = RUNS.get(d);
        if (r == null || r.stormStart < 0) return;
        LivingEntity owner = d.owner();
        boolean pvp = owner instanceof Player && o instanceof Player;
        if (pvp && o.position().distanceTo(d.center()) > p(params, "pvp_radius", 32)) return;
        if (pvp && o.tickCount < Hit.RESPAWN_PROTECTION_T) return;
        int interval = Math.max(1, d.def().sureHit().intervalT());
        float dps = pvp ? p(params, "pvp_damage_per_s", 4) : p(params, "damage_per_s", 6);
        Hit.strike(owner, null, o, dps * interval / 20f, List.of(Hit.SURE_HIT, Hit.RAW, "shrine", "slash"));
    }

    @Override
    public void tick(DomainView d, Map<String, JsonElement> params) {
        Run r = RUNS.get(d);
        if (r == null || r.fx == null || r.fx.isRemoved()) return;
        if (r.stormStart < 0) {
            if (held(d)) return;
            r.stormStart = r.fx.tickCount;
            r.fx.setStyle(r.stormStart + 1);
            Moves.play(d.level(), d.center().add(0, 2, 0), "jjkcraft:malevolent_shrine.storm", 3f, 1f);
        }
        int k = (r.fx.tickCount - r.stormStart) / Sr.STORM_EVERY;
        if (k == r.lastChord) return;
        r.lastChord = k;
        if (k % 4 == 0) Moves.play(d.level(), d.center().add(0, 1, 0), "jjkcraft:malevolent_shrine.slash", 2.2f, 0.9f + Sr.hash(k) * 0.25f);
        shred(d, r, k, params);
    }

    /** Cuts the middle of chord k into the ground: soft blocks on the surface along it. */
    private void shred(DomainView d, Run r, int k, Map<String, JsonElement> params) {
        int total = (int) p(params, "shred_max", 520), per = (int) p(params, "shred_per_cut", 14);
        if (r.shredded >= total) return;
        float hard = p(params, "shred_hardness", 0.8f);
        ServerLevel level = d.level();
        Vec3[] ch = Sr.stormChord(k, d.radius());
        Vec3 mid = d.center().add(ch[1]);
        List<BlockPos> go = new ArrayList<>();
        for (int i = 0; i < per; i++) {
            double s = (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * 1.0;
            Vec3 q = mid.add(ch[0].scale(s));
            if (q.distanceToSqr(d.center()) > d.radius() * d.radius()) continue;
            Vec3 g = Fx.surface(level, new Vec3(q.x, d.center().y + 2, q.z));
            BlockPos top = BlockPos.containing(g.x, g.y - 0.5, g.z);
            if (Cuts.soft(level, top.above(), level.getBlockState(top.above()), hard)) go.add(top.above());
            if (TerrainChange.changeable(level, top, level.getBlockState(top), d.owner(), hard) && !level.getBlockState(top).isAir()) go.add(top);
        }
        if (go.size() > total - r.shredded) go = go.subList(0, total - r.shredded);
        r.shredded += Cuts.sever(level, go, d.owner(), hard);
    }

    @Override
    public void stop(DomainView d, Map<String, JsonElement> params) {
        Run r = RUNS.remove(d);
        if (r == null) return;
        if (r.fx != null && !r.fx.isRemoved()) {
            r.fx.setLen(Math.max(1, r.fx.tickCount));
            r.fx.setLife(r.fx.tickCount + 26);
        }
        LivingEntity owner = d.owner();
        int need = (int) p(params, "auto_fuga_fingers", 15);
        if (owner == null || !owner.isAlive() || !(owner instanceof Player pl) || pl.getData(ModAttachments.SORCERER).fingers < need) return;
        LivingEntity t = d.occupants().stream().filter(LivingEntity::isAlive)
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(owner))).orElse(null);
        Vec3 at = t != null ? t.position().add(0, t.getBbHeight() * 0.4, 0) : Fx.lookPoint(owner, 24);
        Moves.get(owner.level().registryAccess(), "fuga").ifPresent(m -> Fuga.auto(owner, m, at));
    }

    static void clearAll() {
        RUNS.clear();
    }
}
