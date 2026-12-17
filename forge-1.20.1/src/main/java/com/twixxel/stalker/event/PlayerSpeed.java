package com.twixxel.stalker.event;

import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Tanda 82: velocidad horizontal real de cada jugador (bloques por tick, suavizada), medida en el servidor.
 * Las persecuciones la usan para ir al menos igual de rapido que el jugador (elitra, caballo...) en vez de teletransportarse.
 */
public final class PlayerSpeed {
    private static final Map<UUID, double[]> M = new HashMap<>();   // {x, z, velocidad}

    @SubscribeEvent
    public void tick(TickEvent.PlayerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || ev.player.level().isClientSide) return;
        Player p = ev.player;
        double[] s = M.get(p.getUUID());
        if (s == null) {
            M.put(p.getUUID(), new double[]{p.getX(), p.getZ(), 0});
            return;
        }
        double d = Math.hypot(p.getX() - s[0], p.getZ() - s[1]);
        if (d > 8) d = 0;                                             // teletransporte / cambio de dimension: no cuenta
        s[2] = s[2] * 0.7 + d * 0.3;
        s[0] = p.getX();
        s[1] = p.getZ();
    }

    @SubscribeEvent
    public void out(PlayerEvent.PlayerLoggedOutEvent ev) {
        M.remove(ev.getEntity().getUUID());
    }

    /** Bloques por tick (20 b/s = 1.0). */
    public static double get(Player p) {
        double[] s = p == null ? null : M.get(p.getUUID());
        return s == null ? 0 : s[2];
    }
}
