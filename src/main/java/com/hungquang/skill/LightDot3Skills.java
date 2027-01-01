package com.hungquang.skill;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class LightDot3Skills {
    public static final Map<UUID, Integer> COOLDOWN_C = new HashMap<>();
    public static final Map<UUID, Integer> COOLDOWN_V = new HashMap<>();
    public static final Map<UUID, Boolean> FLYING_MODE = new HashMap<>();
    public static final Map<UUID, Integer> DODGE_COOLDOWN = new HashMap<>();

    public static final int CD_C_TICKS = 160; // 8s
    public static final int CD_V_TICKS = 400; // 20s
    public static boolean noCooldown = false;

    public static void tickServer(ServerPlayerEntity player) {
        UUID id = player.getUuid();
        COOLDOWN_C.computeIfPresent(id, (k, v) -> v > 1 ? v - 1 : null);
        COOLDOWN_V.computeIfPresent(id, (k, v) -> v > 1 ? v - 1 : null);
        DODGE_COOLDOWN.computeIfPresent(id, (k, v) -> v > 1 ? v - 1 : null);

        if (Boolean.TRUE.equals(FLYING_MODE.get(id))) {
            Vec3d look = player.getRotationVector().normalize();
            player.setVelocity(look.multiply(1.35));
            player.velocityModified = true;
            player.fallDistance = 0.0f;

            ServerWorld world = player.getServerWorld();
            world.spawnParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.8, player.getZ(), 4, 0.2, 0.2, 0.2, 0.01);
            world.spawnParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.8, player.getZ(), 2, 0.1, 0.1, 0.1, 0.02);
        }
    }

    public static void castC(ServerPlayerEntity player) {
        UUID id = player.getUuid();
        if (!noCooldown && COOLDOWN_C.containsKey(id)) return;

        ServerWorld world = player.getServerWorld();
        Vec3d look = player.getRotationVector().normalize();
        player.setVelocity(look.x * 1.4, 0.85, look.z * 1.4);
        player.velocityModified = true;
        player.fallDistance = 0;

        Box box = player.getBoundingBox().expand(4.5);
        List<Entity> targets = world.getOtherEntities(player, box);
        for (Entity e : targets) {
            if (e instanceof LivingEntity target) {
                target.damage(world, player.getDamageSources().playerAttack(player), 12.0f);
                target.setVelocity(look.x * 0.4, 0.95, look.z * 0.4);
                target.velocityModified = true;
                world.spawnParticles(ParticleTypes.FLASH, target.getX(), target.getY() + 1.0, target.getZ(), 1, 0, 0, 0, 0);
                world.spawnParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + 1.0, target.getZ(), 20, 0.5, 0.8, 0.5, 0.15);
            }
        }

        world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 1.5f, 1.6f);
        if (!noCooldown) COOLDOWN_C.put(id, CD_C_TICKS);
    }

    public static void castV(ServerPlayerEntity player) {
        UUID id = player.getUuid();
        if (!noCooldown && COOLDOWN_V.containsKey(id)) return;

        ServerWorld world = player.getServerWorld();
        Vec3d center = player.getPos().add(player.getRotationVector().normalize().multiply(6.0));

        for (int i = 0; i < 40; i++) {
            double ox = (world.random.nextDouble() - 0.5) * 10.0;
            double oz = (world.random.nextDouble() - 0.5) * 10.0;
            world.spawnParticles(ParticleTypes.END_ROD, center.x + ox, center.y + 8.0, center.z + oz, 3, 0.2, 2.5, 0.2, 0.2);
            world.spawnParticles(ParticleTypes.FIREWORK, center.x + ox, center.y + 0.5, center.z + oz, 2, 0.3, 0.5, 0.3, 0.1);
        }
        world.spawnParticles(ParticleTypes.FLASH, center.x, center.y + 1.0, center.z, 3, 1.0, 1.0, 1.0, 0);

        Box area = new Box(center.x - 7, center.y - 4, center.z - 7, center.x + 7, center.y + 8, center.z + 7);
        for (Entity e : world.getOtherEntities(player, area)) {
            if (e instanceof LivingEntity target) {
                target.damage(world, player.getDamageSources().playerAttack(player), 24.0f);
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 100, 0));
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 2));
                target.setVelocity(0, 0.65, 0);
                target.velocityModified = true;
            }
        }

        world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 2.0f, 1.4f);
        if (!noCooldown) COOLDOWN_V.put(id, CD_V_TICKS);
    }

    public static void toggleFly(ServerPlayerEntity player) {
        UUID id = player.getUuid();
        boolean next = !Boolean.TRUE.equals(FLYING_MODE.get(id));
        FLYING_MODE.put(id, next);
        player.getServerWorld().playSound(null, player.getBlockPos(), SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, SoundCategory.PLAYERS, 1.0f, next ? 1.5f : 0.8f);
    }

    public static boolean tryDodge(PlayerEntity player) {
        if (player.getWorld().isClient) return false;
        UUID id = player.getUuid();
        if (DODGE_COOLDOWN.containsKey(id)) return false;

        if (player.getRandom().nextFloat() < 0.25f) {
            DODGE_COOLDOWN.put(id, 100);
            ServerWorld world = (ServerWorld) player.getWorld();
            world.spawnParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 18, 0.4, 0.8, 0.4, 0.2);
            world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.8f, 1.8f);
            return true;
        }
        return false;
    }
}
