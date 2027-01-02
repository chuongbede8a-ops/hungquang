package dev.hungquang;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public class KitsuneItem extends Item {
    public KitsuneItem(Properties p) { super(p); }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (HungQuang.hasPower(player) || HungQuang.hasKitsune(player)) return InteractionResult.FAIL;
        if (!level.isClientSide()) {
            player.setAttached(HungQuang.KITSUNE, true);
            player.setAttached(HungQuang.TAILS, 0);
            player.setAttached(HungQuang.BEAST_FORM, false);
            player.getItemInHand(hand).shrink(1);
        }
        return InteractionResult.SUCCESS;
    }
}
