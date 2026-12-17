package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.FieldProfile;
import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * PELEA: THE LOCUST CONTRA EL BOILED (sin entidad propia; 7.6.6, main.js P54075-54360, `Ln`). Si un the_locust y un boiled
 * (de verdad, que no se esten yendo) estan a 48 bl o menos en el overworld, pelean en el punto medio usando las entidades reales
 * (prop fase de los dos y brazo del Locust, el angulo del brazo). El Locust se dobla (10 t), el boiled truena (60 t) y embiste
 * (112-124 t), el Locust lo desgarra (146-176 t), el boiled lo golpea (200 t) y sale volando (200-222 t), vuelve (270 t), salta
 * a su cabeza (292-300 t) y lo muerde (300-340 t); el Locust lo agarra con el brazo (340 t), lo estampa 3 veces (380-434 t),
 * lo lanza 15 bl (446-470 t), ruge (472 t) y el boiled desaparece (530 t). A los 580 t el Locust te persigue.
 * Tambien con /twixxel event locust_boiled (delante de ti).
 */
public final class LocustBoiled extends GoreFight {
    private final StalkerEntity L, B;
    private double uL = -3.5, uB = 3.5, yB = 0, th = 0, u0, y0, Lx = 1, Lz = 0;
    private float fyaw = 0;

    private LocustBoiled(ServerLevel l, Vec3 c, StalkerEntity L, StalkerEntity B) {
        super(l, c);
        this.L = L;
        this.B = B;
    }

    @Override
    double range() {
        return 80;
    }

    private Vec3 jn(double u, double y) {
        return new Vec3(A.x + Lx * u, A.y + y, A.z + Lz * u);
    }

    /** E9(): el Locust y el boiled dejan lo suyo y pelean en el punto medio. */
    static boolean start(ServerLevel l, Vec3 c, StalkerEntity L, StalkerEntity B) {
        if (cur != null || L == null || B == null) return false;
        for (ServerPlayer q : l.players()) {
            EvUtil.stop(q, "stalker.locust_chase");
            EvUtil.stop(q, "stalker.boiled_chase");
            EvUtil.stop(q, "stalker.boiled_aparece");
            q.displayClientMessage(net.minecraft.network.chat.Component.literal(" "), true);
        }
        for (StalkerEntity e : new StalkerEntity[]{L, B}) {
            e.freezeForScene();
            e.noCulling = true;
            e.setProp("fase", 0);
            e.setProp("mov", 0);
            e.setProp("rompe", 0);
            e.smokePuff();
        }
        L.setProp("brazo", 0);
        LocustBoiled f = new LocustBoiled(l, c, L, B);
        f.orient();
        cur = f;
        return true;
    }

    private static double suelo(ServerLevel l, double x, double y, double z) {
        int fy = (int) Math.floor(y);
        for (int i = fy + 6; i >= fy + 6 - 24; i--) if (EvUtil.solid(l, x, i, z)) return i + 1;
        return y;
    }

    /** Cada segundo (overworld): un Locust y un boiled a 48 bl o menos. */
    static void autoCheck(MinecraftServer server) {
        if (otherFight()) return;
        ServerLevel l = server.getLevel(Level.OVERWORLD);
        if (l == null) return;
        for (StalkerEntity a : StalkerEntity.ACTIVE) {
            if (!a.isAlive() || a.isScripted() || a.level() != l || !"the_locust".equals(a.getDefId()) || a.fieldPhase() == 7) continue;
            for (StalkerEntity b : StalkerEntity.ACTIVE) {
                if (!b.isAlive() || b.isScripted() || b.level() != l || !"boiled".equals(b.getDefId()) || b.fieldPhase() == 7 || b.distanceTo(a) > 48) continue;
                double x = (a.getX() + b.getX()) / 2, z = (a.getZ() + b.getZ()) / 2;
                start(l, new Vec3(x, suelo(l, x, Math.min(a.getY(), b.getY()), z), z), a, b);
                return;
            }
        }
    }

