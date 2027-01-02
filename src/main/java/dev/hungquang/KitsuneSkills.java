package dev.hungquang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.ServerStopped;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.text.Text;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;
import net.minecraft.server.MinecraftServer;

public final class KitsuneSkills {
   public static final int Z = 0;
   public static final int C = 2;
   private static final int HOLD_MAX = 240;
   private static final Map<UUID, Integer> CHARGE_Z = new HashMap<>();
   private static final Map<UUID, Integer> CHARGE_C = new HashMap<>();
   private static final Map<UUID, Integer> READY_Z = new HashMap<>();
   private static final Map<UUID, Integer> READY_C = new HashMap<>();
   private static final List<KitsuneSkills.Shot> SHOTS = new ArrayList<>();

   public static void init() {
      ServerTickEvents.END_SERVER_TICK.register(KitsuneSkills::tick);
      ServerLifecycleEvents.SERVER_STOPPED.register((ServerStopped)s -> {
         CHARGE_Z.clear();
         CHARGE_C.clear();
         READY_Z.clear();
         READY_C.clear();
         SHOTS.clear();
      });
   }

   static int remaining(UUID id, int skill, int now) {
      return Math.max(0, (skill == 0 ? READY_Z : READY_C).getOrDefault(id, 0) - now);
   }

   public static void input(ServerPlayerEntity p, int skill, boolean down) {
      UUID id = p.getUuid();
      Map<UUID, Integer> charge = skill == 0 ? CHARGE_Z : CHARGE_C;
      ServerWorld level = p.getServerWorld();
      int now = level.getServer().getTicks();
      if (!down) {
         Integer start = charge.remove(id);
         if (start != null) {
            release(p, skill, now - start, now);
         }
      } else if (p.isAlive() && !p.isSpectator() && HungQuang.hasKitsune(p) && !charge.containsKey(id)) {
         boolean beast = HungQuang.isBeast(p);
         if (skill == 2) {
            int cost = beast ? 75 : 45;
            if (HungQuang.tails(p) < cost) {
               p.sendMessage(Text.literal("Không đủ thanh đuôi."), true);
               return;
            }
         }

         Map<UUID, Integer> ready = skill == 0 ? READY_Z : READY_C;
         int wait = ready.getOrDefault(id, 0) - now;
         if (wait > 0 && !Skills.NO_COOLDOWN.contains(id)) {
            p.sendMessage(Text.literal("Hồi chiêu: " + (wait / 20 + 1) + "s"), true);
         } else {
            charge.put(id, now);
            send(level, p.getEntityPos(), new Net.Fx(skill == 0 ? 9 : 11, p.getId(), Vec3d.ZERO, Vec3d.ZERO));
            sound(level, p.getEntityPos(), SoundEvents.ENTITY_EVOKER_CAST_SPELL, 0.7F);
         }
      }
   }

   private static void stopFx(ServerPlayerEntity p) {
      send(p.getServerWorld(), p.getEntityPos(), new Net.Fx(0, p.getId(), Vec3d.ZERO, Vec3d.ZERO));
   }

   private static void release(ServerPlayerEntity p, int skill, int held, int now) {
      stopFx(p);
      if (p.isAlive() && HungQuang.hasKitsune(p)) {
         boolean beast = HungQuang.isBeast(p);
         ServerWorld level = p.getServerWorld();
         UUID id = p.getUuid();
         if (skill == 0) {
            if (beast && Math.abs(p.getPitch()) > 55.0F) {
               p.sendMessage(Text.literal("Góc bắn quá hẹp ở dạng biến hình."), true);
               return;
            }

            Vec3d eye = p.getEyePos();
            LivingEntity target = autoTarget(level, p, 28.0, beast ? 0.55 : 0.8);
            Vec3d to = target != null ? target.getBoundingBox().getCenter() : trace(p, 28.0);
            Vec3d dir = to.subtract(eye).normalize();
            Vec3d muzzle = eye.add(dir.multiply(1.1));
            send(level, eye, new Net.Fx(10, p.getId(), muzzle, to));
            SHOTS.add(new KitsuneSkills.Shot(level, id, to, beast, 0, now + (int)Math.ceil(muzzle.distanceTo(to) / 6.0) + 1));
            READY_Z.put(id, now + (beast ? 90 : 70));
            sound(level, eye, SoundEvents.ENTITY_BLAZE_SHOOT, 1.5F);
         } else {
            HungQuang.addTails(p, -(beast ? 75 : 45));
            Vec3d eye = p.getEyePos();
            double range = beast ? 45.0 : 22.0;
            Vec3d to = trace(p, range);

            for (LivingEntity t : targets(level, new Box(eye, to).expand(1.0), id)) {
               Optional<Vec3d> hit = t.getBoundingBox().expand(0.4).raycast(eye, to);
               if (hit.isPresent() && eye.squaredDistanceTo(hit.get()) < eye.squaredDistanceTo(to)) {
                  to = hit.get();
               }
            }

            Vec3d muzzle = eye.add(p.getRotationVector().multiply(1.1)).add(0.0, -0.2, 0.0);
            send(level, eye, new Net.Fx(12, p.getId(), muzzle, to));
            SHOTS.add(new KitsuneSkills.Shot(level, id, to, beast, 2, now + (int)Math.ceil(muzzle.distanceTo(to) / (beast ? 8 : 5)) + 1));
            READY_C.put(id, now + (beast ? 220 : 160));
            sound(level, eye, SoundEvents.ITEM_FIRECHARGE_USE, beast ? 0.7F : 1.1F);
         }
      }
   }

