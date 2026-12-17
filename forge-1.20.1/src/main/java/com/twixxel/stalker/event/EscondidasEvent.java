package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * RUN A LAS ESCONDIDAS (stalker_run_escondidas, 7.6.6, main.js P51008-51308).
 * Aparece a 12-22 bl delante, quieto mirandote (espera hasta 3600 t). Si te acercas a 7 bl: voz esc_voz(_es) y cuenta de 21 s
 * "Te quedan N segundos para esconderte" (chat + barra). Al acabar, a los escondidos (cama/armario, BedHide) "Stalker: No te encontre...";
 * si alguien no se escondio, el RUN aparece en su sitio (crack del cuello) y lo persigue. Natural (CommonEvents): 20-30 min.
 */
public final class EscondidasEvent {
    public static final String ID = "stalker_run_escondidas";
    private static final int WAIT = 3600, COUNT = 21, RANGE = 48;
    private static final double NEAR = 7;

    private static StalkerEntity e;
    private static ServerLevel level;
    private static UUID pid;
    private static Vec3 pos;
    private static String phase;
    private static int t, n;
    private static final Set<UUID> listeners = new HashSet<>();

    public static boolean active() {
        return e != null;
    }

    /** Iit(): delante del jugador a 18/16/20/14/22/12 bl. */
    private static Vec3 spot(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        Vec3 v = p.getLookAngle();
        double r = Math.max(1e-4, Math.hypot(v.x, v.z)), a = v.x / r, i = v.z / r;
        for (int c : new int[]{18, 16, 20, 14, 22, 12})
            for (int s : new int[]{0, 25, -25, 50, -50, 80, -80}) {
                double k = Math.toRadians(s);
                double x = p.getX() + (a * Math.cos(k) - i * Math.sin(k)) * c, z = p.getZ() + (a * Math.sin(k) + i * Math.cos(k)) * c;
                Integer y = EvUtil.stand(l, x, z, p.getY(), 10, 6);
                if (y != null) return new Vec3(x, y, z);
            }
        return null;
    }

    public static boolean start(ServerPlayer p, boolean natural) {
        if (e != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay uno jugando a las escondidas" : "one is already playing hide and seek";
            return false;
        }
        if (natural && p.isCreative()) return false;
        Vec3 at = spot(p);
        if (at == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay suelo libre delante" : "no free ground ahead";
            return false;
        }
        return begin(p, at);
    }

    private static boolean begin(ServerPlayer p, Vec3 at) {
        ServerLevel l = p.serverLevel();
        StalkerEntity ne = SpawnHelper.createScripted(l, ID, at, EvUtil.yawTo(at.x, at.z, p.getX(), p.getZ()));
        if (ne == null) return false;
        e = ne;
        e.setProp("fase", 0);
        StalkerEntity.ACTIVE.add(e);
        level = l;
        pid = p.getUUID();
        pos = at;
        phase = "wait";
        t = 0;
        n = COUNT;
        listeners.clear();
        return true;
    }

    private static void end() {
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        if (srv != null)
            for (UUID id : listeners) {
                ServerPlayer q = srv.getPlayerList().getPlayer(id);
                if (q == null) continue;
                EvUtil.stop(q, "stalker.esc_voz");
                q.displayClientMessage(Component.empty(), true);
            }
        if (e != null && e.isAlive()) e.discard();
        e = null;
        phase = null;
        listeners.clear();
    }

