package com.tylermessick.jjkcraft.core;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.data.Technique;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Awakening (Build spec section 3): origin roll first (weights in origins.json), then a weighted technique roll
 * (weights in technique JSON, renormalized over techniques not taken when unique_techniques=true).
 * The seed is the world seed XOR the player UUID, so the same player in the same world always rolls the same.
 */
public final class Awakening {
    private Awakening() {}

    public record Result(Origin origin, @Nullable String technique) {}

    public static final String SHRINE = "shrine";

    public static long seed(long worldSeed, UUID uuid) {
        return worldSeed ^ uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits();
    }

    /** Pure roll, no side effects. {@code pool} must be sorted by id (JjkRegistries.techniques does this). */
    public static Result roll(long worldSeed, UUID uuid, List<Technique> pool, Set<String> taken, boolean unique,
                              GameData.Origins origins) {
        RandomSource r = RandomSource.create(seed(worldSeed, uuid));
        double o = r.nextDouble();
        double t = r.nextDouble(); // always drawn, so the technique draw never depends on the origin draw
        double total = origins.sorcerer() + origins.heavenlyRestriction() + origins.vessel();
        Origin origin;
        if (o * total < origins.sorcerer()) origin = Origin.SORCERER;
        else if (o * total < origins.sorcerer() + origins.heavenlyRestriction()) origin = Origin.HEAVENLY_RESTRICTION;
        else origin = Origin.VESSEL;

        if (origin == Origin.HEAVENLY_RESTRICTION) return new Result(origin, null);
        if (origin == Origin.VESSEL) {
            boolean shrineExists = pool.stream().anyMatch(x -> x.id().equals(SHRINE));
            if (shrineExists && !(unique && taken.contains(SHRINE))) return new Result(origin, SHRINE);
            origin = Origin.SORCERER; // shrine already held: this player awakens as a plain sorcerer
        }
        return new Result(origin, pickTechnique(t, pool, unique ? taken : Set.of()));
    }

    @Nullable
    static String pickTechnique(double t, List<Technique> pool, Set<String> taken) {
        List<Technique> eligible = pool.stream().filter(x -> x.rollWeight() > 0 && !taken.contains(x.id())).toList();
        if (eligible.isEmpty()) eligible = pool.stream().filter(x -> x.rollWeight() > 0).toList(); // all taken: ignore uniqueness
        if (eligible.isEmpty()) return null;
        double total = eligible.stream().mapToDouble(Technique::rollWeight).sum();
        double pick = t * total;
        for (Technique x : eligible) {
            pick -= x.rollWeight();
            if (pick < 0) return x.id();
        }
        return eligible.get(eligible.size() - 1).id();
    }

    /** Awakens a non-sorcerer. Returns false if already awakened. */
    public static boolean awaken(ServerPlayer player) {
        SorcererData d = player.getData(ModAttachments.SORCERER);
        if (d.awakened()) return false;
        var server = player.server;
        TechniqueHolders holders = TechniqueHolders.get(server);
        boolean unique = JjkConfig.uniqueTechniques();
        // only techniques this build can play (they have moves in the data) are rolled; the rest join as their
        // milestones land, so nobody awakens into a technique with an empty bar
        java.util.Set<String> playable = new java.util.HashSet<>();
        JjkRegistries.moves(server.registryAccess()).forEach(m -> playable.add(m.technique()));
        List<Technique> pool = JjkRegistries.techniques(server.registryAccess()).stream().filter(t -> playable.contains(t.id())).toList();
        if (pool.isEmpty()) pool = JjkRegistries.techniques(server.registryAccess());
        Result res = roll(server.getWorldData().worldGenOptions().seed(), player.getUUID(),
                pool, holders.takenBy(player.getUUID()), unique, GameData.origins());
        d.origin = res.origin();
        d.technique = null;
        if (res.technique() != null && !(res.origin() == Origin.SORCERER && "admin".equals(JjkConfig.techniqueAssignment()))) {
            setTechnique(player, d, JjkCraft.id(res.technique()));
        }
        d.gradeIndex = 0;
        d.ce = d.origin.hasCe() ? GameData.grade(0).maxCe() : 0;
        Stats.apply(player);
        CeSystem.sync(player, true);
        announce(player, d);
        JjkCraft.LOG.info("{} awakened: origin={} technique={}", player.getGameProfile().getName(), d.origin, d.technique);
        return true;
    }

    public static void setTechnique(ServerPlayer player, SorcererData d, @Nullable ResourceLocation id) {
        TechniqueHolders holders = TechniqueHolders.get(player.server);
        holders.release(player.getUUID());
        boolean changed = !java.util.Objects.equals(d.technique, id);
        d.technique = id;
        if (id != null) holders.claim(id.getPath(), player.getUUID());
        if (changed) com.tylermessick.jjkcraft.move.CastPipeline.onTechniqueChanged(player);
    }

    private static void announce(ServerPlayer p, SorcererData d) {
        Component title = Component.translatable("jjkcraft.awakening.title").withStyle(ChatFormatting.BOLD);
        Component sub = switch (d.origin) {
            case HEAVENLY_RESTRICTION -> Component.translatable("origin.jjkcraft.heavenly_restriction");
            default -> d.technique == null
                    ? Component.translatable("origin.jjkcraft." + d.origin.key())
                    : Component.translatable("technique.jjkcraft." + d.technique.getPath());
        };
        p.connection.send(new ClientboundSetTitlesAnimationPacket(6, 50, 16));
        p.connection.send(new ClientboundSetTitleTextPacket(title));
        p.connection.send(new ClientboundSetSubtitleTextPacket(sub));
        p.sendSystemMessage(Component.translatable("jjkcraft.awakening.chat",
                Component.translatable("origin.jjkcraft." + d.origin.key()), sub.copy().withStyle(ChatFormatting.AQUA)));
        p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0f, 0.55f);
        p.level().playSound(null, p.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.0f, 0.8f);
    }
}
