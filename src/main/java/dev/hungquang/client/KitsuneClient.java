package dev.hungquang.client;

import dev.hungquang.HungQuang;
import dev.hungquang.KitsuneHudPacket;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;

public final class KitsuneClient {
   private static final String[] NAMES = {"[Z] Accursed Enchantment", "[X] Tails of Burning Agony",
      "[C] Fox Fire Disruption", "[V] Transformation", "[F] Wild Assault"};
   private static final int[] CD = new int[5];
   private static int held;

   public static void init() {
      ClientPlayNetworking.registerGlobalReceiver(KitsuneHudPacket.TYPE, (h, ctx) -> {
         CD[0] = h.z();
         CD[1] = h.x();
         CD[2] = h.c();
         CD[3] = h.v();
         CD[4] = h.f();
      });
      ClientTickEvents.END_CLIENT_TICK.register(mc -> {
         var p = mc.player;
         if (p == null) return;
         var o = mc.options;
         boolean holding = false;
         for (var key : o.allKeys) {
            String k = key.getId();
            if (k.startsWith("key.hungquang.") && !k.endsWith("ultimate") && key.isPressed()) holding = true;
         }
         held = holding && HungQuang.hasKitsune(p) ? Math.min(240, held + 1) : 0;
         // Chạy trên mặt nước khi biến hình (giữ Shift để lặn)
         if (HungQuang.isBeast(p) && p.isTouchingWater() && !p.isSneaking()) {
            Vec3d v = p.getVelocity();
            p.setVelocity(v.x, o.jumpKey.isPressed() ? 0.42 : 0.12, v.z);
            p.setOnGround(true);
         }
      });
      HudElementRegistry.addLast(HungQuang.id("kitsune_hud"), (g, delta) -> {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc.player == null || mc.options.hudHidden || !HungQuang.hasKitsune(mc.player)) return;
         int x = g.getScaledWindowWidth() - 166;
         int y = g.getScaledWindowHeight() - 88;
         g.fill(x - 6, y - 6, x + 162, y + 84, 0x88001830);
         for (int i = 0; i < 5; i++) {
            String text = NAMES[i] + (CD[i] > 0 ? " " + (CD[i] / 20 + 1) + "s" : "");
            g.drawTextWithShadow(mc.textRenderer, text, x, y + i * 12, CD[i] > 0 ? 0xFF888888 : 0xFFE0FFFF);
         }
         int tails = HungQuang.tails(mc.player);
         for (int i = 0; i < 3; i++) {
            int w = Math.max(0, Math.min(100, tails - i * 100)) / 2;
            g.fill(x + i * 54, y + 64, x + i * 54 + 50, y + 70, 0xFF102840);
            g.fill(x + i * 54, y + 64, x + i * 54 + w, y + 70, 0xFF00E5FF);
         }
         if (held > 0) g.fill(x, y + 75, x + held * 158 / 240, y + 78, 0xFFFFFFFF);
      });
   }
}
