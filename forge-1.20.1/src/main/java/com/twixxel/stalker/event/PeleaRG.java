package com.twixxel.stalker.event;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * PELEA: EL RUN CONTRA LA CRIATURA GRITANTE (pelea_rg + prg_run + prg_parte; 7.6.6, main.js `twxRG=null` L610:4, P63287-64050).
 * Gana el RUN. El RUN (prg_run, prop ph) y la gritante de verdad (stalker_screamer, prop pr) a +-3.5 bl en el eje; las posiciones
 * de cada tick, las partes que vuelan (prg_parte con parte/pf) y la sangre vienen de las tablas del addon (twxRG_TB/EV/RS/CS/PZ,
 * extraidas tal cual a data/twixxel/peleas_g9.json). Dura 336 t.
 * Empieza sola si un RUN y una gritante (de verdad) estan a 48 bl o menos (y un jugador a 80), con el huevo pelea_rg o con
 * /twixxel event pelea_rg.
 */
public final class PeleaRG extends GoreFight {
    private static JsonObject DATA;
    private static double[] TB;
    private static double[][] EVN, PZ;
    private static String[] EVK;
    private static int[][] RS, CS;
    private static int N = 15, FIN = 336;

    /** Eje de las peleas contra la gritante (twxRG_P / twxHG_P): v hacia el jugador, R perpendicular, m = lado con suelo. */
    static final class Axis {
        final ServerLevel level;
        final Vec3 A;
        final UUID pid;
        double vx, vz, Rx, Rz, m = 1;
        float yaw;

        Axis(ServerLevel l, Vec3 anchor, ServerPlayer pl) {
            level = l;
            A = anchor;
            pid = pl.getUUID();
            double dx = pl.getX() - anchor.x, dz = pl.getZ() - anchor.z, len = Math.hypot(dx, dz);
            if (len < 1e-4) {
                dx = 0;
                dz = 1;
                len = 1;
            }
            vx = dx / len;
            vz = dz / len;
            Rx = vz;
            Rz = -vx;
        }

        /** Punto del eje (sv invertido, como en el addon). */
        Vec3 p(double sv, double hh) {
            sv = -sv;
            return new Vec3(A.x + Rx * m * sv, A.y + hh, A.z + Rz * m * sv);
        }

        /** ok(m): el suelo en cada sv esta a 2.5 bl de la altura del ancla. */
        private boolean fits(double mm, double[] svs) {
            m = mm;
            for (double sv : svs) {
                Vec3 q = p(sv, 0);
                Integer y = EvUtil.ground(level, q.x, q.z, A.y);
                if (y == null || Math.abs(y - A.y) > 2.5) return false;
            }
            return true;
        }

        void choose(double[] svs) {
            m = fits(1, svs) ? 1 : fits(-1, svs) ? -1 : 1;
            yaw = EvUtil.yawTo(0, 0, vx, vz) - 90 + (m < 0 ? 180 : 0);
        }

        ServerPlayer viewer() {
            ServerPlayer q = level.getServer().getPlayerList().getPlayer(pid);
            return q != null && q.level() == level && q.isAlive() ? q : null;
        }
    }

    private final Axis ax;
    private double m = 1;
    private StalkerEntity r, c;
    private final StalkerEntity[] parts = new StalkerEntity[4];

    /** peleas_g9.json (tablas del RUN y del HELLO contra la gritante). */
    static JsonObject data() {
        if (DATA == null) {
            try (var in = PeleaRG.class.getResourceAsStream("/data/twixxel/peleas_g9.json")) {
                DATA = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception ex) {
                DATA = new JsonObject();
            }
        }
        return DATA;
    }

    static double[] arr(JsonArray a) {
        double[] o = new double[a.size()];
        for (int i = 0; i < o.length; i++) o[i] = a.get(i).getAsDouble();
        return o;
    }

    private static boolean load() {
        if (TB != null) return true;
        JsonObject rg = data().getAsJsonObject("rg");
        if (rg == null) return false;
        N = rg.get("N").getAsInt();
        FIN = rg.get("FIN").getAsInt();
        JsonArray ev = rg.getAsJsonArray("EV");
        EVN = new double[ev.size()][];
        EVK = new String[ev.size()];
        for (int i = 0; i < ev.size(); i++) {
            JsonArray e = ev.get(i).getAsJsonArray();
            EVK[i] = e.get(1).getAsString();
            EVN[i] = new double[]{e.get(0).getAsDouble(), e.get(2).getAsDouble(), e.get(3).getAsDouble(), e.get(4).getAsDouble(),
                    e.get(5).getAsDouble(), e.get(6).getAsDouble()};
        }
        RS = ints(rg.getAsJsonArray("RS"));
        CS = ints(rg.getAsJsonArray("CS"));
        JsonArray pz = rg.getAsJsonArray("PZ");
        PZ = new double[pz.size()][];
        for (int i = 0; i < PZ.length; i++) PZ[i] = arr(pz.get(i).getAsJsonArray());
        TB = arr(rg.getAsJsonArray("TB"));
        return true;
    }

