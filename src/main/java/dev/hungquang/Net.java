package dev.hungquang;

import net.minecraft.util.math.Vec3d;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload.Id;

public final class Net {
   public record Fx(int kind, int entityId, Vec3d a, Vec3d b) implements CustomPayload {
      public static final int STOP = 0;
      public static final int CHARGE = 1;
      public static final int BEAM = 2;
      public static final int ARROW = 3;
      public static final int BURST = 4;
      public static final int SPIKES = 5;
      public static final int PILLAR = 6;
      public static final int MARK = 7;
      public static final int FLASH = 8;
      public static final int KZ_CHARGE = 9;
      public static final int KZ_BOLT = 10;
      public static final int KC_CHARGE = 11;
      public static final int KC_BOLT = 12;
      public static final int KZ_BURST = 13;
      public static final int KC_BURST = 14;
      public static final Id<Net.Fx> TYPE = new Id(HungQuang.id("fx"));
      public static final PacketCodec<RegistryByteBuf, Net.Fx> CODEC = PacketCodec.ofStatic(
         (buf, f) -> {
            buf.writeInt(f.kind);
            buf.writeInt(f.entityId);

            for (Vec3d v : new Vec3d[]{f.a, f.b}) {
               buf.writeDouble(v.x);
               buf.writeDouble(v.y);
               buf.writeDouble(v.z);
            }
         },
         buf -> new Net.Fx(
            buf.readInt(),
            buf.readInt(),
            new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()),
            new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble())
         )
      );

      public Id<Net.Fx> getId() {
         return TYPE;
      }
   }

   public record Hud(int z, int x, int c, int v, boolean flying) implements CustomPayload {
      public static final Id<Net.Hud> TYPE = new Id(HungQuang.id("hud"));
      public static final PacketCodec<RegistryByteBuf, Net.Hud> CODEC = PacketCodec.ofStatic((buf, h) -> {
         buf.writeInt(h.z);
         buf.writeInt(h.x);
         buf.writeInt(h.c);
         buf.writeInt(h.v);
         buf.writeBoolean(h.flying);
      }, buf -> new Net.Hud(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readBoolean()));

      public Id<Net.Hud> getId() {
         return TYPE;
      }
   }

   public record Skill(int skill, boolean down) implements CustomPayload {
      public static final Id<Net.Skill> TYPE = new Id(HungQuang.id("skill"));
      public static final PacketCodec<RegistryByteBuf, Net.Skill> CODEC = PacketCodec.ofStatic((buf, s) -> {
         buf.writeInt(s.skill);
         buf.writeBoolean(s.down);
      }, buf -> new Net.Skill(buf.readInt(), buf.readBoolean()));

      public Id<Net.Skill> getId() {
         return TYPE;
      }
   }

   public record Slash(Vec3d origin, Vec3d forward, int step) implements CustomPayload {
      public static final Id<Net.Slash> TYPE = new Id(HungQuang.id("slash"));
      public static final PacketCodec<RegistryByteBuf, Net.Slash> CODEC = PacketCodec.ofStatic(
         (buf, s) -> {
            buf.writeDouble(s.origin.x);
            buf.writeDouble(s.origin.y);
            buf.writeDouble(s.origin.z);
            buf.writeDouble(s.forward.x);
            buf.writeDouble(s.forward.y);
            buf.writeDouble(s.forward.z);
            buf.writeInt(s.step);
         },
         buf -> new Net.Slash(
            new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()),
            new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()),
            buf.readInt()
         )
      );

      public Id<Net.Slash> getId() {
         return TYPE;
      }
   }

   public record Swing() implements CustomPayload {
      public static final Id<Net.Swing> TYPE = new Id(HungQuang.id("swing"));
      public static final PacketCodec<RegistryByteBuf, Net.Swing> CODEC = PacketCodec.unit(new Net.Swing());

      public Id<Net.Swing> getId() {
         return TYPE;
      }
   }
}
