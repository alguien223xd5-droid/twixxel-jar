package com.twixxel.stalker.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Zoom del palo: FOV 20 en lugar de ~70, con transicion suave de 0.15 s. Se quita al entrar al mundo. */
@Mod.EventBusSubscriber(modid = "twixxel", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ZoomClient {
    private static boolean on = false;
    private static float cur = 1f;
    private static long lastToggle = -99;
    private static float evFov = 0f, evCur = 1f;      // Tanda 74: zoom de un evento (fov_set del addon), 0 = normal

    /** FOV en grados pedido por un evento (Don't Cry: 52); 0 lo quita. Transicion de ~0.6 s. */
    public static void eventFov(float fov) {
        evFov = fov;
    }

    private ZoomClient() {
    }

    public static void toggle() {
        long now = System.currentTimeMillis();
        if (now - lastToggle < 250) return;      // evita el doble clic en el mismo instante
        lastToggle = now;
        on = !on;
    }

    @SubscribeEvent
    public static void fov(ComputeFovModifierEvent ev) {
        float target = on ? 20f / 70f : 1f;
        cur += (target - cur) * 0.35f;
        float base = net.minecraft.client.Minecraft.getInstance().options.fov().get();
        float evTarget = evFov > 0 && base > 0 ? Math.min(1f, evFov / base) : 1f;
        evCur += (evTarget - evCur) * 0.25f;
        ev.setNewFovModifier((evFov > 0 ? 1f : ev.getNewFovModifier()) * cur * evCur);   // con zoom de evento no cuenta la lentitud
    }

    @SubscribeEvent
    public static void login(ClientPlayerNetworkEvent.LoggingIn ev) {
        on = false;
        cur = 1f;
        evFov = 0f;
        evCur = 1f;
    }
}
