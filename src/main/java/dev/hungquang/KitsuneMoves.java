package dev.hungquang;

import java.util.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/** X, V, F, nội tại, thảm lửa. Mã skill: 1 = X, 3 = V, 4 = F. FX: 20 vệt, 21 cột lửa, 22 biến hình, 23 thảm lửa. */
public final class KitsuneMoves {
   private static final Map<String, Integer> CHARGE = new HashMap<>();
   private static final Map<String, Integer> READY = new HashMap<>();
   private static final Map<UUID, Integer> IFRAME = new HashMap<>();
   private static final Map<UUID, Move> MOVES = new HashMap<>();
   private static final List<Fire> FIRES = new ArrayList<>();

   private static final class Move {
      int skill, age;
      boolean beast;
      Vec3d dir;
      LivingEntity target;
      final Set<UUID> hit = new HashSet<>();
   }

   private record Fire(ServerWorld level, UUID owner, Vec3d at, double radius, int end) {}

   public static void init() {
      ServerTickEvents.END_SERVER_TICK.register(KitsuneMoves::tick);
      ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
         CHARGE.clear();
         READY.clear();
         IFRAME.clear();
         MOVES.clear();
         FIRES.clear();
      });
      ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) ->
         !(e instanceof ServerPlayerEntity p && IFRAME.getOrDefault(p.getUuid(), 0) > p.getServerWorld().getServer().getTicks()));
      UseItemCallback.EVENT.register((player, world, hand) ->
         HungQuang.isBeast(player) && !player.getStackInHand(hand).isOf(Items.MILK_BUCKET) ? ActionResult.FAIL : ActionResult.PASS);
      UseBlockCallback.EVENT.register((player, world, hand, hit) ->
         HungQuang.isBeast(player) && !player.getStackInHand(hand).isEmpty() ? ActionResult.FAIL : ActionResult.PASS);
   }

   public static void input(ServerPlayerEntity p, int skill, boolean down) {
      if (skill != 1 && skill != 3 && skill != 4) return;
      String key = p.getUuid() + ":" + skill;
      int now = p.getServerWorld().getServer().getTicks();
      if (!down) {
         if (CHARGE.remove(key) != null && skill != 3) cast(p, skill, now);
         return;
      }
      if (!p.isAlive() || p.isSpectator() || !HungQuang.hasKitsune(p) || CHARGE.containsKey(key) || MOVES.containsKey(p.getUuid())) return;
      int wait = READY.getOrDefault(key, 0) - now;
      if (wait > 0 && !Skills.NO_COOLDOWN.contains(p.getUuid())) {
         p.sendMessage(Text.literal("Hồi chiêu: " + (wait / 20 + 1) + "s"), true);
         return;
      }
      if (skill == 3) transform(p, now);
      else CHARGE.put(key, now);
   }

   private static void transform(ServerPlayerEntity p, int now) {
      boolean beast = HungQuang.isBeast(p);
      if (!beast) {
         if (!pay(p, 90)) return;
         IFRAME.put(p.getUuid(), now + 20);
      } else {
         p.removeStatusEffect(StatusEffects.INVISIBILITY);
         p.removeStatusEffect(StatusEffects.RESISTANCE);
         p.removeStatusEffect(StatusEffects.JUMP_BOOST);
      }
      p.setAttached(HungQuang.BEAST_FORM, !beast);
      READY.put(p.getUuid() + ":3", now + 60);
      fx(p.getServerWorld(), 22, p.getId(), p.getEntityPos(), Vec3d.ZERO);
   }

   private static boolean pay(ServerPlayerEntity p, int cost) {
      if (HungQuang.tails(p) < cost) {
         p.sendMessage(Text.literal("Không đủ thanh đuôi."), true);
         return false;
      }
      HungQuang.addTails(p, -cost);
      return true;
   }

   private static void cast(ServerPlayerEntity p, int skill, int now) {
      if (!p.isAlive() || !HungQuang.hasKitsune(p) || MOVES.containsKey(p.getUuid())) return;
      Move m = new Move();
      m.skill = skill;
      m.beast = HungQuang.isBeast(p);
      m.dir = p.getRotationVector();
      m.target = aim(p, skill == 1 ? 18 : 24);
      if (skill == 1 && m.beast && m.target == null) {
         p.sendMessage(Text.literal("Không có mục tiêu."), true);
         return;
      }
      if (skill == 1 && !pay(p, m.beast ? 60 : 37)) return;
      if (m.target != null) m.dir = m.target.getEntityPos().subtract(p.getEntityPos()).normalize();
      MOVES.put(p.getUuid(), m);
      READY.put(p.getUuid() + ":" + skill, now + (skill == 1 ? (m.beast ? 200 : 140) : (m.beast ? 20 : 50)));
   }

   private static LivingEntity aim(ServerPlayerEntity p, double range) {
      Vec3d eye = p.getEyePos();
      LivingEntity best = null;
      double bestDot = 0.85;
      for (LivingEntity t : near(p.getServerWorld(), p.getEntityPos(), range, p.getUuid())) {
         double dot = t.getBoundingBox().getCenter().subtract(eye).normalize().dotProduct(p.getRotationVector());
         if (dot > bestDot && p.canSee(t)) {
            bestDot = dot;
            best = t;
         }
      }
      return best;
   }

   private static List<LivingEntity> near(ServerWorld level, Vec3d c, double r, UUID owner) {
      return level.getEntitiesByClass(LivingEntity.class, new Box(c, c).expand(r),
         e -> e.isAlive() && !e.isSpectator() && !e.getUuid().equals(owner));
   }

   private static void hurt(ServerPlayerEntity p, LivingEntity t, float amount) {
      t.damage(p.getServerWorld(), p.getServerWorld().getDamageSources().playerAttack(p), amount);
   }

   /** Dịch chuyển từng bước, dừng trước tường. */
   private static boolean step(ServerPlayerEntity p, Vec3d delta) {
      ServerWorld level = p.getServerWorld();
      Vec3d from = p.getEntityPos();
      Vec3d to = from.add(delta);
      if (!level.isSpaceEmpty(p, p.getBoundingBox().offset(delta))) return false;
      p.requestTeleport(to.x, to.y, to.z);
      fx(level, 20, p.getId(), from.add(0, 0.8, 0), to.add(0, 0.8, 0));
      return true;
   }

   /** Trả về true khi chiêu kết thúc. */
   private static boolean run(ServerPlayerEntity p, Move m) {
      int age = m.age++;
      if (!p.isAlive() || !HungQuang.hasKitsune(p) || age > 30) return true;
      ServerWorld level = p.getServerWorld();
      if (m.skill == 4) {
         boolean moved = step(p, m.dir.multiply(m.beast ? 2.0 : 1.7));
         if (HungQuang.tails(p) >= 200 && age % 2 == 0) addFire(level, p.getUuid(), p.getEntityPos(), 1.2, 50);
         if (m.target != null && p.squaredDistanceTo(m.target) < 5.0) {
            hurt(p, m.target, 4.0F);
            return true;
         }
         return !moved || age >= 7;
      }
      if (!m.beast) {
         Vec3d flat = new Vec3d(m.dir.x, 0, m.dir.z).normalize();
         Vec3d side = new Vec3d(-flat.z, 0, flat.x).multiply((age / 3) % 2 == 0 ? 0.9 : -0.9);
         boolean moved = step(p, m.dir.multiply(1.4).add(side));
         for (LivingEntity t : near(level, p.getEntityPos(), 2.2, p.getUuid())) {
            if (m.hit.size() < 4 && m.hit.add(t.getUuid())) {
               hurt(p, t, 9.0F);
               t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 13, 6));
            }
         }
         return !moved || age >= 9;
      }
      LivingEntity t = m.target;
      if (t == null || !t.isAlive() || t.getEntityWorld() != level) return true;
      if (m.hit.isEmpty()) {
         Vec3d gap = t.getEntityPos().subtract(p.getEntityPos());
         Vec3d flat = new Vec3d(-gap.z, 0, gap.x).normalize().multiply((age / 2) % 2 == 0 ? 0.8 : -0.8);
         if (gap.length() > 3.0 && step(p, gap.normalize().multiply(2.2).add(flat))) return age > 14;
         if (gap.length() > 5.0) return true;
         m.hit.add(t.getUuid());
         m.age = 0;
         return false;
      }
      if (age < 8) {
         launch(t, 0, 0.75, 0);
         launch(p, 0, 0.75, 0);
         return false;
      }
      if (age < 13) {
         launch(t, 0, -1.8, 0);
         launch(p, 0, -1.6, 0);
         if (!t.isOnGround()) return false;
      }
      Vec3d at = t.getEntityPos();
      hurt(p, t, 6.0F);
      t.damage(level, level.getDamageSources().magic(), 10.0F);
      for (LivingEntity o : near(level, at, 5.0, p.getUuid())) {
         if (o != t) hurt(p, o, 10.0F);
         launch(o, (o.getX() - at.x) * 0.4, 0.5, (o.getZ() - at.z) * 0.4);
         o.setOnFireFor(4.0F);
      }
      IFRAME.put(p.getUuid(), level.getServer().getTicks() + 15);
      p.fallDistance = 0;
      fx(level, 21, p.getId(), at, Vec3d.ZERO);
      return true;
   }

   private static void launch(LivingEntity e, double x, double y, double z) {
      e.setVelocity(x, y, z);
      e.knockedBack = true;
   }

   static void addFire(ServerWorld level, UUID owner, Vec3d at, double radius, int life) {
      FIRES.add(new Fire(level, owner, at, radius, level.getServer().getTicks() + life));
      fx(level, 23, -1, at, new Vec3d(radius, life, 0));
   }

   private static void tick(MinecraftServer server) {
      int now = server.getTicks();
      for (var en : new ArrayList<>(CHARGE.entrySet())) {
         if (now - en.getValue() < 240) continue;
         String[] k = en.getKey().split(":");
         ServerPlayerEntity p = server.getPlayerManager().getPlayer(UUID.fromString(k[0]));
         if (p == null) CHARGE.remove(en.getKey());
         else input(p, Integer.parseInt(k[1]), false);
      }
      for (var it = MOVES.entrySet().iterator(); it.hasNext(); ) {
         var en = it.next();
         ServerPlayerEntity p = server.getPlayerManager().getPlayer(en.getKey());
         if (p == null || run(p, en.getValue())) it.remove();
      }
      FIRES.removeIf(f -> now >= f.end);
      if (now % 10 == 0) {
         for (Fire f : FIRES) {
            for (LivingEntity t : near(f.level, f.at, f.radius, f.owner)) {
               if (Math.abs(t.getY() - f.at.y) < 2.0) t.damage(f.level, f.level.getDamageSources().magic(), 2.0F);
            }
         }
      }
      if (now % 5 != 0) return;
      for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
         if (!HungQuang.hasKitsune(p)) continue;
         UUID id = p.getUuid();
         if (HungQuang.tails(p) >= 200) buff(p, StatusEffects.SPEED, HungQuang.tails(p) >= 300 ? 2 : 1);
         if (HungQuang.isBeast(p)) {
            buff(p, StatusEffects.INVISIBILITY, 0);
            buff(p, StatusEffects.RESISTANCE, 1);
            buff(p, StatusEffects.JUMP_BOOST, 2);
         }
         ServerPlayNetworking.send(p, new KitsuneHudPacket(KitsuneSkills.remaining(id, 0, now), left(id, 1, now),
            KitsuneSkills.remaining(id, 2, now), left(id, 3, now), left(id, 4, now)));
      }
   }

   private static int left(UUID id, int skill, int now) {
      return Math.max(0, READY.getOrDefault(id + ":" + skill, 0) - now);
   }

   private static void buff(ServerPlayerEntity p, net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.effect.StatusEffect> effect, int level) {
      p.addStatusEffect(new StatusEffectInstance(effect, 15, level, true, false, false));
   }

   private static void fx(ServerWorld level, int kind, int id, Vec3d a, Vec3d b) {
      for (ServerPlayerEntity v : PlayerLookup.around(level, a, 96.0)) {
         ServerPlayNetworking.send(v, new Net.Fx(kind, id, a, b));
      }
   }
}
