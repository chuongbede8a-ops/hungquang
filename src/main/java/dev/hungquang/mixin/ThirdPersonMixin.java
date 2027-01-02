package dev.hungquang.mixin;

import dev.hungquang.HungQuang;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ArmedEntityRenderState.class)
public class ThirdPersonMixin {
    @Inject(method = "extractArmedEntityRenderState", at = @At("TAIL"))
    private static void hq$spear(LivingEntity entity, ArmedEntityRenderState state, ItemModelResolver resolver,
                                 float partialTick, CallbackInfo ci) {
        if (entity instanceof Player && entity.getMainHandItem().isEmpty() && !entity.isInvisible()) {
            if (HungQuang.hasKitsune(entity) && !HungQuang.isBeast(entity)) {
                resolver.updateForLiving(state.rightHandItemState, new ItemStack(HungQuang.CLAW_VISUAL),
                    ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, entity);
            } else if (HungQuang.hasPower(entity)) {
                resolver.updateForLiving(state.rightHandItemState, new ItemStack(HungQuang.SPEAR_VISUAL),
                    ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, entity);
            }
        }
    }
}
