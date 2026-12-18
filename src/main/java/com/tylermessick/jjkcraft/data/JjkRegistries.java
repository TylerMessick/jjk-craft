package com.tylermessick.jjkcraft.data;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** The five content registries (Build spec section 4): datapack-loaded on world load and synced to clients. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class JjkRegistries {
    private JjkRegistries() {}

    public static final ResourceKey<Registry<Technique>> TECHNIQUE = key("technique");
    public static final ResourceKey<Registry<MoveDef>> MOVE = key("move");
    public static final ResourceKey<Registry<DomainDef>> DOMAIN = key("domain");
    public static final ResourceKey<Registry<CurseDef>> CURSE = key("curse");
    public static final ResourceKey<Registry<ToolDef>> TOOL = key("tool");

    private static <T> ResourceKey<Registry<T>> key(String path) {
        return ResourceKey.createRegistryKey(JjkCraft.id(path));
    }

    @SubscribeEvent
    static void onNewRegistries(DataPackRegistryEvent.NewRegistry e) {
        e.dataPackRegistry(TECHNIQUE, Technique.CODEC, Technique.CODEC);
        e.dataPackRegistry(MOVE, MoveDef.CODEC, MoveDef.CODEC);
        e.dataPackRegistry(DOMAIN, DomainDef.CODEC, DomainDef.CODEC);
        e.dataPackRegistry(CURSE, CurseDef.CODEC, CurseDef.CODEC);
        e.dataPackRegistry(TOOL, ToolDef.CODEC, ToolDef.CODEC);
    }

    /** All techniques sorted by id, so rolls iterate in a stable order on every machine. */
    public static List<Technique> techniques(RegistryAccess access) {
        return access.registry(TECHNIQUE).map(r -> r.stream().sorted(Comparator.comparing(Technique::id)).toList()).orElse(List.of());
    }

    public static Optional<Technique> technique(RegistryAccess access, ResourceLocation id) {
        if (id == null) return Optional.empty();
        return access.registry(TECHNIQUE).flatMap(r -> r.getOptional(id));
    }

    public static List<MoveDef> moves(RegistryAccess access) {
        return access.registry(MOVE).map(r -> r.stream().sorted(Comparator.comparing(MoveDef::id)).toList()).orElse(List.of());
    }

    public static Optional<DomainDef> domain(RegistryAccess access, ResourceLocation id) {
        if (id == null) return Optional.empty();
        return access.registry(DOMAIN).flatMap(r -> r.getOptional(id));
    }

    /** Domain by bare id ("unlimited_void") or full id. */
    public static Optional<DomainDef> domain(net.minecraft.server.MinecraftServer server, String id) {
        return domain(server.registryAccess(), id.contains(":") ? ResourceLocation.parse(id) : com.tylermessick.jjkcraft.JjkCraft.id(id));
    }
}
