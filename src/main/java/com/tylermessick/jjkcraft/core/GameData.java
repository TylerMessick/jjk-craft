package com.tylermessick.jjkcraft.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.io.Reader;
import java.util.List;
import java.util.Optional;

/**
 * Single-file tuning tables loaded with the datapack: grades.json and origins.json.
 * Server-side only; clients get derived values (max CE) through the sync payload.
 */
public final class GameData {
    private GameData() {}

    public record Origins(float sorcerer, float heavenlyRestriction, float vessel,
                          float hrDamage, float hrSpeed, float hrArmor) {
        public static final Codec<Origins> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("sorcerer").forGetter(Origins::sorcerer),
                Codec.FLOAT.fieldOf("heavenly_restriction").forGetter(Origins::heavenlyRestriction),
                Codec.FLOAT.fieldOf("vessel").forGetter(Origins::vessel),
                Codec.FLOAT.fieldOf("hr_damage").forGetter(Origins::hrDamage),
                Codec.FLOAT.fieldOf("hr_speed").forGetter(Origins::hrSpeed),
                Codec.FLOAT.fieldOf("hr_armor").forGetter(Origins::hrArmor)
        ).apply(i, Origins::new));
    }

    private static final Codec<List<Grade>> GRADES_CODEC = RecordCodecBuilder.create(i -> i.group(
            Grade.CODEC.listOf().fieldOf("grades").forGetter(l -> l)).apply(i, l -> l));

    private static volatile List<Grade> grades = List.of();
    private static volatile Origins origins = new Origins(1, 0, 0, 0, 0, 0);

    public static Grade grade(int index) {
        List<Grade> g = grades;
        if (g.isEmpty()) return Grade.EMPTY;
        return g.get(Math.max(0, Math.min(g.size() - 1, index)));
    }

    public static int gradeCount() {
        return grades.size();
    }

    public static Origins origins() {
        return origins;
    }

    /** Test/command hook: true once grades.json loaded with all six grades. */
    public static boolean loaded() {
        return grades.size() == 6;
    }

    public static final class Loader extends SimplePreparableReloadListener<Void> {
        private static final ResourceLocation GRADES = JjkCraft.id("jjkcraft/grades.json");
        private static final ResourceLocation ORIGINS = JjkCraft.id("jjkcraft/origins.json");

        @Override
        protected Void prepare(ResourceManager rm, ProfilerFiller profiler) {
            read(rm, GRADES).flatMap(j -> GRADES_CODEC.parse(JsonOps.INSTANCE, j)
                    .resultOrPartial(e -> JjkCraft.LOG.error("grades.json: {}", e))).ifPresent(l -> grades = List.copyOf(l));
            read(rm, ORIGINS).flatMap(j -> Origins.CODEC.parse(JsonOps.INSTANCE, j)
                    .resultOrPartial(e -> JjkCraft.LOG.error("origins.json: {}", e))).ifPresent(o -> origins = o);
            if (grades.size() != 6) JjkCraft.LOG.error("grades.json must hold 6 grades, has {}", grades.size());
            return null;
        }

        @Override
        protected void apply(Void v, ResourceManager rm, ProfilerFiller profiler) {}

        private static Optional<JsonElement> read(ResourceManager rm, ResourceLocation id) {
            Optional<Resource> r = rm.getResource(id);
            if (r.isEmpty()) {
                JjkCraft.LOG.error("Missing data file {}", id);
                return Optional.empty();
            }
            try (Reader reader = r.get().openAsReader()) {
                return Optional.of(JsonParser.parseReader(reader));
            } catch (Exception e) {
                JjkCraft.LOG.error("Could not read {}", id, e);
                return Optional.empty();
            }
        }
    }
}
