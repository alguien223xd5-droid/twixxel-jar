package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * RUN DE LA PUERTA 2 (stalker_run_puerta2, 7.6.6, main.js P56106-56488, const r_).
 * Usa el mismo buscador y lugar que el RUN que toca (12-100 bl). Toca igual (fase 1/2 cada 168 t), detras de la puerta.
 * Tras 168 t, si estas a 10 bl, miras la puerta 20 t o abres una hoja -> rompe las puertas (golpe + temblor), fase 3
 * agacha 32 t, fase 4 entra 50 t, fase 5 te mira 16 t, fase 6 huesos 72 t (crujidos a 34/42) -> RUN normal persiguiendo.
 * Si nadie viene en 60 s se va. Natural: 20 min (clave "run_puerta2"), no sale mientras esta el RUN que toca.
 */
public final class RunPuerta2Event {
    public static final String ID = "stalker_run_puerta2";
    private static final String[] CRACK = {"stalker.run_crack_1", "stalker.run_crack_2", "stalker.run_crack_3"};
    private static final Random RND = new Random();

    private static final class Scene {
        ServerLevel level;
        UUID pid;
        StalkerEntity e;
        RunTocaEvent.Lugar L;
        String fase = "toca";
        int t, tt, cyc, ab = 1;
        boolean armado;
        float yaw;
        final Set<UUID> oyentes = new HashSet<>();
        final Map<UUID, Integer> ver = new HashMap<>();
    }

    private static Scene sc;
    private static boolean searching;

    public static boolean active() {
        return sc != null || searching;
    }

    private static double hd(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    // ------------------------------------------------------------------ inicio / fin
    public static boolean start(ServerPlayer p, boolean natural) {
        if (active()) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay un RUN de la puerta 2" : "door RUN 2 is already out";
            return false;
        }
        if (natural && (p.isCreative() || p.level().dimension() != Level.OVERWORLD || RunTocaEvent.active())) return false;
        ServerLevel l = p.serverLevel();
        searching = true;
        UUID pid = p.getUUID();
        DoubleDoors.search(l, p.position(), 100, -10, 10, list -> {
            searching = false;
            ServerPlayer pl = l.getServer().getPlayerList().getPlayer(pid);
            if (sc != null || !EvUtil.ok(pl) || pl.level() != l) return;
            List<DoubleDoors.Pair> ok = new ArrayList<>();
            for (DoubleDoors.Pair q : list) {
                double d = Math.hypot(q.a().getX() + 0.5 - pl.getX(), q.a().getZ() + 0.5 - pl.getZ());
                if (d >= 12 && d <= 100) ok.add(q);
            }
            Collections.shuffle(ok, RND);
            for (DoubleDoors.Pair q : ok.subList(0, Math.min(12, ok.size()))) {
                RunTocaEvent.Lugar L = RunTocaEvent.lugar(l, q, pl.position());
                if (L != null && begin(l, L, pl, false)) return;
            }
            if (natural) CommonEvents.retryLater(ID, 600);
            else pl.displayClientMessage(Component.literal(Lang.es() ? "\u00a7cNecesita una puerta doble (2x2) cerca" : "\u00a7cIt needs a double door (2x2) nearby"), false);
        });
        return true;
    }

    private static void startEgg(ServerPlayer p, Vec3 egg) {
        if (active()) return;
        ServerLevel l = p.serverLevel();
        searching = true;
        UUID pid = p.getUUID();
        DoubleDoors.search(l, egg, 16, -10, 10, list -> {
            searching = false;
            ServerPlayer pl = l.getServer().getPlayerList().getPlayer(pid);
            if (sc != null || !EvUtil.ok(pl) || pl.level() != l) return;
            List<DoubleDoors.Pair> ok = new ArrayList<>(list);
            ok.sort(Comparator.comparingDouble(q -> Math.hypot(q.a().getX() - egg.x, q.a().getZ() - egg.z)));
            for (DoubleDoors.Pair q : ok) {
                RunTocaEvent.Lugar L = RunTocaEvent.lugar(l, q, pl.position());
                if (L != null && begin(l, L, pl, true)) return;
            }
            pl.displayClientMessage(Component.literal(Lang.es() ? "\u00a7cNecesita una puerta doble (2x2) cerca" : "\u00a7cIt needs a double door (2x2) nearby"), false);
        });
    }

    private static boolean begin(ServerLevel l, RunTocaEvent.Lugar L, ServerPlayer p, boolean egg) {
        float yaw = (float) (Math.atan2(-L.nx, L.nz) * 180 / Math.PI);
        StalkerEntity e = SpawnHelper.createScripted(l, ID, pos(L, -0.9), yaw);
        if (e == null) return false;
        Scene s = new Scene();
        s.level = l;
        s.pid = p.getUUID();
        s.e = e;
        s.L = L;
        s.yaw = yaw;
        s.armado = !egg;
        StalkerEntity.ACTIVE.add(e);
        for (BlockPos d : L.doors) EvUtil.door(l, d, false);
        sc = s;
        CommonEvents.retryLater(ID, -1);
        return true;
    }

    private static Vec3 pos(RunTocaEvent.Lugar L, double h) {
        return new Vec3(L.mid.x + L.nx * h, L.mid.y, L.mid.z + L.nz * h);
    }

