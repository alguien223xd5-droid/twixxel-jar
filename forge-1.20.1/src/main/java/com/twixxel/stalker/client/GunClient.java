package com.twixxel.stalker.client;

import com.twixxel.stalker.item.GunItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Contador del arma en la mano (vN() del addon: "cargador / reserva" o "Recargando..."). En el addon va en la barra de acciones;
 * aqui se dibuja al lado de la barra de objetos para no pisar los textos de los stalkers.
 */
@Mod.EventBusSubscriber(modid = "twixxel", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GunClient {
    private GunClient() {
    }

    @SubscribeEvent
    public static void gui(RenderGuiEvent.Post ev) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
        ItemStack s = mc.player.getMainHandItem();
        if (!(s.getItem() instanceof GunItem g)) return;
        GuiGraphics gg = ev.getGuiGraphics();
        int w = ev.getWindow().getGuiScaledWidth(), h = ev.getWindow().getGuiScaledHeight();
        String txt;
        if (GunItem.reloading(s)) txt = ClientLang.es() ? "§eRecargando..." : "§eReloading...";
        else {
            int mag = GunItem.mag(s), res = 0;
            Item ammo = ForgeRegistries.ITEMS.getValue(new ResourceLocation("twixxel", g.kind == GunItem.ESCOPETA ? "bala_escopeta" : "bala"));
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack it = inv.getItem(i);
                if (!it.isEmpty() && it.getItem() == ammo) res += it.getCount();
            }
            txt = g.kind == GunItem.ESCOPETA
                    ? "§l" + (mag > 0 ? "§c" : "§4") + mag + "§r§7 / §c" + res
                    : "§l" + (mag > 0 ? "§f" : "§c") + mag + "§r§7 / §f" + res;
        }
        int x = w / 2 + 91 + 8, y = h - 16;
        gg.pose().pushPose();
        gg.pose().translate(x, y, 0);
        gg.pose().scale(1.25f, 1.25f, 1);
        gg.drawString(mc.font, txt, 0, -4, 0xFFFFFF, true);
        gg.pose().popPose();
    }
}
