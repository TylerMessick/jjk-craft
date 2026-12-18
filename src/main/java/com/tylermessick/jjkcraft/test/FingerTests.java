package com.tylermessick.jjkcraft.test;

import com.mojang.authlib.GameProfile;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.DomainDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.domain.DomainManager;
import com.tylermessick.jjkcraft.hub.HubReg;
import com.tylermessick.jjkcraft.move.shrine.Fingers;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Cursed Fingers (M5, Build spec Fingers formula). */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FingerTests {
    private FingerTests() {}

    static ServerPlayer eater(GameTestHelper h, Origin origin) {
        FakePlayer p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "jjk-finger")) {
            @Override
            public boolean isInvulnerableTo(DamageSource source) {
                return false;
            }
        };
        p.setPos(h.absoluteVec(new Vec3(1.5, 1, 1.5)));
        try { // a new player is spawn-invulnerable for 60 ticks; these tests hurt it at once
            var f = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            f.setAccessible(true);
            f.setInt(p, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.origin = origin;
        d.gradeIndex = 0;
        d.technique = JjkCraft.id(origin == Origin.VESSEL ? "shrine" : "ratio");
        d.ce = CeSystem.maxCe(d);
        return p;
    }

    /** A non-Vessel eating a finger takes 20 HP, the item is used up, and nothing else changes. */
    @GameTest(template = "empty")
    public static void nonVesselTakesDamage(GameTestHelper h) {
        ServerPlayer p = eater(h, Origin.SORCERER);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
        p.setHealth(40);
        ItemStack stack = new ItemStack(HubReg.FINGERS.get(4).get(), 2);
        ItemStack left = stack.finishUsingItem(h.getLevel(), p);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        h.assertTrue(Math.abs(p.getHealth() - 20f) < 0.6f, "a non-Vessel takes 20 HP, health now " + p.getHealth());
        h.assertTrue(left.getCount() == 1, "the finger is used up, " + left.getCount() + " left of 2");
        h.assertTrue(d.fingers == 0 && d.fingerMask == 0 && d.takeover == 0, "nothing else changes: fingers " + d.fingers
                + " mask " + d.fingerMask + " takeover " + d.takeover);
        h.assertTrue(d.origin == Origin.SORCERER, "the eater stays a Sorcerer");
        h.succeed();
    }

    /** A Vessel unlocks Shrine by count: 1 Dismantle, 3 Cleave, 6 Web, 10 the domain, 15 Fuga, 20 World-Cutting Slash. */
    @GameTest(template = "empty")
    public static void unlockOrder(GameTestHelper h) {
        ServerPlayer p = eater(h, Origin.VESSEL);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        List<MoveDef> shrine = new ArrayList<>();
        for (MoveDef m : JjkRegistries.moves(h.getLevel().registryAccess())) if ("shrine".equals(m.technique())) shrine.add(m);
        h.assertTrue(shrine.size() == 5, "Shrine has 5 moves, found " + shrine.size());
        DomainDef dom = JjkRegistries.domain(h.getLevel().registryAccess(), JjkCraft.id("malevolent_shrine")).orElse(null);
        h.assertTrue(dom != null && "open".equals(dom.type()), "Malevolent Shrine is an open domain");
        String[] expect = {"dismantle", "cleave", "dismantle_web", "malevolent_shrine", "fuga", "world_cutting_slash"};
        List<String> order = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            ItemStack stack = new ItemStack(HubReg.FINGERS.get(i).get(), 1);
            stack.finishUsingItem(h.getLevel(), p);
            h.assertTrue(d.fingers == i + 1, "finger " + (i + 1) + " counted, fingers " + d.fingers);
            h.assertTrue((d.fingerMask & (1 << i)) != 0, "finger " + (i + 1) + " is marked eaten");
            for (MoveDef m : shrine) {
                boolean open = Fingers.unlocked(d, m);
                if (open && !order.contains(m.id())) order.add(m.id());
                h.assertTrue(open == (d.fingers >= m.unlock().fingers()), m.id() + " at " + d.fingers + " fingers");
            }
            Boolean dm = DomainManager.UNLOCK.apply(p, dom);
            h.assertTrue(dm != null && dm == (d.fingers >= 10), "domain gate at " + d.fingers + " fingers: " + dm);
            if (Boolean.TRUE.equals(dm) && !order.contains("malevolent_shrine")) order.add("malevolent_shrine");
            int[] at = {1, 3, 6, 10, 15, 20};
            for (int k = 0; k < at.length; k++) {
                if (d.fingers == at[k]) h.assertTrue(order.size() == k + 1 && order.get(k).equals(expect[k]),
                        "at " + at[k] + " fingers " + expect[k] + " opens, order so far " + order);
            }
        }
        h.assertTrue(d.takeover == 100, "the Takeover meter rises 5 a finger, now " + d.takeover);
        h.assertTrue(String.join(",", order).equals(String.join(",", expect)), "unlock order " + order);
        h.succeed();
    }
}
