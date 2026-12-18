package com.tylermessick.jjkcraft.hub;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * One Jujutsu High mission (Design tab, Mission board). type: "exorcise" (count curses of curse grade index grade
 * within radius of center), "cleanse" (bring the Negative Energy at center below threshold = count), "deliver" (bring
 * count of item to the board). area is the area's display key + args, already resolved to text server-side.
 */
public record Mission(String type, int grade, int count, BlockPos center, int radius, String area, String item, long xp, long yen) {
    public static final StreamCodec<ByteBuf, Mission> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public Mission decode(ByteBuf b) {
            return new Mission(ByteBufCodecs.STRING_UTF8.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b),
                    BlockPos.STREAM_CODEC.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.STRING_UTF8.decode(b),
                    ByteBufCodecs.STRING_UTF8.decode(b), ByteBufCodecs.VAR_LONG.decode(b), ByteBufCodecs.VAR_LONG.decode(b));
        }

        @Override
        public void encode(ByteBuf b, Mission m) {
            ByteBufCodecs.STRING_UTF8.encode(b, m.type);
            ByteBufCodecs.VAR_INT.encode(b, m.grade);
            ByteBufCodecs.VAR_INT.encode(b, m.count);
            BlockPos.STREAM_CODEC.encode(b, m.center);
            ByteBufCodecs.VAR_INT.encode(b, m.radius);
            ByteBufCodecs.STRING_UTF8.encode(b, m.area);
            ByteBufCodecs.STRING_UTF8.encode(b, m.item);
            ByteBufCodecs.VAR_LONG.encode(b, m.xp);
            ByteBufCodecs.VAR_LONG.encode(b, m.yen);
        }
    };

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("type", type);
        t.putInt("grade", grade);
        t.putInt("count", count);
        t.putLong("center", center.asLong());
        t.putInt("radius", radius);
        t.putString("area", area);
        t.putString("item", item);
        t.putLong("xp", xp);
        t.putLong("yen", yen);
        return t;
    }

    public static Mission load(CompoundTag t) {
        return new Mission(t.getString("type"), t.getInt("grade"), t.getInt("count"), BlockPos.of(t.getLong("center")),
                t.getInt("radius"), t.getString("area"), t.getString("item"), t.getLong("xp"), t.getLong("yen"));
    }

    public boolean inArea(BlockPos p) {
        long dx = p.getX() - center.getX(), dz = p.getZ() - center.getZ();
        return dx * dx + dz * dz <= (long) radius * radius;
    }
}