    private static int[][] ints(JsonArray a) {
        int[][] o = new int[a.size()][];
        for (int i = 0; i < o.length; i++) {
            JsonArray x = a.get(i).getAsJsonArray();
            o[i] = new int[]{x.get(0).getAsInt(), x.get(1).getAsInt()};
        }
        return o;
    }

    private PeleaRG(ServerLevel l, Vec3 anchor, ServerPlayer pl) {
        super(l, anchor);
        ax = new Axis(l, anchor, pl);
        vx = ax.vx;
        vz = ax.vz;
        Rx = ax.Rx;
        Rz = ax.Rz;
    }

    /** twxRG_P(): punto del eje. */
    Vec3 p(double sv, double hh) {
        return ax.p(sv, hh);
    }

    @Override
    double range() {
        return 128;
    }

    ServerPlayer viewer() {
        return ax.viewer();
    }

    // ------------------------------------------------------------------ inicio

    /** twxRG_Inicia(): arma la pelea en pos mirando a pl. */
    static boolean start(ServerLevel l, Vec3 pos, ServerPlayer pl) {
        if (cur != null || pl == null || !load()) return false;
        Integer gy = EvUtil.ground(l, pos.x, pos.z, pos.y);
        PeleaRG f = new PeleaRG(l, new Vec3(pos.x, gy != null ? gy : pos.y, pos.z), pl);
        f.ax.choose(new double[]{-3.5, 0, 3.5, 7});
        f.m = f.ax.m;
        f.yaw = f.ax.yaw;
        f.r = f.spawn("prg_run", f.p(-3.5, 0));
        f.c = f.spawn("stalker_screamer", f.p(3.5, 0));
        if (f.r == null || f.c == null) {
            f.end();
            return false;
        }
        for (String k : new String[]{"fase", "rompe", "mov", "pelea", "ph", "pr"}) f.c.setProp(k, 0);
        cur = f;
        return true;
    }

    /** Huevo pelea_rg: con el jugador mas cercano. */
    static void egg(ServerLevel l, Vec3 at) {
        start(l, at, nearestAny(l, at));
    }

