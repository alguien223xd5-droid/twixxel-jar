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
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * VIGILANTE 6 (vigilante6, 7.6.6, main.js P65534-65856): media cabeza del Stalker de los Suenos asomada por el borde de un
 * bloque a 5-16 bl: modo 3 = por encima del bloque, modo 4 = colgando por debajo (prop modo).
 * Entra en 16 t con la musica v6_music (340 t). Mirarlo 60 t seguidos (punto > 0.975) -> corta la musica y se va en 14 t.
 * Si te acercas a 2.3 bl: oscuridad 5 s + ceguera 2 s y desaparece. Al acabar la musica se va solo.
 * Natural: 1-5 min (CommonEvents, clave "vigilante6").
 */
public final class Vigilante6Event {
    private static final String ID = "vigilante6", MUS = "twixxel.v6_music";
    private static final int MUS_T = 340, IN_T = 16, OUT_T = 14, LOOK = 60;
    private static final Random RND = new Random();

    private record Cand(Vec3 h, Vec3 hid, int mode) {
    }

    private static StalkerEntity e;
    private static ServerLevel level;
    private static UUID pid;
    private static Cand c;
    private static String phase;
    private static int t, look;

    public static boolean active() {
        return e != null;
    }

    /** Linea libre (pasos de 0.25 bl, como v6Clear del addon). */
    private static boolean clear(ServerLevel l, Vec3 a, Vec3 b) {
        double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int n = (int) Math.ceil(len / 0.25);
        for (int i = 1; i < n; i++) {
            double k = i / (double) n;
            if (!EvUtil.free(l, a.x + dx * k, a.y + dy * k, a.z + dz * k)) return false;
        }
        return true;
    }

    /** v6Find: 220 intentos al azar (sin lag), hasta 12 candidatos. */
    private static Cand find(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        Vec3 eye = p.getEyePosition(), f = p.position();
        List<Cand> cands = new ArrayList<>();
        for (int tr = 0; tr < 220 && cands.size() < 12; tr++) {
            double r = 5 + RND.nextDouble() * 11, a = RND.nextDouble() * Math.PI * 2;
            int x = (int) Math.floor(f.x + Math.cos(a) * r), z = (int) Math.floor(f.z + Math.sin(a) * r);
            int y = (int) Math.floor(f.y) + RND.nextInt(6) - 1;
            if (EvUtil.free(l, x, y, z)) continue;
            double wx = x + 0.5, wz = z + 0.5;
            double dx = eye.x - wx, dz = eye.z - wz, dl = Math.hypot(dx, dz);
            if (dl == 0) dl = 1;
            dx /= dl;
            dz /= dl;
            int[] modes = RND.nextBoolean() ? new int[]{3, 4} : new int[]{4, 3};
            for (int m : modes) {
                Vec3 h, vis, hid;
                if (m == 3) {                                   // por encima del bloque
                    if (!EvUtil.free(l, wx, y + 1, wz)) continue;
                    h = new Vec3(wx - dx * 0.75, y + 1.02, wz - dz * 0.75);
                    vis = h.add(0, 0.3, 0);
                    hid = h.add(0, -0.5, 0);
                    if (!EvUtil.free(l, vis.x, vis.y, vis.z) || eye.y > y + 1.9 || clear(l, eye, h.add(0, -0.3, 0))) continue;
                } else {                                        // colgando por debajo
                    if (!EvUtil.free(l, wx, y - 1, wz)) continue;
                    h = new Vec3(wx - dx * 0.75, y - 0.02, wz - dz * 0.75);
                    vis = h.add(0, -0.3, 0);
                    hid = h.add(0, 0.5, 0);
                    if (!EvUtil.free(l, vis.x, vis.y, vis.z) || eye.y < y - 1.6 || clear(l, eye, h.add(0, 0.3, 0))) continue;
                }
                if (!clear(l, eye, vis)) continue;
                cands.add(new Cand(h, hid, m));
            }
        }
        return cands.isEmpty() ? null : cands.get(RND.nextInt(cands.size()));
    }

