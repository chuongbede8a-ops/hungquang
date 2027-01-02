package dev.hungquang.mixin;

import dev.hungquang.HungQuang;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Item.class)
public class MilkMixin {
    @Inject(method = "finishUsingItem", at = @At("HEAD"))
    private void hq$milk(ItemStack stack, Level level, LivingEntity user, CallbackInfoReturnable<ItemStack> cir) {
        if (!level.isClientSide() && stack.is(Items.MILK_BUCKET)) {
            user.setAttached(HungQuang.POWER, false);
            user.setAttached(HungQuang.KITSUNE, false);
            user.setAttached(HungQuang.TAILS, 0);
            user.setAttached(HungQuang.BEAST_FORM, false);
        }
    }
}
