package com.twixxel.stalker.item;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;

/**
 * Armas de la 7.6.6 (pistola, MP5, escopeta). Usarla (clic derecho, mantener = repetir) dispara; el cargador va en la NBT
 * "twx_cargador" (como la dynamic property del addon) y "twx_rel" marca la recarga. Toda la logica esta en GunHandler.
 */
public class GunItem extends Item {
    public static final int PISTOLA = 0, MP5 = 1, ESCOPETA = 2;
    public final int kind;

    public GunItem(int kind) {
        super(new Item.Properties().stacksTo(1));
        this.kind = kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(st);
        if (!level.isClientSide && player instanceof ServerPlayer sp) com.twixxel.stalker.event.GunHandler.use(sp, st, kind);
        return InteractionResultHolder.consume(st);
    }

    /** No rompe bloques en creativo (como una espada). */
    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return !player.isCreative();
    }

    /** Que el arma no "baje y suba" cada vez que cambia el cargador. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || oldStack.getItem() != newStack.getItem();
    }

    public static int mag(ItemStack st) {
        return st.hasTag() ? st.getTag().getInt("twx_cargador") : 0;
    }

    public static boolean reloading(ItemStack st) {
        return st.hasTag() && st.getTag().getBoolean("twx_rel");
    }
}
