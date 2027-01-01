package dev.hungquang;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

public final class Net {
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
