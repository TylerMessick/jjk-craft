package com.tylermessick.jjkcraft.move.shrine;

import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.DomainDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Moves;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Cursed Fingers for the Vessel (Build spec Fingers formula): a Vessel's finger count unlocks Shrine by count (1
 * Dismantle, 3 Cleave, 6 Dismantle Web, 10 Malevolent Shrine, 15 Fuga, 20 World-Cutting Slash; the moves read it
 * through their unlock.fingers, the domain through {@link #DOMAIN_FINGERS}), marks finger N eaten and raises the
 * Takeover meter by {@link #TAKEOVER_PER_FINGER}. A non-Vessel takes 20 HP and the item is used up, nothing else (the
 * M4 item does that part).
 */
public final class Fingers {
    private Fingers() {}

    public static final int DOMAIN_FINGERS = 10, TAKEOVER_PER_FINGER = 5;
    /** The unlock ladder in order, for the HUD, tests and messages. */
    public static final int[] LADDER = {1, 3, 6, 10, 15, 20};

    /** Called by CursedFingerItem.eat after a Vessel's count rose (finger {@code index}, 0-based). */
    public static void onVesselEat(ServerPlayer p, int index) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.fingerMask |= 1 << index;
        d.takeover = Math.min(100, d.takeover + TAKEOVER_PER_FINGER);
        List<Component> unlocked = unlockedAt(p, d.fingers);
        if (!unlocked.isEmpty()) {
            for (Component c : unlocked) {
                p.sendSystemMessage(Component.translatable("jjkcraft.shrine.unlocked", c).withStyle(ChatFormatting.DARK_RED));
            }
            Moves.play(p, "jjkcraft:shrine.unlock", 1.2f, 1f);
        }
        ServerLevel level = p.serverLevel();
        SpellFx fx = SpellFx.create(level, Sr.TAKEOVER, "shrine", p.position());
        fx.setOwner(p);
        fx.setFollow(p).setSize(p.getBbWidth()).setLen(p.getBbHeight()).setStyle(1).setLife(36);
        level.addFreshEntity(fx);
        CeSystem.sync(p, true);
    }

    /** Names of what opens at exactly {@code count} fingers (moves of the Shrine technique, and the domain at 10). */
    public static List<Component> unlockedAt(ServerPlayer p, int count) {
        List<Component> out = new ArrayList<>();
        for (MoveDef m : JjkRegistries.moves(p.registryAccess())) {
            if ("shrine".equals(m.technique()) && m.unlock().fingers() == count) out.add(Component.translatable("move.jjkcraft." + m.id()));
        }
        if (count == DOMAIN_FINGERS) out.add(Component.translatable("domain.jjkcraft.malevolent_shrine"));
        return out;
    }

    /** DomainManager.UNLOCK: Shrine's domain opens by fingers, not grade. */
    public static Boolean domainUnlock(ServerPlayer p, DomainDef def) {
        if (!"shrine".equals(def.technique())) return null;
        return p.getData(ModAttachments.SORCERER).fingers >= DOMAIN_FINGERS;
    }

    /** True if the shrine move with this id is unlocked for this sorcerer (tests). */
    public static boolean unlocked(SorcererData d, MoveDef m) {
        return d.origin == Origin.VESSEL && Moves.unlocked(d, m);
    }
}
