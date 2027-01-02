package dev.hungquang;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;

public final class SpearCombat {
   private static final Map<UUID, SpearCombat.Combo> COMBOS = new HashMap<>();

   public static void swing(ServerPlayerEntity p) {
      if (p.isAlive() && !p.isSpectator() && HungQuang.hasPower(p) && p.getMainHandStack().isEmpty()) {
         ServerWorld level = p.getServerWorld();
         long now = level.getTime();
         SpearCombat.Combo last = COMBOS.get(p.getUuid());
         long gap = last == null ? 999L : now - last.time;
         if (gap < 0L || gap >= 6L) {
            int step = gap >= 0L && gap <= 25L ? (last.step + 1) % 4 : 0;
            COMBOS.put(p.getUuid(), new SpearCombat.Combo(step, now));
            Vec3d eye = p.getEyePos();
            Vec3d fwd = p.getRotationVector();
            double reach = step == 2 ? 5.0 : 3.6;
            double minDot = step == 2 ? 0.9 : 0.35;
            float damage = step == 3 ? 10.0F : 6.0F;

            for (LivingEntity t : level.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(reach), e -> e != p && e.isAlive() && p.canSee(e))) {
               Vec3d to = t.getBoundingBox().getCenter().subtract(eye);
               if (!(to.length() > reach + t.getWidth() / 2.0F)
                  && !(to.normalize().dotProduct(fwd) < minDot)
                  && t.damage(level, level.getDamageSources().playerAttack(p), damage)) {
                  t.takeKnockback(step == 3 ? 1.4 : 0.3, -fwd.x, -fwd.z);
               }
            }

            level.playSound(
               null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 1.0F, 1.3F + step * 0.1F
            );
            Net.Slash packet = new Net.Slash(eye.add(0.0, -0.35, 0.0), fwd, step);
            Set<ServerPlayerEntity> viewers = new HashSet<>(PlayerLookup.tracking(p));
            viewers.add(p);
            viewers.forEach(v -> ServerPlayNetworking.send(v, packet));
         }
      }
   }

   private record Combo(int step, long time) {
   }
}
