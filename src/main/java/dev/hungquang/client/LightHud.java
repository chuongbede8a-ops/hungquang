package dev.hungquang.client;

import dev.hungquang.HungQuang;
import dev.hungquang.Net;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;

/** HUD hồi chiêu, chớp màn hình và rung camera. */
public final class LightHud {
    private static final String[] NAMES = {"[Z] Tiễn Bình Minh", "[X] Tia Rạng Đông",
        "[C] Liên Hoàn Không", "[V] Mưa Ánh Sáng"};
    private static final int[] COOLDOWN = new int[4];
    private static boolean flying;
    private static float flash, shake, offYaw, offPitch;
    private static int flashColor = 0xFFF3C4;

    public static void impact(float strength) { impact(strength, 0xFFF3C4); }

    public static void impact(float strength, int color) {
        float contribution = 0.75f * strength;
        if (contribution >= flash) flashColor = color;
        flash = Math.max(flash, contribution);
        shake = Math.max(shake, 2.5f * strength);
    }

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Net.Hud.TYPE, (p, ctx) -> {
            COOLDOWN[0] = p.z(); COOLDOWN[1] = p.x(); COOLDOWN[2] = p.c(); COOLDOWN[3] = p.v();
            flying = p.flying();
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null) { flash = shake = offYaw = offPitch = 0; return; }
            if (mc.isPaused()) return;
            for (int i = 0; i < 4; i++) if (COOLDOWN[i] > 0) COOLDOWN[i]--;
            flash = flash < 0.02f ? 0 : flash * 0.8f;
            shake = shake < 0.05f ? 0 : shake * 0.82f;
            // bỏ độ lệch của tick trước rồi mới lệch tiếp, để tâm ngắm không bị trôi
            float yaw = shake == 0 ? 0 : (mc.player.getRandom().nextFloat() - 0.5f) * shake;
            float pitch = shake == 0 ? 0 : (mc.player.getRandom().nextFloat() - 0.5f) * shake;
            mc.player.setYRot(mc.player.getYRot() - offYaw + yaw);
            mc.player.setXRot(mc.player.getXRot() - offPitch + pitch);
            offYaw = yaw; offPitch = pitch;
        });
        HudElementRegistry.addLast(HungQuang.id("hud"), (g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui) return;
            if (flash > 0) g.fill(0, 0, g.guiWidth(), g.guiHeight(), ((int) (flash * 255) << 24) | (flashColor & 0xFFFFFF));
            if (!HungQuang.hasPower(mc.player)) return;
            int x = g.guiWidth() - 140, y = g.guiHeight() - 70;
            g.fill(x - 6, y - 6, g.guiWidth() - 4, g.guiHeight() - 4, 0x88111111);
            for (int i = 0; i < 4; i++) {
                String text = NAMES[i] + (COOLDOWN[i] > 0 ? " " + (COOLDOWN[i] / 20 + 1) + "s" : "");
                g.drawString(mc.font, text, x, y + i * 12, COOLDOWN[i] > 0 ? 0xFF888888 : 0xFFFFD166);
            }
            g.drawString(mc.font, flying ? "[F] Bay: BẬT" : "[F] Bay: TẮT", x, y + 48,
                flying ? 0xFF80FFDB : 0xFFAAAAAA);
        });
    }
}
