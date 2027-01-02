package dev.hungquang.client;

import dev.hungquang.HungQuang;
import dev.hungquang.Net;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.AfterEntities;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack.Entry;

public final class KitsuneVfxRenderer {
   private static final int ICE = 14745599;
   private static final int GLOW = 50175;
   private static final Vec3d X = new Vec3d(1.0, 0.0, 0.0);
   private static final Vec3d Y = new Vec3d(0.0, 1.0, 0.0);
   private static final Vec3d Z = new Vec3d(0.0, 0.0, 1.0);
   private static final List<KitsuneVfxRenderer.Fx> ACTIVE = new ArrayList<>();
   private static VertexConsumer vc;
   private static Entry pose;
   private static Vec3d cam;

   public static void onFx(Net.Fx p) {
      if (p.kind() == 0) {
         ACTIVE.removeIf(f -> f.p.entityId() == p.entityId() && (f.p.kind() == 9 || f.p.kind() == 11));
      } else {
         int life = switch (p.kind()) {
            case 9, 11 -> 12000;
            case 10 -> (int)Math.ceil(p.a().distanceTo(p.b()) / 6.0) + 2;
            case 12 -> (int)Math.ceil(p.a().distanceTo(p.b()) / 4.0) + 2;
            case 13 -> 16;
            case 14 -> 44;
            case 20 -> 10;
            case 21 -> 36;
            case 22 -> 14;
            case 23 -> (int)p.b().y;
            default -> -1;
         };
         if (life >= 0) {
            if (p.kind() == 14 && p.b().y > 0.0) {
               float near = 1.0F;
               MinecraftClient mc = MinecraftClient.getInstance();
               if (mc.player != null) {
                  near = (float)Math.max(0.0, 1.0 - mc.player.getEntityPos().distanceTo(p.a()) / 40.0);
               }

               LightHud.impact(near * 1.3F, 12189695);
            }

            ACTIVE.add(new KitsuneVfxRenderer.Fx(p, life));
         }
      }
   }

