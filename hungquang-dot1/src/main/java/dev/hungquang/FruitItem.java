package dev.hungquang;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public class FruitItem extends Item {
    public FruitItem(Properties p) { super(p); }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (HungQuang.hasPower(player)) return InteractionResult.FAIL;
        if (!level.isClientSide()) {
            player.setAttached(HungQuang.POWER, true);
            player.getItemInHand(hand).shrink(1);
        }
        return InteractionResult.SUCCESS;
    }
}
