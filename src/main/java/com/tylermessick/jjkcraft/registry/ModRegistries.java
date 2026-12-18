package com.tylermessick.jjkcraft.registry;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.TrainingDummy;
import com.tylermessick.jjkcraft.item.TrainingDummyItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Entities, items and the creative tab. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class ModRegistries {
    private ModRegistries() {}

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, JjkCraft.MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, JjkCraft.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, JjkCraft.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<TrainingDummy>> TRAINING_DUMMY = ENTITIES.register("training_dummy",
            () -> EntityType.Builder.<TrainingDummy>of(TrainingDummy::new, MobCategory.MISC).sized(0.7f, 1.95f).clientTrackingRange(10)
                    .build(JjkCraft.id("training_dummy").toString()));

    /** The synced technique shape (Build spec section 8). Never saved; tracked every tick so projectiles stay smooth. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.tylermessick.jjkcraft.entity.SpellFx>> SPELL_FX = ENTITIES.register("spell_fx",
            () -> EntityType.Builder.<com.tylermessick.jjkcraft.entity.SpellFx>of(com.tylermessick.jjkcraft.entity.SpellFx::new, MobCategory.MISC)
                    .sized(0.25f, 0.25f).clientTrackingRange(10).updateInterval(1).noSave().noSummon().fireImmune()
                    .build(JjkCraft.id("spell_fx").toString()));

    /** A closed domain's barrier shell (M3). Never saved: the domain core rebuilds or collapses domains on load. */
    public static final DeferredHolder<EntityType<?>, EntityType<com.tylermessick.jjkcraft.entity.domain.BarrierEntity>> DOMAIN_BARRIER = ENTITIES.register("domain_barrier",
            () -> EntityType.Builder.<com.tylermessick.jjkcraft.entity.domain.BarrierEntity>of(com.tylermessick.jjkcraft.entity.domain.BarrierEntity::new, MobCategory.MISC)
                    .sized(1f, 1f).clientTrackingRange(16).updateInterval(2).noSave().noSummon().fireImmune()
                    .build(JjkCraft.id("domain_barrier").toString()));

    public static final DeferredHolder<Item, TrainingDummyItem> TRAINING_DUMMY_ITEM = ITEMS.register("training_dummy",
            () -> new TrainingDummyItem(new Item.Properties().stacksTo(16)));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.jjkcraft"))
            .icon(() -> new ItemStack(TRAINING_DUMMY_ITEM.get()))
            .displayItems((params, out) -> out.accept(TRAINING_DUMMY_ITEM.get()))
            .build());

    @SubscribeEvent
    static void onAttributes(EntityAttributeCreationEvent e) {
        e.put(TRAINING_DUMMY.get(), TrainingDummy.attributes().build());
    }
}
