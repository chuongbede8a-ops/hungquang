package dev.hungquang;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import java.util.*;

/** Đợt 3: combo trên không (C), mưa ánh sáng (V), bay (F), né đòn. */
public final class Ultimate {
    public static final int COMBO = 2, ULT = 3, FLY = 4;
    private static final Map<UUID, Integer> READY_C = new HashMap<>(), READY_V = new HashMap<>(),
        SAFE_FALL = new HashMap<>(), DODGE = new HashMap<>();
    private static final Set<UUID> FLYING = new HashSet<>();
    private record Air(ServerLevel level, List<LivingEntity> targets, int start) {}
    private record Rain(ServerLevel level, Vec3 center, int start) {}
    private static final Map<UUID, Air> COMBOS = new HashMap<>();
    private static final Map<UUID, Rain> RAINS = new HashMap<>();

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Ultimate::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> stopFly(handler.getPlayer()));
        ServerLifecycleEvents.SERVER_STOPPING.register(s ->
            s.getPlayerList().getPlayers().forEach(Ultimate::stopFly));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            READY_C.clear(); READY_V.clear(); SAFE_FALL.clear(); DODGE.clear();
            FLYING.clear(); COMBOS.clear(); RAINS.clear();
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer p)) return true;
            int now = ((ServerLevel) p.level()).getServer().getTickCount();
            if (source.is(DamageTypeTags.IS_FALL) && SAFE_FALL.getOrDefault(p.getUUID(), 0) > now) return false;
            if (!HungQuang.hasPower(p) || source.getEntity() == null || source.getEntity() == p
                    || DODGE.getOrDefault(p.getUUID(), 0) > now || p.getRandom().nextFloat() >= 0.25f) return true;
            DODGE.put(p.getUUID(), now + 60);
            ServerLevel level = (ServerLevel) p.level();
            level.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 30, 0.35, 0.7, 0.35, 0.15);
            sound(level, p.position(), SoundEvents.ENDERMAN_TELEPORT, 1.8f);
            return false;
        });
    }

    public static void cast(ServerPlayer p, int skill) {
        if (!p.isAlive() || p.isSpectator() || !HungQuang.hasPower(p)) return;
        if (skill == FLY) {
            if (FLYING.contains(p.getUUID())) stopFly(p); else startFly(p);
            return;
        }
        UUID id = p.getUUID();
        ServerLevel level = (ServerLevel) p.level();
        int now = level.getServer().getTickCount();
        Map<UUID, Integer> ready = skill == COMBO ? READY_C : READY_V;
        int wait = ready.getOrDefault(id, 0) - now;
        if (wait > 0 && !Skills.NO_COOLDOWN.contains(id)) {
            p.displayClientMessage(Component.literal("Hồi chiêu: " + (wait / 20 + 1) + "s"), true);
            return;
        }
        if (skill == COMBO) {
            if (COMBOS.containsKey(id)) return;
            Vec3 look = p.getLookAngle();
            List<LivingEntity> found = new ArrayList<>();
            for (LivingEntity t : targets(level, p.getBoundingBox().inflate(7), id)) {
                Vec3 to = t.getBoundingBox().getCenter().subtract(p.getEyePosition());
                if (to.length() < 3 || (to.length() < 7 && to.normalize().dot(look) > 0.4)) found.add(t);
            }
            push(p, look.x * 0.5, 0.9, look.z * 0.5);
            found.forEach(t -> push(t, 0, 0.95, 0));
            COMBOS.put(id, new Air(level, found, now));
            SAFE_FALL.put(id, now + 100);
            ready.put(id, now + 160);
            sound(level, p.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.6f);
        } else {
            if (RAINS.containsKey(id)) return;
            Vec3 eye = p.getEyePosition();
            Vec3 aim = level.clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(40)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
            Vec3 center = ground(level, aim);
            RAINS.put(id, new Rain(level, center, now));
            ready.put(id, now + 400);
            send(level, center, new Net.Fx(Net.Fx.MARK, -1, center, new Vec3(9, 0, 0)));
            sound(level, center, SoundEvents.BEACON_ACTIVATE, 0.7f);
        }
    }

    private static void startFly(ServerPlayer p) {
        FLYING.add(p.getUUID());
        p.getAbilities().mayfly = true;
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        push(p, 0, 0.4, 0);
        sound((ServerLevel) p.level(), p.position(), SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.5f);
    }

    private static void stopFly(ServerPlayer p) {
        if (!FLYING.remove(p.getUUID())) return;
        if (!p.isCreative() && !p.isSpectator()) {
            p.getAbilities().mayfly = false;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
        SAFE_FALL.put(p.getUUID(), ((ServerLevel) p.level()).getServer().getTickCount() + 160);
        p.resetFallDistance();
    }

    private static void tick(MinecraftServer server) {
        int now = server.getTickCount();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            if (FLYING.contains(id)) {
                if (!p.isAlive() || !HungQuang.hasPower(p) || !p.getAbilities().mayfly) stopFly(p);
                else {
                    p.resetFallDistance();
                    if (p.getAbilities().flying)
                        ((ServerLevel) p.level()).sendParticles(ParticleTypes.END_ROD,
                            p.getX(), p.getY() + 0.2, p.getZ(), 3, 0.2, 0.1, 0.2, 0.01);
                }
            }
            if (now % 5 == 0) {
                boolean free = Skills.NO_COOLDOWN.contains(id);
                ServerPlayNetworking.send(p, new Net.Hud(
                    free ? 0 : Skills.remaining(id, Skills.ARROW, now),
                    free ? 0 : Skills.remaining(id, Skills.BEAM, now),
                    free ? 0 : Math.max(0, READY_C.getOrDefault(id, 0) - now),
                    free ? 0 : Math.max(0, READY_V.getOrDefault(id, 0) - now),
                    FLYING.contains(id)));
            }
        }
        COMBOS.entrySet().removeIf(e -> airTick(server, e.getKey(), e.getValue(), now));
        RAINS.entrySet().removeIf(e -> rainTick(server, e.getKey(), e.getValue(), now));
    }

    private static boolean airTick(MinecraftServer server, UUID id, Air air, int now) {
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p == null || !p.isAlive() || !HungQuang.hasPower(p) || p.level() != air.level) return true;
        int age = now - air.start;
        if (age >= 8 && age <= 23 && (age - 8) % 5 == 0) {
            int step = (age - 8) / 5;
            Net.Slash slash = new Net.Slash(p.getEyePosition().add(0, -0.35, 0), p.getLookAngle(), step);
            send(air.level, p.position(), slash);
            push(p, 0, 0.25, 0);
            for (LivingEntity t : air.targets) {
                if (!t.isAlive() || t.level() != air.level || t.distanceToSqr(p) > 100) continue;
                hit(air.level, p, t, 3f);
                push(t, 0, 0.28, 0);
            }
            sound(air.level, p.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f + step * 0.2f);
        }
        if (age < 30) return false;
        for (LivingEntity t : air.targets) {
            if (!t.isAlive() || t.level() != air.level || t.distanceToSqr(p) > 144) continue;
            hit(air.level, p, t, 10f);
            push(t, 0, -1.6, 0);
            burst(air.level, ground(air.level, t.position()), 2.5);
        }
        return true;
    }

    private static boolean rainTick(MinecraftServer server, UUID id, Rain rain, int now) {
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p == null || !p.isAlive() || !HungQuang.hasPower(p)) return true;
        int age = now - rain.start;
        if (age >= 20 && age < 60 && age % 3 == 0) {
            double a = p.getRandom().nextDouble() * Math.PI * 2, r = Math.sqrt(p.getRandom().nextDouble()) * 8;
            Vec3 at = ground(rain.level, rain.center.add(Math.cos(a) * r, 0, Math.sin(a) * r));
            send(rain.level, at, new Net.Fx(Net.Fx.PILLAR, -1, at, new Vec3(0.35, 0, 0)));
            for (LivingEntity t : targets(rain.level, new AABB(at, at).inflate(2.5, 4, 2.5), id)) hit(rain.level, p, t, 6f);
            sound(rain.level, at, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.5f);
        }
        if (age < 70) return false;
        Vec3 c = rain.center;
        send(rain.level, c, new Net.Fx(Net.Fx.PILLAR, -1, c, new Vec3(2.2, 0, 0)));
        send(rain.level, c, new Net.Fx(Net.Fx.FLASH, -1, c, new Vec3(1, 0, 0)));
        burst(rain.level, c, 9);
        for (LivingEntity t : targets(rain.level, new AABB(c, c).inflate(9, 5, 9), id)) {
            hit(rain.level, p, t, 24f);
            t.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2));
            push(t, 0, 0.8, 0);
        }
        sound(rain.level, c, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.4f);
        return true;
    }

    private static void burst(ServerLevel level, Vec3 at, double radius) {
        send(level, at, new Net.Fx(Net.Fx.BURST, -1, at, new Vec3(radius, at.y, 1)));
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 0.5, at.z, 20, radius / 3, 0.4, radius / 3, 0.02);
    }

    private static Vec3 ground(ServerLevel level, Vec3 at) {
        return level.clip(new ClipContext(at.add(0, 2, 0), at.add(0, -20, 0),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getLocation();
    }

    private static void hit(ServerLevel level, ServerPlayer p, LivingEntity t, float damage) {
        t.invulnerableTime = 0;
        t.hurtServer(level, level.damageSources().playerAttack(p), damage);
    }

    private static void push(LivingEntity e, double x, double y, double z) {
        e.setDeltaMovement(x, y, z);
        e.hurtMarked = true;
    }

    private static List<LivingEntity> targets(ServerLevel level, AABB box, UUID owner) {
        return level.getEntitiesOfClass(LivingEntity.class, box,
            e -> e.isAlive() && !e.isSpectator() && !e.getUUID().equals(owner));
    }

    private static void send(ServerLevel level, Vec3 at, net.minecraft.network.protocol.common.custom.CustomPacketPayload packet) {
        for (ServerPlayer v : PlayerLookup.around(level, at, 96)) ServerPlayNetworking.send(v, packet);
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent s, float pitch) {
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.PLAYERS, 1.2f, pitch);
    }
}
