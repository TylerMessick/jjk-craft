package com.tylermessick.jjkcraft.boss;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** M6 bosses: their sounds, the Reroll Token, the shared curse behaviour "disaster_boss". Called once from {@link JjkCraft}. */
public final class BossReg {
    private BossReg() {}

    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, JjkCraft.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(JjkCraft.MOD_ID);
    public static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> SOUND = new LinkedHashMap<>();
    public static final List<String> BOSSES = List.of("rootmaw", "tidewyrm", "cindercrown", "patchwork");

    /** Sound events per boss (sounds/<boss>/<name>.ogg, tools/sound/gen_bosses.py). */
    static final String[] COMMON = {"roar", "swing", "slam", "phase", "death", "telegraph"};
    static final Map<String, String[]> OWN = Map.of(
            "rootmaw", new String[]{"root_burst", "bark_crack", "bark_block", "bloom"},
            "tidewyrm", new String[]{"wave", "swarm", "bite", "whirl"},
            "cindercrown", new String[]{"palm", "crown_flare"},
            "patchwork", new String[]{"stitch", "spike", "horde"});

    static {
        for (String b : BOSSES) {
            for (String s : COMMON) reg(b + "." + s);
            for (String s : OWN.get(b)) reg(b + "." + s);
        }
    }

    private static void reg(String name) {
        SOUND.put(name, SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(JjkCraft.id(name))));
    }

    public static final DeferredItem<RerollToken> REROLL_TOKEN = ITEMS.register("reroll_token",
            () -> new RerollToken(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    @Nullable
    public static SoundEvent sound(String name) {
        DeferredHolder<SoundEvent, SoundEvent> h = SOUND.get(name);
        return h == null ? null : h.get();
    }

    public static void init(IEventBus modBus) {
        SOUNDS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey() == CreativeModeTabs.SPAWN_EGGS || e.getTabKey() == CreativeModeTabs.OP_BLOCKS) return;
            if (e.getTabKey() == CreativeModeTabs.INGREDIENTS) {
                e.accept(RerollToken.of("disaster_flames"));
                e.accept(RerollToken.of("idle_transfiguration"));
            }
        });
        com.tylermessick.jjkcraft.domain.SureHits.register(SkandhaBite.NAME, new SkandhaBite());
        CurseBehaviors.register("disaster_boss", new CurseBehavior() {
            @Override
            public void tick(CurseEntity e) {
                if (e instanceof DisasterBoss b) b.serverTick();
            }

            @Override
            public float hurt(CurseEntity e, DamageSource src, float amount) {
                return e instanceof DisasterBoss b ? b.onHurt(src, amount) : amount;
            }

            @Override
            public void died(CurseEntity e, DamageSource src) {
                if (e instanceof DisasterBoss b) b.onDied();
            }
        });
    }
}