    /** LN(): jugadores a menos de 48 bl. */
    private static List<ServerPlayer> around() {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer q : level.players())
            if (EvUtil.ok(q) && Math.hypot(q.getX() - e.getX(), q.getZ() - e.getZ()) <= RANGE) out.add(q);
        return out;
    }

    private static String left(int k) {
        return Lang.es() ? "\u00a7cTe quedan \u00a7l" + k + "\u00a7r\u00a7c segundos para esconderte"
                : "\u00a7cYou have \u00a7l" + k + "\u00a7r\u00a7c seconds left to hide";
    }

    private static void notFound(ServerPlayer q) {
        q.sendSystemMessage(Component.literal(Lang.es() ? "\u00a74Stalker:\u00a7r No te encontr\u00e9..." : "\u00a74Stalker:\u00a7r I didn't find you..."));
    }

    /** Sit(): se acabo la cuenta. */
    private static void finish(List<ServerPlayer> ps) {
        List<ServerPlayer> open = new ArrayList<>();
        for (ServerPlayer q : ps) {
            if (BedHide.isHidden(q.getUUID())) notFound(q);
            else open.add(q);
        }
        boolean chasing = false;
        for (StalkerEntity o : StalkerEntity.ACTIVE) if (o.isAlive() && o.isFieldChasing()) chasing = true;
        if (open.isEmpty() || chasing) {
            for (ServerPlayer q : open) notFound(q);
            end();
            return;
        }
        ServerPlayer r = null;
        for (ServerPlayer q : open) if (q.getUUID().equals(pid)) r = q;
        if (r == null) {
            double bd = 1e9;
            for (ServerPlayer q : open) {
                double d = Math.hypot(q.getX() - pos.x, q.getZ() - pos.z);
                if (d < bd) {
                    bd = d;
                    r = q;
                }
            }
        }
        Vec3 at = e.position();
        end();
        SpawnHelper.spawnChaseAtE(r, "stalker_run", at, true);          // el RUN en su sitio: crack del cuello y persecucion
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || e == null) return;
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        if (srv == null) return;
        try {
            if (!e.isAlive()) {
                end();
                return;
            }
            t++;
            List<ServerPlayer> ps = around();
            if (ps.isEmpty()) {
                end();
                return;
            }
            ServerPlayer o = null;
            for (ServerPlayer q : ps) if (q.getUUID().equals(pid)) o = q;
            if (o == null) {
                o = ps.get(0);
                pid = o.getUUID();
            }
            if (t % 5 == 0) EvUtil.move(e, pos, EvUtil.yawTo(e.getX(), e.getZ(), o.getX(), o.getZ()));
            if (phase.equals("wait")) {
                if (t >= WAIT) {
                    end();
                    return;
                }
                ServerPlayer a = null;
                for (ServerPlayer q : ps)
                    if (Math.hypot(q.getX() - e.getX(), q.getZ() - e.getZ()) <= NEAR && Math.abs(q.getY() - e.getY()) <= 4) {
                        a = q;
                        break;
                    }
                if (a == null) return;
                pid = a.getUUID();
                phase = "count";
                t = 0;
                n = COUNT;
                for (ServerPlayer q : ps) {
                    listeners.add(q.getUUID());
                    EvUtil.play(q, "stalker.esc_voz", 1f, 1f);
                    q.sendSystemMessage(Component.literal("\u00a74" + n + "..."));
                    q.displayClientMessage(Component.literal(left(n)), true);
                }
                return;
            }
            for (ServerPlayer q : ps) listeners.add(q.getUUID());
            if (t % 20 == 0) {
                n--;
                if (n < 0) {
                    finish(ps);
                    return;
                }
                for (ServerPlayer q : ps) q.sendSystemMessage(Component.literal("\u00a74" + n + "..."));
            }
            if (t % 10 == 0) for (ServerPlayer q : ps) q.displayClientMessage(Component.literal(left(Math.max(0, n))), true);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] escondidas: error", ex);
            end();
        }
    }

    /** Huevo o /summon: aparece donde se puso el huevo, frente al jugador mas cercano. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        if (!se.getDefId().equals(ID) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = EvUtil.nearest(sl, se.position());
        if (p == null) return;
        Vec3 at = se.position();
        sl.getServer().execute(() -> {
            if (e == null) begin(p, at);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        e = null;
        level = null;
        phase = null;
        listeners.clear();
    }
}