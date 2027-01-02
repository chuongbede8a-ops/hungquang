package dev.hungquang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AllowDamage;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStopped;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStopping;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.Disconnect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;
import net.minecraft.text.Text;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.minecraft.block.ShapeContext;
import net.minecraft.world.RaycastContext;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;
import net.minecraft.server.MinecraftServer;

public final class Ultimate {
   public static final int COMBO = 2;
   public static final int ULT = 3;
   public static final int FLY = 4;
   private static final Map<UUID, Integer> READY_C = new HashMap<>();
   private static final Map<UUID, Integer> READY_V = new HashMap<>();
   private static final Map<UUID, Integer> SAFE_FALL = new HashMap<>();
   private static final Map<UUID, Integer> DODGE = new HashMap<>();
   private static final Set<UUID> FLYING = new HashSet<>();
   private static final Map<UUID, Ultimate.Air> COMBOS = new HashMap<>();
   private static final Map<UUID, Ultimate.Rain> RAINS = new HashMap<>();

   public static void init() {
      ServerTickEvents.END_SERVER_TICK.register(Ultimate::tick);
      ServerPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, server) -> stopFly(handler.getPlayer()));
      ServerLifecycleEvents.SERVER_STOPPING.register((ServerStopping)s -> s.getPlayerManager().getPlayerList().forEach(Ultimate::stopFly));
      ServerLifecycleEvents.SERVER_STOPPED.register((ServerStopped)s -> {
         READY_C.clear();
         READY_V.clear();
         SAFE_FALL.clear();
         DODGE.clear();
         FLYING.clear();
         COMBOS.clear();
         RAINS.clear();
      });
      ServerLivingEntityEvents.ALLOW_DAMAGE
         .register(
            (AllowDamage)(entity, source, amount) -> {
               if (entity instanceof ServerPlayerEntity p) {
                  int now = p.getServerWorld().getServer().getTicks();
                  if (source.isIn(DamageTypeTags.IS_FALL) && SAFE_FALL.getOrDefault(p.getUuid(), 0) > now) {
                     return false;
                  } else if (HungQuang.hasPower(p)
                     && source.getAttacker() != null
                     && source.getAttacker() != p
                     && DODGE.getOrDefault(p.getUuid(), 0) <= now
                     && !(p.getRandom().nextFloat() >= 0.25F)) {
                     DODGE.put(p.getUuid(), now + 60);
                     ServerWorld level = p.getServerWorld();
                     level.spawnParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1.0, p.getZ(), 30, 0.35, 0.7, 0.35, 0.15);
                     sound(level, p.getEntityPos(), SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 1.8F);
                     return false;
                  } else {
                     return true;
                  }
               } else {
                  return true;
               }
            }
         );
   }

   public static void cast(ServerPlayerEntity p, int skill) {
      if (p.isAlive() && !p.isSpectator() && HungQuang.hasPower(p)) {
         if (skill == 4) {
            if (FLYING.contains(p.getUuid())) {
               stopFly(p);
            } else {
               startFly(p);
            }
         } else {
            UUID id = p.getUuid();
            ServerWorld level = p.getServerWorld();
            int now = level.getServer().getTicks();
            Map<UUID, Integer> ready = skill == 2 ? READY_C : READY_V;
            int wait = ready.getOrDefault(id, 0) - now;
            if (wait > 0 && !Skills.NO_COOLDOWN.contains(id)) {
               p.sendMessage(Text.literal("Hồi chiêu: " + (wait / 20 + 1) + "s"), true);
            } else {
               if (skill == 2) {
                  if (COMBOS.containsKey(id)) {
                     return;
                  }

                  Vec3d look = p.getRotationVector();
                  List<LivingEntity> found = new ArrayList<>();

                  for (LivingEntity t : targets(level, p.getBoundingBox().expand(7.0), id)) {
                     Vec3d to = t.getBoundingBox().getCenter().subtract(p.getEyePos());
                     if (to.length() < 3.0 || to.length() < 7.0 && to.normalize().dotProduct(look) > 0.4) {
                        found.add(t);
                     }
                  }

                  push(p, look.x * 0.5, 0.9, look.z * 0.5);
                  found.forEach(tx -> push(tx, 0.0, 0.95, 0.0));
                  COMBOS.put(id, new Ultimate.Air(level, found, now));
                  SAFE_FALL.put(id, now + 100);
                  ready.put(id, now + 160);
                  sound(level, p.getEntityPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.6F);
               } else {
                  if (RAINS.containsKey(id)) {
                     return;
                  }

                  Vec3d eye = p.getEyePos();
                  Vec3d aim = level.raycast(
                        new RaycastContext(eye, eye.add(p.getRotationVector().multiply(40.0)), ShapeType.COLLIDER, FluidHandling.NONE, p)
                     )
                     .getPos();
                  Vec3d center = ground(level, aim);
                  RAINS.put(id, new Ultimate.Rain(level, center, now));
                  ready.put(id, now + 400);
                  send(level, center, new Net.Fx(7, -1, center, new Vec3d(9.0, 0.0, 0.0)));
                  sound(level, center, SoundEvents.BLOCK_BEACON_POWER_SELECT, 0.7F);
               }
            }
         }
      }
   }

   private static void startFly(ServerPlayerEntity p) {
      FLYING.add(p.getUuid());
      p.getAbilities().allowFlying = true;
      p.getAbilities().flying = true;
      p.sendAbilitiesUpdate();
      push(p, 0.0, 0.4, 0.0);
      sound(p.getServerWorld(), p.getEntityPos(), SoundEvents.ENTITY_BLAZE_SHOOT, 1.5F);
   }

   private static void stopFly(ServerPlayerEntity p) {
      if (FLYING.remove(p.getUuid())) {
         if (!p.isCreative() && !p.isSpectator()) {
            p.getAbilities().allowFlying = false;
            p.getAbilities().flying = false;
            p.sendAbilitiesUpdate();
         }

         SAFE_FALL.put(p.getUuid(), p.getServerWorld().getServer().getTicks() + 160);
         p.onLanding();
      }
   }

   private static void tick(MinecraftServer server) {
      int now = server.getTicks();

      for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
         UUID id = p.getUuid();
         if (FLYING.contains(id)) {
            if (p.isAlive() && HungQuang.hasPower(p) && p.getAbilities().allowFlying) {
               p.onLanding();
               if (p.getAbilities().flying) {
                  p.getServerWorld().spawnParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 0.2, p.getZ(), 3, 0.2, 0.1, 0.2, 0.01);
               }
            } else {
               stopFly(p);
            }
         }

         if (now % 5 == 0) {
            boolean free = Skills.NO_COOLDOWN.contains(id);
            ServerPlayNetworking.send(
               p,
               new Net.Hud(
                  free ? 0 : Skills.remaining(id, 0, now),
                  free ? 0 : Skills.remaining(id, 1, now),
                  free ? 0 : Math.max(0, READY_C.getOrDefault(id, 0) - now),
                  free ? 0 : Math.max(0, READY_V.getOrDefault(id, 0) - now),
                  FLYING.contains(id)
               )
            );
         }
      }

      COMBOS.entrySet().removeIf(e -> airTick(server, e.getKey(), e.getValue(), now));
      RAINS.entrySet().removeIf(e -> rainTick(server, e.getKey(), e.getValue(), now));
   }

   private static boolean airTick(MinecraftServer server, UUID id, Ultimate.Air air, int now) {
      ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
      if (p != null && p.isAlive() && HungQuang.hasPower(p) && p.getServerWorld() == air.level) {
         int age = now - air.start;
         if (age >= 8 && age <= 23 && (age - 8) % 5 == 0) {
            int step = (age - 8) / 5;
            Net.Slash slash = new Net.Slash(p.getEyePos().add(0.0, -0.35, 0.0), p.getRotationVector(), step);
            send(air.level, p.getEntityPos(), slash);
            push(p, 0.0, 0.25, 0.0);

            for (LivingEntity t : air.targets) {
               if (t.isAlive() && t.getEntityWorld() == air.level && !(t.squaredDistanceTo(p) > 100.0)) {
                  hit(air.level, p, t, 3.0F);
                  push(t, 0.0, 0.28, 0.0);
               }
            }

            sound(air.level, p.getEntityPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.2F + step * 0.2F);
         }

         if (age < 30) {
            return false;
         } else {
            for (LivingEntity tx : air.targets) {
               if (tx.isAlive() && tx.getEntityWorld() == air.level && !(tx.squaredDistanceTo(p) > 144.0)) {
                  hit(air.level, p, tx, 10.0F);
                  push(tx, 0.0, -1.6, 0.0);
                  burst(air.level, ground(air.level, tx.getEntityPos()), 2.5);
               }
            }

            return true;
         }
      } else {
         return true;
      }
   }

   private static boolean rainTick(MinecraftServer server, UUID id, Ultimate.Rain rain, int now) {
      ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
      if (p != null && p.isAlive() && HungQuang.hasPower(p)) {
         int age = now - rain.start;
         if (age >= 20 && age < 60 && age % 3 == 0) {
            double a = p.getRandom().nextDouble() * Math.PI * 2.0;
            double r = Math.sqrt(p.getRandom().nextDouble()) * 8.0;
            Vec3d at = ground(rain.level, rain.center.add(Math.cos(a) * r, 0.0, Math.sin(a) * r));
            send(rain.level, at, new Net.Fx(6, -1, at, new Vec3d(0.35, 0.0, 0.0)));

            for (LivingEntity t : targets(rain.level, new Box(at, at).expand(2.5, 4.0, 2.5), id)) {
               hit(rain.level, p, t, 6.0F);
            }

            sound(rain.level, at, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 1.5F);
         }

         if (age < 70) {
            return false;
         } else {
            Vec3d c = rain.center;
            send(rain.level, c, new Net.Fx(6, -1, c, new Vec3d(2.2, 0.0, 0.0)));
            send(rain.level, c, new Net.Fx(8, -1, c, new Vec3d(1.0, 0.0, 0.0)));
            burst(rain.level, c, 9.0);

            for (LivingEntity t : targets(rain.level, new Box(c, c).expand(9.0, 5.0, 9.0), id)) {
               hit(rain.level, p, t, 24.0F);
               t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 2));
               push(t, 0.0, 0.8, 0.0);
            }

            sound(rain.level, c, SoundEvents.BLOCK_BEACON_ACTIVATE, 1.4F);
            return true;
         }
      } else {
         return true;
      }
   }

   private static void burst(ServerWorld level, Vec3d at, double radius) {
      send(level, at, new Net.Fx(4, -1, at, new Vec3d(radius, at.y, 1.0)));
      level.spawnParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 20, radius / 3.0, 0.4, radius / 3.0, 0.02);
   }

   private static Vec3d ground(ServerWorld level, Vec3d at) {
      return level.raycast(
            new RaycastContext(
               at.add(0.0, 2.0, 0.0), at.add(0.0, -20.0, 0.0), ShapeType.COLLIDER, FluidHandling.NONE, ShapeContext.absent()
            )
         )
         .getPos();
   }

   private static void hit(ServerWorld level, ServerPlayerEntity p, LivingEntity t, float damage) {
      t.timeUntilRegen = 0;
      t.damage(level, level.getDamageSources().playerAttack(p), damage);
   }

   private static void push(LivingEntity e, double x, double y, double z) {
      e.setVelocity(x, y, z);
      e.knockedBack = true;
   }

   private static List<LivingEntity> targets(ServerWorld level, Box box, UUID owner) {
      return level.getEntitiesByClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator() && !e.getUuid().equals(owner));
   }

   private static void send(ServerWorld level, Vec3d at, CustomPayload packet) {
      for (ServerPlayerEntity v : PlayerLookup.around(level, at, 96.0)) {
         ServerPlayNetworking.send(v, packet);
      }
   }

   private static void sound(ServerWorld level, Vec3d at, SoundEvent s, float pitch) {
      level.playSound(null, at.x, at.y, at.z, s, SoundCategory.PLAYERS, 1.2F, pitch);
   }

   private record Air(ServerWorld level, List<LivingEntity> targets, int start) {
   }

   private record Rain(ServerWorld level, Vec3d center, int start) {
   }
}
