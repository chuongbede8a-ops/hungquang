package dev.hungquang;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class Skills {
    public static final int ARROW = 0, BEAM = 1;
    public static final Set<UUID> NO_COOLDOWN = new HashSet<>();
    private static final Map<UUID, Integer> CHARGING = new HashMap<>(), BEAMING = new HashMap<>();
    private static final Map<String, Integer> READY = new HashMap<>();
    private record Shot(ServerLevel level, UUID owner, Vec3 at, float power, int due) {}
    private static final List<Shot> SHOTS = new ArrayList<>();

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Skills::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            CHARGING.clear(); BEAMING.clear(); READY.clear(); SHOTS.clear(); NO_COOLDOWN.clear();
        });
    }

    static int remaining(UUID id, int skill, int now) {
        return Math.max(0, READY.getOrDefault(id + ":" + skill, 0) - now);
    }

    public static void input(ServerPlayer p, int skill, boolean down) {
        if (HungQuang.hasKitsune(p)) {
            if (skill == KitsuneSkills.Z || skill == KitsuneSkills.C) KitsuneSkills.input(p, skill, down);
            return; // X/V/F của Kitsune chưa làm (đợt 3)
        }
        if (skill >= Ultimate.COMBO && skill <= Ultimate.FLY) {
            if (down) Ultimate.cast(p, skill);
            return;
        }
        if (skill != ARROW && skill != BEAM) return;
        UUID id = p.getUUID();
        ServerLevel level = (ServerLevel) p.level();
        int now = level.getServer().getTickCount();
        if (!down) {
            if (skill == ARROW && CHARGING.containsKey(id)) fire(p, now - CHARGING.remove(id), now);
            if (skill == BEAM && BEAMING.remove(id) != null) endBeam(p, now);
            return;
        }
        if (!p.isAlive() || p.isSpectator() || !HungQuang.hasPower(p)
                || CHARGING.containsKey(id) || BEAMING.containsKey(id)) return;
        int wait = READY.getOrDefault(id + ":" + skill, 0) - now;
        if (wait > 0 && !NO_COOLDOWN.contains(id)) {
            p.displayClientMessage(Component.literal("Hồi chiêu: " + (wait / 20 + 1) + "s"), true);
            return;
        }
        (skill == ARROW ? CHARGING : BEAMING).put(id, now);
        send(level, p.position(), new Net.Fx(skill == ARROW ? Net.Fx.CHARGE : Net.Fx.BEAM,
            p.getId(), Vec3.ZERO, Vec3.ZERO));
        sound(level, p.position(), skill == ARROW ? SoundEvents.BEACON_ACTIVATE : SoundEvents.BEACON_POWER_SELECT, 1.6f);
    }

    private static void stop(ServerPlayer p) {
        send((ServerLevel) p.level(), p.position(), new Net.Fx(Net.Fx.STOP, p.getId(), Vec3.ZERO, Vec3.ZERO));
    }

    private static void endBeam(ServerPlayer p, int now) {
        READY.put(p.getUUID() + ":" + BEAM, now + 200);
        stop(p);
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

    private static void fire(ServerPlayer p, int held, int now) {
        stop(p);
        if (!p.isAlive() || !HungQuang.hasPower(p)) return;
        ServerLevel level = (ServerLevel) p.level();
        float power = Math.min(1f, held / 28f);
        Vec3 from = p.getEyePosition(), to = trace(p, 50);
        for (LivingEntity t : targets(level, new AABB(from, to).inflate(1), p.getUUID())) {
            Optional<Vec3> hit = t.getBoundingBox().inflate(0.3).clip(from, to);
            if (hit.isPresent() && from.distanceToSqr(hit.get()) < from.distanceToSqr(to)) to = hit.get();
        }
        Vec3 muzzle = from.add(p.getLookAngle().scale(1.3)).add(0, -0.25, 0);
        send(level, from, new Net.Fx(Net.Fx.ARROW, p.getId(), muzzle, to));
        SHOTS.add(new Shot(level, p.getUUID(), to, power, now + (int) Math.ceil(from.distanceTo(to) / 5)));
        READY.put(p.getUUID() + ":" + ARROW, now + 100);
        sound(level, from, SoundEvents.ARROW_SHOOT, 1.4f);
    }

    private static void explode(MinecraftServer server, Shot s) {
        double radius = 3 + 2 * s.power;
        ServerPlayer owner = server.getPlayerList().getPlayer(s.owner);
        var source = owner != null ? s.level.damageSources().playerAttack(owner) : s.level.damageSources().magic();
        for (LivingEntity t : targets(s.level, new AABB(s.at, s.at).inflate(radius), s.owner)) {
            if (t.hurtServer(s.level, source, 6 + 10 * s.power))
                t.knockback(0.8, s.at.x - t.getX(), s.at.z - t.getZ());
        }
        var ground = s.level.clip(new ClipContext(s.at.add(0, 0.5, 0), s.at.add(0, -4, 0),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        double hasGround = ground.getType() == HitResult.Type.MISS ? 0 : 1;
        send(s.level, s.at, new Net.Fx(Net.Fx.BURST, -1, s.at, new Vec3(radius, ground.getLocation().y, hasGround)));
        s.level.sendParticles(ParticleTypes.LARGE_SMOKE, s.at.x, s.at.y, s.at.z, 30, 1.2, 0.5, 1.2, 0.02);
        sound(s.level, s.at, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.8f);
    }

    private static void tick(MinecraftServer server) {
        int now = server.getTickCount();
        for (Iterator<Shot> it = SHOTS.iterator(); it.hasNext(); ) {
            Shot s = it.next();
            if (now >= s.due) { explode(server, s); it.remove(); }
        }
        CHARGING.keySet().removeIf(id -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) return true;
            if (p.isAlive() && HungQuang.hasPower(p)) return false;
            stop(p);
            return true;
        });
        BEAMING.entrySet().removeIf(entry -> {
            ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
            if (p == null) return true;
            int age = now - entry.getValue();
            if (!p.isAlive() || !HungQuang.hasPower(p) || age >= 68) { endBeam(p, now); return true; }
            if (age >= 8 && age % 4 == 0) beamHit(p, age);
            return false;
        });
    }

    private static void beamHit(ServerPlayer p, int age) {
        ServerLevel level = (ServerLevel) p.level();
        Vec3 from = p.getEyePosition(), to = trace(p, 40);
        for (LivingEntity t : targets(level, new AABB(from, to).inflate(1.5), p.getUUID())) {
            AABB box = t.getBoundingBox().inflate(0.8);
            if (!box.contains(from) && box.clip(from, to).isEmpty()) continue;
            t.invulnerableTime = 0;
            if (t.hurtServer(level, level.damageSources().playerAttack(p), 2f))
                t.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 3));
        }
        if (age % 8 == 0) {
            send(level, to, new Net.Fx(Net.Fx.SPIKES, -1, to, Vec3.ZERO));
            level.sendParticles(ParticleTypes.LARGE_SMOKE, to.x, to.y, to.z, 8, 0.6, 0.3, 0.6, 0.02);
        }
    }

    private static void send(ServerLevel level, Vec3 at, Net.Fx fx) {
        for (ServerPlayer v : PlayerLookup.around(level, at, 96)) ServerPlayNetworking.send(v, fx);
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent s, float pitch) {
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, 1.2f, pitch);
    }
}
