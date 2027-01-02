package dev.hungquang.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hungquang.Net;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class LightVfxRenderer {
    private static final int WHITE = 0xFFFFFF, GLOW = 0xFF9A3C, TEAL = 0x35E0C0;
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0), Z = new Vec3(0, 0, 1);
    private static final class Fx {
        final Net.Fx p; final int life; int age;
        Fx(Net.Fx p, int life) { this.p = p; this.life = life; }
    }
    private static final List<Fx> ACTIVE = new ArrayList<>();
    private static VertexConsumer vc;
    private static PoseStack.Pose pose;
    private static Vec3 cam;

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Net.Fx.TYPE, (p, ctx) -> {
            KitsuneVfxRenderer.onFx(p);
            if (p.kind() == Net.Fx.STOP) {
                ACTIVE.removeIf(f -> f.p.entityId() == p.entityId()
                    && (f.p.kind() == Net.Fx.CHARGE || f.p.kind() == Net.Fx.BEAM));
                return;
            }
            if (p.kind() == Net.Fx.FLASH) {
                var player = ctx.client().player;
                if (player != null) {
                    float near = (float) Math.max(0, 1 - player.position().distanceTo(p.a()) / 48);
                    LightHud.impact(near * (float) p.b().x);
                }
                return;
            }
            int life = switch (p.kind()) {
                case Net.Fx.CHARGE -> 12000;
                case Net.Fx.BEAM -> 70;
                case Net.Fx.ARROW -> (int) Math.ceil(p.a().distanceTo(p.b()) / 5) + 2;
                case Net.Fx.BURST -> 60;
                case Net.Fx.PILLAR -> 14;
                case Net.Fx.MARK -> 70;
                default -> 10;
            };
            ACTIVE.add(new Fx(p, life));
        });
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
            // pass 1: cracks and rocks (normal blending), pass 2: light (additive)
            vc = ctx.consumers().getBuffer(RenderTypes.debugFilledBox());
            for (Fx f : ACTIVE) if (f.p.kind() == Net.Fx.BURST && f.p.b().z > 0) debris(f, pt);
            vc = ctx.consumers().getBuffer(RenderTypes.lightning());
            for (Fx f : ACTIVE) light(mc, f, pt);
        });
    }

    private static void light(Minecraft mc, Fx f, float pt) {
        float age = f.age + pt;
        switch (f.p.kind()) {
            case Net.Fx.CHARGE, Net.Fx.BEAM -> {
                Entity e = mc.level.getEntity(f.p.entityId());
                if (e == null) return;
                Vec3 eye = e.getEyePosition(pt), fwd = e.getViewVector(pt);
                Vec3 right = fwd.cross(Y);
                right = right.lengthSqr() < 1e-4 ? X : right.normalize();
                Vec3 up = right.cross(fwd).normalize();
                if (f.p.kind() == Net.Fx.CHARGE) bow(eye, fwd, right, up, Math.min(1, age / 28));
                else beam(mc, e, eye, fwd, right, up, age);
            }
            case Net.Fx.ARROW -> {
                Vec3 a = f.p.a(), path = f.p.b().subtract(a), dir = path.normalize();
                double gone = Math.min(path.length(), age * 5);
                Vec3 head = a.add(dir.scale(gone));
                if (age < f.life - 1) {
                    glowLine(head.subtract(dir.scale(Math.min(5, gone))), head, 0.09, 1);
                    star(head, 0.5, age, 1);
                }
                if (age < 6) {
                    Vec3 side = dir.cross(Y).lengthSqr() < 1e-4 ? X : dir.cross(Y).normalize();
                    ring(a, side, side.cross(dir), 0.3 + age * 0.3, TEAL, 1 - age / 6);
                }
            }
            case Net.Fx.BURST -> {
                if (age >= 18) return;
                double t = age / 18, r = f.p.b().x * (1 - Math.pow(1 - t, 3)), fade = 1 - t;
                Vec3 c = f.p.a();
                for (int m = 0; m < 8; m++) {
                    double a = m * Math.PI / 4;
                    Vec3 side = new Vec3(Math.cos(a), 0, Math.sin(a));
                    for (int i = 0; i < 6; i++) {
                        double q = i * Math.PI / 12, n = (i + 1) * Math.PI / 12;
                        glowLine(c.add(side.scale(r * Math.cos(q))).add(0, r * Math.sin(q), 0),
                                 c.add(side.scale(r * Math.cos(n))).add(0, r * Math.sin(n), 0), 0.06, fade);
                    }
                }
                for (int i = 0; i < 11; i++) {
                    double h = 0.1 + (i % 5) * 0.18, a = i * 2.39996, w = Math.sqrt(1 - h * h);
                    Vec3 d = new Vec3(Math.cos(a) * w, h, Math.sin(a) * w);
                    glowLine(c.add(d.scale(r * 0.3)), c.add(d.scale(r * 1.8)), 0.08 * fade, fade);
                }
                ring(c, X, Z, r * 1.4, TEAL, fade);
                star(c, r * 0.6, age, fade);
            }
            case Net.Fx.SPIKES -> {
                double fade = 1 - age / (f.life + 1);
                for (int i = 0; i < 7; i++) {
                    double a = i * 2.39996, lean = i == 0 ? 0 : 1.6;
                    Vec3 tip = f.p.a().add(Math.cos(a) * lean, 6 + (i * 5 % 4), Math.sin(a) * lean);
                    glowLine(f.p.a(), tip, 0.12 * fade, fade);
                }
            }
            case Net.Fx.PILLAR -> {
                double fade = Math.max(0, 1 - age / (f.life + 1)), w = f.p.b().x;
                Vec3 c = f.p.a();
                glowLine(c, c.add(0, 40, 0), w * (0.4 + 0.6 * fade), fade);
                ring(c.add(0, 0.1, 0), X, Z, w * 2 + age * 0.25, TEAL, fade);
                star(c.add(0, 0.3, 0), w * 2.5, age, fade);
            }
            case Net.Fx.MARK -> {
                double r = f.p.b().x * Math.min(1, age / 12), spin = age * 0.08;
                Vec3 c = f.p.a().add(0, 0.12, 0);
                ring(c, X, Z, r, GLOW, 0.9);
                ring(c, X, Z, r * 0.6, TEAL, 0.9);
                for (int i = 0; i < 6; i++) {
                    double a = spin + i * Math.PI / 3, n = a + Math.PI * 2 / 3;
                    glowLine(c.add(Math.cos(a) * r, 0, Math.sin(a) * r),
                             c.add(Math.cos(n) * r, 0, Math.sin(n) * r), 0.04, 0.8);
                }
            }
            default -> {}
        }
    }

    private static void bow(Vec3 eye, Vec3 fwd, Vec3 right, Vec3 up, double pull) {
        Vec3 grip = eye.add(fwd.scale(1.3)).add(right.scale(0.4)).subtract(up.scale(0.25));
        Vec3 axis = up.scale(0.85).add(right.scale(0.55)).normalize();
        Vec3 prev = null, first = null;
        for (int i = -5; i <= 5; i++) {
            double t = i / 5.0;
            Vec3 point = grip.add(axis.scale(t * 0.75)).add(fwd.scale(0.2 - 0.4 * t * t));
            if (prev == null) first = point; else glowLine(prev, point, 0.022, 1);
            prev = point;
        }
        Vec3 nock = grip.subtract(fwd.scale(0.2 + 0.3 * pull)), tip = nock.add(fwd.scale(0.9));
        tube(first, nock, 0.008, TEAL, 0.9);
        tube(nock, prev, 0.008, TEAL, 0.9);
        glowLine(nock, tip, 0.015, 1);
        star(tip, 0.07 + 0.16 * pull, pull * 20, 1);
    }

    private static void beam(Minecraft mc, Entity e, Vec3 eye, Vec3 fwd, Vec3 right, Vec3 up, float age) {
        Vec3 start = eye.add(fwd.scale(1.1)).add(right.scale(0.25)).subtract(up.scale(0.35));
        if (age < 8) { star(start, 0.06 * age, age, 1); return; }
        Vec3 end = mc.level.clip(new ClipContext(eye, eye.add(fwd.scale(40)),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e)).getLocation();
        double pulse = 1 + 0.15 * Math.sin(age * 2.2), len = start.distanceTo(end);
        glowLine(start, end, 0.3 * pulse, 1);
        Vec3 dir = end.subtract(start).normalize();
        for (double d = (age * 1.5) % 5 + 1; d < len; d += 5) ring(start.add(dir.scale(d)), right, up, 0.85, TEAL, 0.7);
        star(start, 0.4, age, 1);
        star(end, 1.5 * pulse, -age, 1);
    }

    private static void debris(Fx f, float pt) {
        Vec3 c = new Vec3(f.p.a().x, f.p.b().y + 0.03, f.p.a().z);
        double radius = f.p.b().x, age = f.age + pt;
        int alpha = (int) (220 * Math.max(0, Math.min(1, (f.life - age) / 15)));
        Random rnd = new Random(Double.hashCode(c.x + c.z));
        for (int i = 0; i < 9; i++) {
            double a = i * Math.PI * 2 / 9 + rnd.nextDouble() * 0.4;
            Vec3 prev = c;
            for (int s = 1; s <= 4; s++) {
                double an = a + (rnd.nextDouble() - 0.5) * 0.5, d = radius * 1.3 * s / 4;
                Vec3 next = c.add(Math.cos(an) * d, 0, Math.sin(an) * d);
                Vec3 side = next.subtract(prev).cross(Y).normalize().scale(0.09 * (5 - s) / 4);
                quad(prev.add(side), next.add(side), next.subtract(side), prev.subtract(side), 0x080605, alpha);
                prev = next;
            }
        }
        double rise = Math.min(1, age / 4);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6 + rnd.nextDouble() * 0.3, s = 0.25 + rnd.nextDouble() * 0.25;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a)), side = new Vec3(-out.z, 0, out.x).scale(s);
            Vec3 in = c.add(out.scale(radius * 0.75)), far = in.add(out.scale(s * 1.4));
            Vec3 p0 = in.add(side), p1 = in.subtract(side);
            Vec3 p2 = far.subtract(side).add(0, s * 1.6 * rise, 0), p3 = far.add(side).add(0, s * 1.6 * rise, 0);
            quad(p0, p1, p2, p3, 0x6B625A, alpha);
            Vec3 b2 = far.subtract(side), b3 = far.add(side);
            quad(b3, b2, p2, p3, 0x3F3934, alpha);
            quad(p0, b3, p3, p0, 0x4E4741, alpha);
            quad(p1, b2, p2, p1, 0x4E4741, alpha);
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
        tube(a, b, r, WHITE, fade);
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
