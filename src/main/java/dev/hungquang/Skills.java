package dev.hungquang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStopped;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.damage.DamageSource;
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
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;
import net.minecraft.server.MinecraftServer;

public final class Skills {
   public static final int ARROW = 0;
   public static final int BEAM = 1;
   public static final Set<UUID> NO_COOLDOWN = new HashSet<>();
   private static final Map<UUID, Integer> CHARGING = new HashMap<>();
   private static final Map<UUID, Integer> BEAMING = new HashMap<>();
   private static final Map<String, Integer> READY = new HashMap<>();
   private static final List<Skills.Shot> SHOTS = new ArrayList<>();

   public static void init() {
      ServerTickEvents.END_SERVER_TICK.register(Skills::tick);
      ServerLifecycleEvents.SERVER_STOPPED.register((ServerStopped)s -> {
         CHARGING.clear();
         BEAMING.clear();
         READY.clear();
         SHOTS.clear();
         NO_COOLDOWN.clear();
      });
   }

   static int remaining(UUID id, int skill, int now) {
      return Math.max(0, READY.getOrDefault(id + ":" + skill, 0) - now);
   }

   public static void input(ServerPlayerEntity p, int skill, boolean down) {
      if (!HungQuang.hasKitsune(p)) {
         if (skill >= 2 && skill <= 4) {
            if (down) {
               Ultimate.cast(p, skill);
            }
         } else if (skill == 0 || skill == 1) {
            UUID id = p.getUuid();
            ServerWorld level = p.getServerWorld();
            int now = level.getServer().getTicks();
            if (!down) {
               if (skill == 0 && CHARGING.containsKey(id)) {
                  fire(p, now - CHARGING.remove(id), now);
               }

               if (skill == 1 && BEAMING.remove(id) != null) {
                  endBeam(p, now);
               }
            } else if (p.isAlive() && !p.isSpectator() && HungQuang.hasPower(p) && !CHARGING.containsKey(id) && !BEAMING.containsKey(id)) {
               int wait = READY.getOrDefault(id + ":" + skill, 0) - now;
               if (wait > 0 && !NO_COOLDOWN.contains(id)) {
                  p.sendMessage(Text.literal("Hồi chiêu: " + (wait / 20 + 1) + "s"), true);
               } else {
                  (skill == 0 ? CHARGING : BEAMING).put(id, now);
                  send(level, p.getEntityPos(), new Net.Fx(skill == 0 ? 1 : 2, p.getId(), Vec3d.ZERO, Vec3d.ZERO));
                  sound(level, p.getEntityPos(), skill == 0 ? SoundEvents.BLOCK_BEACON_POWER_SELECT : SoundEvents.BLOCK_BEACON_ACTIVATE, 1.6F);
               }
            }
         }
      } else {
         if (skill == 0 || skill == 2) {
            KitsuneSkills.input(p, skill, down);
         } else {
            KitsuneMoves.input(p, skill, down);
         }
      }
   }

   private static void stop(ServerPlayerEntity p) {
      send(p.getServerWorld(), p.getEntityPos(), new Net.Fx(0, p.getId(), Vec3d.ZERO, Vec3d.ZERO));
   }

   private static void endBeam(ServerPlayerEntity p, int now) {
      READY.put(p.getUuid() + ":1", now + 200);
      stop(p);
   }

   private static Vec3d trace(ServerPlayerEntity p, double range) {
      Vec3d eye = p.getEyePos();
      return p.getServerWorld()
         .raycast(new RaycastContext(eye, eye.add(p.getRotationVector().multiply(range)), ShapeType.COLLIDER, FluidHandling.NONE, p))
         .getPos();
   }