   public static void init() {
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (mc.world == null) {
            ACTIVE.clear();
         } else if (!mc.isPaused()) {
            ACTIVE.removeIf(f -> ++f.age > f.life);
         }
      });
      WorldRenderEvents.AFTER_ENTITIES.register((AfterEntities)ctx -> {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc.world != null) {
            pose = ctx.matrices().peek();
            cam = ctx.worldState().cameraRenderState.pos;
            float pt = mc.getRenderTickCounter().getTickProgress(false);
            vc = ctx.consumers().getBuffer(RenderLayers.debugFilledBox());

            for (var pl : mc.world.getPlayers()) {
               if (pl == mc.player && mc.options.getPerspective().isFirstPerson()) continue;
               if (HungQuang.isBeast(pl)) fox(pl, pt);
               else if (HungQuang.hasKitsune(pl) && HungQuang.tails(pl) >= 200) tails(pl, pt, HungQuang.tails(pl) / 100, 1.0);
            }

            for (KitsuneVfxRenderer.Fx f : ACTIVE) {
               if (f.p.kind() == 14 || f.p.kind() == 21) {
                  slabs(f, pt);
               }
               if (f.p.kind() == 14) {
                  groundFire(f, pt);
               }
            }

            vc = ctx.consumers().getBuffer(RenderLayers.lightning());

            for (KitsuneVfxRenderer.Fx fx : ACTIVE) {
               light(mc, fx, pt);
            }
         }
      });
   }

   private static void light(MinecraftClient mc, KitsuneVfxRenderer.Fx f, float pt) {
      float age = f.age + pt;
      switch (f.p.kind()) {
         case 20:
            glowLine(f.p.a(), f.p.b(), 0.25 * (1.0 - age / (f.life + 1.0)), 1.0);
            break;
         case 21: {
            double fade = Math.max(0.0, 1.0 - age / f.life);
            Vec3d base = f.p.a();
            glowLine(base, base.add(0.0, 7.0, 0.0), 0.7 * fade, fade);
            ring(base, X, Z, 5.0 * (1.0 - fade), 50175, fade);
            for (int i = 0; i < 9; i++) {
               double an = i * Math.PI * 2.0 / 9.0 + age * 0.08;
               Vec3d out = new Vec3d(Math.cos(an), 0.0, Math.sin(an));
               glowLine(base.add(out), base.add(out.multiply(3.5)).add(0.0, 4.0, 0.0), 0.22 * fade, fade);
            }
            break;
         }
         case 22:
            ring(f.p.a().add(0.0, 1.0, 0.0), X, Z, age * 0.35, 14745599, 1.0 - age / (f.life + 1.0));
            orb(f.p.a().add(0.0, 1.0, 0.0), 1.2, age);
            break;
         case 23: {
            double fade = Math.min(1.0, (f.life - age) / 20.0);
            Random rnd = new Random(Double.hashCode(f.p.a().x * 31 + f.p.a().z));
            for (int i = 0; i < 12; i++) {
               double an = rnd.nextDouble() * Math.PI * 2.0;
               double d = Math.sqrt(rnd.nextDouble()) * f.p.b().x;
               Vec3d at = f.p.a().add(Math.cos(an) * d, 0.03, Math.sin(an) * d);
               double h = 0.3 + 0.25 * Math.abs(Math.sin(age * 0.35 + i));
               glowLine(at, at.add(0.0, h, 0.0), 0.07, Math.max(0.0, fade));
            }
            break;
         }
         case 9:
         case 11:
            Entity e = mc.world.getEntityById(f.p.entityId());
            if (e == null) {
               return;
            }

            Vec3d eye = e.getCameraPosVec(pt);
            Vec3d fwd = e.getRotationVec(pt);
            Vec3d right = fwd.crossProduct(Y);
            right = right.lengthSquared() < 1.0E-4 ? X : right.normalize();
            Vec3d up = right.crossProduct(fwd).normalize();
            double grow = Math.min(1.0F, age / 28.0F);
            Vec3d at = eye.add(fwd.multiply(1.0)).subtract(up.multiply(0.2));
            if (f.p.kind() == 9) {
               runes(at, right, up, age, grow);
            } else {
               orb(at, 0.12 + 0.34 * grow, age);
            }
            break;
         case 10:
         case 12:
            boolean big = f.p.kind() == 12;
            Vec3d a = f.p.a();
            Vec3d path = f.p.b().subtract(a);
            Vec3d dir = path.normalize();
            double speed = big ? 4.0 : 6.0;
            double gone = Math.min(path.length(), age * speed);
            Vec3d head = a.add(dir.multiply(gone));
            if (age < f.life - 1) {
               glowLine(head.subtract(dir.multiply(Math.min(big ? 2.2 : 4.0, gone))), head, big ? 0.22 : 0.09, 1.0);
               orb(head, big ? 0.3 : 0.18, age);
            }
            break;
         case 13:
            if (age >= f.life) {
               return;
            }

            double t = age / f.life;
            double r = f.p.b().x * (1.0 - Math.pow(1.0 - t, 3.0));
            double fade = 1.0 - t;
            Vec3d c = f.p.a();
            ring(c, X, Z, r, 50175, fade);
            ring(c, X, Z, r * 0.5, 14745599, fade);

            for (int i = 0; i < 6; i++) {
               double ax = i * Math.PI / 3.0 + age * 0.3;
               glowLine(c, c.add(Math.cos(ax) * r * 1.3, 0.3, Math.sin(ax) * r * 1.3), 0.06 * fade, fade);
            }

            star(c, r * 0.6, age, fade);
            break;
         case 14:
            if (age >= 18.0F) {
               return;
            }

            double t = age / 18.0F;
            double r = f.p.b().x * (1.0 - Math.pow(1.0 - t, 3.0));
            double fade = 1.0 - t;
            Vec3d c = f.p.a();

            for (int m = 0; m < 9; m++) {
               double ax = m * Math.PI * 2.0 / 9.0;
               Vec3d side = new Vec3d(Math.cos(ax), 0.0, Math.sin(ax));

               for (int i = 0; i < 6; i++) {
                  double q = i * Math.PI / 12.0;
                  double n = (i + 1) * Math.PI / 12.0;
                  glowLine(
                     c.add(side.multiply(r * Math.cos(q))).add(0.0, r * Math.sin(q), 0.0),
                     c.add(side.multiply(r * Math.cos(n))).add(0.0, r * Math.sin(n), 0.0),
                     0.07,
                     fade
                  );
               }
            }

            ring(c, X, Z, r * 1.5, 50175, fade);
            star(c, r * 0.7, age, fade);
      }
   }

   /** Đá giả bật lên quanh hố, không đụng block thật. */
   private static void slabs(Fx f, float pt) {
      double age = f.age + pt;
      double rise = Math.min(1.0, age / 4.0) * Math.max(0.0, Math.min(1.0, (f.life - age) / 10.0));
      Vec3d c = f.p.a();
      for (int i = 0; i < 10; i++) {
         double an = i * Math.PI / 5.0;
         Vec3d out = new Vec3d(Math.cos(an), 0.0, Math.sin(an));
         Vec3d side = new Vec3d(-out.z, 0.0, out.x).multiply(0.5);
         Vec3d in = c.add(out.multiply(2.0)).add(0.0, 0.03, 0.0);
         Vec3d top = c.add(out.multiply(3.0)).add(0.0, 0.03 + 0.9 * rise, 0.0);
         quad(in.add(side), in.subtract(side), top.subtract(side), top.add(side), i % 2 == 0 ? 0x5A5048 : 0x453D38, 255);
      }
   }

   private static void tails(Entity e, float pt, int count, double scale) {
      Vec3d look = e.getRotationVec(pt);
      Vec3d fwd = new Vec3d(look.x, 0.0, look.z).normalize();
      Vec3d right = new Vec3d(-fwd.z, 0.0, fwd.x);
      Vec3d root = e.getLerpedPos(pt).add(0.0, 0.8 * scale, 0.0).subtract(fwd.multiply(0.3 * scale));
      double time = e.age + pt;
      for (int i = 0; i < count; i++) {
         double spread = count == 1 ? 0.0 : (i / (count - 1.0) - 0.5) * 2.0;
         Vec3d prev = root;
         for (int s = 1; s <= 6; s++) {
            double t = s / 6.0;
            double wave = Math.sin(time * 0.25 + s * 0.7 + i) * 0.15 * t;
            Vec3d next = root.add(fwd.multiply(-1.6 * t * scale))
               .add(right.multiply((spread * 1.3 * t + wave) * scale))
               .add(0.0, (1.3 * t * t - spread * spread * 0.5 * t) * scale, 0.0);
            glowLine(prev, next, 0.13 * scale * Math.sin(Math.PI * (0.15 + 0.75 * t)), 1.0);
            prev = next;
         }
      }
   }

   private static void fox(Entity e, float pt) {
      Vec3d look = e.getRotationVec(pt);
      Vec3d f = new Vec3d(look.x, 0.0, look.z).normalize();
      Vec3d r = new Vec3d(-f.z, 0.0, f.x);
      Vec3d o = e.getLerpedPos(pt);
      Vec3d hip = o.add(0.0, 0.9, 0.0).subtract(f.multiply(0.6));
      Vec3d chest = o.add(0.0, 1.05, 0.0).add(f.multiply(0.6));
      Vec3d head = o.add(0.0, 1.55, 0.0).add(f.multiply(1.1));
      glowLine(hip, chest, 0.32, 0.9);
      glowLine(chest, head, 0.22, 1.0);
      glowLine(head, head.add(f.multiply(0.55)).add(0.0, -0.12, 0.0), 0.12, 1.0);
      double swing = Math.sin((e.age + pt) * 0.5) * Math.min(0.5, e.getVelocity().horizontalLength() * 2.0);
      for (int side = -1; side <= 1; side += 2) {
         Vec3d s = r.multiply(0.25 * side);
         glowLine(head.add(s), head.add(s.multiply(1.6)).add(0.0, 0.5, 0.0), 0.08, 1.0);
         glowLine(chest.add(s), o.add(s).add(f.multiply(0.6 + swing * side)), 0.1, 1.0);
         glowLine(hip.add(s), o.add(s).add(f.multiply(-0.6 - swing * side)), 0.1, 1.0);
      }
      tails(e, pt, 9, 1.35);
   }

   private static void runes(Vec3d c, Vec3d right, Vec3d up, double age, double grow) {
      double spin = age * 0.12;
      double r = 0.22 * grow;
      Vec3d prev = c.add(right.multiply(r));

      for (int i = 1; i <= 16; i++) {
         double a = spin + i * Math.PI / 8.0;
         Vec3d next = c.add(right.multiply(r * Math.cos(a))).add(up.multiply(r * Math.sin(a)));
         tube(prev, next, 0.012, 14745599, 0.9 * grow);
         prev = next;
      }

      for (int i = 0; i < 3; i++) {
         double a = spin * 1.6 + i * Math.PI * 2.0 / 3.0;
         Vec3d p = c.add(right.multiply(r * 1.4 * Math.cos(a))).add(up.multiply(r * 1.4 * Math.sin(a)));
         star(p, 0.04 + 0.03 * grow, age + i * 7, grow);
      }
   }

   private static void orb(Vec3d c, double r, double spin) {
      ring(c, X, Z, r, 50175, 1.0);
      ring(c, Y, Z, r * 0.9, 14745599, 1.0);
      star(c, r * 0.8, spin, 1.0);
   }

   private static void groundFire(KitsuneVfxRenderer.Fx f, float pt) {
      Vec3d c = new Vec3d(f.p.a().x, f.p.a().y + 0.03, f.p.a().z);
      double radius = f.p.b().x;
      double age = f.age + pt;
      int alpha = (int)(170.0 * Math.max(0.0, Math.min(1.0, (f.life - age) / 20.0)));
      Random rnd = new Random(Double.hashCode(c.x + c.z));

      for (int i = 0; i < 7; i++) {
         double a = i * Math.PI * 2.0 / 7.0 + rnd.nextDouble() * 0.4;
         Vec3d prev = c;

         for (int s = 1; s <= 3; s++) {
            double an = a + (rnd.nextDouble() - 0.5) * 0.5;
            double d = radius * 1.2 * s / 3.0;
            Vec3d next = c.add(Math.cos(an) * d, 0.0, Math.sin(an) * d);
            Vec3d side = next.subtract(prev).crossProduct(Y).normalize().multiply(0.08 * (4 - s) / 3.0);
            quad(prev.add(side), next.add(side), next.subtract(side), prev.subtract(side), 662298, alpha);
            prev = next;
         }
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
      tube(a, b, r * 2.1, 50175, 0.4 * fade);
      tube(a, b, r, 14745599, fade);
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
