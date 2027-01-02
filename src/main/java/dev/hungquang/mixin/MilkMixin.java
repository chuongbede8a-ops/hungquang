package dev.hungquang.mixin;

import dev.hungquang.HungQuang;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Item.class})
public class MilkMixin {
   @Inject(
      method = {"finishUsing"},
      at = {@At("HEAD")}
   )
   private void hq$milk(ItemStack stack, World level, LivingEntity user, CallbackInfoReturnable<ItemStack> cir) {
      if (!level.isClient() && stack.isOf(Items.MILK_BUCKET)) {
         user.setAttached(HungQuang.POWER, false);
         user.setAttached(HungQuang.KITSUNE, false);
         user.setAttached(HungQuang.TAILS, 0);
         user.setAttached(HungQuang.BEAST_FORM, false);
      }
   }
}
