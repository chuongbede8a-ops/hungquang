package dev.hungquang;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Đợt 2 của Kitsune: [Z] Accursed Enchantment và [C] Fox Fire Disruption.
 *  Dùng chung 2 ô phím Z/C với Trái Hừng Quang — server định tuyến theo trái đang ăn. */
public final class KitsuneSkills {
    public static final int Z = 0, C = 2;
    private static final int HOLD_MAX = 240; // 12s
    private static final Map<UUID, Integer> CHARGE_Z = new HashMap<>(), CHARGE_C = new HashMap<>();
    private static final Map<UUID, Integer> READY_Z = new HashMap<>(), READY_C = new HashMap<>();
    private record Shot(ServerLevel level, UUID owner, Vec3 at, boolean beast, int skill, int due) {}
    private static final List<Shot> SHOTS = new ArrayList<>();

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(KitsuneSkills::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            CHARGE_Z.clear(); CHARGE_C.clear(); READY_Z.clear(); READY_C.clear(); SHOTS.clear();
        });
    }

    static int remaining(UUID id, int skill, int now) {
        return Math.max(0, (skill == Z ? READY_Z : READY_C).getOrDefault(id, 0) - now);
    }

    public static void input(ServerPlayer p, int skill, boolean down) {
        UUID id = p.getUUID();
        Map<UUID, Integer> charge = skill == Z ? CHARGE_Z : CHARGE_C;
        ServerLevel level = (ServerLevel) p.level();
        int now = level.getServer().getTickCount();
        if (!down) {
            Integer start = charge.remove(id);
            if (start != null) release(p, skill, now - start, now);
            return;
        }
        if (!p.isAlive() || p.isSpectator() || !HungQuang.hasKitsune(p) || charge.containsKey(id)) return;
        boolean beast = HungQuang.isBeast(p);
        if (skill == C) {
            int cost = beast ? 75 : 45;
            if (HungQuang.tails(p) < cost) {
                p.displayClientMessage(Component.literal("Không đủ thanh đuôi."), true);
                return;
            }
        }
        Map<UUID, Integer> ready = skill == Z ? READY_Z : READY_C;
        int wait = ready.getOrDefault(id, 0) - now;
        if (wait > 0 && !Skills.NO_COOLDOWN.contains(id)) {
            p.displayClientMessage(Component.literal("Hồi chiêu: " + (wait / 20 + 1) + "s"), true);
            return;
        }
        charge.put(id, now);
        send(level, p.position(), new Net.Fx(skill == Z ? Net.Fx.KZ_CHARGE : Net.Fx.KC_CHARGE, p.getId(), Vec3.ZERO, Vec3.ZERO));
        sound(level, p.position(), SoundEvents.FOX_AMBIENT, 0.7f);
    }

    private static void stopFx(ServerPlayer p) {
        send((ServerLevel) p.level(), p.position(), new Net.Fx(Net.Fx.STOP, p.getId(), Vec3.ZERO, Vec3.ZERO));
    }

    private static void release(ServerPlayer p, int skill, int held, int now) {
        stopFx(p);
        if (!p.isAlive() || !HungQuang.hasKitsune(p)) return;
        boolean beast = HungQuang.isBeast(p);
        ServerLevel level = (ServerLevel) p.level();
        UUID id = p.getUUID();
        if (skill == Z) {
            if (beast && Math.abs(p.getXRot()) > 55) {
                p.displayClientMessage(Component.literal("Góc bắn quá hẹp ở dạng biến hình."), true);
                return;
            }
            Vec3 eye = p.getEyePosition();
            LivingEntity target = autoTarget(level, p, 28, beast ? 0.55 : 0.8);
            Vec3 to = target != null ? target.getBoundingBox().getCenter() : trace(p, 28);
            Vec3 dir = to.subtract(eye).normalize();
            Vec3 muzzle = eye.add(dir.scale(1.1));
            send(level, eye, new Net.Fx(Net.Fx.KZ_BOLT, p.getId(), muzzle, to));
            SHOTS.add(new Shot(level, id, to, beast, Z, now + (int) Math.ceil(muzzle.distanceTo(to) / 6) + 1));
            READY_Z.put(id, now + (beast ? 90 : 70));
            sound(level, eye, SoundEvents.ILLUSIONER_CAST_SPELL, 1.5f);
        } else {
            HungQuang.addTails(p, -(beast ? 75 : 45));
            Vec3 eye = p.getEyePosition();
            double range = beast ? 45 : 22;
            Vec3 to = trace(p, range);
            for (LivingEntity t : targets(level, new AABB(eye, to).inflate(1), id)) {
                Optional<Vec3> hit = t.getBoundingBox().inflate(0.4).clip(eye, to);
                if (hit.isPresent() && eye.distanceToSqr(hit.get()) < eye.distanceToSqr(to)) to = hit.get();
            }
            Vec3 muzzle = eye.add(p.getLookAngle().scale(1.1)).add(0, -0.2, 0);
            send(level, eye, new Net.Fx(Net.Fx.KC_BOLT, p.getId(), muzzle, to));
            SHOTS.add(new Shot(level, id, to, beast, C, now + (int) Math.ceil(muzzle.distanceTo(to) / (beast ? 8 : 5)) + 1));
            READY_C.put(id, now + (beast ? 220 : 160));
            sound(level, eye, SoundEvents.BLAZE_SHOOT, beast ? 0.7f : 1.1f);
        }
    }

    private static void tick(MinecraftServer server) {
        int now = server.getTickCount();
        for (Iterator<Shot> it = SHOTS.iterator(); it.hasNext(); ) {
            Shot s = it.next();
            if (now >= s.due) { explode(server, s); it.remove(); }
        }
    }

    private static void explode(MinecraftServer server, Shot s) {
        ServerPlayer owner = server.getPlayerList().getPlayer(s.owner);
        var source = owner != null ? s.level.damageSources().playerAttack(owner) : s.level.damageSources().magic();
        double radius = s.skill == Z ? (s.beast ? 3.2 : 2.6) : (s.beast ? 6 : 4);
        float damage = s.skill == Z ? (s.beast ? 9f : 7f) : (s.beast ? 20f : 10f);
        float fireSeconds = s.skill == C ? (s.beast ? 7f : 3.5f) : 0f;
        for (LivingEntity t : targets(s.level, new AABB(s.at, s.at).inflate(radius), s.owner)) {
            if (t.hurtServer(s.level, source, damage)) {
                t.knockback(s.beast ? 0.5 : 0.3, s.at.x - t.getX(), s.at.z - t.getZ());
                if (fireSeconds > 0) t.igniteForSeconds(fireSeconds);
            }
        }
        int kind = s.skill == Z ? Net.Fx.KZ_BURST : Net.Fx.KC_BURST;
        send(s.level, s.at, new Net.Fx(kind, -1, s.at, new Vec3(radius, s.beast ? 1 : 0, 0)));
        sound(s.level, s.at, s.skill == C ? SoundEvents.FIRECHARGE_USE : SoundEvents.FIREWORK_ROCKET_LARGE_BLAST,
            s.beast ? 0.7f : 1.2f);
    }

    private static LivingEntity autoTarget(ServerLevel level, ServerPlayer p, double range, double minDot) {
        Vec3 eye = p.getEyePosition(), fwd = p.getLookAngle();
        LivingEntity best = null; double bestDot = minDot;
        for (LivingEntity t : targets(level, p.getBoundingBox().inflate(range), p.getUUID())) {
            if (!p.hasLineOfSight(t)) continue;
            Vec3 to = t.getBoundingBox().getCenter().subtract(eye);
            if (to.length() > range) continue;
            double dot = to.normalize().dot(fwd);
            if (dot > bestDot) { bestDot = dot; best = t; }
        }
        return best;
    }

    private static Vec3 trace(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        return p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(range)),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
    }

    private static List<LivingEntity> targets(ServerLevel level, AABB box, UUID owner) {
        return level.getEntitiesOfClass(LivingEntity.class, box,
            e -> e.isAlive() && !e.isSpectator() && !e.getUUID().equals(owner));
    }

    private static void send(ServerLevel level, Vec3 at, Net.Fx fx) {
        for (ServerPlayer v : PlayerLookup.around(level, at, 96)) ServerPlayNetworking.send(v, fx);
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent s, float pitch) {
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, 1.2f, pitch);
    }
}