    public static boolean start(ServerPlayer p, boolean natural) {
        if (e != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay un vigilante 6" : "watcher 6 is already out";
            return false;
        }
        if (natural && p.isCreative()) return false;
        Cand k = null;
        for (int i = 0; i < (natural ? 1 : 6) && k == null; i++) k = find(p);
        if (k == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay paredes ni bloques cerca para que se asome" : "no walls or blocks nearby to peek from";
            return false;
        }
        ServerLevel l = p.serverLevel();
        StalkerEntity ne = SpawnHelper.createScripted(l, ID, k.hid, EvUtil.yawTo(k.h.x, k.h.z, p.getX(), p.getZ()));
        if (ne == null) return false;
        e = ne;
        level = l;
        pid = p.getUUID();
        c = k;
        phase = "in";
        t = look = 0;
        e.setProp("modo", k.mode);
        StalkerEntity.ACTIVE.add(e);
        EvUtil.play(p, MUS, 1f, 1f);
        e.smokePuff();
        return true;
    }

    private static void end(ServerPlayer p) {
        if (p != null) EvUtil.stop(p, MUS);
        if (e != null && e.isAlive()) {
            e.smokePuff();
            e.discard();
        }
        e = null;
        level = null;
        c = null;
        phase = null;
    }

    private static void moveTo(Vec3 at, ServerPlayer p) {
        EvUtil.move(e, at, EvUtil.yawTo(at.x, at.z, p.getX(), p.getZ()));
    }

    private static boolean tooClose(ServerPlayer p) {
        double dx = p.getX() - c.h.x, dy = p.getY() + 0.9 - c.h.y, dz = p.getZ() - c.h.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz) <= 2.3;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || e == null) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        ServerPlayer p = server.getPlayerList().getPlayer(pid);
        try {
            if (!e.isAlive() || !EvUtil.ok(p) || p.level() != level) {
                end(p);
                return;
            }
            t++;
            switch (phase) {
                case "in" -> {
                    if (tooClose(p)) {
                        dark(p);
                        return;
                    }
                    double k = Math.min(1, t / (double) IN_T);
                    moveTo(EvUtil.lerp(c.hid, c.h, EvUtil.ease(k)), p);
                    if (k >= 1) {
                        phase = "watch";
                        t = 0;
                    }
                }
                case "watch" -> {
                    if (tooClose(p)) {
                        dark(p);
                        return;
                    }
                    Vec3 eye = p.getEyePosition(), d = c.h.subtract(eye);
                    double len = Math.max(1e-3, d.length());
                    if (p.getLookAngle().dot(d) / len > 0.975) look++;
                    else look = 0;
                    if (look >= LOOK) {
                        phase = "out";
                        t = 0;
                        EvUtil.stop(p, MUS);
                        return;
                    }
                    if (t >= MUS_T) {
                        phase = "out";
                        t = 0;
                    }
                }
                default -> {
                    double k = Math.min(1, t / (double) OUT_T);
                    moveTo(EvUtil.lerp(c.h, c.hid, EvUtil.ease(k)), p);
                    if (k >= 1) end(p);
                }
            }
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] vigilante6: error", ex);
            end(p);
        }
    }

    private static void dark(ServerPlayer p) {
        EvUtil.dark(p, 100);
        EvUtil.blind(p, 40);
        end(p);
    }

    /** Huevo o /summon: se quita y arranca el evento junto al jugador mas cercano. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        if (!se.getDefId().equals(ID) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = EvUtil.nearest(sl, se.position());
        if (p == null) return;
        sl.getServer().execute(() -> {
            if (e != null) end(sl.getServer().getPlayerList().getPlayer(pid));
            SpawnHelper.lastFail = null;
            if (!start(p, false))
                p.displayClientMessage(Component.literal("\u00a74" + (SpawnHelper.lastFail != null ? SpawnHelper.lastFail : "?")), true);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        e = null;
        level = null;
        c = null;
        phase = null;
    }
}
