package dev.hungquang;

import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.world.World;
import net.minecraft.item.Item.Settings;

public class FruitItem extends Item {
   public FruitItem(Settings p) {
      super(p);
   }

   public ActionResult use(World level, PlayerEntity player, Hand hand) {
      if (HungQuang.hasPower(player)) {
         return ActionResult.FAIL;
      } else {
         if (!level.isClient()) {
            player.setAttached(HungQuang.POWER, true);
            player.getStackInHand(hand).decrement(1);
         }

         return ActionResult.SUCCESS;
      }
   }
}
