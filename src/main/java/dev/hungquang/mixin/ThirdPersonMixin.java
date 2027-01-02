package dev.hungquang.mixin;

import dev.hungquang.HungQuang;
import net.minecraft.client.render.entity.state.ArmedEntityRenderState;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ArmedEntityRenderState.class})
public class ThirdPersonMixin {
   @Inject(
      method = {"updateRenderState"},
      at = {@At("TAIL")}
   )
   private static void hq$spear(LivingEntity entity, ArmedEntityRenderState state, ItemModelManager resolver, float partialTick, CallbackInfo ci) {
      if (entity instanceof PlayerEntity && entity.getMainHandStack().isEmpty() && !entity.isInvisible()) {
         if (HungQuang.hasKitsune(entity) && !HungQuang.isBeast(entity)) {
            resolver.updateForLivingEntity(state.rightHandItemState, new ItemStack(HungQuang.CLAW_VISUAL), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, entity);
         } else if (HungQuang.hasPower(entity)) {
            resolver.updateForLivingEntity(state.rightHandItemState, new ItemStack(HungQuang.SPEAR_VISUAL), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, entity);
         }
      }
   }
}