   private static List<LivingEntity> targets(ServerWorld level, Box box, UUID owner) {
      return level.getEntitiesByClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator() && !e.getUuid().equals(owner));
   }

   private static void fire(ServerPlayerEntity p, int held, int now) {
      stop(p);
      if (p.isAlive() && HungQuang.hasPower(p)) {
         ServerWorld level = p.getServerWorld();
         float power = Math.min(1.0F, held / 28.0F);
         Vec3d from = p.getEyePos();
         Vec3d to = trace(p, 50.0);

         for (LivingEntity t : targets(level, new Box(from, to).expand(1.0), p.getUuid())) {
            Optional<Vec3d> hit = t.getBoundingBox().expand(0.3).raycast(from, to);
            if (hit.isPresent() && from.squaredDistanceTo(hit.get()) < from.squaredDistanceTo(to)) {
               to = hit.get();
            }
         }

         Vec3d muzzle = from.add(p.getRotationVector().multiply(1.3)).add(0.0, -0.25, 0.0);
         send(level, from, new Net.Fx(3, p.getId(), muzzle, to));
         SHOTS.add(new Skills.Shot(level, p.getUuid(), to, power, now + (int)Math.ceil(from.distanceTo(to) / 5.0)));
         READY.put(p.getUuid() + ":0", now + 100);
         sound(level, from, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 1.4F);
      }
   }

   private static void explode(MinecraftServer server, Skills.Shot s) {
      double radius = 3.0F + 2.0F * s.power;
      ServerPlayerEntity owner = server.getPlayerManager().getPlayer(s.owner);
      DamageSource source = owner != null ? s.level.getDamageSources().playerAttack(owner) : s.level.getDamageSources().magic();

      for (LivingEntity t : targets(s.level, new Box(s.at, s.at).expand(radius), s.owner)) {
         if (t.damage(s.level, source, 6.0F + 10.0F * s.power)) {
            t.takeKnockback(0.8, s.at.x - t.getX(), s.at.z - t.getZ());
         }
      }

      BlockHitResult ground = s.level
         .raycast(
            new RaycastContext(
               s.at.add(0.0, 0.5, 0.0), s.at.add(0.0, -4.0, 0.0), ShapeType.COLLIDER, FluidHandling.NONE, ShapeContext.absent()
            )
         );
      double hasGround = ground.getType() == Type.MISS ? 0.0 : 1.0;
      send(s.level, s.at, new Net.Fx(4, -1, s.at, new Vec3d(radius, ground.getPos().y, hasGround)));
      s.level.spawnParticles(ParticleTypes.EXPLOSION, s.at.x, s.at.y, s.at.z, 30, 1.2, 0.5, 1.2, 0.02);
      sound(s.level, s.at, SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, 0.8F);
   }

   private static void tick(MinecraftServer server) {
      int now = server.getTicks();
      Iterator<Skills.Shot> it = SHOTS.iterator();

      while (it.hasNext()) {
         Skills.Shot s = it.next();
         if (now >= s.due) {
            explode(server, s);
            it.remove();
         }
      }

      CHARGING.keySet().removeIf(id -> {
         ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
         if (p == null) {
            return true;
         } else if (p.isAlive() && HungQuang.hasPower(p)) {
            return false;
         } else {
            stop(p);
            return true;
         }
      });
      BEAMING.entrySet().removeIf(entry -> {
         ServerPlayerEntity p = server.getPlayerManager().getPlayer(entry.getKey());
         if (p == null) {
            return true;
         } else {
            int age = now - entry.getValue();
            if (p.isAlive() && HungQuang.hasPower(p) && age < 68) {
               if (age >= 8 && age % 4 == 0) {
                  beamHit(p, age);
               }

               return false;
            } else {
               endBeam(p, now);
               return true;
            }
         }
      });
   }

   private static void beamHit(ServerPlayerEntity p, int age) {
      ServerWorld level = p.getServerWorld();
      Vec3d from = p.getEyePos();
      Vec3d to = trace(p, 40.0);

      for (LivingEntity t : targets(level, new Box(from, to).expand(1.5), p.getUuid())) {
         Box box = t.getBoundingBox().expand(0.8);
         if (box.contains(from) || !box.raycast(from, to).isEmpty()) {
            t.timeUntilRegen = 0;
            if (t.damage(level, level.getDamageSources().playerAttack(p), 2.0F)) {
               t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 3));
            }
         }
      }

      if (age % 8 == 0) {
         send(level, to, new Net.Fx(5, -1, to, Vec3d.ZERO));
         level.spawnParticles(ParticleTypes.EXPLOSION, to.x, to.y, to.z, 8, 0.6, 0.3, 0.6, 0.02);
      }
   }

   private static void send(ServerWorld level, Vec3d at, Net.Fx fx) {
      for (ServerPlayerEntity v : PlayerLookup.around(level, at, 96.0)) {
         ServerPlayNetworking.send(v, fx);
      }
   }

   private static void sound(ServerWorld level, Vec3d at, SoundEvent s, float pitch) {
      level.playSound(null, at.x, at.y, at.z, s, SoundCategory.PLAYERS, 1.2F, pitch);
   }

   private record Shot(ServerWorld level, UUID owner, Vec3d at, float power, int due) {
   }
}
