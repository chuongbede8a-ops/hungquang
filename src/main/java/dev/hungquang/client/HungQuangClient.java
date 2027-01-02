package dev.hungquang.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;
import java.util.Arrays;
import dev.hungquang.HungQuang;
import dev.hungquang.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;

public class HungQuangClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPreAttackCallback.EVENT.register((client, player, clicks) -> {
            boolean kitsune = HungQuang.hasKitsune(player);
            boolean canSwing = kitsune ? (HungQuang.isBeast(player) || player.getMainHandItem().isEmpty())
                                        : (HungQuang.hasPower(player) && player.getMainHandItem().isEmpty());
            if (clicks > 0 && canSwing) {
                ClientPlayNetworking.send(new Net.Swing());
            }
            return false;
        });
        SlashRenderer.init();
        LightVfxRenderer.init();
        LightHud.init();
        KitsuneVfxRenderer.init();

        KeyMapping.Category category = KeyMapping.Category.register(HungQuang.id("skills"));
        KeyMapping[] keys = {
            KeyBindingHelper.registerKeyBinding(new KeyMapping("key.hungquang.arrow",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, category)),
            KeyBindingHelper.registerKeyBinding(new KeyMapping("key.hungquang.beam",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, category)),
            KeyBindingHelper.registerKeyBinding(new KeyMapping("key.hungquang.combo",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, category)),
            KeyBindingHelper.registerKeyBinding(new KeyMapping("key.hungquang.ultimate",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, category)),
            KeyBindingHelper.registerKeyBinding(new KeyMapping("key.hungquang.fly",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F, category))
        };
        boolean[] held = new boolean[keys.length];
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null) { Arrays.fill(held, false); return; }
            for (int i = 0; i < keys.length; i++) {
                boolean clicked = false;
                while (keys[i].consumeClick()) clicked = true;
                boolean power = HungQuang.hasPower(mc.player);
                boolean down = power && keys[i].isDown();
                if (down != held[i]) {
                    held[i] = down;
                    ClientPlayNetworking.send(new Net.Skill(i, down));
                } else if (power && clicked && !down) {
                    // tap shorter than one tick
                    ClientPlayNetworking.send(new Net.Skill(i, true));
                    ClientPlayNetworking.send(new Net.Skill(i, false));
                }
            }
        });
    }
}
