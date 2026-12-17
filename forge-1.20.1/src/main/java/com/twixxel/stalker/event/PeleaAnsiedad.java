package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.FieldProfile;
import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * PELEA: LA ANSIEDAD SUICIDA CONTRA "TE GUSTA LA VIDA" (pelea_ansiedad; 7.6.6, main.js `twxPV=null` L460:4, P62616-62930).
 * Cada stalker_vida que aparece tiene un 10 % (60-400 t despues, si no esta preguntando) de que salga la Ansiedad suicida detras
 * de el y se pelee: la ansiedad grita (1 t), se le acerca (30-50 t), lo agarra (prop pelea 1-4 en los dos), le rompe los huesos
 * (65/80/95 t), lo tira (110-117 t), lo remata (120-190 t, random.hurt cada 12 t) y a los 190 t "te gusta la vida" desaparece
 * con humo. A los 230 t la ansiedad te persigue (abre la cabeza y su persecucion normal).
 * Tambien con el huevo pelea_ansiedad (pone una "te gusta la vida" donde cae) o con /twixxel event pelea_ansiedad.
 */
public final class PeleaAnsiedad extends GoreFight {
    private static final int[] CRACK = {65, 80, 95};
    private static final Set<StalkerEntity> VISTO = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<StalkerEntity, Long> PROG = new WeakHashMap<>();

    private final StalkerEntity v, an;
    private final UUID pid;
    private final Vec3 V, A0;
    private final double fx, fz;

    private PeleaAnsiedad(ServerLevel l, StalkerEntity v, StalkerEntity an, ServerPlayer pl, Vec3 V, Vec3 A0, double fx, double fz) {
        super(l, V);
        this.v = v;
        this.an = an;
        this.pid = pl.getUUID();
        this.V = V;
        this.A0 = A0;
        this.fx = fx;
        this.fz = fz;
    }

    static void clear() {
        VISTO.clear();
        PROG.clear();
    }

    /** Hay una ansiedad en el mundo (Fu() del addon) o persiguiendo (jo). */
    private static boolean ansiedad() {
        for (StalkerEntity e : StalkerEntity.ACTIVE) if (e.isAlive() && "stalker_ansiedad".equals(e.getDefId())) return true;
        return false;
    }

    /** twxPV_Jug(): jugador mas cercano a 64 bl (3D). */
    private static ServerPlayer jug(ServerLevel l, Vec3 pos) {
        ServerPlayer b = null;
        double bd = 64;
        for (ServerPlayer q : l.players()) {
            if (!EvUtil.ok(q)) continue;
            double d = q.position().distanceTo(pos);
            if (d <= bd) {
                bd = d;
                b = q;
            }
        }
        return b;
    }

    /** twxPV_Inicia(): la ansiedad aparece detras de v (lejos del jugador) y empieza la pelea. */
    static boolean start(StalkerEntity v, ServerPlayer pl) {
        if (cur != null || v == null || !v.isAlive() || !(v.level() instanceof ServerLevel l) || ansiedad()) return false;
        if (pl == null) pl = jug(l, v.position());
        if (pl == null) return false;
        if (!v.isScripted() && v.vidaPhase() >= 2) return false;            // ya te esta castigando
        Integer gy = EvUtil.ground(l, v.getX(), v.getZ(), v.getY());
        Vec3 V = new Vec3(v.getX(), gy != null ? gy : v.getY(), v.getZ());
        double fx = V.x - pl.getX(), fz = V.z - pl.getZ(), fl = Math.hypot(fx, fz);
        if (fl < 1e-4) {
            fx = 0;
            fz = 1;
            fl = 1;
        }
        fx /= fl;
        fz /= fl;
        int sd = RND.nextBoolean() ? -1 : 1;
        Vec3 a0 = null;
        for (double[] dq : new double[][]{{5, 2.5}, {5, -2.5}, {4, 1.5}, {6, 0}, {3, 0}}) {
            double x = V.x + fx * dq[0] - fz * dq[1] * sd, z = V.z + fz * dq[0] + fx * dq[1] * sd;
            Integer y = EvUtil.ground(l, x, z, V.y);
            if (y != null && Math.abs(y - V.y) <= 3) {
                a0 = new Vec3(x, y, z);
                break;
            }
        }
        if (a0 == null) a0 = new Vec3(V.x + fx * 3, V.y, V.z + fz * 3);
        StalkerEntity an = SpawnHelper.createScripted(l, "stalker_ansiedad", a0, EvUtil.yawTo(a0.x, a0.z, pl.getX(), pl.getZ()));
        if (an == null) return false;
        an.noCulling = true;
        v.freezeForScene();
        v.noCulling = true;
        for (StalkerEntity e : new StalkerEntity[]{v, an})
            for (String k : new String[]{"fase", "rompe", "mov", "pelea"}) e.setProp(k, 0);
        cur = new PeleaAnsiedad(l, v, an, pl, V, a0, fx, fz);
        return true;
    }

