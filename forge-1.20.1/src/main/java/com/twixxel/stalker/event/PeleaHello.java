package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * PELEA: HELLO CONTRA LA CRIATURA GRITANTE (pelea_hello; 7.6.6, main.js `twxHG=null` L534:4, P62933-63285). Gana HELLO.
 * Usa las entidades de verdad (stalker_hello y stalker_screamer, prop ph) como actores a -+3.5 bl en el eje. La gritante se
 * acerca, la golpea, la levanta (tabla twxHG_TB de 101 a 186 t, en data/twixxel/peleas_g9.json) y la estampa dos veces (148 y
 * 170 t); HELLO le rompe los huesos (196/208/220 t) y a los 232 t la gritante desaparece con humo. HELLO baila (fase 3) a los
 * 272 t y se va a los 300 t.
 * Empieza sola si un HELLO y una gritante (de verdad) estan a 48 bl o menos, con el huevo pelea_hello o con
 * /twixxel event pelea_hello.
 */
public final class PeleaHello extends GoreFight {
    private static double[] TB;

    private final PeleaRG.Axis ax;
    private StalkerEntity h, g;

    private PeleaHello(ServerLevel l, Vec3 anchor, ServerPlayer pl) {
        super(l, anchor);
        ax = new PeleaRG.Axis(l, anchor, pl);
        vx = ax.vx;
        vz = ax.vz;
        Rx = ax.Rx;
        Rz = ax.Rz;
    }

    @Override
    double range() {
        return 128;
    }

    private static double e(double k) {
        k = Math.max(0, Math.min(1, k));
        return k * k * (3 - 2 * k);
    }

    /** twxHG_GS(): posicion de la gritante (s, h) en el tick t. */
    private static double[] gs(int t) {
        if (t < 40) return new double[]{3.5, 0};
        if (t < 52) return new double[]{3.5 + (-1 - 3.5) * e((t - 40) / 12.0), 0};
        if (t < 72) return new double[]{-1, 0};
        if (t < 101) return new double[]{-1 + (3.33 + 1) * e((t - 72) / 16.0), 0};
        int i = Math.min(t, 186) - 101;
        i = Math.min(i, TB.length / 2 - 1);
        return new double[]{TB[i * 2], TB[i * 2 + 1]};
    }

    /** twxHG_HS(): posicion de HELLO. */
    private static double hs(int t) {
        return t < 186 ? -3.5 : -3.5 + (-1.3 + 3.5) * e((t - 186) / 10.0);
    }

    static boolean start(ServerLevel l, Vec3 pos, ServerPlayer pl) {
        if (cur != null || pl == null) return false;
        if (TB == null) TB = PeleaRG.arr(PeleaRG.data().getAsJsonObject("hg").getAsJsonArray("TB"));
        Integer gy = EvUtil.ground(l, pos.x, pos.z, pos.y);
        PeleaHello f = new PeleaHello(l, new Vec3(pos.x, gy != null ? gy : pos.y, pos.z), pl);
        f.ax.choose(new double[]{-3.5, 0, 3.5, 5});
        f.yaw = f.ax.yaw;
        f.h = f.spawn("stalker_hello", f.ax.p(-3.5, 0));
        f.g = f.spawn("stalker_screamer", f.ax.p(3.5, 0));
        if (f.h == null || f.g == null) {
            f.end();
            return false;
        }
        for (StalkerEntity x : new StalkerEntity[]{f.h, f.g})
            for (String k : new String[]{"fase", "rompe", "mov", "pelea", "ph"}) x.setProp(k, 0);
        cur = f;
        return true;
    }

    static void egg(ServerLevel l, Vec3 at) {
        start(l, at, nearestAny(l, at));
    }

    /** /twixxel event pelea_hello: delante de ti a unos 12 bl. */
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

    /** Cada segundo: un HELLO y una gritante juntos se pelean. */
    static void autoCheck(MinecraftServer server) {
        if (otherFight()) return;
        Object[] o = PeleaRG.pareja("stalker_hello", "stalker_screamer");
        if (o == null) return;
        limpia((ServerLevel) o[2], "stalker.hello_chase", "stalker.hello_run", "stalker.hello", "stalker.screamer_chase", "stalker.screamer_grito");
        start((ServerLevel) o[2], (Vec3) o[0], (ServerPlayer) o[1]);
    }

