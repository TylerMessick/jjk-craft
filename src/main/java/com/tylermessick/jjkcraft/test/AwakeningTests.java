package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.Awakening;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.data.Technique;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** M0 acceptance: the Awakening roll is deterministic per world seed + UUID, and unique techniques skip taken ones. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AwakeningTests {
    private AwakeningTests() {}

    private static List<Technique> pool(GameTestHelper h) {
        List<Technique> pool = JjkRegistries.techniques(h.getLevel().registryAccess());
        h.assertTrue(pool.size() == 12, "expected 12 techniques in the registry, found " + pool.size());
        return pool;
    }

    @GameTest(template = "empty")
    public static void rollIsDeterministic(GameTestHelper h) {
        List<Technique> pool = pool(h);
        long seed = 20261217L;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            UUID u = UUID.nameUUIDFromBytes(("player" + i).getBytes());
            Awakening.Result a = Awakening.roll(seed, u, pool, Set.of(), true, GameData.origins());
            Awakening.Result b = Awakening.roll(seed, u, pool, Set.of(), true, GameData.origins());
            h.assertTrue(a.equals(b), "same seed + UUID rolled differently: " + a + " vs " + b);
            if (a.technique() != null) seen.add(a.technique());
            if (a.origin() == Origin.VESSEL) h.assertTrue("shrine".equals(a.technique()), "Vessel must get Shrine");
            if (a.origin() == Origin.HEAVENLY_RESTRICTION) h.assertTrue(a.technique() == null, "HR has no technique");
            if (a.origin() == Origin.SORCERER) h.assertFalse("shrine".equals(a.technique()), "Shrine is Vessel-only");
        }
        h.assertTrue(seen.size() >= 6, "200 rolls should spread over many techniques, saw " + seen);
        // a different world seed changes at least some outcomes
        int differ = 0;
        for (int i = 0; i < 50; i++) {
            UUID u = UUID.nameUUIDFromBytes(("player" + i).getBytes());
            if (!Awakening.roll(seed, u, pool, Set.of(), true, GameData.origins())
                    .equals(Awakening.roll(seed + 1, u, pool, Set.of(), true, GameData.origins()))) differ++;
        }
        h.assertTrue(differ > 0, "world seed has no effect on the roll");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void uniqueSkipsTaken(GameTestHelper h) {
        List<Technique> pool = pool(h);
        Set<String> taken = pool.stream().map(Technique::id).filter(id -> !id.equals("ratio") && !id.equals("shrine"))
                .collect(Collectors.toSet());
        int sorcerers = 0;
        for (int i = 0; i < 100; i++) {
            UUID u = UUID.nameUUIDFromBytes(("uniq" + i).getBytes());
            Awakening.Result r = Awakening.roll(1L, u, pool, taken, true, GameData.origins());
            if (r.origin() == Origin.SORCERER) {
                sorcerers++;
                h.assertTrue("ratio".equals(r.technique()), "rolled a taken technique: " + r.technique());
            }
        }
        h.assertTrue(sorcerers > 50, "expected most rolls to be sorcerers, got " + sorcerers);
        // with uniqueness off, taken techniques come back
        Set<String> got = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            UUID u = UUID.nameUUIDFromBytes(("uniq" + i).getBytes());
            Awakening.Result r = Awakening.roll(1L, u, pool, taken, false, GameData.origins());
            if (r.technique() != null) got.add(r.technique());
        }
        h.assertTrue(got.size() > 2, "unique=false should ignore the taken set");
        // Vessel with Shrine already held awakens as a sorcerer
        Set<String> shrineTaken = Set.of("shrine");
        for (int i = 0; i < 400; i++) {
            UUID u = UUID.nameUUIDFromBytes(("vessel" + i).getBytes());
            Awakening.Result r = Awakening.roll(7L, u, pool, shrineTaken, true, GameData.origins());
            h.assertFalse("shrine".equals(r.technique()), "Shrine rolled while held");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void weightsMatchSpec(GameTestHelper h) {
        Map<String, Integer> expected = new HashMap<>();
        for (String c : List.of("straw_doll", "ratio", "blood_manipulation", "boogie_woogie")) expected.put(c, 14);
        for (String r : List.of("ten_shadows", "cursed_speech", "disaster_flames", "cursed_spirit_manipulation",
                "deadly_sentencing", "idle_transfiguration")) expected.put(r, 6);
        expected.put("limitless", 2);
        expected.put("shrine", 0);
        for (Technique t : pool(h)) {
            Integer w = expected.get(t.id());
            h.assertTrue(w != null && w == t.rollWeight(), "weight for " + t.id() + " is " + t.rollWeight() + ", spec says " + w);
        }
        h.succeed();
    }
}
