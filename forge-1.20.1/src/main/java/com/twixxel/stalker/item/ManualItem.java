package com.twixxel.stalker.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Manual de un arma (pistola, mp5, escopeta): al usarlo abre sus paginas (formularios del addon). Solo cliente. */
public class ManualItem extends Item {
    private final String which;

    public ManualItem(String which) {
        super(new Item.Properties().stacksTo(1));
        this.which = which;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) com.twixxel.stalker.client.ManualScreen.open(which);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
