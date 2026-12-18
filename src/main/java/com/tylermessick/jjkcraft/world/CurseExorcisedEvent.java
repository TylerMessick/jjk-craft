package com.tylermessick.jjkcraft.world;

import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.Nullable;

/**
 * Posted on NeoForge.EVENT_BUS when a curse dies (server side), after the Negative Energy drop and the XP award:
 * "a curse of grade X was exorcised by player Y at Z". For missions, exams and stats. {@code player} is the player
 * credited (the killer, a shikigami's or pet's owner, or the last player who hurt it), or null.
 */
public class CurseExorcisedEvent extends Event {
    private final CurseEntity curse;
    private final int grade;
    @Nullable private final ServerPlayer player;
    private final BlockPos pos;
    private final int xp;

    public CurseExorcisedEvent(CurseEntity curse, int grade, @Nullable ServerPlayer player, BlockPos pos, int xp) {
        this.curse = curse;
        this.grade = grade;
        this.player = player;
        this.pos = pos;
        this.xp = xp;
    }

    public CurseEntity curse() { return curse; }
    /** The curse id, e.g. "fly_head". */
    public String curseId() { return curse.curseId(); }
    /** Grade index 0 (Grade 4) .. 5 (Special). */
    public int grade() { return grade; }
    @Nullable public ServerPlayer player() { return player; }
    public BlockPos pos() { return pos; }
    /** Sorcerer XP awarded to {@link #player()} (0 when nobody was credited). */
    public int xp() { return xp; }
}
