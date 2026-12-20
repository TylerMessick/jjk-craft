package com.tylermessick.jjkcraft.boss;

import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.BossCast;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Cindercrown, the volcanic disaster curse (original design): a tall, lean figure of cooled obsidian plates over molten
 * seams, a smooth faceless head with a floating crown of five magma horns, a hem of trailing ash and fire. It casts the
 * Disaster Flames moves with the players' own executors: Phase 1 Magma Palm, Ember Insects, Volcano; Phase 2 (2/3 HP)
 * Crown Flare (a ring of fire round it) and Maximum: Meteor; Phase 3 (1/3 HP) it expands Coffin of the Iron Mountain.
 * Keeps its distance. Drops a Cursed Finger and a Reroll Token (Disaster Flames).
 */
public class Cindercrown extends DisasterBoss {
    public static final String ID = "cindercrown";
    static final List<Move> MOVES = List.of(
            mv("magma_palm", 1, 3, 0, 4.2f, 30, 10, 12, "attack_palm", "cone:4.2", false),
            mv("ember_insects", 1, 3, 4, 24, 110, 14, 6, "attack_cast", "", false),
            mv("volcano", 1, 3, 3, 18, 140, 12, 44, "attack_volcano", "", true),
            mv("crown_flare", 2, 3, 0, 7, 160, 18, 14, "attack_flare", "circle:6:0:self", true),
            mv("maximum_meteor", 2, 3, 8, 30, 420, 30, 100, "attack_meteor", "", true));

    public Cindercrown(EntityType<? extends CurseEntity> type, Level level) {
        super(type, level);
    }

    @Override public String bossId() { return ID; }
    @Override protected List<Move> moves() { return MOVES; }
    @Override protected int paletteIndex() { return 2; }
    @Override protected double prefRange() { return 7.0; }
    @Override protected String domain() { return "coffin_of_the_iron_mountain"; }
    @Override protected String rerollTechnique() { return "disaster_flames"; }

    @Override
    protected void onPhaseImpact(int n) {
        sound("crown_flare", 2f, n == 3 ? 0.75f : 0.9f);
        fx("cc_flare", position(), fwd(), n == 3 ? 9f : 7f, 30, n);
        for (LivingEntity e : Fx.around(level(), position(), 6, this))
            if (!(e instanceof CurseEntity)) {
                Fx.knock(e, e.position().subtract(position()), 0.9);
                e.igniteForTicks(40);
            }
    }

    @Override
    protected void onWind(Move m, LivingEntity target) {
        switch (m.id()) {
            case "magma_palm" -> sound("swing", 1f, 1f);
            case "crown_flare" -> {
                sound("crown_flare", 1.2f, 1.3f);
                fx("cc_crown", position().add(0, 4.2, 0), fwd(), 1f, m.wind() + 6, 0).setFollow(this);
            }
            default -> {
                sound("roar", 1.2f, 1.05f);
                fx("cc_crown", position().add(0, 4.2, 0), fwd(), 0.7f, m.wind() + 4, 1).setFollow(this);
            }
        }
    }

    /** Points the head at the locked aim so the executors (which aim along the look) land there. */
    private Vec3 aimLook() {
        face(aim);
        return aim.add(0, 0.5, 0).subtract(getEyePosition()).normalize();
    }

    @Override
    protected void act(Move m, @Nullable LivingEntity target, int t) {
        float hard = phase() >= 3 ? 1.25f : 1f;
        switch (m.id()) {
            case "magma_palm" -> {
                if (t == 2) {
                    int n = swipe(55, 4.2, 12 * hard, 0.9);
                    for (LivingEntity e : Fx.cone(level(), position().add(0, 1.2, 0), fwd(), 55, 4.2, this))
                        if (!(e instanceof CurseEntity)) e.igniteForTicks(60);
                    sound("palm", 1.2f, n > 0 ? 0.9f : 1.1f);
                    fx("cc_palm", position().add(fwd().scale(1.6)).add(0, 2.0, 0), fwd(), 2.4f, 12, 0);
                }
            }
            case "ember_insects", "volcano", "maximum_meteor" -> {
                if (t == 0) {
                    // track the target into the cast unless it is far off the locked aim (then it was dodged)
                    if (target != null && target.position().distanceTo(aim) < 3) aim = target.position();
                    BossCast.cast(this, m.id(), aimLook(), target);
                }
                if (m.id().equals("maximum_meteor") && t < 40) face(aim);
            }
            case "crown_flare" -> {
                if (t == 0) {
                    blast(position(), 6.2, 14 * hard, 1.2);
                    for (LivingEntity e : Fx.around(level(), position(), 6.2, this)) if (!(e instanceof CurseEntity)) e.igniteForTicks(80);
                    fx("cc_flare", position(), fwd(), 6.2f, 26, 0);
                    sound("slam", 1.6f, 0.9f);
                }
            }
            default -> {}
        }
    }
}
