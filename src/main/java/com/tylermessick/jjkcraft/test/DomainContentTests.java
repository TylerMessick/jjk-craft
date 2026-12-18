package com.tylermessick.jjkcraft.test;

import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.DomainDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.domain.DomainView;
import com.tylermessick.jjkcraft.domain.SureHit;
import com.tylermessick.jjkcraft.domain.SureHits;
import com.tylermessick.jjkcraft.domain.content.FreezeInfo;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.tenshadows.DivineDog;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.tenshadows.ShadowTravel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * M3 domain content: Unlimited Void's freeze_info (players 80 t frozen / 20 t free, mobs for the whole domain, owner
 * immune to what it holds, Domain Amplification frees at once, overload shape on the body) and Chimera Shadow Garden's
 * free_summons (free, doubled shikigami inside the garden, normal outside; its floor is shadow whatever the light).
 * The sure-hits run against a stand-in DomainView, the way the domain core drives them.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DomainContentTests {
    private DomainContentTests() {}

    private static final Vec3 LOOK = new Vec3(0, 0, -1);

    /** A running domain the test drives by hand. */
    static final class View implements DomainView {
        final DomainDef def;
        final LivingEntity owner;
        final ServerLevel level;
        final Vec3 center;
        final float radius;
        final long start, end;
        final List<LivingEntity> occ = new ArrayList<>();

        View(DomainDef def, LivingEntity owner, ServerLevel level, Vec3 center, float radius, long start, long end) {
            this.def = def; this.owner = owner; this.level = level; this.center = center; this.radius = radius; this.start = start; this.end = end;
        }

        @Override public DomainDef def() { return def; }
        @Override public LivingEntity owner() { return owner; }
        @Override public ServerLevel level() { return level; }
        @Override public Vec3 center() { return center; }
        @Override public float radius() { return radius; }
        @Override public long startTick() { return start; }
        @Override public long endTick() { return end; }
        @Override public List<LivingEntity> occupants() { return occ; }

        SureHit sureHit() { return SureHits.get(def.sureHit().executor()); }
        Map<String, JsonElement> params() { return def.sureHit().params(); }
    }

    static DomainDef def(GameTestHelper h, String id) {
        DomainDef d = JjkRegistries.domain(h.getLevel().getServer(), id).orElse(null);
        h.assertTrue(d != null, "domain " + id + " missing from the registry");
        return d;
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void unlimitedVoidFreezeCycle(GameTestHelper h) {
        ServerPlayer owner = CastTests.sorcerer(h, "limitless", 5);
        ServerPlayer victim = CastTests.sorcerer(h, "ten_shadows", 3);
        victim.setPos(h.absoluteVec(new Vec3(3.5, 1, 3.5)));
        IronGolem golem = h.spawn(EntityType.IRON_GOLEM, new BlockPos(1, 1, 3));
        long now = h.getLevel().getGameTime();
        View v = new View(def(h, "unlimited_void"), owner, h.getLevel(), h.absoluteVec(new Vec3(2.5, 1, 2.5)), 12, now, now + 600);
        h.assertTrue(v.sureHit() instanceof FreezeInfo, "freeze_info must be registered in SureHits.init()");
        v.sureHit().start(v, v.params());
        // the core: apply every interval_t to each occupant without a counter, tick every tick
        int[] t = {0};
        h.onEachTick(() -> {
            if (t[0] < 130) {
                if (t[0] % 20 == 0) for (LivingEntity o : List.of(victim, golem)) v.sureHit().apply(v, o, v.params());
                v.sureHit().tick(v, v.params());
            }
            t[0]++;
        });
        h.runAtTickTime(5, () -> {
            h.assertTrue(FreezeInfo.frozen(victim) && Freeze.isFrozen(victim), "a player is frozen at the first sure-hit");
            h.assertTrue(FreezeInfo.frozen(golem), "a mob is frozen");
            h.assertTrue(CastPipeline.validate(victim, victim.getData(ModAttachments.SORCERER),
                    Moves.get(victim.registryAccess(), "divine_dogs").orElseThrow()) == Reject.CINEMATIC, "a frozen player cannot cast");
            // (a test player is not in the level, so a shape that follows it goes at once; the golem's stays)
            List<SpellFx> fx = h.getLevel().getEntitiesOfClass(SpellFx.class, golem.getBoundingBox().inflate(3), f -> "uv_overload".equals(f.kind()) && f.followId() == golem.getId());
            h.assertTrue(fx.size() == 1, "one overload shape follows the frozen golem, found " + fx.size());
            // owner immune: a hit from a body it holds does nothing; from anyone else it lands
            float hp = owner.getHealth();
            owner.hurt(h.getLevel().damageSources().mobAttack(golem), 4f);
            h.assertTrue(owner.getHealth() == hp, "the owner takes no damage from a frozen golem");
        });
        h.runAtTickTime(85, () -> {
            h.assertFalse(FreezeInfo.frozen(victim), "after 80 t the player has its free second");
            h.assertTrue(FreezeInfo.frozen(golem), "a mob stays frozen for the whole domain");
        });
        h.runAtTickTime(105, () -> {
            h.assertTrue(FreezeInfo.frozen(victim), "the next cycle freezes the player again");
            // Domain Amplification on: freed at once
            SorcererData d = victim.getData(ModAttachments.SORCERER);
            d.amplificationOn = true;
        });
        h.runAtTickTime(108, () -> {
            h.assertFalse(FreezeInfo.frozen(victim), "Domain Amplification frees a frozen player at once");
            victim.getData(ModAttachments.SORCERER).amplificationOn = false;
            v.sureHit().stop(v, v.params());
            h.assertFalse(Freeze.isFrozen(golem), "stop releases every hold");
            h.assertTrue(h.getLevel().getEntitiesOfClass(SpellFx.class, golem.getBoundingBox().inflate(3), f -> "uv_overload".equals(f.kind())).stream().allMatch(SpellFx::isRemoved),
                    "and removes the overload shapes");
            golem.discard();
            CastPipeline.reset(victim);
            com.tylermessick.jjkcraft.core.TechniqueHolders.get(victim.server).release(victim.getUUID());
            CastTests.done(h, owner);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void chimeraShadowGardenFreeDoubleSummons(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "ten_shadows", 5);
        long now = h.getLevel().getGameTime();
        View v = new View(def(h, "chimera_shadow_garden"), p, h.getLevel(), p.position(), 10, now, now + 400);
        v.sureHit().start(v, v.params());
        SorcererData d = p.getData(ModAttachments.SORCERER);
        float ce = d.ce;
        h.assertTrue(ShadowTravel.SHADOW_FLOOR.test(h.getLevel(), p.blockPosition()), "the garden's floor is shadow whatever the light");
        Reject r = CastPipeline.press(p, "z", false, LOOK, -1);
        h.assertTrue(r == Reject.NONE, "Divine Dogs cast in the garden, got " + r);
        h.assertTrue(d.ce == ce, "summons in the garden cost no CE, spent " + (ce - d.ce));
        h.assertTrue(d.cooldowns.get(Moves.key(Moves.get(p.registryAccess(), "divine_dogs").orElseThrow())) == null, "and set no cooldown");
        h.runAfterDelay(16, () -> {
            List<DivineDog> dogs = Owned.entities(p.getUUID(), DivineDog.class);
            long white = dogs.stream().filter(x -> x.variant() == DivineDog.WHITE).count(), black = dogs.stream().filter(x -> x.variant() == DivineDog.BLACK).count();
            h.assertTrue(white == 2 && black == 2, "two of each dog rise in the garden, found white " + white + " black " + black);
            v.sureHit().stop(v, v.params());
            h.assertFalse(ShadowTravel.SHADOW_FLOOR.test(h.getLevel(), p.blockPosition()), "the floor is plain ground again once the garden ends");
            h.assertTrue(CastPipeline.validate(p, d, Moves.get(p.registryAccess(), "toad").orElseThrow()) == Reject.NONE, "outside a garden casts validate as usual");
            CastTests.done(h, p);
        });
    }
}
