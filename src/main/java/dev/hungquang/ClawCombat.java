package dev.hungquang;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Fox Claw / Normal Attack — 4-hit combo, human form (virtual claw) and beast form (wide swipe). */
public final class ClawCombat {
    private record Combo(int step, long time) {}
    private static final Map<UUID, Combo> COMBOS = new HashMap<>();
    public static final int TAILS_MAX = 300; // 3 tails worth of charge, 100 per tail

    public static void swing(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator() || !HungQuang.hasKitsune(p)) return;
        boolean beast = HungQuang.isBeast(p);
        if (!beast && !p.getMainHandItem().isEmpty()) return;
        ServerLevel level = (ServerLevel) p.level();
        long now = level.getGameTime();
        Combo last = COMBOS.get(p.getUUID());
        long gap = last == null ? 999 : now - last.time;
        int cd = beast ? 5 : 3;
        if (gap >= 0 && gap < cd) return;
        int step = (gap < 0 || gap > 22) ? 0 : (last.step + 1) % 4;
        COMBOS.put(p.getUUID(), new Combo(step, now));

        int tails = HungQuang.tails(p);
        double reach = beast ? 4.6 : 3.2;
        double minDot = beast ? 0.25 : 0.4;
        float damage = (beast ? 4.5f : 2.6f) + (step == 3 ? 2f : 0f);
        Vec3 eye = p.getEyePosition(), fwd = p.getLookAngle();
        boolean any = false;
        for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(reach),
                e -> e != p && e.isAlive() && p.hasLineOfSight(e))) {
            Vec3 to = t.getBoundingBox().getCenter().subtract(eye);
            if (to.length() > reach + t.getBbWidth() / 2 || to.normalize().dot(fwd) < minDot) continue;
            any = true;
            if (t.hurtServer(level, level.damageSources().playerAttack(p), damage)) {
                t.knockback(beast ? 0.5 : 0.25, -fwd.x, -fwd.z);
                if (tails >= 200) {
                    t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
                    t.hurtServer(level, level.damageSources().magic(), 1f);
                }
            }
        }
        if (any) HungQuang.addTails(p, beast ? 14 : 8);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
            SoundSource.PLAYERS, 1f, beast ? 0.75f + step * 0.05f : 1.5f + step * 0.1f);

        Net.Slash packet = new Net.Slash(eye.add(0, -0.35, 0), fwd, beast ? step + 10 : step + 20);
        Set<ServerPlayer> viewers = new HashSet<>(PlayerLookup.tracking(p));
        viewers.add(p);
        viewers.forEach(v -> ServerPlayNetworking.send(v, packet));
    }
}
