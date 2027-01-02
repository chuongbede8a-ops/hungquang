package dev.hungquang.mixin;

import dev.hungquang.HungQuang;
import net.minecraft.util.Hand;
import net.minecraft.item.ItemStack;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.item.HeldItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({HeldItemRenderer.class})
public class HandMixin {
   @Unique
   private Hand hq$hand;

   @ModifyVariable(
      method = {"renderFirstPersonItem"},
      at = {@At("HEAD")},
      argsOnly = true
   )
   private Hand hq$remember(Hand hand) {
      this.hq$hand = hand;
      return hand;
   }

   @ModifyVariable(
      method = {"renderFirstPersonItem"},
      at = {@At("HEAD")},
      argsOnly = true
   )
   private ItemStack hq$spear(ItemStack stack) {
      ClientPlayerEntity p = MinecraftClient.getInstance().player;
      if (p != null && this.hq$hand == Hand.MAIN_HAND && stack.isEmpty() && !p.isInvisible()) {
         if (HungQuang.hasKitsune(p) && !HungQuang.isBeast(p)) {
            return new ItemStack(HungQuang.CLAW_VISUAL);
         }

         if (HungQuang.hasPower(p)) {
            return new ItemStack(HungQuang.SPEAR_VISUAL);
         }
      }

      return stack;
   }
}
