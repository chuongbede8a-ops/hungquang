package dev.hungquang;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;

public final class ClawCombat {
   private static final Map<UUID, ClawCombat.Combo> COMBOS = new HashMap<>();
   public static final int TAILS_MAX = 300;

   public static void swing(ServerPlayerEntity p) {
      if (p.isAlive() && !p.isSpectator() && HungQuang.hasKitsune(p)) {
         boolean beast = HungQuang.isBeast(p);
         if (beast || p.getMainHandStack().isEmpty()) {
            ServerWorld level = p.getServerWorld();
            long now = level.getTime();
            ClawCombat.Combo last = COMBOS.get(p.getUuid());
            long gap = last == null ? 999L : now - last.time;
            int cd = beast ? 5 : 3;
            if (gap < 0L || gap >= cd) {
               int step = gap >= 0L && gap <= 22L ? (last.step + 1) % 4 : 0;
               COMBOS.put(p.getUuid(), new ClawCombat.Combo(step, now));
               int tails = HungQuang.tails(p);
               double reach = beast ? 4.6 : 3.2;
               double minDot = beast ? 0.25 : 0.4;
               float damage = (beast ? 4.5F : 2.6F) + (step == 3 ? 2.0F : 0.0F);
               Vec3d eye = p.getEyePos();
               Vec3d fwd = p.getRotationVector();
               boolean any = false;

               for (LivingEntity t : level.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(reach), e -> e != p && e.isAlive() && p.canSee(e))) {
                  Vec3d to = t.getBoundingBox().getCenter().subtract(eye);
                  if (!(to.length() > reach + t.getWidth() / 2.0F) && !(to.normalize().dotProduct(fwd) < minDot)) {
                     any = true;
                     if (t.damage(level, level.getDamageSources().playerAttack(p), damage)) {
                        t.takeKnockback(beast ? 0.5 : 0.25, -fwd.x, -fwd.z);
                        if (tails >= 200) {
                           t.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 60, 0));
                           t.damage(level, level.getDamageSources().magic(), 1.0F);
                        }
                     }
                  }
               }

               if (any) {
                  HungQuang.addTails(p, beast ? 14 : 8);
               }

               level.playSound(
                  null,
                  p.getX(),
                  p.getY(),
                  p.getZ(),
                  SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP,
                  SoundCategory.PLAYERS,
                  1.0F,
                  beast ? 0.75F + step * 0.05F : 1.5F + step * 0.1F
               );
               Net.Slash packet = new Net.Slash(eye.add(0.0, -0.35, 0.0), fwd, beast ? step + 10 : step + 20);
               Set<ServerPlayerEntity> viewers = new HashSet<>(PlayerLookup.tracking(p));
               viewers.add(p);
               viewers.forEach(v -> ServerPlayNetworking.send(v, packet));
            }
         }
      }
   }

   private record Combo(int step, long time) {
   }
}