   private static void tick(MinecraftServer server) {
      int now = server.getTicks();
      for (int skill : new int[]{0, 2}) {
         for (var en : new ArrayList<>((skill == 0 ? CHARGE_Z : CHARGE_C).entrySet())) {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(en.getKey());
            if (p != null && now - en.getValue() >= HOLD_MAX) {
               input(p, skill, false);
            }
         }
      }
      Iterator<KitsuneSkills.Shot> it = SHOTS.iterator();

      while (it.hasNext()) {
         KitsuneSkills.Shot s = it.next();
         if (now >= s.due) {
            explode(server, s);
            it.remove();
         }
      }
   }

   private static void explode(MinecraftServer server, KitsuneSkills.Shot s) {
      ServerPlayerEntity owner = server.getPlayerManager().getPlayer(s.owner);
      DamageSource source = owner != null ? s.level.getDamageSources().playerAttack(owner) : s.level.getDamageSources().magic();
      double radius = s.skill == 0 ? (s.beast ? 3.2 : 2.6) : (s.beast ? 6 : 4);
      float damage = s.skill == 0 ? (s.beast ? 9.0F : 7.0F) : (s.beast ? 20.0F : 10.0F);
      float fireSeconds = s.skill == 2 ? (s.beast ? 7.0F : 3.5F) : 0.0F;

      for (LivingEntity t : targets(s.level, new Box(s.at, s.at).expand(radius), s.owner)) {
         if (t.damage(s.level, source, damage)) {
            t.takeKnockback(s.beast ? 0.5 : 0.3, s.at.x - t.getX(), s.at.z - t.getZ());
            if (fireSeconds > 0.0F) {
               t.setOnFireFor(fireSeconds);
            }
         }
      }

      if (s.skill == 2) {
         KitsuneMoves.addFire(s.level, s.owner, s.at, radius * 0.8, s.beast ? 100 : 70);
      }
      int kind = s.skill == 0 ? 13 : 14;
      send(s.level, s.at, new Net.Fx(kind, -1, s.at, new Vec3d(radius, s.beast ? 1.0 : 0.0, 0.0)));
      sound(s.level, s.at, s.skill == 2 ? SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT : SoundEvents.ENTITY_FIREWORK_ROCKET_BLAST, s.beast ? 0.7F : 1.2F);
   }

   private static LivingEntity autoTarget(ServerWorld level, ServerPlayerEntity p, double range, double minDot) {
      Vec3d eye = p.getEyePos();
      Vec3d fwd = p.getRotationVector();
      LivingEntity best = null;
      double bestDot = minDot;

      for (LivingEntity t : targets(level, p.getBoundingBox().expand(range), p.getUuid())) {
         if (p.canSee(t)) {
            Vec3d to = t.getBoundingBox().getCenter().subtract(eye);
            if (!(to.length() > range)) {
               double dot = to.normalize().dotProduct(fwd);
               if (dot > bestDot) {
                  bestDot = dot;
                  best = t;
               }
            }
         }
      }

      return best;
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

   private static void send(ServerWorld level, Vec3d at, Net.Fx fx) {
      for (ServerPlayerEntity v : PlayerLookup.around(level, at, 96.0)) {
         ServerPlayNetworking.send(v, fx);
      }
   }

   private static void sound(ServerWorld level, Vec3d at, SoundEvent s, float pitch) {
      level.playSound(null, at.x, at.y, at.z, s, SoundCategory.PLAYERS, 1.2F, pitch);
   }

   private record Shot(ServerWorld level, UUID owner, Vec3d at, boolean beast, int skill, int due) {
   }
}
