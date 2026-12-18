package com.tylermessick.jjkcraft.move.strawdoll;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.item.strawdoll.RemnantItem;
import com.tylermessick.jjkcraft.item.strawdoll.RemnantLink;
import com.tylermessick.jjkcraft.move.Executors;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Straw Doll technique: hammer and nails, curse at a distance. init() runs in the mod constructor (its own items, data
 * component and listeners); register() runs in common setup (its four executors).
 * <ul>
 *   <li>Nail Volley (projectile): the hammer strikes three tossed nails; they fly where you look and stay embedded.</li>
 *   <li>Hairpin (detonate_marks): every embedded nail within range bursts into spikes laid along the nail.</li>
 *   <li>Resonance (remote_curse): nail a Remnant to the straw doll; the curse lands on its owner, through walls.</li>
 *   <li>Hammer Slam (melee_launch): a reinforced rising hammer blow that launches the target.</li>
 * </ul>
 */
public final class StrawDollMoves {
    private StrawDollMoves() {}

    public static final String TECHNIQUE = "straw_doll";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(JjkCraft.MOD_ID);
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(JjkCraft.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<RemnantLink>> REMNANT_LINK =
            COMPONENTS.registerComponentType("remnant", b -> b.persistent(RemnantLink.CODEC).networkSynchronized(RemnantLink.STREAM_CODEC));

    /** The cursed hammer, shown in the caster's right hand while a Straw Doll move plays. */
    public static final DeferredItem<Item> HAMMER = ITEMS.register("straw_doll_hammer", () -> new Item(new Item.Properties().stacksTo(1)));
    /** The straw doll Resonance nails a Remnant to. */
    public static final DeferredItem<Item> DOLL = ITEMS.register("straw_doll", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<RemnantItem> REMNANT = ITEMS.register("remnant", () -> new RemnantItem(new Item.Properties().stacksTo(1)));

    public static void init(IEventBus modBus) {
        ITEMS.register(modBus);
        COMPONENTS.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey().equals(ModRegistries.TAB.getKey())) {
                e.accept(HAMMER.get());
                e.accept(DOLL.get());
            }
        });
        if (FMLEnvironment.dist.isClient()) com.tylermessick.jjkcraft.client.strawdoll.StrawDollClient.init(modBus);
    }

    public static void register() {
        Executors.register("projectile", NailVolley::new);
        Executors.register("detonate_marks", Hairpin::new);
        Executors.register("remote_curse", Resonance::new);
        Executors.register("melee_launch", HammerSlam::new);
    }
}