    /** Cada segundo: el 10 % de cada "te gusta la vida" nueva, 60-400 t despues (si no esta preguntando). */
    static void watch(MinecraftServer server) {
        long now = server.getTickCount();
        for (StalkerEntity v : StalkerEntity.ACTIVE) {
            if (!v.isAlive() || v.isScripted() || !"stalker_vida".equals(v.getDefId()) || VISTO.contains(v)) continue;
            VISTO.add(v);
            if (RND.nextDouble() < 0.1) PROG.put(v, now + 60 + RND.nextInt(341));
        }
        if (PROG.isEmpty()) return;
        for (Map.Entry<StalkerEntity, Long> en : new HashMap<>(PROG).entrySet()) {
            StalkerEntity v = en.getKey();
            if (!v.isAlive() || v.isScripted()) {
                PROG.remove(v);
                continue;
            }
            if (now < en.getValue() || otherFight()) continue;
            if (v.vidaPhase() == 1) {                                   // esta preguntando: espera
                PROG.put(v, now + 40);
                continue;
            }
            PROG.remove(v);
            start(v, null);
        }
    }

    /** Huevo pelea_ansiedad: pone una "te gusta la vida" donde cae y empieza la pelea. */
    static boolean egg(ServerLevel l, Vec3 pos) {
        ServerPlayer pl = jug(l, pos);
        if (ansiedad()) {
            if (pl != null) EvUtil.bar(pl, "\u00a7cYa hay una pelea o persecuci\u00f3n de la ansiedad", "\u00a7cThere is already a fight or chase");
            return false;
        }
        if (pl == null) return false;
        Integer y = EvUtil.ground(l, pos.x, pos.z, pos.y);
        StalkerEntity v = SpawnHelper.createScripted(l, "stalker_vida", new Vec3(pos.x, y != null ? y : pos.y, pos.z),
                EvUtil.yawTo(pos.x, pos.z, pl.getX(), pl.getZ()));
        if (v == null) return false;
        VISTO.add(v);
        if (!start(v, pl)) {
            v.discard();
            SpawnHelper.lastFail = Lang.es() ? "no se pudo" : "could not start";
            return false;
        }
        return true;
    }

    /** /twixxel event pelea_ansiedad: la "te gusta la vida" a unos 8 bl delante de ti. */
    public static boolean command(ServerPlayer p) {
        if (otherFight()) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay una pelea" : "a fight is already running";
            return false;
        }
        Vec3 at = PeleaDesc.ahead(p, new int[]{8, 7, 9, 6, 10});
        if (at == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay suelo" : "no ground";
            return false;
        }
        return egg(p.serverLevel(), at);
    }

    // ------------------------------------------------------------------ escena

    @Override
    void step() {
        final int t = this.t;
        boolean vOk = v.isAlive();
        ServerPlayer pl = level.getServer().getPlayerList().getPlayer(pid);
        if (!an.isAlive() || (!vOk && t < 190) || pl == null || pl.level() != level) {
            fin(false);
            return;
        }
        Vec3 P = pl.position(), ap;
        if (t < 30) ap = A0;
        else if (t < 195) {
            double k = Math.min(1, (t - 30) / 20.0), e = k * k * (3 - 2 * k);
            double tx = V.x + fx * 0.9, tz = V.z + fz * 0.9;
            ap = new Vec3(A0.x + (tx - A0.x) * e, A0.y + (V.y - A0.y) * e, A0.z + (tz - A0.z) * e);
        } else ap = an.position();
        EvUtil.move(an, ap, EvUtil.yawTo(ap.x, ap.z, P.x, P.z));
        if (vOk) EvUtil.move(v, V, EvUtil.yawTo(V.x, V.z, P.x, P.z));
        if (t == 1) {
            an.setProp("pelea", 1);
            sndAt("stalker.unknown_scream", A0, 2, 0.55);
        }
        if (t == 8) v.setProp("pelea", 1);
        if (t == 30) an.setProp("pelea", 2);
        if (t == 38) v.setProp("pelea", 2);
        if (t == 50) {
            an.setProp("pelea", 3);
            v.setProp("pelea", 3);
            sndAt("mob.zombie.wood", V, 1, 0.6);
        }
        for (int ci = 0; ci < CRACK.length; ci++) {
            if (CRACK[ci] != t) continue;
            sndAt("stalker.vendado_huesos", V.add(0, 2, 0), 2, 1 - ci * 0.08);
            EvUtil.play(pl, "stalker.vendado_huesos", 0.7f, (float) (1 - ci * 0.08));
            Net.shake(pl, 0.25f, 5);
        }
        if (t == 110) {
            an.setProp("pelea", 4);
            v.setProp("pelea", 4);
        }
        if (t == 117) sndAt("damage.fallbig", V, 1.5, 0.7);
        if (t >= 120 && t < 190 && t % 12 == 0) sndAt("random.hurt", V, 0.35, 0.5 + RND.nextDouble() * 0.2);
        if (t == 190) {
            EvUtil.smoke(level, V, 4);
            if (vOk) v.discard();
        }
        if (t == 230) fin(true);
    }

    /** twxPV_Fin(): la vida se va; la ansiedad te persigue (chase) o se quita. */
    private void fin(boolean chase) {
        if (cur == this) cur = null;
        if (v.isAlive()) v.discard();
        if (!an.isAlive()) return;
        an.setProp("pelea", 0);
        ServerPlayer pl = level.getServer().getPlayerList().getPlayer(pid);
        if (pl == null || pl.level() != level || !EvUtil.ok(pl)) pl = jug(level, an.position());
        FieldProfile fp = FieldProfile.ALL.get("stalker_ansiedad");
        if (chase && pl != null && fp != null) an.toChaserPre(fp, pl);
        else an.discard();
    }

    @Override
    void end() {
        fin(false);
    }
}
