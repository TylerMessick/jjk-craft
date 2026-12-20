package com.tylermessick.jjkcraft.move.idle;

import com.tylermessick.jjkcraft.domain.SureHits;
import com.tylermessick.jjkcraft.entity.idle.IdleEntities;
import com.tylermessick.jjkcraft.move.Executors;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * Idle Transfiguration: touches the soul. A player with it takes half damage from anything that does not hit the soul
 * ({@link IdleEvents}).
 * <ul>
 *   <li>Soul Touch (touch_strike): a palm strike on the soul, ignores armor, slowness II.</li>
 *   <li>Transfigured Humans (minion_convert): a villager, zombie or skeleton becomes a minion (max 4).</li>
 *   <li>Polymorphic Soul Isomer (minion_launch): the minions fold into fleshy missiles.</li>
 *   <li>Body Repel (form_cycle): blade arm, wing glide, spike shell, own shape.</li>
 *   <li>Instant Spirit Body of Distorted Killing (transform, cinematic): 20 s, 2x melee, +20 armor, soul hits.</li>
 *   <li>Self-Embodiment of Perfection (domain, sure-hit soul_touch_aura).</li>
 * </ul>
 */
public final class IdleMoves {
    private IdleMoves() {}

    public static final String TECHNIQUE = "idle_transfiguration";

    public static void init(IEventBus modBus) {
        IdleEntities.init(modBus);
        SureHits.register(SoulTouchAura.NAME, new SoulTouchAura());
        if (FMLEnvironment.dist.isClient()) com.tylermessick.jjkcraft.client.idle.IdleClient.init(modBus);
    }

    public static void register() {
        Executors.registerMove("soul_touch", SoulTouch::new); // "touch_strike" is Cleave's name too
        Executors.register("minion_convert", Transfigure::new);
        Executors.register("minion_launch", IsomerLaunch::new);
        Executors.register("form_cycle", BodyRepel::new);
        Executors.register("transform", SpiritBody::new);
    }
}
