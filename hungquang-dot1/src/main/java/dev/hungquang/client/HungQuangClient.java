package dev.hungquang.client;

import dev.hungquang.HungQuang;
import dev.hungquang.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;

public class HungQuangClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPreAttackCallback.EVENT.register((client, player, clicks) -> {
            if (clicks > 0 && HungQuang.hasPower(player) && player.getMainHandItem().isEmpty()) {
                ClientPlayNetworking.send(new Net.Swing());
            }
            return false;
        });
        SlashRenderer.init();
    }
}
