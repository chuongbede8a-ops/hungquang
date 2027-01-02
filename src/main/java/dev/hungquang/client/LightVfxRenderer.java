package dev.hungquang.client;

import dev.hungquang.Net;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.AfterEntities;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.RaycastContext;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.world.RaycastContext.FluidHandling;
import net.minecraft.world.RaycastContext.ShapeType;
import net.minecraft.client.util.math.MatrixStack.Entry;

public final class LightVfxRenderer {
   private static final int WHITE = 16777215;
   private static final int GLOW = 16751164;
   private static final int TEAL = 3530944;
   private static final Vec3d X = new Vec3d(1.0, 0.0, 0.0);
   private static final Vec3d Y = new Vec3d(0.0, 1.0, 0.0);
   private static final Vec3d Z = new Vec3d(0.0, 0.0, 1.0);
   private static final List<LightVfxRenderer.Fx> ACTIVE = new ArrayList<>();
   private static VertexConsumer vc;
   private static Entry pose;
   private static Vec3d cam;

   public static void init() {
      ClientPlayNetworking.registerGlobalReceiver(Net.Fx.TYPE, (p, ctx) -> {
         KitsuneVfxRenderer.onFx(p);
         if (p.kind() == 0) {
            ACTIVE.removeIf(f -> f.p.entityId() == p.entityId() && (f.p.kind() == 1 || f.p.kind() == 2));
         } else if (p.kind() == 8) {
            ClientPlayerEntity player = ctx.client().player;
            if (player != null) {
               float near = (float)Math.max(0.0, 1.0 - player.getEntityPos().distanceTo(p.a()) / 48.0);
               LightHud.impact(near * (float)p.b().x);
            }
         } else {
            int life = switch (p.kind()) {
               case 1 -> 12000;
               case 2 -> 70;
               case 3 -> (int)Math.ceil(p.a().distanceTo(p.b()) / 5.0) + 2;
               case 4 -> 60;
               default -> 10;
               case 6 -> 14;
               case 7 -> 70;
            };
            ACTIVE.add(new LightVfxRenderer.Fx(p, life));
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (mc.world == null) {
            ACTIVE.clear();
         } else if (!mc.isPaused()) {
            ACTIVE.removeIf(f -> ++f.age > f.life);
         }
      });
      WorldRenderEvents.AFTER_ENTITIES.register((AfterEntities)ctx -> {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (!ACTIVE.isEmpty() && mc.world != null) {
            pose = ctx.matrices().peek();
            cam = ctx.worldState().cameraRenderState.pos;
            float pt = mc.getRenderTickCounter().getTickProgress(false);
            vc = ctx.consumers().getBuffer(RenderLayers.debugFilledBox());

            for (LightVfxRenderer.Fx f : ACTIVE) {
               if (f.p.kind() == 4 && f.p.b().z > 0.0) {
                  debris(f, pt);
               }
            }

            vc = ctx.consumers().getBuffer(RenderLayers.lightning());

            for (LightVfxRenderer.Fx fx : ACTIVE) {
               light(mc, fx, pt);
            }
         }
      });
   }

   private static void light(MinecraftClient mc, LightVfxRenderer.Fx f, float pt) {
      float age = f.age + pt;
      switch (f.p.kind()) {
         case 1:
         case 2:
            Entity e = mc.world.getEntityById(f.p.entityId());
            if (e == null) {
               return;
            }

            Vec3d eye = e.getCameraPosVec(pt);
            Vec3d fwd = e.getRotationVec(pt);
            Vec3d right = fwd.crossProduct(Y);
            right = right.lengthSquared() < 1.0E-4 ? X : right.normalize();
            Vec3d up = right.crossProduct(fwd).normalize();
            if (f.p.kind() == 1) {
               bow(eye, fwd, right, up, Math.min(1.0F, age / 28.0F));
            } else {
               beam(mc, e, eye, fwd, right, up, age);
            }
            break;
         case 3:
            Vec3d a = f.p.a();
            Vec3d path = f.p.b().subtract(a);
            Vec3d dir = path.normalize();
            double gone = Math.min(path.length(), (double)(age * 5.0F));
            Vec3d head = a.add(dir.multiply(gone));
            if (age < f.life - 1) {
               glowLine(head.subtract(dir.multiply(Math.min(5.0, gone))), head, 0.09, 1.0);
               star(head, 0.5, age, 1.0);
            }

            if (age < 6.0F) {
               Vec3d side = dir.crossProduct(Y).lengthSquared() < 1.0E-4 ? X : dir.crossProduct(Y).normalize();
               ring(a, side, side.crossProduct(dir), 0.3 + age * 0.3, 3530944, 1.0F - age / 6.0F);
            }
            break;
         case 4: {
            if (age >= 18.0F) {
               return;
            }

            double t = age / 18.0F;
            double r = f.p.b().x * (1.0 - Math.pow(1.0 - t, 3.0));
            double fade = 1.0 - t;
            Vec3d c = f.p.a();

            for (int m = 0; m < 8; m++) {
               double ax = m * Math.PI / 4.0;
               Vec3d side = new Vec3d(Math.cos(ax), 0.0, Math.sin(ax));

               for (int i = 0; i < 6; i++) {
                  double q = i * Math.PI / 12.0;
                  double n = (i + 1) * Math.PI / 12.0;
                  glowLine(
                     c.add(side.multiply(r * Math.cos(q))).add(0.0, r * Math.sin(q), 0.0),
                     c.add(side.multiply(r * Math.cos(n))).add(0.0, r * Math.sin(n), 0.0),
                     0.06,
                     fade
                  );
               }
            }

            for (int i = 0; i < 11; i++) {
               double h = 0.1 + i % 5 * 0.18;
               double ax = i * 2.39996;
               double wx = Math.sqrt(1.0 - h * h);
               Vec3d d = new Vec3d(Math.cos(ax) * wx, h, Math.sin(ax) * wx);
               glowLine(c.add(d.multiply(r * 0.3)), c.add(d.multiply(r * 1.8)), 0.08 * fade, fade);
            }

            ring(c, X, Z, r * 1.4, 3530944, fade);
            star(c, r * 0.6, age, fade);
            break;
         }
         case 5: {
            double fade = 1.0F - age / (f.life + 1);

            for (int i = 0; i < 7; i++) {
               double ax = i * 2.39996;
               double lean = i == 0 ? 0.0 : 1.6;
               Vec3d tip = f.p.a().add(Math.cos(ax) * lean, 6 + i * 5 % 4, Math.sin(ax) * lean);
               glowLine(f.p.a(), tip, 0.12 * fade, fade);
            }
            break;
         }
         case 6: {
            double fade = Math.max(0.0F, 1.0F - age / (f.life + 1));
            double w = f.p.b().x;
            Vec3d c = f.p.a();
            glowLine(c, c.add(0.0, 40.0, 0.0), w * (0.4 + 0.6 * fade), fade);
            ring(c.add(0.0, 0.1, 0.0), X, Z, w * 2.0 + age * 0.25, 3530944, fade);
            star(c.add(0.0, 0.3, 0.0), w * 2.5, age, fade);
            break;
         }
         case 7: {
            double r = f.p.b().x * Math.min(1.0F, age / 12.0F);
            double spin = age * 0.08;
            Vec3d c = f.p.a().add(0.0, 0.12, 0.0);
            ring(c, X, Z, r, 16751164, 0.9);
            ring(c, X, Z, r * 0.6, 3530944, 0.9);

            for (int i = 0; i < 6; i++) {
               double ax = spin + i * Math.PI / 3.0;
               double n = ax + (Math.PI * 2.0 / 3.0);
               glowLine(c.add(Math.cos(ax) * r, 0.0, Math.sin(ax) * r), c.add(Math.cos(n) * r, 0.0, Math.sin(n) * r), 0.04, 0.8);
            }
         }
      }
   }

   private static void bow(Vec3d eye, Vec3d fwd, Vec3d right, Vec3d up, double pull) {
      Vec3d grip = eye.add(fwd.multiply(1.3)).add(right.multiply(0.4)).subtract(up.multiply(0.25));
      Vec3d axis = up.multiply(0.85).add(right.multiply(0.55)).normalize();
      Vec3d prev = null;
      Vec3d first = null;

      for (int i = -5; i <= 5; i++) {
         double t = i / 5.0;
         Vec3d point = grip.add(axis.multiply(t * 0.75)).add(fwd.multiply(0.2 - 0.4 * t * t));
         if (prev == null) {
            first = point;
         } else {
            glowLine(prev, point, 0.022, 1.0);
         }

         prev = point;
      }

      Vec3d nock = grip.subtract(fwd.multiply(0.2 + 0.3 * pull));
      Vec3d tip = nock.add(fwd.multiply(0.9));
      tube(first, nock, 0.008, 3530944, 0.9);
      tube(nock, prev, 0.008, 3530944, 0.9);
      glowLine(nock, tip, 0.015, 1.0);
      star(tip, 0.07 + 0.16 * pull, pull * 20.0, 1.0);
   }

   private static void beam(MinecraftClient mc, Entity e, Vec3d eye, Vec3d fwd, Vec3d right, Vec3d up, float age) {
      Vec3d start = eye.add(fwd.multiply(1.1)).add(right.multiply(0.25)).subtract(up.multiply(0.35));
      if (age < 8.0F) {
         star(start, 0.06 * age, age, 1.0);
      } else {
         Vec3d end = mc.world
            .raycast(new RaycastContext(eye, eye.add(fwd.multiply(40.0)), ShapeType.COLLIDER, FluidHandling.NONE, e))
            .getPos();
         double pulse = 1.0 + 0.15 * Math.sin(age * 2.2);
         double len = start.distanceTo(end);
         glowLine(start, end, 0.3 * pulse, 1.0);
         Vec3d dir = end.subtract(start).normalize();

         for (double d = age * 1.5 % 5.0 + 1.0; d < len; d += 5.0) {
            ring(start.add(dir.multiply(d)), right, up, 0.85, 3530944, 0.7);
         }

         star(start, 0.4, age, 1.0);
         star(end, 1.5 * pulse, -age, 1.0);
      }
   }

   private static void debris(LightVfxRenderer.Fx f, float pt) {
      Vec3d c = new Vec3d(f.p.a().x, f.p.b().y + 0.03, f.p.a().z);
      double radius = f.p.b().x;
      double age = f.age + pt;
      int alpha = (int)(220.0 * Math.max(0.0, Math.min(1.0, (f.life - age) / 15.0)));
      Random rnd = new Random(Double.hashCode(c.x + c.z));

      for (int i = 0; i < 9; i++) {
         double a = i * Math.PI * 2.0 / 9.0 + rnd.nextDouble() * 0.4;
         Vec3d prev = c;

         for (int s = 1; s <= 4; s++) {
            double an = a + (rnd.nextDouble() - 0.5) * 0.5;
            double d = radius * 1.3 * s / 4.0;
            Vec3d next = c.add(Math.cos(an) * d, 0.0, Math.sin(an) * d);
            Vec3d side = next.subtract(prev).crossProduct(Y).normalize().multiply(0.09 * (5 - s) / 4.0);
            quad(prev.add(side), next.add(side), next.subtract(side), prev.subtract(side), 525829, alpha);
            prev = next;
         }
      }

      double rise = Math.min(1.0, age / 4.0);

      for (int i = 0; i < 12; i++) {
         double a = i * Math.PI / 6.0 + rnd.nextDouble() * 0.3;
         double s = 0.25 + rnd.nextDouble() * 0.25;
         Vec3d out = new Vec3d(Math.cos(a), 0.0, Math.sin(a));
         Vec3d side = new Vec3d(-out.z, 0.0, out.x).multiply(s);
         Vec3d in = c.add(out.multiply(radius * 0.75));
         Vec3d far = in.add(out.multiply(s * 1.4));
         Vec3d p0 = in.add(side);
         Vec3d p1 = in.subtract(side);
         Vec3d p2 = far.subtract(side).add(0.0, s * 1.6 * rise, 0.0);
         Vec3d p3 = far.add(side).add(0.0, s * 1.6 * rise, 0.0);
         quad(p0, p1, p2, p3, 7037530, alpha);
         Vec3d b2 = far.subtract(side);
         Vec3d b3 = far.add(side);
         quad(b3, b2, p2, p3, 4143412, alpha);
         quad(p0, b3, p3, p0, 5130049, alpha);
         quad(p1, b2, p2, p1, 5130049, alpha);
      }
   }

   private static void star(Vec3d c, double size, double spin, double fade) {
      double a = spin * 0.25;
      Vec3d u = new Vec3d(Math.cos(a), 0.0, Math.sin(a));
      Vec3d w = new Vec3d(-u.z, 0.0, u.x);

      for (Vec3d d : new Vec3d[]{u, w, Y, u.add(Y).normalize(), w.subtract(Y).normalize()}) {
         glowLine(c.subtract(d.multiply(size)), c.add(d.multiply(size)), size * 0.06, fade);
      }
   }

   private static void ring(Vec3d c, Vec3d u, Vec3d w, double r, int color, double fade) {
      Vec3d prev = c.add(u.multiply(r));

      for (int i = 1; i <= 20; i++) {
         double a = i * Math.PI / 10.0;
         Vec3d next = c.add(u.multiply(r * Math.cos(a))).add(w.multiply(r * Math.sin(a)));
         tube(prev, next, 0.04, color, 0.8 * fade);
         prev = next;
      }
   }

   private static void glowLine(Vec3d a, Vec3d b, double r, double fade) {
      tube(a, b, r * 2.1, 16751164, 0.4 * fade);
      tube(a, b, r, 16777215, fade);
   }

   private static void tube(Vec3d a, Vec3d b, double r, int color, double alpha) {
      Vec3d dir = b.subtract(a);
      if (!(dir.lengthSquared() < 1.0E-6)) {
         dir = dir.normalize();
         Vec3d s = (Math.abs(dir.y) > 0.99 ? X : dir.crossProduct(Y)).normalize();
         Vec3d t = dir.crossProduct(s);
         int al = (int)(255.0 * Math.max(0.0, Math.min(1.0, alpha)));
         Vec3d prev = s.multiply(r);

         for (int i = 1; i <= 6; i++) {
            double an = i * Math.PI / 3.0;
            Vec3d next = s.multiply(r * Math.cos(an)).add(t.multiply(r * Math.sin(an)));
            quad(a.add(prev), a.add(next), b.add(next), b.add(prev), color, al);
            prev = next;
         }
      }
   }

   private static void quad(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int rgb, int alpha) {
      for (Vec3d v : new Vec3d[]{a, b, c, d, d, c, b, a}) {
         vc.vertex(pose, (float)(v.x - cam.x), (float)(v.y - cam.y), (float)(v.z - cam.z))
            .color(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, alpha);
      }
   }

   private static final class Fx {
      final Net.Fx p;
      final int life;
      int age;

      Fx(Net.Fx p, int life) {
         this.p = p;
         this.life = life;
      }
   }
}
