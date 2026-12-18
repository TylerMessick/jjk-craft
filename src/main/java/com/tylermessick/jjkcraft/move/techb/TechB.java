package com.tylermessick.jjkcraft.move.techb;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.net.TechBNet.S2CTechB;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Shared state for the M5-b techniques (Cursed Speech, Ratio, Boogie Woogie, Cursed Spirit Manipulation): the
 * jjkcraft:techb attachment, the owner HUD sync, and grade helpers.
 */
public final class TechB {
    private TechB() {}

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, JjkCraft.MOD_ID);
    public static final Supplier<AttachmentType<TechBData>> DATA = ATTACHMENTS.register("techb",
            () -> AttachmentType.serializable(TechBData::new).copyOnDeath().build());

    private static boolean registered;

    /** Called from each M5-b technique's init; registers the attachment once. */
    public static synchronized void init(IEventBus modBus) {
        if (registered) return;
        registered = true;
        ATTACHMENTS.register(modBus);
    }

    public static TechBData data(Player p) {
        return p.getData(DATA);
    }

    /** Overtime on, per player (not saved: the toggle ends at logout like every toggle). */
    public static final Map<UUID, Boolean> OVERTIME = new HashMap<>();

    private static final Map<UUID, Integer> SENT = new HashMap<>();

    /** Sends the owner's HUD state when it changed (or always with {@code force}). */
    public static void sync(ServerPlayer p, boolean force) {
        CompoundTag t = state(p);
        int h = t.hashCode();
        Integer old = SENT.get(p.getUUID());
        if (!force && old != null && old == h) return;
        SENT.put(p.getUUID(), h);
        PacketDistributor.sendToPlayer(p, new S2CTechB(S2CTechB.STATE, t));
    }

    public static void forget(UUID id) {
        SENT.remove(id);
        OVERTIME.remove(id);
    }

    static CompoundTag state(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        TechBData b = data(p);
        long now = p.level().getGameTime();
        CompoundTag t = new CompoundTag();
        t.putInt("strain", d.throatStrain);
        if (b.silenced(now)) t.putLong("silenceEnd", b.silenceUntil);
        ListTag l = new ListTag();
        for (TechBData.Entry e : b.roster) {
            CompoundTag c = new CompoundTag();
            c.putString("curse", e.curse);
            c.putInt("grade", e.grade);
            c.putBoolean("out", e.out != null);
            l.add(c);
        }
        t.put("roster", l);
        t.putInt("selected", b.roster.isEmpty() ? 0 : Math.floorMod(b.selected, b.roster.size()));
        t.putBoolean("overtime", OVERTIME.getOrDefault(p.getUUID(), false));
        return t;
    }

    /** Tells a player to black out their screen for {@code t} ticks (Cursed Speech's Sleep on players). */
    public static void blackout(ServerPlayer p, int t) {
        CompoundTag c = new CompoundTag();
        c.putInt("t", t);
        PacketDistributor.sendToPlayer(p, new S2CTechB(S2CTechB.BLACKOUT, c));
    }

    // ---------------------------------------------------------------- grades

    /**
     * Grade index (0 = Grade 4 .. 5 = Special) of anything a technique can target: a player's sorcerer grade (-1 for a
     * non-sorcerer), a curse's grade, and -1 for everything else (ordinary mobs rank below every sorcerer).
     */
    public static int gradeOf(Entity e) {
        if (e instanceof CurseEntity c) return c.grade();
        if (e instanceof Player p) {
            SorcererData d = p.getData(ModAttachments.SORCERER);
            return d.awakened() ? d.gradeIndex : -1;
        }
        return -1;
    }

    /** The Design tab's "grade" as a number for costs and Uzumaki: Grade 4 = 1, Grade 3 = 2, Grade 2 = 3, Grade 1 = 4, Special = 5. */
    public static int gradeNumber(int gradeIndex) {
        return com.tylermessick.jjkcraft.entity.curse.CurseGrades.tier(gradeIndex) + 1;
    }

    /** moveCost-style discount by the caster's Control (Build spec section 3). */
    public static float discounted(SorcererData d, float ce) {
        return ce * (1 - GameData.grade(d.gradeIndex).control());
    }
}
