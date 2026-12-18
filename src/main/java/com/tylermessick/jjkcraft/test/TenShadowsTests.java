package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.Awakening;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.tenshadows.DivineDog;
import com.tylermessick.jjkcraft.entity.tenshadows.Shikigami;
import com.tylermessick.jjkcraft.entity.tenshadows.Toad;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.tenshadows.ShadowData;
import com.tylermessick.jjkcraft.move.tenshadows.TenShadowsMoves;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** M2 acceptance for Ten Shadows: summons belong to their caster and go when the technique does. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TenShadowsTests {
    private TenShadowsTests() {}

    private static final Vec3 LOOK = new Vec3(0.6, 0, 0.8);

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void dogsDespawnOnTechniqueChange(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "ten_shadows", 5);
        Reject r = CastPipeline.press(p, "z", false, LOOK, -1);
        h.assertTrue(r == Reject.NONE, "Divine Dogs should cast, got " + r);
        h.runAfterDelay(12, () -> {
            List<DivineDog> dogs = Owned.entities(p.getUUID(), DivineDog.class);
            h.assertTrue(dogs.size() == 2, "two Divine Dogs should be out, found " + dogs.size());
            h.assertTrue(dogs.stream().anyMatch(d -> d.variant() == DivineDog.WHITE) && dogs.stream().anyMatch(d -> d.variant() == DivineDog.BLACK),
                    "one white and one black dog");
            for (DivineDog d : dogs) {
                h.assertTrue(d.isAlive() && !d.isRemoved(), "dog must be alive in the world");
                h.assertTrue(d.isAlliedTo(p), "a dog is allied to its summoner");
                h.assertTrue(!d.validTarget(p), "a dog never targets its summoner");
            }
            h.assertTrue(dogs.get(0).isAlliedTo(dogs.get(1)), "the summoner's shikigami are allies");
            List<SpellFx> pools = Owned.entities(p.getUUID(), SpellFx.class);
            h.assertTrue(!pools.isEmpty(), "the dogs rise out of shadow pools");
            SorcererData d = p.getData(ModAttachments.SORCERER);
            Awakening.setTechnique(p, d, JjkCraft.id("limitless"));
            for (DivineDog dog : dogs) h.assertTrue(dog.isRemoved(), "a technique change must discard the dogs at once");
            for (SpellFx fx : pools) h.assertTrue(fx.isRemoved(), "and their pools");
            h.assertTrue(Owned.entities(p.getUUID(), Shikigami.class).isEmpty(), "nothing of Ten Shadows may stay owned");
            CastTests.done(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void destroyedShikigamiStaysAway(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "ten_shadows", 5);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        ShadowData sd = TenShadowsMoves.data(p);
        sd.destroyedUntil.put("toad", p.level().getGameTime() + TenShadowsMoves.DAY_T);
        float ce = d.ce;
        Reject r = CastPipeline.press(p, "c", false, LOOK, -1);
        h.assertTrue(r == Reject.NONE, "the press goes through the pipeline, got " + r);
        h.assertTrue(Math.abs(d.ce - ce) < 0.01f, "a destroyed Toad's cast must give the CE back, " + ce + " -> " + d.ce);
        h.assertTrue(d.cooldowns.isEmpty(), "and start no cooldown");
        sd.destroyedUntil.put("divine_dog_white", p.level().getGameTime() + TenShadowsMoves.DAY_T);
        CastPipeline.reset(p);
        h.assertTrue(CastPipeline.press(p, "z", false, LOOK, -1) == Reject.NONE, "Divine Dogs with one dog left still casts");
        h.runAfterDelay(12, () -> {
            h.assertTrue(Owned.entities(p.getUUID(), Toad.class).isEmpty(), "no Toad may rise while it is destroyed");
            List<DivineDog> dogs = Owned.entities(p.getUUID(), DivineDog.class);
            h.assertTrue(dogs.size() == 1 && dogs.get(0).variant() == DivineDog.BLACK, "only the black dog rises, found " + dogs.size());
            CastTests.done(h, p);
        });
    }

    @GameTest(template = "empty")
    public static void shadowDataSaves(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "ten_shadows", 5);
        ShadowData sd = TenShadowsMoves.data(p);
        sd.inventory.set(3, new ItemStack(Items.ENDER_PEARL, 5));
        sd.destroyedUntil.put("nue", 1234L);
        sd.totality = true;
        CompoundTag t = sd.serializeNBT(p.registryAccess());
        ShadowData back = new ShadowData();
        back.deserializeNBT(p.registryAccess(), t);
        h.assertTrue(back.inventory.size() == 9, "nine shadow slots");
        h.assertTrue(back.inventory.get(3).is(Items.ENDER_PEARL) && back.inventory.get(3).getCount() == 5, "the shadow inventory must save");
        h.assertTrue(back.until("nue") == 1234L && back.totality, "destroyed timers and Totality must save");
        CastTests.done(h, p);
    }
}
