package dev.hungquang.client;

import dev.hungquang.HungQuang;
import dev.hungquang.Net;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;

public final class LightHud {
   private static final String[] NAMES = new String[]{"[Z] Tiễn Bình Minh", "[X] Tia Rạng Đông", "[C] Liên Hoàn Không", "[V] Mưa Ánh Sáng"};
   private static final int[] COOLDOWN = new int[4];
   private static boolean flying;
   private static float flash;
   private static float shake;
   private static float offYaw;
   private static float offPitch;
   private static int flashColor = 16774084;

   public static void impact(float strength) {
      impact(strength, 16774084);
   }

   public static void impact(float strength, int color) {
      float contribution = 0.75F * strength;
      if (contribution >= flash) {
         flashColor = color;
      }

      flash = Math.max(flash, contribution);
      shake = Math.max(shake, 2.5F * strength);
   }

   public static void init() {
      ClientPlayNetworking.registerGlobalReceiver(Net.Hud.TYPE, (p, ctx) -> {
         COOLDOWN[0] = p.z();
         COOLDOWN[1] = p.x();
         COOLDOWN[2] = p.c();
         COOLDOWN[3] = p.v();
         flying = p.flying();
      });
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (mc.player == null) {
            offPitch = 0.0F;
            offYaw = 0.0F;
            shake = 0.0F;
            flash = 0.0F;
         } else if (!mc.isPaused()) {
            for (int i = 0; i < 4; i++) {
               if (COOLDOWN[i] > 0) {
                  COOLDOWN[i]--;
               }
            }

            flash = flash < 0.02F ? 0.0F : flash * 0.8F;
            shake = shake < 0.05F ? 0.0F : shake * 0.82F;
            float yaw = shake == 0.0F ? 0.0F : (mc.player.getRandom().nextFloat() - 0.5F) * shake;
            float pitch = shake == 0.0F ? 0.0F : (mc.player.getRandom().nextFloat() - 0.5F) * shake;
            mc.player.setYaw(mc.player.getYaw() - offYaw + yaw);
            mc.player.setPitch(mc.player.getPitch() - offPitch + pitch);
            offYaw = yaw;
            offPitch = pitch;
         }
      });
      HudElementRegistry.addLast(HungQuang.id("hud"), (g, delta) -> {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc.player != null && !mc.options.hudHidden) {
            if (flash > 0.0F) {
               g.fill(0, 0, g.getScaledWindowWidth(), g.getScaledWindowHeight(), (int)(flash * 255.0F) << 24 | flashColor & 16777215);
            }

            if (HungQuang.hasPower(mc.player)) {
               int x = g.getScaledWindowWidth() - 140;
               int y = g.getScaledWindowHeight() - 70;
               g.fill(x - 6, y - 6, g.getScaledWindowWidth() - 4, g.getScaledWindowHeight() - 4, -2012147439);

               for (int i = 0; i < 4; i++) {
                  String text = NAMES[i] + (COOLDOWN[i] > 0 ? " " + (COOLDOWN[i] / 20 + 1) + "s" : "");
                  g.drawTextWithShadow(mc.textRenderer, text, x, y + i * 12, COOLDOWN[i] > 0 ? -7829368 : -11930);
               }

               g.drawTextWithShadow(mc.textRenderer, flying ? "[F] Bay: BẬT" : "[F] Bay: TẮT", x, y + 48, flying ? -8323109 : -5592406);
            }
         }
      });
   }
}
