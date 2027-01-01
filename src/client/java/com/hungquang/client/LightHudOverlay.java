package com.hungquang.client;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

public class LightHudOverlay implements HudRenderCallback {
    public static float screenFlashAlpha = 0.0f;
    public static float cameraShakeTicks = 0.0f;

    public static int cdZ = 0, cdX = 0, cdC = 0, cdV = 0;
    public static boolean isFlying = false;

    public static void triggerFlashAndShake(float flash, float shakeTicks) {
        screenFlashAlpha = Math.max(screenFlashAlpha, flash);
        cameraShakeTicks = Math.max(cameraShakeTicks, shakeTicks);
    }

    @Override
    public void onHudRender(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;

        int w = context.getScaledWindowWidth();
        int h = context.getScaledWindowHeight();

        if (screenFlashAlpha > 0.01f) {
            int alpha = Math.min(255, (int) (screenFlashAlpha * 255));
            int color = (alpha << 24) | 0xFFF3C4;
            context.fill(0, 0, w, h, color);
            screenFlashAlpha *= 0.88f;
        }

        TextRenderer tr = client.textRenderer;
        int startX = w - 125;
        int startY = h - 98;

        context.fill(startX - 6, startY - 6, w - 8, h - 8, 0x88111111);

        drawSkillRow(context, tr, startX, startY,      "[Z] Tien Binh Minh", cdZ, 0xFFFFD166);
        drawSkillRow(context, tr, startX, startY + 18, "[X] Tia Rang Dong",  cdX, 0xFFFF9F68);
        drawSkillRow(context, tr, startX, startY + 36, "[C] Lien Hoan Khong", cdC, 0xFF72EFDD);
        drawSkillRow(context, tr, startX, startY + 54, "[V] Mua Anh Sang",   cdV, 0xFFFFFFFF);
        String fText = isFlying ? "[F] Bay: BAT" : "[F] Bay: TAT";
        context.drawText(tr, fText, startX, startY + 72, isFlying ? 0xFF80FFDB : 0xFFAAAAAA, true);
    }

    private void drawSkillRow(DrawContext context, TextRenderer tr, int x, int y, String label, int cdTicks, int readyColor) {
        if (cdTicks <= 0) {
            context.drawText(tr, label, x, y, readyColor, true);
        } else {
            String sec = String.format("%.1fs", cdTicks / 20.0f);
            context.drawText(tr, label + " (" + sec + ")", x, y, 0xFF888888, true);
        }
    }
}