    @Override
    void step() {
        final int t = this.t;
        boolean gOk = g != null && g.isAlive();
        ServerPlayer pl = ax.viewer();
        if (h == null || !h.isAlive() || (!gOk && t < 232) || pl == null || t >= 300) {
            end();
            return;
        }
        Vec3 hp = ax.p(hs(t), 0);
        if (t < 270) EvUtil.move(h, hp, yaw);
        else EvUtil.move(h, hp, EvUtil.yawTo(hp.x, hp.z, pl.getX(), pl.getZ()));   // ya sin rotacion forzada: te mira
        Vec3 gp = null;
        if (t < 232 && gOk) {
            double[] q = gs(t);
            gp = ax.p(q[0], q[1]);
            EvUtil.move(g, gp, yaw + 180);
        }
        if (gp == null) gp = gOk ? g.position() : hp;
        if (t == 1) {
            h.setProp("ph", 1);
            g.setProp("ph", 1);
            humo(hp, 14);
            humo(gp, 14);
            sndAt("ambient.weather.thunder", A, 2, 0.8);
            shake(0.3, 0.5);
            sndAt("stalker.spotted_hueso", hp, 2, 1);
            sndAt("stalker.gritante_grito", gp, 2.5, 1);
        }
        if (t == 30) h.setProp("ph", 2);
        if (t == 40) {
            g.setProp("ph", 2);
            sndAt("mob.ravager.roar", gp, 1.5, 1.3);
        }
        if (t == 52) {
            h.setProp("ph", 3);
            sndAt("mob.irongolem.hit", hp, 2, 0.6);
            shake(0.35, 0.3);
        }
        if (t == 60 || t == 66) sndAt("mob.irongolem.hit", hp, 1.2, 0.8);
        if (t == 70) g.setProp("ph", 3);
        if (t == 77) {
            sndAt("stalker.spotted_hueso", hp, 2.5, 0.9);
            EvUtil.play(pl, "stalker.spotted_hueso", 0.7f, 0.9f);
        }
        if (t == 92) h.setProp("ph", 4);
        if (t == 101) {
            g.setProp("ph", 4);
            sndAt("mob.zombie.wood", gp, 1.5, 0.5);
            sndAt("stalker.gritante_grito", gp, 2, 1.4);
        }
        if (t == 142) {
            h.setProp("ph", 5);
            g.setProp("ph", 5);
        }
        if (t == 148 || t == 170) {
            sndAt("random.explode", gp, 1.2, 0.7);
            sndAt("damage.fallbig", gp, 2, 0.6);
            shake(0.6, 0.6);
            for (int i = 0; i < 4; i++)
                level.sendParticles(ParticleTypes.EXPLOSION, gp.x + (RND.nextDouble() - 0.5) * 3, gp.y + 0.3, gp.z + (RND.nextDouble() - 0.5) * 3, 1, 0, 0, 0, 0);
        }
        if (t == 186) {
            h.setProp("ph", 6);
            g.setProp("ph", 6);
        }
        if (t == 196 || t == 208 || t == 220) {
            double k = (t - 196) / 12.0;
            sndAt("stalker.vendado_huesos", gp, 2.5, 1 - k * 0.1);
            sndAt("stalker.spotted_hueso", gp, 1.5, 1.1 - k * 0.1);
            EvUtil.play(pl, "stalker.vendado_huesos", 0.6f, (float) (1 - k * 0.1));
            shake(0.25, 0.25);
        }
        if (t == 232) {
            humo(gp, 22);
            if (gOk) g.discard();
            h.setProp("ph", 7);
        }
        if (t == 263) {
            sndAt("stalker.spotted_hueso", hp, 2.5, 0.85);
            EvUtil.play(pl, "stalker.spotted_hueso", 0.7f, 0.85f);
        }
        if (t == 270) h.setProp("ph", 0);
        if (t == 272) {
            h.setProp("fase", 3);
            sndAt("stalker.spotted_hueso", hp, 2.5, 1);
            EvUtil.play(pl, "stalker.spotted_hueso", 0.8f, 1f);
        }
    }

    /** twxHG_Fin(): humo negro y se quitan los dos. */
    @Override
    void end() {
        if (cur == this) cur = null;
        fuera(h, 8);
        fuera(g, 8);
    }
}