    private static void finish(Scene s) {
        if (sc == s) sc = null;
        RunTocaEvent.callar(s.level, s.oyentes);
        if (s.e != null && s.e.isAlive()) {
            RunTocaEvent.humo(s.level, s.e.position());
            s.e.discard();
        }
    }

    /** D() del addon: mirando la puerta (cos 0.955, 64 bl) con linea de vista. */
    private static boolean mira(ServerPlayer p, Scene s) {
        Vec3 u = new Vec3(s.L.mid.x + s.L.nx * 0.6, s.L.mid.y + 1, s.L.mid.z + s.L.nz * 0.6);
        Vec3 h = p.getEyePosition(), d = u.subtract(h);
        double len = d.length();
        if (len > 64 || len < 0.5 || p.getLookAngle().dot(d) / len < 0.955) return false;
        return EvUtil.sight(s.level, h, u, p);
    }

    /** C() del addon: rompe las dos hojas (golpe, temblor). */
    private static void rompe(Scene s) {
        ServerLevel l = s.level;
        for (BlockPos d : s.L.doors) for (int u : new int[]{1, 0}) if (Houses.isDoor(l, d.above(u))) l.destroyBlock(d.above(u), true);
        Vec3 w = s.L.mid.add(0, 1, 0);
        EvUtil.at(l, w, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 1.5f, 0.6f);
        EvUtil.at(l, w, "stalker.js_golpe", 1.5f, 0.8f);
        if (!com.twixxel.stalker.Config.CALM.get()) Net.shakeNear(l, w, 24, 0.5f, 8);
    }

    private static void tick(Scene s) {
        ServerPlayer H = s.level.getServer().getPlayerList().getPlayer(s.pid);
        if (s.e == null || !s.e.isAlive() || !EvUtil.ok(H) || H.level() != s.level) {
            finish(s);
            return;
        }
        s.t++;
        s.tt++;
        Vec3 W = s.L.mid;
        ServerLevel l = s.level;
        switch (s.fase) {
            case "toca" -> {
                if (s.t >= s.cyc) {
                    s.cyc = s.t + 168 + (s.ab == 1 ? 0 : 1);
                    s.ab = s.ab == 1 ? 2 : 1;
                    s.e.setProp("fase", s.ab);
                    RunTocaEvent.golpes(l, W, s.oyentes);
                }
                EvUtil.move(s.e, pos(s.L, -0.9), s.yaw);
                if (!s.armado && s.t >= 168) s.armado = true;
                ServerPlayer F = null;
                for (ServerPlayer u : l.players()) {
                    if (!EvUtil.ok(u) || u.isCreative()) continue;
                    double et = hd(u.position(), W);
                    if (!s.armado) {
                        if (et > 11) s.armado = true;
                        continue;
                    }
                    if (et <= 10 && Math.abs(u.getY() - W.y) < 6) {
                        F = u;
                        break;
                    }
                    int rt = mira(u, s) ? s.ver.getOrDefault(u.getUUID(), 0) + 1 : 0;
                    s.ver.put(u.getUUID(), rt);
                    if (rt >= 20) {
                        F = u;
                        break;
                    }
                }
                if (F == null && s.armado) for (BlockPos d : s.L.doors) if (EvUtil.doorOpen(l, d)) F = H;
                if (F != null) {
                    s.pid = F.getUUID();
                    RunTocaEvent.callar(l, s.oyentes);
                    rompe(s);
                    s.e.setProp("fase", 3);
                    s.fase = "agacha";
                    s.t = 0;
                    return;
                }
                if (s.tt >= 1200) finish(s);
            }
            case "agacha" -> {
                if (s.t >= 32) {
                    s.fase = "entra";
                    s.t = 0;
                    s.e.setProp("fase", 4);
                }
            }
            case "entra" -> {
                double f = Math.min(1, s.t / 50.0);
                EvUtil.move(s.e, pos(s.L, -0.9 + 3.1 * f), s.yaw);
                if (s.t >= 50) {
                    s.fase = "mira";
                    s.t = 0;
                    s.e.setProp("fase", 5);
                }
            }
            case "mira" -> {
                Vec3 F = s.e.position();
                double want = Math.atan2(-(H.getX() - F.x), H.getZ() - F.z) * 180 / Math.PI;
                double d = ((want - s.yaw + 540) % 360) - 180;
                s.yaw += (float) (d * 0.15);
                EvUtil.move(s.e, F, s.yaw);
                if (s.t >= 16) {
                    s.fase = "huesos";
                    s.t = 0;
                    s.e.setProp("fase", 6);
                }
            }
            default -> {                                              // huesos
                if (s.t == 34 || s.t == 42) EvUtil.at(l, s.e.position(), CRACK[s.t == 34 ? 2 : 0], 4f, 0.9f + RND.nextFloat() * 0.2f);
                if (s.t >= 72) {
                    Vec3 at = s.e.position();
                    finish(s);
                    SpawnHelper.spawnChaseAtE(H, "stalker_run", at, false);
                }
            }
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || sc == null) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        Scene s = sc;
        try {
            tick(s);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] run puerta 2: error", ex);
            finish(s);
        }
    }

    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        if (!ID.equals(se.getDefId()) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !(ev.getLevel() instanceof ServerLevel sl)) return;
        Vec3 pos = se.position();
        ServerPlayer p = EvUtil.nearest(sl, pos);
        if (p == null) return;
        sl.getServer().execute(() -> startEgg(p, pos));
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        sc = null;
        searching = false;
    }
}
