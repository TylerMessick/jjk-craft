package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseGrades;
import com.tylermessick.jjkcraft.world.CurseSpawner;
import com.tylermessick.jjkcraft.world.NegativeEnergy;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;

/**
 * M4 acceptance: spawn grade follows the Negative Energy value (0-30 Grade 4, 31-55 Grade 3, 56-75 Grade 2,
 * 76-90 Grade 1, 91+ Special at most once a day, else Grade 1), light_max is respected, and with the real curse data
 * every band that has curses spawns curses of its own grade in a chunk pinned to that value.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpawnTests {
    private SpawnTests() {}

    private static CurseDef def(String id, int grade, int min, int max, int light) {
        return new CurseDef(id, grade, 10, 0, 0.25f, List.of(1, 1), new CurseDef.Spawn(min, max, 10, light, "*"), "melee_basic",
                List.of(new CurseDef.Attack("hit", 1, 1.5f, 20, "attack")), List.of(), "jjkcraft:" + id);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void gradeFollowsValue(GameTestHelper h) {
        List<CurseDef> defs = List.of(def("a4", 0, 0, 30, 7), def("a3", 1, 31, 55, 7), def("a2", 2, 56, 75, 7),
                def("a1", 4, 76, 90, 7), def("as", 5, 91, 100, 7), def("bright4", 0, 0, 30, 15));
        RandomSource r = RandomSource.create(7);
        int[] values = {0, 15, 30, 31, 50, 55, 56, 70, 75, 76, 85, 90, 91, 100};
        int[] tiers = {0, 0, 0, 1, 1, 1, 2, 2, 2, 3, 3, 3, 3, 3};
        for (int i = 0; i < values.length; i++) {
            h.assertTrue(CurseGrades.band(values[i]) == Math.min(tiers[i] + (values[i] >= 91 ? 1 : 0), 4), "band of " + values[i]);
            for (int k = 0; k < 8; k++) {
                Optional<CurseDef> d = CurseSpawner.choose(defs, values[i], 0, b -> true, r, false);
                h.assertTrue(d.isPresent() && CurseGrades.tier(d.get().grade()) == tiers[i],
                        "value " + values[i] + " spawns tier " + tiers[i] + ", got " + d.map(CurseDef::id).orElse("nothing"));
            }
        }
        // 91+: the day's Special wanderer when allowed
        Optional<CurseDef> s = CurseSpawner.choose(defs, 95, 0, b -> true, r, true);
        h.assertTrue(s.isPresent() && s.get().id().equals("as"), "91+ with the day's Special free spawns the Special");
        // light: in light 12 only the curse that tolerates it can come
        for (int k = 0; k < 8; k++) {
            Optional<CurseDef> lit = CurseSpawner.choose(defs, 10, 12, b -> true, r, false);
            h.assertTrue(lit.isPresent() && lit.get().id().equals("bright4"), "light 12 leaves only the light_max 15 curse");
        }
        h.assertTrue(CurseSpawner.choose(defs, 60, 12, b -> true, r, false).isEmpty(), "no Grade 2 curse tolerates light 12");

        // the real data, in a chunk pinned to each band's value
        ServerLevel l = h.getLevel();
        BlockPos rel = new BlockPos(2, 2, 2), pos = h.absolutePos(rel);
        List<CurseDef> real = CurseSpawner.defs(l);
        int checked = 0;
        for (int i = 0; i < 4; i++) {
            int v = new int[]{15, 45, 65, 85}[i];
            NegativeEnergy.pin(l, pos, v);
            int ne = NegativeEnergy.value(l, pos);
            h.assertTrue(ne == v, "pinned value reads back, " + ne);
            Optional<CurseDef> d = CurseSpawner.choose(real, ne, 0, b -> CurseSpawner.biomeMatches(l, l.getBiome(pos), b), r, false);
            if (d.isEmpty()) continue;
            h.assertTrue(CurseGrades.tier(d.get().grade()) == i, "real data: value " + v + " picked " + d.get().id() + " (grade " + d.get().grade() + ")");
            List<CurseEntity> out = CurseSpawner.spawnGroup(l, d.get(), pos);
            h.assertTrue(!out.isEmpty(), "real data: " + d.get().id() + " spawns at value " + v);
            for (CurseEntity c : out) {
                h.assertTrue(CurseGrades.tier(c.grade()) == i, "spawned " + c.curseId() + " is of the band's grade");
                c.discard();
            }
            checked++;
        }
        NegativeEnergy.clear(l, pos);
        JjkCraft.LOG.info("SpawnTests.gradeFollowsValue: {} curse data files, {} bands checked against real data", real.size(), checked);
        h.succeed();
    }
}
