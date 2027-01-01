package dev.hungquang;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class SpearCombat {
    private record Combo(int step, long time) {}
    private static final Map<UUID, Combo> COMBOS = new HashMap<>();

    public static void swing(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator() || !HungQuang.hasPower(p) || !p.getMainHandItem().isEmpty()) return;
        ServerLevel level = (ServerLevel) p.level();
        long now = level.getGameTime();
        Combo last = COMBOS.get(p.getUUID());
        long gap = last == null ? 999 : now - last.time;
        if (gap >= 0 && gap < 6) return;
        int step = (gap < 0 || gap > 25) ? 0 : (last.step + 1) % 4;
        COMBOS.put(p.getUUID(), new Combo(step, now));

        Vec3 eye = p.getEyePosition();
        Vec3 fwd = p.getLookAngle();
        double reach = step == 2 ? 5.0 : 3.6;
        double minDot = step == 2 ? 0.9 : 0.35;
        float damage = step == 3 ? 10f : 6f;
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(reach),
                e -> e != p && e.isAlive() && p.hasLineOfSight(e))) {
            Vec3 to = t.getBoundingBox().getCenter().subtract(eye);
            if (to.length() > reach + t.getBbWidth() / 2 || to.normalize().dot(fwd) < minDot) continue;
            if (t.hurtServer(level, level.damageSources().playerAttack(p), damage)) {
                t.knockback(step == 3 ? 1.4 : 0.3, -fwd.x, -fwd.z);
            }
        }
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
            SoundSource.PLAYERS, 1f, 1.3f + step * 0.1f);

        Net.Slash packet = new Net.Slash(eye.add(0, -0.35, 0), fwd, step);
        Set<ServerPlayer> viewers = new HashSet<>(PlayerLookup.tracking(p));
        viewers.add(p);
        viewers.forEach(v -> ServerPlayNetworking.send(v, packet));
    }
}