    /** /twixxel event locust_boiled: los dos a unos 12 bl delante de ti. */
    public static boolean command(ServerPlayer p) {
        if (otherFight()) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay una pelea" : "a fight is already running";
            return false;
        }
        Vec3 at = PeleaDesc.ahead(p, new int[]{12, 10, 14, 9, 16});
        if (at == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay suelo" : "no ground";
            return false;
        }
        ServerLevel l = p.serverLevel();
        StalkerEntity L = SpawnHelper.createScripted(l, "the_locust", at, 0);
        StalkerEntity B = SpawnHelper.createScripted(l, "boiled", at, 0);
        if (L == null || B == null) {
            if (L != null) L.discard();
            if (B != null) B.discard();
            return false;
        }
        return start(l, at, L, B);
    }

    private void orient() {
        ServerPlayer b = null;
        double bd = 1e9;
        for (ServerPlayer q : players()) {
            double d = Math.hypot(q.getX() - A.x, q.getZ() - A.z);
            if (d < bd) {
                bd = d;
                b = q;
            }
        }
        if (b != null && bd > 2) {
            fyaw = EvUtil.yawTo(A.x, A.z, b.getX(), b.getZ());
            double r = Math.toRadians(fyaw);
            Lx = Math.cos(r);
            Lz = Math.sin(r);
        }
    }

    private static double mt(double a, double b, double k) {
        return a + (b - a) * Math.max(0, Math.min(1, k));
    }

    private void lf(int v) {
        L.setProp("fase", v);
    }

    private void bf(int v) {
        if (B.isAlive()) B.setProp("fase", v);
    }

    /** Nt(): angulo del brazo del Locust (prop brazo). */
    private void brazo(double v) {
        th = v;
        L.setProp("brazo", Math.round(v));
    }

    /** u_(): punta del brazo (u, y) segun el angulo. */
    private double[] mano(double ang) {
        double r = Math.toRadians(ang);
        return new double[]{uL + 0.3 + 4.86 * -Math.sin(r), 4.83 + 4.86 * -Math.cos(r)};
    }

    private void enMano() {
        double[] m = mano(th);
        uB = m[0] + 0.2;
        yB = Math.max(0, m[1] - 2.65);
    }

    private void boom(Vec3 p) {
        level.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y, p.z, 1, 0, 0, 0, 0);
    }

    @Override
    void step() {
        final int O = this.t;
        if (!L.isAlive()) {
            bu(false);
            return;
        }
        if (!B.isAlive() && O < 470) {
            bu(true);
            return;
        }
        if (players().isEmpty() && O > 40) {
            bu(false);
            return;
        }
        orient();
        if (O == 1) {
            snd("ambient.weather.thunder", 0.8, 0.7);
            shake(0.5, 1);
            snd("stalker.boiled_aparece", 1, 0.9);
        }
        if (O == 10) lf(5);
        if (O == 14) snd("stalker.js_crack1", 1, 0.55);
        if (O == 22) snd("stalker.js_crack2", 1, 0.55);
        if (O == 30) snd("stalker.js_crack3", 1, 0.55);
        if (O == 58) lf(0);
        if (O == 60) bf(1);
        if (O == 63) snd("stalker.js_crack1", 1, 0.9);
        if (O == 71) snd("stalker.js_crack2", 1, 0.85);
        if (O == 79) snd("stalker.js_crack3", 1, 0.8);
        if (O == 88) snd("stalker.js_crack2", 1, 1.25);
        if (O == 95) snd("stalker.js_crack1", 1, 1.3);
        if (O == 112) {
            bf(5);
            snd("stalker.boiled_aparece", 1, 1.35);
        }
        if (O >= 112 && O <= 124) uB = mt(3.5, -1.3, (O - 112) / 12.0);
        if (O == 124) {
            lf(7);
            snd("stalker.js_golpe", 1, 0.8);
            snd("stalker.pelea_golpe", 1, 0.9);
            shake(1.6, 0.45);
            blood("salpica", jn(uL + 0.4, 3.6), new Vec3(-Lx, 0.4, -Lz), 1.1);
            snd("stalker.unknown_scream", 1, 0.55);
        }
        if (O >= 124 && O <= 134) {
            uL = mt(-3.5, -4.3, (O - 124) / 10.0);
            uB = mt(-1.3, -0.5, (O - 124) / 10.0);
        }
        if (O == 140) {
            bf(6);
            lf(0);
        }
        for (int It : new int[]{146, 156, 166, 176}) {
            if (O == It) {
                lf(7);
                snd("stalker.pelea_desgarro", 1, 0.9 + (It - 146) / 100.0);
                snd("stalker.js_crack2", 0.6, 1.4);
                shake(0.6, 0.2);
                Vec3 g = jn(uL + 0.5, 2.6 + (It - 146) / 30.0);
                blood("salpica", g, new Vec3(-Lx, 0.6, -Lz), 1);
                blood("trozos", g, new Vec3(-Lx, 0.8, -Lz), 0.7);
            }
            if (O == It + 4) lf(0);
        }
        if (O == 186) bf(0);
        if (O == 190) {
            lf(8);
            snd("stalker.unknown_scream", 1.1, 0.5);
        }
        if (O == 200) {
            bf(11);
            snd("stalker.js_golpe", 1, 0.6);
            snd("stalker.pelea_golpe", 1, 0.7);
            shake(2.2, 0.5);
            blood("salpica", jn(uB, 1.6), new Vec3(Lx, 0.6, Lz), 1.2);
            snd("stalker.js_screamer", 0.8, 1.4);
        }
        if (O >= 200 && O <= 222) {
            double k = (O - 200) / 22.0;
            uB = mt(-0.5, 7.5, k);
            yB = Math.sin(k * Math.PI) * 3.2;
        }
        if (O == 222) {
            bf(7);
            yB = 0;
            boom(jn(7.5, 0.4));
            snd("stalker.js_golpe", 1, 0.7);
            snd("stalker.pelea_golpe", 1, 0.6);
            shake(1.4, 0.4);
            blood("charco", jn(7.5, 0.05), new Vec3(0, 1, 0), 1.1);
        }
        if (O == 225) {
            lf(6);
            snd("stalker.unknown_scream", 1.2, 0.45);
            snd("mob.ravager.roar", 0.7, 0.6);
            shake(1, 1.6);
        }
        if (O == 250) bf(8);
        if (O == 260) snd("stalker.js_crack1", 1, 1.1);
        if (O == 264) snd("stalker.js_crack3", 1, 1.1);
        if (O == 266) lf(0);
        if (O == 270) {
            bf(2);
            snd("stalker.boiled_aparece", 1, 1.5);
        }
        if (O >= 270 && O <= 292) uB = mt(7.5, -2.2, (O - 270) / 22.0);
        if (O == 292) {
            bf(9);
            snd("stalker.js_screamer", 1, 1.25);
        }
        if (O >= 292 && O <= 300) {
            double k = (O - 292) / 8.0;
            uB = mt(-2.2, uL + 0.15, k);
            yB = mt(0, 3.35, k) + Math.sin(k * Math.PI) * 0.8;
        }
        if (O == 300) {
            lf(9);
            snd("stalker.unknown_scream", 1.2, 0.7);
            shake(1.8, 0.5);
        }
        if (O > 300 && O < 340) {
            uB = uL + 0.15 + Math.sin(O * 0.9) * 0.08;
            yB = 3.35 + Math.sin(O * 1.3) * 0.06;
            if (O % 8 == 4) {
                snd("stalker.pelea_desgarro", 0.9, 1 + RND.nextDouble() * 0.3);
                if (O % 16 == 4) snd("stalker.js_crack" + (1 + O % 3), 0.7, 1.2);
                blood("salpica", jn(uL + 0.2, 5.9), new Vec3(RND.nextDouble() - 0.5, 0.7, RND.nextDouble() - 0.5), 0.9);
                shake(0.4, 0.15);
            }
        }
        if (O == 340) {
            lf(10);
            brazo(0);
        }
        if (O >= 340 && O <= 350) brazo(mt(0, -100, (O - 340) / 10.0));
        if (O == 347) {
            bf(10);
            snd("stalker.pelea_desgarro", 1, 0.7);
            snd("stalker.js_screamer", 1, 1.4);
            blood("chorro", jn(uL + 0.2, 5.9), new Vec3(Lx, 0.6, Lz), 1.2);
        }
        if (!(O >= 340 && O < 347)) {
            if (O >= 347 && O <= 353) {
                double[] m = mano(th);
                double k = (O - 347) / 6.0;
                uB = mt(uL + 0.15, m[0] + 0.2, k);
                yB = mt(3.35, Math.max(0, m[1] - 2.65), k);
            } else if (O > 353 && O < 446) enMano();
        }
        if (O == 362) {
            snd("stalker.unknown_scream", 1.3, 0.5);
            snd("mob.ravager.roar", 0.8, 0.5);
            shake(1.2, 1);
        }
        int[][] tt = {{380, 390}, {402, 412}, {424, 434}};
        for (int It = 0; It < tt.length; It++) {
            int ge = tt[It][0], er = tt[It][1];
            if (O >= ge && O <= er) brazo(mt(-100, -35, (O - ge) / (double) (er - ge)));
            if (O == er) {
                bf(7);
                double[] q0 = mano(th);
                boom(jn(q0[0], 0.3));
                snd("stalker.pelea_golpe", 1, 0.8 - It * 0.08);
                snd("stalker.js_golpe", 1, 0.7);
                shake(2 + It * 0.4, 0.4);
                blood("salpica", jn(q0[0] + 0.4, 0.3), new Vec3(0, 1, 0), 1.2);
                blood("trozos", jn(q0[0] + 0.4, 0.3), new Vec3(Lx, 0.8, Lz), 0.9);
                blood("charco", jn(q0[0] + 0.6, 0.05), new Vec3(0, 1, 0), 1 + It * 0.2);
                if (It < 2) snd("stalker.js_screamer", 0.7, 1.5);
            }
            if (It < 2 && O > er && O <= er + 12) {
                if (O == er + 2) bf(10);
                brazo(mt(-35, -100, (O - er) / 12.0));
            }
        }
        if (O > 434 && O <= 446) brazo(mt(-35, -170, (O - 434) / 12.0));
        if (O == 438) bf(10);
        if (O == 446) {
            bf(11);
            u0 = uB;
            y0 = yB;
            snd("stalker.unknown_scream", 1.2, 0.6);
            shake(1.2, 0.4);
        }
        if (O > 446 && O <= 470) {
            double k = (O - 446) / 24.0;
            uB = mt(u0, uL + 15, k);
            yB = mt(y0, 0, k) + Math.sin(k * Math.PI) * 4.5;
        }
        if (O > 446 && O <= 460) brazo(mt(-170, 0, (O - 446) / 14.0));
        if (O == 470) {
            bf(7);
            yB = 0;
            Vec3 p = jn(uB, 0.4);
            boom(p);
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            snd("stalker.pelea_golpe", 1, 0.5);
            snd("stalker.js_golpe", 1, 0.5);
            shake(2.6, 0.6);
            blood("charco", jn(uB + 0.5, 0.05), new Vec3(0, 1, 0), 1.6);
        }
        if (O == 472) {
            lf(11);
            snd("stalker.unknown_scream", 1.4, 0.42);
            snd("mob.ravager.roar", 1, 0.5);
            snd("ambient.weather.thunder", 1, 0.6);
            shake(1.6, 2.2);
        }
        if (O == 490) bf(3);
        if (O == 530 && B.isAlive()) {
            B.smokePuff();
            B.discard();
        }
        if (O == 536) lf(5);
        if (O >= 580) {
            bu(true);
            return;
        }
        EvUtil.move(L, jn(uL, 0), fyaw);
        if (B.isAlive()) EvUtil.move(B, jn(uB, yB), fyaw);
    }

    /** bu(): se quita el boiled; el Locust te persigue (chase) o se va. */
    private void bu(boolean chase) {
        if (cur == this) cur = null;
        if (B.isAlive()) {
            B.smokePuff();
            B.discard();
        }
        if (!L.isAlive()) return;
        L.setProp("brazo", 0);
        ServerPlayer kt = null;
        double md = 1e9;
        for (ServerPlayer q : players()) {
            if (q.isCreative()) continue;
            double d = q.distanceTo(L);
            if (d < md) {
                md = d;
                kt = q;
            }
        }
        FieldProfile fp = FieldProfile.ALL.get("the_locust");
        if (!chase || kt == null || fp == null) {
            L.smokePuff();
            L.discard();
            return;
        }
        L.setProp("fase", 0);
        L.toChaser(fp, kt);
    }

    @Override
    void end() {
        bu(false);
    }
}
