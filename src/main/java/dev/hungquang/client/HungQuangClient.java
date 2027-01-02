package dev.hungquang.client;

import dev.hungquang.HungQuang;
import dev.hungquang.Net;
import java.util.Arrays;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.KeyBinding.Category;
import net.minecraft.client.util.InputUtil.Type;

public class HungQuangClient implements ClientModInitializer {
   public void onInitializeClient() {
      ClientPreAttackCallback.EVENT
         .register(
            (ClientPreAttackCallback)(client, player, clicks) -> {
               boolean kitsune = HungQuang.hasKitsune(player);
               boolean canSwing = kitsune
                  ? HungQuang.isBeast(player) || player.getMainHandStack().isEmpty()
                  : HungQuang.hasPower(player) && player.getMainHandStack().isEmpty();
               if (clicks > 0 && canSwing) {
                  ClientPlayNetworking.send(new Net.Swing());
               }

               return HungQuang.isBeast(player);
            }
         );
      SlashRenderer.init();
      LightVfxRenderer.init();
      LightHud.init();
      KitsuneVfxRenderer.init();
      KitsuneClient.init();
      Category category = Category.create(HungQuang.id("skills"));
      KeyBinding[] keys = new KeyBinding[]{
         KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hungquang.arrow", Type.KEYSYM, 90, category)),
         KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hungquang.beam", Type.KEYSYM, 88, category)),
         KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hungquang.combo", Type.KEYSYM, 67, category)),
         KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hungquang.ultimate", Type.KEYSYM, 86, category)),
         KeyBindingHelper.registerKeyBinding(new KeyBinding("key.hungquang.fly", Type.KEYSYM, 70, category))
      };
      boolean[] held = new boolean[keys.length];
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (mc.player == null) {
            Arrays.fill(held, false);
         } else {
            for (int i = 0; i < keys.length; i++) {
               boolean clicked = false;

               while (keys[i].wasPressed()) {
                  clicked = true;
               }

               boolean power = HungQuang.hasPower(mc.player) || HungQuang.hasKitsune(mc.player);
               boolean down = power && keys[i].isPressed();
               if (down != held[i]) {
                  held[i] = down;
                  ClientPlayNetworking.send(new Net.Skill(i, down));
               } else if (power && clicked && !down) {
                  ClientPlayNetworking.send(new Net.Skill(i, true));
                  ClientPlayNetworking.send(new Net.Skill(i, false));
               }
            }
         }
      });
   }
}
