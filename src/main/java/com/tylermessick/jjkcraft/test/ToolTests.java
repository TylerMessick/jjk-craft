package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.data.ToolDef;
import com.tylermessick.jjkcraft.domain.Counters;
import com.tylermessick.jjkcraft.move.limitless.InfinitySystem;
import com.tylermessick.jjkcraft.tool.CursedTools;
import com.tylermessick.jjkcraft.tool.ToolAbilities;
import com.tylermessick.jjkcraft.tool.forge.ForgeRecipes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Cursed tools (Design tab, Cursed tools): the Inverted Spear of Heaven goes through Infinity (an ordinary blade does
 * not) and its hit nullifies the target's Infinity; the Hollow Wicker Basket counts as a sure-hit counter while held;
 * every tool's item stats match its data file; the forge turns cores and metal into a tool.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ToolTests {
    private ToolTests() {}

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void spearBypassesInfinity(GameTestHelper h) {
        ServerPlayer p = SentencingTests.plain(h, "jjk-test-spear");
        IronGolem g = h.spawn(EntityType.IRON_GOLEM, new Vec3(1.5, 1, 1.5));
        g.setNoAi(true);
        InfinitySystem.enable(g, 1f, 0.55f, 0.3f, 3f, 100, List.of("amplification", "sure_hit", "inverted_spear", "black_flash", "soul"));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        float before = g.getHealth();
        g.invulnerableTime = 0;
        g.hurt(p.damageSources().playerAttack(p), 6f);
        h.assertTrue(g.getHealth() == before, "Infinity stops an iron sword");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CursedTools.INVERTED_SPEAR.get()));
        g.invulnerableTime = 0;
        g.hurt(p.damageSources().playerAttack(p), 6f);
        h.assertTrue(g.getHealth() < before, "the Inverted Spear of Heaven goes through Infinity");
        h.assertFalse(InfinitySystem.active(g), "and its hit nullifies the target's Infinity");
        g.discard();
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void basketCountersSureHit(GameTestHelper h) {
        ServerPlayer owner = CastTests.sorcerer(h, "deadly_sentencing", 4);
        ServerPlayer p = SentencingTests.plain(h, "jjk-test-basket");
        h.assertFalse(Counters.blocksSureHit(p, owner), "an empty-handed non-sorcerer has no counter");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(CursedTools.HOLLOW_WICKER_BASKET.get()));
        h.assertTrue(Counters.blocksSureHit(p, owner), "the Hollow Wicker Basket held counters sure-hit");
        h.assertTrue(ToolAbilities.bossTier(owner), "a player is boss-tier for the Prison Realm");
        CastTests.done(h, owner);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void statsMatchData(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var reg = server.registryAccess().registryOrThrow(JjkRegistries.TOOL);
        h.assertTrue(reg.size() == 13, "13 cursed tools in the data, found " + reg.size());
        for (CursedTools.Spec s : CursedTools.SPECS.values()) {
            ToolDef d = reg.get(JjkCraft.id(s.id()));
            h.assertTrue(d != null, "tool data for " + s.id());
            h.assertTrue(d.grade() == s.grade() && d.damage() == s.damage() && Math.abs(d.speed() - s.speed()) < 1e-4 && d.unique() == s.unique(),
                    s.id() + ": item stats must match tool/" + s.id() + ".json");
            h.assertTrue(BuiltInRegistries.ITEM.containsKey(JjkCraft.id(s.id())), "item " + s.id() + " registered");
        }
        // the forge: two Grade 4 cores, three iron and a leather make a Slaughter Demon
        ServerPlayer p = SentencingTests.plain(h, "jjk-test-forge");
        ForgeRecipes.Recipe r = ForgeRecipes.ALL.get(0);
        h.assertTrue(ForgeRecipes.forge(p.getInventory(), r).isEmpty(), "no parts, no tool");
        for (ForgeRecipes.Part part : r.parts()) p.getInventory().add(new ItemStack(part.get(), part.count()));
        ItemStack out = ForgeRecipes.forge(p.getInventory(), r);
        h.assertTrue(out.is(CursedTools.SLAUGHTER_DEMON.get()), "the forge makes " + r.result() + ", got " + out);
        for (ForgeRecipes.Part part : r.parts()) h.assertTrue(ForgeRecipes.have(p.getInventory(), part.get()) == 0, "the parts are spent");
        h.succeed();
    }
}
