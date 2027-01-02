package dev.hungquang;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

public final class Net {
    public record Skill(int skill, boolean down) implements CustomPacketPayload {
        public static final Type<Skill> TYPE = new Type<>(HungQuang.id("skill"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Skill> CODEC = StreamCodec.of(
            (buf, s) -> { buf.writeInt(s.skill); buf.writeBoolean(s.down); },
            buf -> new Skill(buf.readInt(), buf.readBoolean()));
        @Override public Type<Skill> type() { return TYPE; }
    }

    public record Fx(int kind, int entityId, Vec3 a, Vec3 b) implements CustomPacketPayload {
        public static final int STOP = 0, CHARGE = 1, BEAM = 2, ARROW = 3, BURST = 4, SPIKES = 5,
            PILLAR = 6, MARK = 7, FLASH = 8, KZ_CHARGE = 9, KZ_BOLT = 10, KC_CHARGE = 11, KC_BOLT = 12,
            KZ_BURST = 13, KC_BURST = 14;
        public static final Type<Fx> TYPE = new Type<>(HungQuang.id("fx"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Fx> CODEC = StreamCodec.of(
            (buf, f) -> {
                buf.writeInt(f.kind); buf.writeInt(f.entityId);
                for (Vec3 v : new Vec3[]{f.a, f.b}) { buf.writeDouble(v.x); buf.writeDouble(v.y); buf.writeDouble(v.z); }
            },
            buf -> new Fx(buf.readInt(), buf.readInt(),
                          new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                          new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble())));
        @Override public Type<Fx> type() { return TYPE; }
    }

    public record Hud(int z, int x, int c, int v, boolean flying) implements CustomPacketPayload {
        public static final Type<Hud> TYPE = new Type<>(HungQuang.id("hud"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Hud> CODEC = StreamCodec.of(
            (buf, h) -> {
                buf.writeInt(h.z); buf.writeInt(h.x); buf.writeInt(h.c); buf.writeInt(h.v);
                buf.writeBoolean(h.flying);
            },
            buf -> new Hud(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readBoolean()));
        @Override public Type<Hud> type() { return TYPE; }
    }

    public record Swing() implements CustomPacketPayload {
        public static final Type<Swing> TYPE = new Type<>(HungQuang.id("swing"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Swing> CODEC = StreamCodec.unit(new Swing());
        @Override public Type<Swing> type() { return TYPE; }
    }

    public record Slash(Vec3 origin, Vec3 forward, int step) implements CustomPacketPayload {
        public static final Type<Slash> TYPE = new Type<>(HungQuang.id("slash"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Slash> CODEC = StreamCodec.of(
            (buf, s) -> {
                buf.writeDouble(s.origin.x); buf.writeDouble(s.origin.y); buf.writeDouble(s.origin.z);
                buf.writeDouble(s.forward.x); buf.writeDouble(s.forward.y); buf.writeDouble(s.forward.z);
                buf.writeInt(s.step);
            },
            buf -> new Slash(new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                             new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readInt()));
        @Override public Type<Slash> type() { return TYPE; }
    }
}
