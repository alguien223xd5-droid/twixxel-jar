package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * PELEA: LA CABRA CONTRA "NUESTRA DIVERSION" (pelea_sufrimiento + psuf_cabra + psuf_victima + psuf_parte; 7.6.6, main.js
 * twxPS_* L268:21, P60863-61225). La cabra en el ancla y el gigante a -9 bl. Voz diversion_voz y "Tu sufrimiento es nuestra
 * diversion". La victima ataca (50 t), la cabra embiste (60 t) y golpea (84/92/100/108/128/136 t), le arranca el brazo (117 t),
 * la pierna (145 t, cae), lo levanta (170 t), mas partes (205/240 t) y la cabeza (276 t, la cabra la sostiene en alto mientras
 * gotea); el cuerpo cae (292 t), la cabra ruge (295 t), "Eres el siguiente" a los 330 t y se acaba a los 440 t.
 * Empieza sola si hay una diversion y una cabra a 96 bl o menos (las quita), con el huevo pelea_sufrimiento o con
 * /twixxel event pelea_sufrimiento.
 */
public final class PeleaSufrimiento extends GoreFight {
    static final double KA = 9;
    private static final double[][] C = {{96.503, 17.994}, {94.743, -13.772}, {58.706, 10.203}, {58.756, -22.115}, {174.107, 1.659}};
    private static final int[] GOLPES = {84, 92, 100, 108, 128, 136};
    private static final int[][] PARTES = {{205, 0}, {240, 1}};
    private static final int FIN = 440;

    private int sin;
    private StalkerEntity cab;

    private PeleaSufrimiento(ServerLevel l, Vec3 anchor, ServerPlayer near) {
        super(l, anchor, near, KA);
    }

    private static String texto() {
        return Lang.es() ? "\u00a74Tu sufrimiento es nuestra diversi\u00f3n" : "\u00a74Your suffering is our fun";
    }

    /** twxPS_Inicia(): arma la pelea en e (quita la cabra y la diversion reales si se pasan). */
    static boolean start(ServerLevel l, Vec3 e, StalkerEntity goat, StalkerEntity diversion) {
        if (cur != null) return false;
        ServerPlayer near = nearestAny(l, e);
        if (near == null) return false;
        PeleaSufrimiento f = new PeleaSufrimiento(l, e, near);
        quita(goat);
        quita(diversion);
        Actor g = f.actor("G", "psuf_cabra", 0, 0, 0);
        Integer gu = EvUtil.ground(l, e.x + f.Rx * -KA, e.z + f.Rz * -KA, e.y);
        Actor v = f.actor("V", "psuf_victima", -KA, gu != null ? gu - e.y : 0, -0.2);
        if (g.e == null || v.e == null) {
            f.end();
            return false;
        }
        f.fase("G", 1);
        f.fase("V", 1);
        f.place("G");
        f.place("V");
        f.boom(f.sr(0, 0, 0), 3);
        f.boom(f.sr(-KA, v.h, 0), 4);
        boolean es = Lang.es();
        for (ServerPlayer q : f.players()) {
            EvUtil.play(q, es ? "stalker.diversion_voz_es" : "stalker.diversion_voz_en", 1f, 1f);
            q.displayClientMessage(net.minecraft.network.chat.Component.literal(texto()), true);
        }
        cur = f;
        return true;
    }

    /** Cada segundo: si hay una diversion y una cabra (de verdad, no titeres) a 96 bl, pelean. */
    static void autoCheck(MinecraftServer server) {
        if (otherFight()) return;
        for (StalkerEntity d : StalkerEntity.ACTIVE) {
            if (!d.isAlive() || d.isScripted() || !"stalker_diversion".equals(d.getDefId()) || !(d.level() instanceof ServerLevel l)) continue;
            for (StalkerEntity g : StalkerEntity.ACTIVE) {
                if (!g.isAlive() || g.isScripted() || g.level() != l || !"stalker_goat".equals(g.getDefId()) || g.distanceTo(d) > RANGE) continue;
                Integer y = EvUtil.ground(l, g.getX(), g.getZ(), g.getY());
                start(l, new Vec3(g.getX(), y != null ? y : g.getY(), g.getZ()), g, d);
                return;
            }
        }
    }

