package com.tylermessick.jjkcraft.hub.detention;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.hub.FingerLedger;
import com.tylermessick.jjkcraft.hub.HubReg;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The Detention Center's pocket interior (Design tab: "A Finger Bearer lair with a pocket-domain interior that shifts
 * rooms"). Each Detention Center in the overworld gets its own cell in the void dimension jjkcraft:detention: a 3x3 grid
 * of rooms round an entry hall. Every {@link #SHIFT_T} ticks with someone inside, the rooms nobody stands in turn into
 * other rooms (the doorways stay, what is behind them changes). Among them: three finger vaults and the lair, where the
 * Finger Bearer wakes when a player first walks in; the lair holds still while it lives. Data lives on the overworld.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class Detention extends SavedData {
    public static final ResourceKey<Level> DIM = ResourceKey.create(Registries.DIMENSION, JjkCraft.id("detention"));
    public static final int CELL = 256, BASE_Y = 64, PITCH = 20, HEIGHT = 9, SHIFT_T = 600;

    /** One interior. types: room type per grid slot (index gx + 3 * gz; slot 4 is the hall). */
    public static final class Instance {
        public int index;
        public long gate;
        public final int[] types = new int[9];
        /** 0 asleep, 1 awake, 2 exorcised. */
        public int bearer;
        public UUID bearerId;
        public int vaultsOpened;
        public long lastShift;
        public int shifts;
        public boolean built;

        public BlockPos origin() {
            return new BlockPos(index * CELL, BASE_Y, 0);
        }

        public BlockPos roomMin(int slot) {
            return origin().offset((slot % 3) * PITCH, 0, (slot / 3) * PITCH);
        }

        /** Room centre at floor level. */
        public Vec3 roomCenter(int slot) {
            BlockPos m = roomMin(slot);
            return new Vec3(m.getX() + PITCH / 2.0 + 0.5, m.getY(), m.getZ() + PITCH / 2.0 + 0.5);
        }

        public int slotAt(BlockPos p) {
            int lx = p.getX() - index * CELL, lz = p.getZ();
            if (lx < 0 || lz < 0 || lx > 3 * PITCH || lz > 3 * PITCH) return -1;
            return Math.min(2, lx / PITCH) + 3 * Math.min(2, lz / PITCH);
        }

        public int slotOf(int type) {
            for (int i = 0; i < 9; i++) if (types[i] == type) return i;
            return -1;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putInt("index", index);
            t.putLong("gate", gate);
            t.putIntArray("types", types);
            t.putInt("bearer", bearer);
            if (bearerId != null) t.putUUID("bearer_id", bearerId);
            t.putInt("vaults", vaultsOpened);
            t.putLong("last_shift", lastShift);
            t.putInt("shifts", shifts);
            t.putBoolean("built", built);
            return t;
        }

        static Instance load(CompoundTag t) {
            Instance i = new Instance();
            i.index = t.getInt("index");
            i.gate = t.getLong("gate");
            int[] ty = t.getIntArray("types");
            System.arraycopy(ty, 0, i.types, 0, Math.min(9, ty.length));
            i.bearer = t.getInt("bearer");
            if (t.hasUUID("bearer_id")) i.bearerId = t.getUUID("bearer_id");
            i.vaultsOpened = t.getInt("vaults");
            i.lastShift = t.getLong("last_shift");
            i.shifts = t.getInt("shifts");
            i.built = t.getBoolean("built");
            return i;
        }
    }

    private final Map<Long, Instance> byGate = new HashMap<>();
    private final Map<Integer, Instance> byIndex = new HashMap<>();
    private final Map<UUID, Long> returns = new HashMap<>();
    private int next;

    private static final Factory<Detention> FACTORY = new Factory<>(Detention::new, Detention::load, null);

    public static Detention get(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(FACTORY, "jjkcraft_detention");
    }

    private static Detention load(CompoundTag t, HolderLookup.Provider p) {
        Detention d = new Detention();
        d.next = t.getInt("next");
        for (Tag e : t.getList("instances", Tag.TAG_COMPOUND)) d.add(Instance.load((CompoundTag) e));
        CompoundTag r = t.getCompound("returns");
        for (String k : r.getAllKeys()) d.returns.put(UUID.fromString(k), r.getLong(k));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider p) {
        t.putInt("next", next);
        ListTag l = new ListTag();
        byIndex.values().forEach(i -> l.add(i.save()));
        t.put("instances", l);
        CompoundTag r = new CompoundTag();
        returns.forEach((k, v) -> r.putLong(k.toString(), v));
        t.put("returns", r);
        return t;
    }

    private void add(Instance i) {
        byGate.put(i.gate, i);
        byIndex.put(i.index, i);
    }

    /** The instance behind the gate whose lowest-north-west veil block is nearest {@code gate} (gates are 3x4 veils). */
    public Instance forGate(BlockPos gate) {
        for (Instance i : byIndex.values()) if (BlockPos.of(i.gate).closerThan(gate, 8)) return i;
        Instance i = new Instance();
        i.index = next++;
        i.gate = gate.asLong();
        Rooms.rollInitial(i, new Random(gate.asLong() * 31 + i.index));
        add(i);
        setDirty();
        return i;
    }

    public Instance at(BlockPos p) {
        int idx = Math.floorDiv(p.getX() + CELL / 4, CELL);
        Instance i = byIndex.get(idx);
        return i != null && i.slotAt(p) >= 0 ? i : null;
    }

    public java.util.Collection<Instance> instances() {
        return byIndex.values();
    }

    // ---------------------------------------------------------------- crossing

    /** A player walked into a veil at {@code pos}: overworld gate -> interior hall; interior veil -> back outside. */
    public static void cross(ServerPlayer p, BlockPos pos) {
        MinecraftServer s = p.server;
        Detention d = get(s);
        ServerLevel inside = s.getLevel(DIM);
        if (inside == null) return;
        p.setPortalCooldown(60);
        if (p.level().dimension() != DIM) {
            Instance i = d.forGate(pos);
            d.returns.put(p.getUUID(), outside(p, pos).asLong());
            d.setDirty();
            enter(p, i);
        } else {
            Instance i = d.at(pos);
            Long back = d.returns.get(p.getUUID());
            BlockPos out = back != null ? BlockPos.of(back) : i != null ? BlockPos.of(i.gate).south(3) : s.overworld().getSharedSpawnPos();
            p.level().playSound(null, p.blockPosition(), HubReg.GATE.get(), SoundSource.AMBIENT, 1f, 0.8f);
            p.teleportTo(s.overworld(), out.getX() + 0.5, out.getY(), out.getZ() + 0.5, p.getYRot() + 180, 0);
        }
    }

    /** Where a player comes back out: two blocks out of the side of the veil they walked in from. */
    private static BlockPos outside(ServerPlayer p, BlockPos gate) {
        Vec3 off = p.position().subtract(Vec3.atCenterOf(gate));
        Direction dir = Math.abs(off.x) > Math.abs(off.z) ? (off.x > 0 ? Direction.EAST : Direction.WEST) : (off.z > 0 ? Direction.SOUTH : Direction.NORTH);
        BlockPos b = gate.relative(dir, 2);
        while (!p.level().getBlockState(b).isAir() && b.getY() < gate.getY() + 6) b = b.above();
        return b;
    }

    public static void enter(ServerPlayer p, Instance i) {
        ServerLevel inside = p.server.getLevel(DIM);
        if (inside == null) return;
        if (!i.built) {
            Rooms.buildAll(inside, i);
            i.built = true;
            i.lastShift = inside.getGameTime();
            get(p.server).setDirty();
        }
        Vec3 c = i.roomCenter(4);
        p.teleportTo(inside, c.x, c.y, c.z + 4.5, 180f, 0f);
        inside.playSound(null, BlockPos.containing(c), HubReg.GATE.get(), SoundSource.AMBIENT, 1.2f, 0.7f);
        p.displayClientMessage(Component.translatable("jjkcraft.detention.enter"), true);
    }

    // ---------------------------------------------------------------- shifting

    @SubscribeEvent
    static void onTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != DIM || level.getGameTime() % 20 != 0) return;
        Detention d = get(level.getServer());
        for (Instance i : d.byIndex.values()) {
            if (!i.built) continue;
            List<ServerPlayer> in = playersIn(level, i);
            if (in.isEmpty()) continue;
            int lair = i.slotOf(Rooms.LAIR);
            if (lair >= 0 && i.bearer == 0) {
                for (ServerPlayer p : in) {
                    if (i.slotAt(p.blockPosition()) == lair) {
                        wakeBearer(level, i);
                        d.setDirty();
                        break;
                    }
                }
            }
            if (i.bearer == 1 && (i.bearerId == null || level.getEntity(i.bearerId) == null)) {
                // unloaded or gone without dying (e.g. /kill): it sleeps again and wakes when someone comes back
                i.bearer = 0;
                d.setDirty();
            }
            if (level.getGameTime() - i.lastShift >= SHIFT_T) {
                shift(level, i, in);
                d.setDirty();
            }
        }
    }

    static List<ServerPlayer> playersIn(ServerLevel level, Instance i) {
        BlockPos o = i.origin();
        AABB box = new AABB(o.getX(), o.getY() - 2, o.getZ(), o.getX() + 3 * PITCH + 1, o.getY() + HEIGHT + 2, o.getZ() + 3 * PITCH + 1);
        return level.getEntitiesOfClass(ServerPlayer.class, box);
    }

    /** Re-rolls every room nobody stands in (the hall and a lair with a living bearer stay). Returns the slots that changed. */
    public static List<Integer> shift(ServerLevel level, Instance i, List<ServerPlayer> in) {
        boolean[] held = new boolean[9];
        held[4] = true;
        for (ServerPlayer p : in) {
            int s = i.slotAt(p.blockPosition());
            if (s >= 0) held[s] = true;
        }
        if (i.bearer == 1) {
            int lair = i.slotOf(Rooms.LAIR);
            if (lair >= 0) held[lair] = true;
        }
        List<Integer> changed = Rooms.reroll(i, held, new Random(level.getGameTime() * 7919 + i.index));
        for (int s : changed) {
            Rooms.buildRoom(level, i, s);
            Vec3 c = i.roomCenter(s);
            // the doorways ripple as the room behind them changes
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                Vec3 door = c.add(dir.getStepX() * PITCH / 2.0, 1.6, dir.getStepZ() * PITCH / 2.0);
                if (i.slotAt(BlockPos.containing(door.add(dir.getStepX() * 2, 0, dir.getStepZ() * 2))) < 0) continue;
                SpellFx f = SpellFx.create(level, "hub_shift", "", door);
                f.setDir(new Vec3(dir.getStepX(), 0, dir.getStepZ())).setSize(1.5f).setLife(30);
                level.addFreshEntity(f);
            }
        }
        i.lastShift = level.getGameTime();
        i.shifts++;
        if (!changed.isEmpty()) {
            for (ServerPlayer p : in) {
                level.playSound(null, p.blockPosition(), HubReg.ROOM_SHIFT.get(), SoundSource.AMBIENT, 1f, 0.9f + level.random.nextFloat() * 0.2f);
            }
        }
        return changed;
    }

    // ---------------------------------------------------------------- bearer and vaults

    static void wakeBearer(ServerLevel level, Instance i) {
        int lair = i.slotOf(Rooms.LAIR);
        if (lair < 0) return;
        Vec3 c = i.roomCenter(lair);
        CurseEntity b = CurseEntities.type("finger_bearer").create(level);
        if (b == null) return;
        b.moveTo(c.x, c.y, c.z, level.random.nextFloat() * 360, 0);
        b.setPersistenceRequired();
        level.addFreshEntity(b);
        i.bearer = 1;
        i.bearerId = b.getUUID();
    }

    /** Called by the Finger Bearer's death: marks the lair's bearer exorcised. */
    public static void bearerDied(ServerLevel level, BlockPos at) {
        if (level.dimension() != DIM) return;
        Detention d = get(level.getServer());
        Instance i = d.at(at);
        if (i != null) {
            i.bearer = 2;
            d.setDirty();
        }
    }

    static void openVault(ServerLevel level, BlockPos pos, BlockState s, ServerPlayer p) {
        level.setBlock(pos, s.setValue(FingerVaultBlock.OPEN, true), 3);
        level.playSound(null, pos, HubReg.VAULT_OPEN.get(), SoundSource.BLOCKS, 1f, 1f);
        Detention d = get(level.getServer());
        Instance i = level.dimension() == DIM ? d.at(pos) : null;
        if (i != null) {
            i.vaultsOpened++;
            int slot = i.slotAt(pos);
            if (slot >= 0) i.types[slot] = Rooms.VAULT_OPEN;
            d.setDirty();
        }
        ItemStack finger = FingerLedger.get(level.getServer()).claim("detention_vault");
        if (finger.isEmpty()) {
            p.displayClientMessage(Component.translatable("jjkcraft.detention.vault_empty"), true);
            return;
        }
        ItemEntity it = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, finger);
        it.setDeltaMovement(0, 0.18, 0);
        it.setPickUpDelay(10);
        level.addFreshEntity(it);
        p.displayClientMessage(Component.translatable("jjkcraft.detention.vault_finger"), true);
    }
}
