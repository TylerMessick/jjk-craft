package com.tylermessick.jjkcraft.hub;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.hub.detention.DetentionGateBlock;
import com.tylermessick.jjkcraft.hub.detention.FingerVaultBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * M4 hub content: Tokyo Jujutsu High (mission board, examiner), the Detention Center (gate, finger vaults), the 20
 * Cursed Fingers, the player's hub attachment and the hub sounds. Called once from {@link JjkCraft}.
 */
public final class HubReg {
    private HubReg() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(JjkCraft.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(JjkCraft.MOD_ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, JjkCraft.MOD_ID);
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, JjkCraft.MOD_ID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, JjkCraft.MOD_ID);

    public static final Supplier<AttachmentType<HubData>> HUB = ATTACHMENTS.register("hub",
            () -> AttachmentType.serializable(HubData::new).copyOnDeath().build());

    public static final DeferredBlock<MissionBoardBlock> MISSION_BOARD = BLOCKS.register("mission_board",
            () -> new MissionBoardBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(-1f, 3600000f)
                    .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK)));
    public static final DeferredBlock<DetentionGateBlock> DETENTION_GATE = BLOCKS.register("detention_gate",
            () -> new DetentionGateBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1f, 3600000f)
                    .noCollission().noLootTable().lightLevel(s -> 3).pushReaction(PushReaction.BLOCK)));
    public static final DeferredBlock<FingerVaultBlock> FINGER_VAULT = BLOCKS.register("finger_vault",
            () -> new FingerVaultBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(-1f, 3600000f)
                    .sound(SoundType.BONE_BLOCK).noOcclusion().noLootTable().lightLevel(s -> s.getValue(FingerVaultBlock.OPEN) ? 2 : 7)
                    .pushReaction(PushReaction.BLOCK)));

    public static final DeferredItem<BlockItem> MISSION_BOARD_ITEM = ITEMS.registerSimpleBlockItem(MISSION_BOARD);

    /** cursed_finger_01 .. cursed_finger_20 (Build spec section 1), index 0..19. */
    public static final List<DeferredItem<CursedFingerItem>> FINGERS = new ArrayList<>();

    static {
        for (int i = 0; i < 20; i++) {
            int idx = i;
            FINGERS.add(ITEMS.register(String.format("cursed_finger_%02d", i + 1),
                    () -> new CursedFingerItem(idx, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant())));
        }
    }

    public static final DeferredHolder<EntityType<?>, EntityType<ExaminerEntity>> EXAMINER = ENTITIES.register("examiner",
            () -> EntityType.Builder.<ExaminerEntity>of(ExaminerEntity::new, MobCategory.MISC).sized(0.7f, 2.05f)
                    .clientTrackingRange(10).build(JjkCraft.id("examiner").toString()));

    public static final DeferredHolder<SoundEvent, SoundEvent> BOARD_OPEN = sound("hub.board_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> MISSION_DONE = sound("hub.mission_done");
    public static final DeferredHolder<SoundEvent, SoundEvent> PROMOTED = sound("hub.promoted");
    public static final DeferredHolder<SoundEvent, SoundEvent> EXAM_BEGIN = sound("hub.exam_begin");
    public static final DeferredHolder<SoundEvent, SoundEvent> EXAMINER_STRIKE = sound("hub.examiner_strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> EXAMINER_STOMP = sound("hub.examiner_stomp");
    public static final DeferredHolder<SoundEvent, SoundEvent> TALISMAN = sound("hub.talisman");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROOM_SHIFT = sound("hub.room_shift");
    public static final DeferredHolder<SoundEvent, SoundEvent> GATE = sound("hub.detention_gate");
    public static final DeferredHolder<SoundEvent, SoundEvent> VAULT_OPEN = sound("hub.vault_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> FINGER_EAT = sound("hub.finger_eat");
    public static final DeferredHolder<SoundEvent, SoundEvent> FB_ROAR = sound("finger_bearer.roar");
    public static final DeferredHolder<SoundEvent, SoundEvent> FB_CLAW = sound("finger_bearer.claw");
    public static final DeferredHolder<SoundEvent, SoundEvent> FB_POUNCE = sound("finger_bearer.pounce");
    public static final DeferredHolder<SoundEvent, SoundEvent> FB_SLAM = sound("finger_bearer.slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> FB_SEVER = sound("finger_bearer.sever");
    public static final DeferredHolder<SoundEvent, SoundEvent> FB_REGROW = sound("finger_bearer.regrow");
    public static final DeferredHolder<SoundEvent, SoundEvent> FB_SPIT = sound("finger_bearer.spit");
    public static final DeferredHolder<SoundEvent, SoundEvent> FB_MOUTH = sound("finger_bearer.mouth");
    public static final DeferredHolder<SoundEvent, SoundEvent> FB_DEATH = sound("finger_bearer.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> FB_SKITTER = sound("finger_bearer.skitter");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(JjkCraft.id(name)));
    }

    public static void init(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        ATTACHMENTS.register(modBus);
        SOUNDS.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, e -> e.put(EXAMINER.get(), ExaminerEntity.attributes().build()));
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey() == com.tylermessick.jjkcraft.registry.ModRegistries.TAB.getKey()) {
                e.accept(MISSION_BOARD_ITEM.get());
                FINGERS.forEach(f -> e.accept(f.get()));
            }
        });
    }

    public static Block block(DeferredBlock<?> b) {
        return b.get();
    }
}
