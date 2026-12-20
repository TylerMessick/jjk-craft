package com.tylermessick.jjkcraft.move.sentencing;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.domain.SureHits;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Executors;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import com.tylermessick.jjkcraft.sentencing.Judgeman;
import com.tylermessick.jjkcraft.sentencing.Sanctions;
import com.tylermessick.jjkcraft.sentencing.Trial;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Deadly Sentencing technique (Higuruma's kit; a domain-first technique). init() runs in the mod constructor (props,
 * Judgeman, the trial sure-hit and its hooks); register() runs in common setup (the four executors).
 * <ul>
 *   <li>Gavel Strike (melee_heavy): an overhead blow of the gavel, 9 HP.</li>
 *   <li>Gavel Grow (melee_sweep): the gavel grows to 5 blocks for one wide sweep, 14 HP to everything in the arc.</li>
 *   <li>Judgeman (decoy): Judgeman rises as a 10 s decoy that draws aggro.</li>
 *   <li>Executioner's Sword (verdict_weapon): only after a Death Penalty verdict; 60 s of a sword whose hits kill the
 *       convicted outright.</li>
 * </ul>
 * Domain: Deadly Sentencing (closed, no violence; the trial sure-hit, {@link Trial}).
 */
public final class SentencingMoves {
    private SentencingMoves() {}

    public static final String TECHNIQUE = "deadly_sentencing";

    // SpellFx kinds
    public static final String FX_PROP = "ds_prop", FX_IMPACT = "ds_impact", FX_SWEEP = "ds_sweep", FX_JUDGEMAN = "ds_judgeman",
            FX_CONFISCATE = "ds_confiscate", FX_EXECUTE = "ds_execute";
    /** ds_prop style bits: which prop is in the right hand, and which move is playing. */
    public static final int PROP_GAVEL = 1, PROP_GROW = 2, PROP_SWORD = 4, PROP_CALL = 8;

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(JjkCraft.MOD_ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, JjkCraft.MOD_ID);

    /** The gavel and the Executioner's Sword: models drawn in the caster's hand while a move plays. */
    public static final DeferredItem<Item> GAVEL = ITEMS.register("judgeman_gavel", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> SWORD = ITEMS.register("executioners_sword", () -> new Item(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<EntityType<?>, EntityType<Judgeman>> JUDGEMAN = ENTITIES.register("judgeman",
            () -> EntityType.Builder.<Judgeman>of(Judgeman::new, MobCategory.MISC).sized(0.9f, 2.9f).clientTrackingRange(10)
                    .build(JjkCraft.id("judgeman").toString()));

    public static void init(IEventBus modBus) {
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, e -> e.put(JUDGEMAN.get(), Judgeman.attributes().build()));
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey().equals(ModRegistries.TAB.getKey())) {
                e.accept(GAVEL.get());
                e.accept(SWORD.get());
            }
        });
        SureHits.register(Trial.NAME, new Trial());
        Trial.init();
        Sanctions.init();
        if (FMLEnvironment.dist.isClient()) com.tylermessick.jjkcraft.client.sentencing.SentencingClient.init(modBus);
    }

    public static void register() {
        Executors.register("melee_heavy", GavelSwing::new);
        Executors.register("melee_sweep", GavelSwing::new);
        Executors.register("decoy", JudgemanCall::new);
        Executors.register("verdict_weapon", ExecutionersSword::new);
    }

    /** A Deadly Sentencing shape outside a cast (trial, Judgeman): add it with {@link SpellFx} setters, then spawn(). */
    public static Shape fx(ServerLevel level, String kind, Vec3 pos) {
        return new Shape(SpellFx.create(level, kind, TECHNIQUE, pos), level);
    }

    public record Shape(SpellFx fx, ServerLevel level) {
        public Shape size(float v) { fx.setSize(v); return this; }
        public Shape len(float v) { fx.setLen(v); return this; }
        public Shape life(int v) { fx.setLife(v); return this; }
        public Shape style(int v) { fx.setStyle(v); return this; }
        public Shape dir(Vec3 d) { fx.setDir(d); return this; }
        public Shape target(Vec3 t) { fx.setTarget(t); return this; }
        public Shape follow(Entity e) { fx.setFollow(e); fx.setPos(e.position()); return this; }
        public SpellFx spawn() { level.addFreshEntity(fx); return fx; }
    }
}