    /** /twixxel event pelea_sufrimiento: delante de ti a unos 18 bl (o al azar a 12-16). */
    public static boolean command(ServerPlayer p) {
        if (otherFight()) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay una pelea" : "a fight is already running";
            return false;
        }
        Vec3 at = PeleaDesc.ahead(p, new int[]{18, 16, 20, 14, 22});
        if (at == null) at = PeleaDesc.around(p);
        if (at == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay suelo" : "no ground";
            return false;
        }
        return start(p.serverLevel(), at, null, null);
    }

    // ------------------------------------------------------------------ escena

    /** twxPS_Parte(): arranca la parte i (0-3 brazos/piernas, 4 la cabeza); quieta = no sale volando (la cabeza). */
    private StalkerEntity parte(int i, boolean quieta) {
        Actor v = a.get("V");
        if (v == null || v.e == null || !v.e.isAlive()) return null;
        sin |= 1 << i;
        v.e.setProp("sin", sin);
        Vec3 p = sr(v.s - C[i][1] / 16, v.h + C[i][0] / 16, v.d);
        StalkerEntity e = spawn("psuf_parte", p);
        if (e == null) return null;
        e.setProp("parte", i);
        if (!quieta) {
            double c = (i % 2 == 0 ? 1 : -1) * 0.12;
            fly(e, p, -Rx * (0.3 + RND.nextDouble() * 0.12) + vx * c, 0.45 + RND.nextDouble() * 0.15, -Rz * (0.3 + RND.nextDouble() * 0.12) + vz * c);
        }
        blood("chorro", p, new Vec3(-Rx * 0.6, 0.8, -Rz * 0.6), 1.5);
        blood("trozos", p, new Vec3(-Rx * 0.5, 1, -Rz * 0.5), 1.2);
        blood("salpica", p, new Vec3(-Rx * 0.3, 0.5, -Rz * 0.3), 1.3);
        snd("stalker.pelea_desgarro", 1, 0.9 + RND.nextDouble() * 0.2);
        snd("stalker.run_crack_" + (1 + i % 3), 0.9, 1);
        snd("stalker.unknown_scream", 1.2, 0.7 + i * 0.06);
        shake(0.4, 0.3);
        return e;
    }

    /** twxPS_Golpe(): golpe con sangre a la altura y del gigante. */
    private void golpe(double y) {
        Actor v = a.get("V");
        snd("mob.warden.attack_impact", 0.8, 1);
        snd("stalker.pelea_golpe", 1, 0.9 + RND.nextDouble() * 0.2);
        blood("salpica", sr(v.s, v.h + y, 0), new Vec3(-Rx * 0.4, 0.5, -Rz * 0.4), 1.1);
        shake(0.2, 0.2);
    }

    private void vfase(int f) {
        fase("V", f);
    }

    @Override
    void step() {
        final int e = t;
        Actor g = a.get("G"), v = a.get("V");
        physics(0.2, 0.1, 0, 1);
        if (e % 20 == 0 && e <= 60) for (ServerPlayer q : players()) q.displayClientMessage(net.minecraft.network.chat.Component.literal(texto()), true);
        if (e == 8) {
            snd("mob.ravager.roar", 0.7, 1);
            snd("stalker.arriba_grito", 1, 0.85);
        }
        if (e == 40) fase("G", 2);
        if (e == 50) {
            vfase(3);                                            // la victima ataca
            snd("stalker.unknown_scream", 1.2, 0.7);
        }
        if (e > 50 && e <= 80 && v != null) {
            v.s = -KA + (e - 50) * 0.05;
            place("V");
        }
        if (e == 60) {
            fase("G", 3);                                        // embiste
            snd("mob.ravager.roar", 0.7, 1);
        }
        if (e > 60 && e <= 78 && g != null) {
            g.s = -(e - 60) * 0.185;
            place("G");
        }
        if (e == 80) fase("G", 4);
        if (v != null) for (int gt : GOLPES) if (e == gt) golpe(2.5);
        if (e == 112) fase("G", 6);
        if (e == 117) parte(2, false);
        if (e == 124) fase("G", 4);
        if (e == 140) fase("G", 6);
        if (e == 145 && v != null) {
            parte(3, false);
            vfase(5);                                            // cae
        }
        if (e > 145 && e <= 153 && v != null) {
            double k = (e - 145) / 8.0;
            v.h = v.h0 - 6.7 * k * k;
            place("V");
        }
        if (e == 153 && v != null) {
            snd("mob.slime.big", 1, 0.6);
            snd("stalker.pelea_golpe", 1, 0.7);
            snd("stalker.unknown_scream", 1.3, 0.6);
            blood("salpica", sr(v.s, v.h0 + 0.3, 0), new Vec3(0, 0.7, 0), 1.5);
            shake(0.7, 0.5);
        }
        if (e == 156) fase("G", 4);
        if (e == 170) {
            fase("G", 5);                                        // lo levanta
            vfase(4);
            snd("mob.ravager.bite", 0.8, 1);
        }
        if (e > 170 && e <= 185 && v != null) {
            double k = (e - 170) / 15.0;
            v.s += ((g != null ? g.s : 0) - 5.1 - v.s) * k;
            v.h = v.h0 - 6.7 + 3.6 * k;
            place("V");
        }
        if (e > 153 && e < 282 && v != null && e % 4 == 0) blood("gota", sr(v.s, v.h + 7.1, 0), Vec3.ZERO, 1.1);
        for (int[] pt : PARTES) {
            if (e == pt[0] - 6) fase("G", 6);
            if (e == pt[0]) parte(pt[1], false);
            if (e == pt[0] + 18) fase("G", 5);
        }
        if (e == 270) {
            fase("G", 6);
            snd("stalker.unknown_scream", 1.4, 0.6);
        }
        if (e == 276 && v != null) {                             // la cabeza
            cab = parte(4, true);
            if (cab != null) extra.add(cab);
            snd("mob.zombie.woodbreak", 1, 0.5);
            snd("stalker.run_crack_1", 1.2, 0.6);
            snd("mob.warden.attack_impact", 1, 0.7);
            Vec3 p = sr(v.s, v.h + 9.8, 0);
            blood("chorro", p, new Vec3(0, 1.3, 0), 1.8);
            blood("chorro", p, new Vec3(-Rx * 0.5, 1, -Rz * 0.5), 1.5);
            blood("salpica", p, new Vec3(0, 0.8, 0), 1.5);
            shake(0.7, 0.6);
        }
        if (e >= 282 && e < 292 && v != null) {                // el cuerpo cae
            double k = (e - 282) / 10.0;
            v.h = v.h0 - 3.1 - 3.85 * k * k;
            v.s -= 0.1;
            place("V");
        }
        if (e == 283) vfase(6);
        if (e == 292 && v != null) {
            snd("mob.slime.big", 0.8, 0.8);
            snd("stalker.pelea_golpe", 0.9, 0.8);
            blood("charco", sr(v.s, v.h0 + 0.05, 0), Vec3.ZERO, 2);
            blood("salpica", sr(v.s, v.h0 + 0.3, 0), new Vec3(0, 0.6, 0), 1.4);
            shake(0.5, 0.4);
        }
        if (e >= 292 && e % 6 == 0 && v != null) blood("gota", sr(v.s + (RND.nextDouble() - 0.5) * 3, v.h0 + 0.2, 0), Vec3.ZERO, 1);
        if (e == 295) {
            fase("G", 7);                                        // levanta la cabeza y ruge
            snd("mob.ravager.roar", 0.8, 0.8);
            snd("stalker.arriba_grito", 1.4, 0.7);
        }
        if (cab != null && cab.isAlive() && e > 276 && e < 440) {
            double gs = g != null ? g.s : 0;
            double k = Math.min(1, Math.max(0, (e - 295) / 20.0));
            k = k * k * (3 - 2 * k);
            Vec3 c = sr(gs - 5.1 + k * 5.96, 7.2 + k * 1.1, 0.3 + k * 0.5);
            EvUtil.move(cab, c, yaw);
            if (e % 2 == 0) blood("gota", new Vec3(c.x, c.y - 0.6, c.z), Vec3.ZERO, 1.1);
            if (e % 10 == 0) blood("chorro", new Vec3(c.x, c.y - 0.7, c.z), new Vec3(0, -0.4, 0), 0.9);
            if (e % 8 == 0) blood("charco", new Vec3(c.x, A.y + 0.05, c.z), Vec3.ZERO, 0.6);
        }
        if (e == 330) siguiente();
        if (e >= FIN) end();
    }
}
