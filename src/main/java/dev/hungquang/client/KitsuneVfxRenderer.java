package dev.hungquang.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hungquang.Net;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Đợt 2 của Kitsune: "Azure Fox Fire" — lõi trắng-xanh băng + quầng xanh ngọc lam, 2 lớp fullbright. */
public final class KitsuneVfxRenderer {
    private static final int ICE = 0xE0FFFF, GLOW = 0x00C3FF;
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0), Z = new Vec3(0, 0, 1);
    private static final class Fx {
        final Net.Fx p; final int life; int age;
        Fx(Net.Fx p, int life) { this.p = p; this.life = life; }
    }
    private static final List<Fx> ACTIVE = new ArrayList<>();
    private static VertexConsumer vc;
    private static PoseStack.Pose pose;
    private static Vec3 cam;

    /** Gọi từ bộ nhận gói tin chung (LightVfxRenderer) để không đăng ký trùng receiver. */
    public static void onFx(Net.Fx p) {
        if (p.kind() == Net.Fx.STOP) {
            ACTIVE.removeIf(f -> f.p.entityId() == p.entityId()
                && (f.p.kind() == Net.Fx.KZ_CHARGE || f.p.kind() == Net.Fx.KC_CHARGE));
            return;
        }
        int life = switch (p.kind()) {
            case Net.Fx.KZ_CHARGE, Net.Fx.KC_CHARGE -> 12000;
            case Net.Fx.KZ_BOLT -> (int) Math.ceil(p.a().distanceTo(p.b()) / 6) + 2;
            case Net.Fx.KC_BOLT -> (int) Math.ceil(p.a().distanceTo(p.b()) / 4) + 2;
            case Net.Fx.KZ_BURST -> 16;
            case Net.Fx.KC_BURST -> 44;
            default -> { yield -1; }
        };
        if (life < 0) return;
        if (p.kind() == Net.Fx.KC_BURST && p.b().y > 0) {
            float near = 1f;
            var mc = Minecraft.getInstance();
            if (mc.player != null) near = (float) Math.max(0, 1 - mc.player.position().distanceTo(p.a()) / 40);
            LightHud.impact(near * 1.3f, 0xB9FFFF);
        }
        ACTIVE.add(new Fx(p, life));
    }

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null) ACTIVE.clear();
            else if (!mc.isPaused()) ACTIVE.removeIf(f -> ++f.age > f.life);
        });
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
            Minecraft mc = Minecraft.getInstance();
            if (ACTIVE.isEmpty() || mc.level == null) return;
            pose = ctx.matrices().last();
            cam = ctx.worldState().cameraRenderState.pos;
            float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            vc = ctx.consumers().getBuffer(RenderTypes.debugFilledBox());
            for (Fx f : ACTIVE) if (f.p.kind() == Net.Fx.KC_BURST) groundFire(f, pt);
            vc = ctx.consumers().getBuffer(RenderTypes.lightning());
            for (Fx f : ACTIVE) light(mc, f, pt);
        });
    }

    private static void light(Minecraft mc, Fx f, float pt) {
        float age = f.age + pt;
        switch (f.p.kind()) {
            case Net.Fx.KZ_CHARGE, Net.Fx.KC_CHARGE -> {
                Entity e = mc.level.getEntity(f.p.entityId());
                if (e == null) return;
                Vec3 eye = e.getEyePosition(pt), fwd = e.getViewVector(pt);
                Vec3 right = fwd.cross(Y);
                right = right.lengthSqr() < 1e-4 ? X : right.normalize();
                Vec3 up = right.cross(fwd).normalize();
                double grow = Math.min(1, age / 28);
                Vec3 at = eye.add(fwd.scale(1.0)).subtract(up.scale(0.2));
                if (f.p.kind() == Net.Fx.KZ_CHARGE) runes(at, right, up, age, grow);
                else orb(at, 0.12 + 0.34 * grow, age);
            }
            case Net.Fx.KZ_BOLT, Net.Fx.KC_BOLT -> {
                boolean big = f.p.kind() == Net.Fx.KC_BOLT;
                Vec3 a = f.p.a(), path = f.p.b().subtract(a), dir = path.normalize();
                double speed = big ? 4 : 6, gone = Math.min(path.length(), age * speed);
                Vec3 head = a.add(dir.scale(gone));
                if (age < f.life - 1) {
                    glowLine(head.subtract(dir.scale(Math.min(big ? 2.2 : 4, gone))), head, big ? 0.22 : 0.09, 1);
                    orb(head, big ? 0.3 : 0.18, age);
                }
            }
            case Net.Fx.KZ_BURST -> {
                if (age >= f.life) return;
                double t = age / f.life, r = f.p.b().x * (1 - Math.pow(1 - t, 3)), fade = 1 - t;
                Vec3 c = f.p.a();
                ring(c, X, Z, r, GLOW, fade);
                ring(c, X, Z, r * 0.5, ICE, fade);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3 + age * 0.3;
                    glowLine(c, c.add(Math.cos(a) * r * 1.3, 0.3, Math.sin(a) * r * 1.3), 0.06 * fade, fade);
                }
                star(c, r * 0.6, age, fade);
            }
            case Net.Fx.KC_BURST -> {
                if (age >= 18) return;
                double t = age / 18, r = f.p.b().x * (1 - Math.pow(1 - t, 3)), fade = 1 - t;
                Vec3 c = f.p.a();
                for (int m = 0; m < 9; m++) {
                    double a = m * Math.PI * 2 / 9;
                    Vec3 side = new Vec3(Math.cos(a), 0, Math.sin(a));
                    for (int i = 0; i < 6; i++) {
                        double q = i * Math.PI / 12, n = (i + 1) * Math.PI / 12;
                        glowLine(c.add(side.scale(r * Math.cos(q))).add(0, r * Math.sin(q), 0),
                                 c.add(side.scale(r * Math.cos(n))).add(0, r * Math.sin(n), 0), 0.07, fade);
                    }
                }
                ring(c, X, Z, r * 1.5, GLOW, fade);
                star(c, r * 0.7, age, fade);
            }
            default -> {}
        }
    }

    private static void runes(Vec3 c, Vec3 right, Vec3 up, double age, double grow) {
        double spin = age * 0.12, r = 0.22 * grow;
        Vec3 prev = c.add(right.scale(r));
        for (int i = 1; i <= 16; i++) {
            double a = spin + i * Math.PI / 8;
            Vec3 next = c.add(right.scale(r * Math.cos(a))).add(up.scale(r * Math.sin(a)));
            tube(prev, next, 0.012, ICE, 0.9 * grow);
            prev = next;
        }
        for (int i = 0; i < 3; i++) {
            double a = spin * 1.6 + i * Math.PI * 2 / 3;
            Vec3 p = c.add(right.scale(r * 1.4 * Math.cos(a))).add(up.scale(r * 1.4 * Math.sin(a)));
            star(p, 0.04 + 0.03 * grow, age + i * 7, grow);
        }
    }

    private static void orb(Vec3 c, double r, double spin) {
        ring(c, X, Z, r, GLOW, 1);
        ring(c, Y, Z, r * 0.9, ICE, 1);
        star(c, r * 0.8, spin, 1);
    }

    private static void groundFire(Fx f, float pt) {
        Vec3 c = new Vec3(f.p.a().x, f.p.a().y + 0.03, f.p.a().z);
        double radius = f.p.b().x, age = f.age + pt;
        int alpha = (int) (170 * Math.max(0, Math.min(1, (f.life - age) / 20)));
        Random rnd = new Random(Double.hashCode(c.x + c.z));
        for (int i = 0; i < 7; i++) {
            double a = i * Math.PI * 2 / 7 + rnd.nextDouble() * 0.4;
            Vec3 prev = c;
            for (int s = 1; s <= 3; s++) {
                double an = a + (rnd.nextDouble() - 0.5) * 0.5, d = radius * 1.2 * s / 3;
                Vec3 next = c.add(Math.cos(an) * d, 0, Math.sin(an) * d);
                Vec3 side = next.subtract(prev).cross(Y).normalize().scale(0.08 * (4 - s) / 3);
                quad(prev.add(side), next.add(side), next.subtract(side), prev.subtract(side), 0x0A1B1A, alpha);
                prev = next;
            }
        }
    }

    private static void star(Vec3 c, double size, double spin, double fade) {
        double a = spin * 0.25;
        Vec3 u = new Vec3(Math.cos(a), 0, Math.sin(a)), w = new Vec3(-u.z, 0, u.x);
        for (Vec3 d : new Vec3[]{u, w, Y, u.add(Y).normalize(), w.subtract(Y).normalize()}) {
            glowLine(c.subtract(d.scale(size)), c.add(d.scale(size)), size * 0.06, fade);
        }
    }

    private static void ring(Vec3 c, Vec3 u, Vec3 w, double r, int color, double fade) {
        Vec3 prev = c.add(u.scale(r));
        for (int i = 1; i <= 20; i++) {
            double a = i * Math.PI / 10;
            Vec3 next = c.add(u.scale(r * Math.cos(a))).add(w.scale(r * Math.sin(a)));
            tube(prev, next, 0.04, color, 0.8 * fade);
            prev = next;
        }
    }

    private static void glowLine(Vec3 a, Vec3 b, double r, double fade) {
        tube(a, b, r * 2.1, GLOW, 0.4 * fade);
        tube(a, b, r, ICE, fade);
    }

    private static void tube(Vec3 a, Vec3 b, double r, int color, double alpha) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1e-6) return;
        dir = dir.normalize();
        Vec3 s = (Math.abs(dir.y) > 0.99 ? X : dir.cross(Y)).normalize(), t = dir.cross(s);
        int al = (int) (255 * Math.max(0, Math.min(1, alpha)));
        Vec3 prev = s.scale(r);
        for (int i = 1; i <= 6; i++) {
            double an = i * Math.PI / 3;
            Vec3 next = s.scale(r * Math.cos(an)).add(t.scale(r * Math.sin(an)));
            quad(a.add(prev), a.add(next), b.add(next), b.add(prev), color, al);
            prev = next;
        }
    }

    private static void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, int alpha) {
        for (Vec3 v : new Vec3[]{a, b, c, d, d, c, b, a}) {
            vc.addVertex(pose, (float) (v.x - cam.x), (float) (v.y - cam.y), (float) (v.z - cam.z))
              .setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, alpha);
        }
    }
}