    /** /twixxel event pelea_rg: delante de ti a unos 12 bl. */
    public static boolean command(ServerPlayer p) {
        if (otherFight()) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay una pelea" : "a fight is already running";
            return false;
        }
        Vec3 at = PeleaDesc.ahead(p, new int[]{12, 10, 14, 9, 16});
        if (at == null) at = PeleaDesc.around(p);
        if (at == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay suelo" : "no ground";
            return false;
        }
        return start(p.serverLevel(), at, p);
    }

    /**
     * Busca dos stalkers de verdad (a y b) a 48 bl o menos (y 12 de altura) con un jugador a 80: los quita con humo y devuelve el
     * centro de la pelea (a 12 bl del jugador si esta lejos) en [0] y el jugador en [1]. Comun a RUN/HELLO contra la gritante.
     */
    static Object[] pareja(String ida, String idb) {
        for (StalkerEntity a : StalkerEntity.ACTIVE) {
            if (!a.isAlive() || a.isScripted() || !ida.equals(a.getDefId()) || !(a.level() instanceof ServerLevel l)) continue;
            for (StalkerEntity b : StalkerEntity.ACTIVE) {
                if (!b.isAlive() || b.isScripted() || b.level() != l || !idb.equals(b.getDefId())) continue;
                if (Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()) > 48 || Math.abs(a.getY() - b.getY()) > 12) continue;
                Vec3 mid = new Vec3((a.getX() + b.getX()) / 2, Math.min(a.getY(), b.getY()), (a.getZ() + b.getZ()) / 2);
                ServerPlayer pl = null;
                double bd = 1e9;
                for (ServerPlayer q : l.players()) {
                    if (!EvUtil.ok(q)) continue;
                    double d = Math.hypot(q.getX() - mid.x, q.getZ() - mid.z);
                    if (d < bd) {
                        bd = d;
                        pl = q;
                    }
                }
                if (pl == null || bd > 80) continue;
                EvUtil.smoke(l, a.position(), 10);
                EvUtil.smoke(l, b.position(), 10);
                quita(a);
                quita(b);
                Vec3 c = mid;
                if (bd > 14) {
                    double dx = pl.getX() - mid.x, dz = pl.getZ() - mid.z, len = Math.max(1e-4, Math.hypot(dx, dz));
                    c = new Vec3(pl.getX() - dx / len * 12, pl.getY(), pl.getZ() - dz / len * 12);
                }
                return new Object[]{c, pl, l};
            }
        }
        return null;
    }

    /** Cada segundo: un RUN y una gritante juntos se pelean. */
    static void autoCheck(MinecraftServer server) {
        if (otherFight()) return;
        Object[] o = pareja("stalker_run", "stalker_screamer");
        if (o == null) return;
        limpia((ServerLevel) o[2], "stalker.run_chase", "stalker.screamer_chase", "stalker.screamer_grito");
        start((ServerLevel) o[2], (Vec3) o[0], (ServerPlayer) o[1]);
    }

    // ------------------------------------------------------------------ escena

    private static int faseDe(int[][] seq, int t) {
        int p = 0;
        for (int[] x : seq) if (t == x[0] || (x[0] == 0 && t == 1)) p = x[1];
        return p;
    }

    private void rip(Vec3 at, double pitch) {
        sndAt("mob.zombie.woodbreak", at, 1.5, 0.8);
        sndAt("stalker.vendado_huesos", at, 2.5, pitch);
        ServerPlayer pl = viewer();
        if (pl != null) EvUtil.play(pl, "stalker.vendado_huesos", 0.7f, (float) pitch);
        shake(0.45, 0.45);
    }

    private static Vec3 up(Vec3 p, double d) {
        return p.add(0, d, 0);
    }

    @Override
    void step() {
        final int t = this.t;
        if (r == null || !r.isAlive() || ((c == null || !c.isAlive()) && t < FIN) || viewer() == null || t >= FIN) {
            end();
            return;
        }
        int i = Math.min(t, TB.length / N - 1) * N;
        double[] T = TB;
        Vec3 rp = p(T[i], 0), cp = p(T[i + 1], T[i + 2]);
        EvUtil.move(r, rp, yaw);
        if (c.isAlive()) EvUtil.move(c, cp, yaw + 180);
        for (int k = 0; k < 4; k++) {
            int f = (int) T[i + 3 + k * 3 + 2];
            if (f == 0) continue;
            double[] pz = PZ[k];
            boolean fl = pz[4] != 0;
            StalkerEntity e = parts[k];
            if (e == null) {
                e = spawn("prg_parte", cp);
                if (e == null) continue;
                parts[k] = e;
                e.setProp("parte", pz[0]);
            }
            e.setProp("pf", f);
            double ps = T[i + 3 + k * 3], ph = T[i + 4 + k * 3];
            double es = fl ? ps + pz[2] * pz[3] / 16 : ps - pz[2] * pz[3] / 16;
            double eh = f == 2 ? 0 : ph - pz[1] * pz[3] / 16;
            EvUtil.move(e, p(es, eh), yaw + (fl ? 180 : 0));
        }
        int rf = faseDe(RS, t);
        if (rf != 0) r.setProp("ph", rf);
        int cf = faseDe(CS, t);
        if (cf != 0) c.setProp("pr", cf);
        for (int k = 0; k < EVN.length; k++) {
            double[] e = EVN[k];
            if ((int) e[0] != t) continue;
            blood(EVK[k], p(e[1], e[2]), new Vec3(Rx * m * -e[3], e[4], Rz * m * -e[3]), e[5]);
        }
        if (t == 1) {
            humo(rp, 14);
            humo(cp, 14);
            sndAt("stalker.run_grito", rp, 2, 1);
            sndAt("stalker.gritante_grito", cp, 2.5, 1);
            shake(0.3, 0.5);
        }
        if (t == 52) {
            sndAt("mob.irongolem.hit", up(rp, 3), 2, 0.6);
            sndAt("mob.irongolem.hit", up(cp, 3), 2, 0.8);
            shake(0.4, 0.35);
        }
        if (t == 60 || t == 68 || t == 76) sndAt("mob.irongolem.hit", up(rp, 3), 1, 0.7 + RND.nextDouble() * 0.2);
        if (t == 80) {
            rip(up(rp, 4.5), 1);
            sndAt("stalker.run_grito", rp, 2, 1.35);
        }
        if (t == 100) {
            sndAt("stalker.run_grito", rp, 3, 0.7);
            shake(0.5, 1);
        }
        if (t == 110) sndAt("stalker.gritante_grito", cp, 2, 1.1);
        if (t == 147) {
            rip(up(cp, 4), 0.9);
            sndAt("stalker.gritante_grito", cp, 2.5, 1.5);
        }
        if (t == 164) {
            sndAt("mob.irongolem.hit", up(cp, 3), 2, 0.5);
            shake(0.5, 0.4);
        }
        if (t == 172) sndAt("damage.fallbig", cp, 2, 0.7);
        if (t == 211) {
            rip(cp, 0.85);
            sndAt("stalker.gritante_grito", cp, 2.5, 1.6);
        }
        if (t == 232) sndAt("mob.zombie.wood", cp, 1.5, 0.5);
        if (t == 269) {
            rip(up(cp, 4), 0.75);
            sndAt("mob.zombie.woodbreak", cp, 1.5, 0.6);
        }
        if (t == 276) sndAt("damage.fallbig", cp, 2, 0.8);
        if (t == 290) {
            sndAt("stalker.run_grito", rp, 3, 0.8);
            shake(0.4, 1.2);
        }
        if (t == 314) sndAt("random.bow", up(rp, 6), 1.5, 0.5);
    }

    /** twxRG_Fin(): humo negro en cada uno y se quitan. */
    @Override
    void end() {
        if (cur == this) cur = null;
        fuera(r, 8);
        fuera(c, 8);
        for (StalkerEntity e : parts) fuera(e, 8);
    }
}
