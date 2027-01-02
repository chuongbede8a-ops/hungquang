package dev.hungquang.mixin;

import dev.hungquang.HungQuang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemInHandRenderer.class)
public class HandMixin {
    @Unique private InteractionHand hq$hand;

    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true)
    private InteractionHand hq$remember(InteractionHand hand) {
        hq$hand = hand;
        return hand;
    }

    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack hq$spear(ItemStack stack) {
        var p = Minecraft.getInstance().player;
        if (p != null && hq$hand == InteractionHand.MAIN_HAND && stack.isEmpty() && !p.isInvisible()) {
            if (HungQuang.hasKitsune(p) && !HungQuang.isBeast(p)) return new ItemStack(HungQuang.CLAW_VISUAL);
            if (HungQuang.hasPower(p)) return new ItemStack(HungQuang.SPEAR_VISUAL);
        }
        return stack;
    }
}
