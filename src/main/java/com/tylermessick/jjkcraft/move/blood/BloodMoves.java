package com.tylermessick.jjkcraft.move.blood;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Executors;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Blood Manipulation (palette dark #3A0008, mid #7A0010, highlight #FF2A3D; every blood mesh carries a wet specular dot).
 * Every move spends HP with its CE (hp_cost); a Blood Pack's stored blood pays that HP first ({@link BloodReserve}).
 * <ul>
 *   <li>Piercing Blood (beam, charge): blood compressed between the palms, fired as a thin fast line with a dense core.</li>
 *   <li>Slicing Exorcism (projectile): two thick spinning blood disks that bounce once.</li>
 *   <li>Flowing Red Scale (buff): veins rise and the skin flushes; speed, melee, immune to slowness and poison.</li>
 *   <li>Supernova (orbit_burst): six orbs of blood circle the body, then burst into shrapnel.</li>
 * </ul>
 * Executors bind by move id ("beam" and "projectile" are Hollow Purple's and Nail Volley's names too).
 */
public final class BloodMoves {
    private BloodMoves() {}

    public static final String TECHNIQUE = "blood_manipulation";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(JjkCraft.MOD_ID);
    public static final DeferredItem<BloodReserve.PackItem> BLOOD_PACK = ITEMS.register("blood_pack",
            () -> new BloodReserve.PackItem(new Item.Properties().stacksTo(16)));

    public static void init(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey().equals(ModRegistries.TAB.getKey())) e.accept(BLOOD_PACK.get());
        });
    }

    public static void register() {
        Executors.registerMove("piercing_blood", PiercingBlood::new);
        Executors.registerMove("slicing_exorcism", SlicingExorcism::new);
        Executors.registerMove("flowing_red_scale", FlowingRedScale::new);
        Executors.registerMove("supernova", Supernova::new);
        // the M5 names nobody else uses still get a name binding, so a data pack can point another move at them
        Executors.register("orbit_burst", Supernova::new);
        java.util.function.BiFunction<net.minecraft.server.level.ServerPlayer, Float, Float> prev = CastPipeline.HP_COST;
        CastPipeline.HP_COST = (p, hp) -> prev.apply(p, BloodReserve.pay(p, hp));
        java.util.function.ToDoubleFunction<net.minecraft.server.level.ServerPlayer> prevR = CastPipeline.HP_RESERVE;
        CastPipeline.HP_RESERVE = p -> prevR.applyAsDouble(p) + BloodReserve.get(p);
    }
}
