package dev.hungquang;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

public record KitsuneHudPacket(int z, int x, int c, int v, int f) implements CustomPayload {
   public static final CustomPayload.Id<KitsuneHudPacket> TYPE = new CustomPayload.Id<>(HungQuang.id("khud"));
   public static final PacketCodec<RegistryByteBuf, KitsuneHudPacket> CODEC = PacketCodec.ofStatic(
      (b, h) -> { b.writeInt(h.z); b.writeInt(h.x); b.writeInt(h.c); b.writeInt(h.v); b.writeInt(h.f); },
      b -> new KitsuneHudPacket(b.readInt(), b.readInt(), b.readInt(), b.readInt(), b.readInt()));

   @Override
   public CustomPayload.Id<KitsuneHudPacket> getId() {
      return TYPE;
   }
}
