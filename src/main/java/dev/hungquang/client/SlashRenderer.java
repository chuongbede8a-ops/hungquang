package dev.hungquang.client;

import dev.hungquang.Net;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.AfterEntities;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack.Entry;

public final class SlashRenderer {
   private static final int LIFE = 7;
   private static final List<SlashRenderer.Fx> ACTIVE = new ArrayList<>();

   public static void init() {
      ClientPlayNetworking.registerGlobalReceiver(Net.Slash.TYPE, (p, ctx) -> ACTIVE.add(new SlashRenderer.Fx(p)));
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (mc.world == null) {
            ACTIVE.clear();
         } else if (!mc.isPaused()) {
            ACTIVE.removeIf(f -> ++f.age > 7);
         }
      });
      WorldRenderEvents.AFTER_ENTITIES.register((AfterEntities)ctx -> {
         if (!ACTIVE.isEmpty()) {
            VertexConsumer vc = ctx.consumers().getBuffer(RenderLayers.lightning());
            Entry pose = ctx.matrices().peek();
            Vec3d cam = ctx.worldState().cameraRenderState.pos;

            for (SlashRenderer.Fx f : ACTIVE) {
               float fade = 1.0F - f.age / 8.0F;
               boolean kitsune = f.s.step() >= 10;
               int glow = kitsune ? '\ua6ff' : 16758784;
               int core = kitsune ? 14745599 : 16777215;
               draw(vc, pose, f.s, cam, Math.min(1.0F, (f.age + 1) / 3.0F), 1.9, glow, (int)(110.0F * fade));
               draw(vc, pose, f.s, cam, Math.min(1.0F, (f.age + 1) / 3.0F), 1.0, core, (int)(255.0F * fade));
            }
         }
      });
   }

   private static void draw(VertexConsumer vc, Entry pose, Net.Slash s, Vec3d cam, float reveal, double widen, int rgb, int alpha) {
      int step = s.step() % 10;
      Vec3d fwd = s.forward().normalize();
      Vec3d right = fwd.crossProduct(new Vec3d(0.0, 1.0, 0.0));
      right = right.lengthSquared() < 1.0E-4 ? new Vec3d(1.0, 0.0, 0.0) : right.normalize();
      Vec3d up = right.crossProduct(fwd).normalize();
      Vec3d o = s.origin().subtract(cam);
      int n = 24;

      for (int i = 0; i < n; i++) {
         double u0 = (double)i / n * reveal;
         double u1 = (double)(i + 1) / n * reveal;
         if (step == 2) {
            for (Vec3d side : new Vec3d[]{right, up}) {
               Vec3d a = o.add(fwd.multiply(0.8 + 4.2 * u0));
               Vec3d b = o.add(fwd.multiply(0.8 + 4.2 * u1));
               double w0 = 0.22 * widen * envelope(u0);
               double w1 = 0.22 * widen * envelope(u1);
               quad(
                  vc,
                  pose,
                  a.add(side.multiply(w0)),
                  b.add(side.multiply(w1)),
                  b.subtract(side.multiply(w1)),
                  a.subtract(side.multiply(w0)),
                  rgb,
                  alpha
               );
            }
         } else {
            Vec3d d0 = direction(step, u0, fwd, right, up);
            Vec3d d1 = direction(step, u1, fwd, right, up);
            double mid = 2.425;
            double h0 = 0.675 * widen * envelope(u0);
            double h1 = 0.675 * widen * envelope(u1);
            quad(
               vc,
               pose,
               o.add(d0.multiply(mid - h0)),
               o.add(d0.multiply(mid + h0)),
               o.add(d1.multiply(mid + h1)),
               o.add(d1.multiply(mid - h1)),
               rgb,
               alpha
            );
         }
      }
   }

   private static double envelope(double u) {
      return Math.pow(Math.max(0.0, Math.sin(u * Math.PI)), 0.75);
   }

   private static Vec3d direction(int step, double u, Vec3d fwd, Vec3d right, Vec3d up) {
      double from = step == 1 ? -80.0 : 80.0;
      double to = step == 1 ? 80.0 : (step == 3 ? -65.0 : -80.0);
      double a = Math.toRadians(from + (to - from) * u);
      return fwd.multiply(Math.cos(a)).add((step == 3 ? up : right).multiply(Math.sin(a)));
   }

   private static void quad(VertexConsumer vc, Entry pose, Vec3d a, Vec3d b, Vec3d c, Vec3d d, int rgb, int alpha) {
      for (Vec3d v : new Vec3d[]{a, b, c, d, d, c, b, a}) {
         vc.vertex(pose, (float)v.x, (float)v.y, (float)v.z).color(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, alpha);
      }
   }

   private static final class Fx {
      final Net.Slash s;
      int age;

      Fx(Net.Slash s) {
         this.s = s;
      }
   }
}
