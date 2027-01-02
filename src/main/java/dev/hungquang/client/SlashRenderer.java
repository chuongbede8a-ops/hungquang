package dev.hungquang.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hungquang.Net;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public final class SlashRenderer {
    private static final int LIFE = 7;
    private static final class Fx {
        final Net.Slash s; int age;
        Fx(Net.Slash s) { this.s = s; }
    }
    private static final List<Fx> ACTIVE = new ArrayList<>();

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Net.Slash.TYPE, (p, ctx) -> ACTIVE.add(new Fx(p)));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null) ACTIVE.clear();
            else if (!mc.isPaused()) ACTIVE.removeIf(f -> ++f.age > LIFE);
        });
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
            if (ACTIVE.isEmpty()) return;
            VertexConsumer vc = ctx.consumers().getBuffer(RenderTypes.lightning());
            PoseStack.Pose pose = ctx.matrices().last();
            Vec3 cam = ctx.worldState().cameraRenderState.pos;
            for (Fx f : ACTIVE) {
                float fade = 1f - (float) f.age / (LIFE + 1);
                boolean kitsune = f.s.step() >= 10;
                int glow = kitsune ? 0x00A6FF : 0xFFB800, core = kitsune ? 0xE0FFFF : 0xFFFFFF;
                draw(vc, pose, f.s, cam, Math.min(1f, (f.age + 1) / 3f), 1.9, glow, (int) (110 * fade));
                draw(vc, pose, f.s, cam, Math.min(1f, (f.age + 1) / 3f), 1.0, core, (int) (255 * fade));
            }
        });
    }

    private static void draw(VertexConsumer vc, PoseStack.Pose pose, Net.Slash s, Vec3 cam,
                             float reveal, double widen, int rgb, int alpha) {
        int step = s.step() % 10;
        Vec3 fwd = s.forward().normalize();
        Vec3 right = fwd.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = right.cross(fwd).normalize();
        Vec3 o = s.origin().subtract(cam);
        int n = 24;
        for (int i = 0; i < n; i++) {
            double u0 = (double) i / n * reveal, u1 = (double) (i + 1) / n * reveal;
            if (step == 2) {
                // thrust: two crossed blades along forward
                for (Vec3 side : new Vec3[]{right, up}) {
                    Vec3 a = o.add(fwd.scale(0.8 + 4.2 * u0)), b = o.add(fwd.scale(0.8 + 4.2 * u1));
                    double w0 = 0.22 * widen * envelope(u0), w1 = 0.22 * widen * envelope(u1);
                    quad(vc, pose, a.add(side.scale(w0)), b.add(side.scale(w1)),
                         b.subtract(side.scale(w1)), a.subtract(side.scale(w0)), rgb, alpha);
                }
                continue;
            }
            Vec3 d0 = direction(step, u0, fwd, right, up), d1 = direction(step, u1, fwd, right, up);
            double mid = 2.425, h0 = 0.675 * widen * envelope(u0), h1 = 0.675 * widen * envelope(u1);
            quad(vc, pose, o.add(d0.scale(mid - h0)), o.add(d0.scale(mid + h0)),
                 o.add(d1.scale(mid + h1)), o.add(d1.scale(mid - h1)), rgb, alpha);
        }
    }

    private static double envelope(double u) { return Math.pow(Math.max(0, Math.sin(u * Math.PI)), 0.75); }

    private static Vec3 direction(int step, double u, Vec3 fwd, Vec3 right, Vec3 up) {
        double from = step == 1 ? -80 : 80, to = step == 1 ? 80 : step == 3 ? -65 : -80;
        double a = Math.toRadians(from + (to - from) * u);
        return fwd.scale(Math.cos(a)).add((step == 3 ? up : right).scale(Math.sin(a)));
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                             int rgb, int alpha) {
        for (Vec3 v : new Vec3[]{a, b, c, d, d, c, b, a}) {
            vc.addVertex(pose, (float) v.x, (float) v.y, (float) v.z)
              .setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, alpha);
        }
    }
}
