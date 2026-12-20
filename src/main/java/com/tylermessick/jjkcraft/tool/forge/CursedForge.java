package com.tylermessick.jjkcraft.tool.forge;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.hub.HubSite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Cursed Forge (Design tab: Jujutsu High's forge room): forges Grade 4 to 2 cursed tools from Cursed Cores and
 * vanilla metals ({@link ForgeRecipes}). Placed by code at the hub's forge marker (the hearth alcove of the forge room)
 * once the campus stands; craftable nowhere else.
 */
public final class CursedForge {
    private CursedForge() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(JjkCraft.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(JjkCraft.MOD_ID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, JjkCraft.MOD_ID);

    public static final DeferredBlock<CursedForgeBlock> FORGE = BLOCKS.register("cursed_forge", () -> new CursedForgeBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1f, 3600000f).lightLevel(s -> 11).noOcclusion()));
    public static final DeferredItem<BlockItem> FORGE_ITEM = ITEMS.register("cursed_forge", () -> new BlockItem(FORGE.get(), new Item.Properties()));
    public static final DeferredHolder<MenuType<?>, MenuType<ForgeMenu>> MENU = MENUS.register("cursed_forge",
            () -> new MenuType<>(ForgeMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static void init(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        MENUS.register(modBus);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, CursedForge::placeAtHub);
    }

    private static boolean checked;

    /** Once per server run, after the campus is placed: the forge goes into the forge room's hearth. */
    static void placeAtHub(ServerTickEvent.Post e) {
        if (checked || e.getServer().getTickCount() % 40 != 0) return;
        HubSite site = HubSite.get(e.getServer());
        if (!site.placed()) {
            if (e.getServer().getTickCount() > 2400) checked = true;
            return;
        }
        checked = true;
        ServerLevel level = e.getServer().overworld();
        BlockPos at = site.marker("forge");
        if (!level.getBlockState(at).is(FORGE.get())) {
            level.setBlock(at, FORGE.get().defaultBlockState(), Block.UPDATE_ALL);
            JjkCraft.LOG.info("Cursed Forge placed at {}", at);
        }
    }

    public static void resetCheck() {
        checked = false;
    }
}
