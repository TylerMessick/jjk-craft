package com.tylermessick.jjkcraft;

import com.mojang.logging.LogUtils;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.core.ModAttachments;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

/** Jujutsu Craft entry point. Registries are wired here; game logic lives in the packages named in the Build spec. */
@Mod(JjkCraft.MOD_ID)
public final class JjkCraft {
    public static final String MOD_ID = "jjkcraft";
    public static final Logger LOG = LogUtils.getLogger();

    public JjkCraft(IEventBus modBus, ModContainer container) {
        ModAttachments.TYPES.register(modBus);
        com.tylermessick.jjkcraft.combat.Sounds.REG.register(modBus);
        com.tylermessick.jjkcraft.registry.ModRegistries.ENTITIES.register(modBus);
        com.tylermessick.jjkcraft.registry.ModRegistries.ITEMS.register(modBus);
        com.tylermessick.jjkcraft.registry.ModRegistries.TABS.register(modBus);
        com.tylermessick.jjkcraft.anim.JjkAnimations.init(modBus);
        com.tylermessick.jjkcraft.move.TechniqueBootstrap.init(modBus);
        com.tylermessick.jjkcraft.domain.SureHits.init();
        com.tylermessick.jjkcraft.entity.curse.CurseEntities.init(modBus);
        com.tylermessick.jjkcraft.entity.curse.CurseBehaviors.init();
        com.tylermessick.jjkcraft.hub.HubReg.init(modBus);
        com.tylermessick.jjkcraft.boss.BossReg.init(modBus);
        com.tylermessick.jjkcraft.world.WorldSetup.init(modBus);
        container.registerConfig(ModConfig.Type.SERVER, JjkConfig.SERVER_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, JjkConfig.CLIENT_SPEC);
        LOG.info("Jujutsu Craft loading");
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
