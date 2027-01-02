package dev.hungquang;

import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.world.World;
import net.minecraft.item.Item.Settings;

public class KitsuneItem extends Item {
   public KitsuneItem(Settings p) {
      super(p);
   }

   public ActionResult use(World level, PlayerEntity player, Hand hand) {
      if (!HungQuang.hasPower(player) && !HungQuang.hasKitsune(player)) {
         if (!level.isClient()) {
            player.setAttached(HungQuang.KITSUNE, true);
            player.setAttached(HungQuang.TAILS, 0);
            player.setAttached(HungQuang.BEAST_FORM, false);
            player.getStackInHand(hand).decrement(1);
         }

         return ActionResult.SUCCESS;
      } else {
         return ActionResult.FAIL;
      }
   }
}
