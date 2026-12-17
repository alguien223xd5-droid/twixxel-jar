package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * PELEA: LA CABRA CONTRA EL DESCONOCIDO (pelea_desc + pdesc_goat + pdesc_goatevil + pdesc_unknown + pdesc_limb; 7.6.6,
 * main.js `let Is=null` L132:23524, P54596-54898). La cabra en el ancla y el Desconocido a -6 bl en el eje. A los 12 t gritan,
 * a los 85 t la cabra se convierte en la cabra malvada (explosion, rugido de warden), a los 136 t lo agarra y le arranca los
 * 4 miembros (165/195/225/255 t, pdesc_limb vuela y el cuerpo pierde partes por la prop sin), lo tira a los 300 t, ruge a los 320,
 * "Eres el siguiente" a los 360 y se acaba a los 430 t.
 * Sale con el 10 % de las apariciones naturales de la cabra (qit: la cabra aparece y 30 t despues empieza la pelea), con el
 * huevo pelea_desc, con /twixxel event pelea_desc y cada 90 min (la rotacion fija del addon, aqui un reloj del programador).
 */
public final class PeleaDesc extends GoreFight {
    public static final double CHANCE = 0.10;
    static final double KA = 6;
    private static final double[][] UIT = {{1.18, -0.28}, {1.19, 0.3}, {0.63, -0.19}, {0.64, 0.13}};   // cy, cz de cada miembro
    private static final int[][] LIMBS = {{165, 0}, {195, 1}, {225, 2}, {255, 3}};
    private static final int FIN = 430, GOAT_DELAY = 30;

    private int mag;

    private PeleaDesc(ServerLevel l, Vec3 anchor, ServerPlayer near) {
        super(l, anchor, near, KA);
    }

    // ------------------------------------------------------------------ inicio

    /** XN(): arma la pelea en e (quita la cabra y el Desconocido reales si se pasan). */
    static boolean start(ServerLevel l, Vec3 e, StalkerEntity goat, StalkerEntity unknown) {
        if (cur != null) return false;
        ServerPlayer near = nearestAny(l, e);
        if (near == null) return false;
        PeleaDesc f = new PeleaDesc(l, e, near);
        quita(goat);
        quita(unknown);
        Actor g = f.actor("G", "pdesc_goat", 0, 0, 0);
        Integer gu = EvUtil.ground(l, e.x + f.Rx * -KA, e.z + f.Rz * -KA, e.y);
        Actor u = f.actor("U", "pdesc_unknown", -KA, gu != null ? gu - e.y : 0, -0.2);
        if (g.e == null || u.e == null) {
            f.end();
            return false;
        }
        f.fase("G", 1);
        f.fase("U", 1);
        f.place("G");
        f.place("U");
        f.boom(f.sr(0, 0, 0), 3);
        f.boom(f.sr(-KA, u.h, 0), 3);
        cur = f;
        return true;
    }

    // la cabra que aparece 30 t antes (qit del addon)
    private static StalkerEntity pendGoat;
    private static int pendT;

    static boolean pending() {
        return pendGoat != null;
    }

    static void clearPending() {
        pendGoat = null;
    }

    static void tickPending(MinecraftServer server) {
        StalkerEntity g = pendGoat;
        if (g == null) return;
        if (!g.isAlive()) {
            pendGoat = null;
            return;
        }
        if (--pendT > 0) return;
        pendGoat = null;
        ServerLevel l = (ServerLevel) g.level();
        Vec3 at = g.position();
        StalkerEntity un = unknownNear(l, at);
        if (un != null) {                                   // si el Desconocido te esta persiguiendo, la pelea es junto a el
            Vec3 o = un.position();
            at = new Vec3(o.x + (at.x > o.x ? KA : -KA) * 0.5, o.y, o.z);
        }
        if (!start(l, at, g, un)) g.discard();
    }

    private static StalkerEntity unknownNear(ServerLevel l, Vec3 at) {
        for (StalkerEntity e : StalkerEntity.ACTIVE)
            if (e.isAlive() && !e.isScripted() && e.level() == l && "stalker_unknown".equals(e.getDefId())
                    && Math.hypot(e.getX() - at.x, e.getZ() - at.z) < RANGE) return e;
        return null;
    }

    /** 10 % de las apariciones naturales de la cabra: la cabra aparece delante y a los 30 t empieza la pelea. */
    public static boolean fromGoatSpawn(ServerPlayer p, int[] dists) {
        if (otherFight()) return false;
        ServerLevel l = p.serverLevel();
        Vec3 look = p.getLookAngle();
        double len = Math.hypot(look.x, look.z);
        if (len < 1e-4) return false;
        for (int d : dists) {
            double x = p.getX() + look.x / len * d, z = p.getZ() + look.z / len * d;
            Integer y = SpawnHelper.groundY(l, x, z, p.getY());
            if (y == null) continue;
            StalkerEntity g = SpawnHelper.createScripted(l, "stalker_goat", new Vec3(x, y, z), EvUtil.yawTo(x, z, p.getX(), p.getZ()));
            if (g == null) return false;
            g.noCulling = true;
            g.setProp("fase", 0);
            GoatBedEvent.alto(g);
            l.sendParticles(ParticleTypes.LARGE_SMOKE, x, y + 1.5, z, 20, .4, 1, .4, .02);
            pendGoat = g;
            pendT = GOAT_DELAY;
            return true;
        }
        return false;
    }

    /** Suelo como el de la rotacion del addon: de y+6 a y-8 (bloque solido con 2 de aire encima). */
    private static Integer suelo(ServerLevel l, double x, double z, double y) {
        int fy = (int) Math.floor(y);
        for (int i = fy + 6; i >= fy - 8; i--) if (EvUtil.standAt(l, x, i + 1, z)) return i + 1;
        return null;
    }

    /** Sitio al azar a 12-16 bl (la rotacion del addon pone el huevo asi). */
    static Vec3 around(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        for (int i = 0; i < 10; i++) {
            double ang = RND.nextDouble() * Math.PI * 2, r = 12 + RND.nextDouble() * 4;
            double x = p.getX() + Math.cos(ang) * r, z = p.getZ() + Math.sin(ang) * r;
            Integer y = suelo(l, x, z, p.getY());
            if (y != null) return new Vec3(Math.floor(x) + 0.5, y, Math.floor(z) + 0.5);
        }
        return null;
    }

    /** Programador (cada 90 min, como la rotacion fija): overworld, supervivencia. */
    public static boolean natural(ServerPlayer p) {
        if (otherFight() || p.isCreative() || p.isSpectator() || p.level().dimension() != Level.OVERWORLD) return false;
        Vec3 at = around(p);
        return at != null && start(p.serverLevel(), at, null, null);
    }

    /** /twixxel event pelea_desc: delante de ti a unos 14 bl (o al azar a 12-16). */
    public static boolean command(ServerPlayer p) {
        if (otherFight()) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay una pelea" : "a fight is already running";
            return false;
        }
        Vec3 at = ahead(p, new int[]{14, 12, 16, 10, 18});
        if (at == null) at = around(p);
        if (at == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay suelo" : "no ground";
            return false;
        }
        return start(p.serverLevel(), at, null, null);
    }

    static Vec3 ahead(ServerPlayer p, int[] dists) {
        Vec3 look = p.getLookAngle();
        double len = Math.hypot(look.x, look.z);
        if (len < 1e-4) return null;
        for (int d : dists) {
            double x = p.getX() + look.x / len * d, z = p.getZ() + look.z / len * d;
            Integer y = SpawnHelper.groundY(p.serverLevel(), x, z, p.getY());
            if (y != null) return new Vec3(x, y, z);
        }
        return null;
    }

    // ------------------------------------------------------------------ escena

    /** Wit(): arranca el miembro i (0 brazo der, 1 brazo izq, 2 pierna der, 3 pierna izq) y sale volando. */
    private void arranca(int i) {
        Actor u = a.get("U");
        if (u == null || u.e == null || !u.e.isAlive()) return;
        mag |= 1 << i;
        u.e.setProp("sin", mag);
        Vec3 r = sr(u.s - UIT[i][1], u.h + UIT[i][0] - 0.25, u.d);
        StalkerEntity limb = spawn("pdesc_limb", r);
        if (limb != null) {
            limb.setProp("parte", i);
            double c = (i % 2 == 0 ? 1 : -1) * 0.12;
            fly(limb, r, -Rx * (0.28 + RND.nextDouble() * 0.12) + vx * c, 0.42 + RND.nextDouble() * 0.15, -Rz * (0.28 + RND.nextDouble() * 0.12) + vz * c);
        }
        Vec3 p = sr(u.s, u.h + (i < 2 ? 1.6 : 1.1), u.d + 0.25);
        blood("chorro", p, new Vec3(-Rx * 0.6, 0.8, -Rz * 0.6), 1.2);
        blood("trozos", p, new Vec3(-Rx * 0.5, 1, -Rz * 0.5), 1);
        blood("salpica", p, new Vec3(-Rx * 0.3, 0.5, -Rz * 0.3), 1);
        snd("stalker.pelea_desgarro", 1, 0.9 + RND.nextDouble() * 0.2);
        snd("stalker.run_crack_" + (1 + i % 3), 0.9, 1);
        snd("stalker.unknown_scream", 1.2, 1.1 + i * 0.08);
        shake(0.35, 0.3);
    }

    @Override
    void step() {
        final int e = t;
        Actor u = a.get("U");
        physics(0, 0, 0.6, 0.7);
        if (e == 12) {
            fase("U", 2);
            fase("G", 2);
            snd("stalker.unknown_scream", 1.2, 1);
            snd("mob.ravager.roar", 0.6, 1.2);
        }
        if (e == 20) snd("stalker.arriba_grito", 1, 0.85);
        if (e == 55) {
            fase("G", 3);                                        // se transforma
            snd("stalker.run_crack_1", 1, 0.8);
            shake(0.25, 2.2);
        }
        if (e == 62) snd("stalker.run_crack_2", 1, 0.7);
        if (e == 70) snd("stalker.run_crack_3", 1, 0.6);
        if (e == 76) snd("mob.zombie.woodbreak", 0.8, 0.6);
        Actor g = a.get("G");
        if (e == 85 && g != null && g.e != null && g.e.isAlive()) {   // la cabra pasa a ser la cabra malvada
            Vec3 p = sr(0, 0, 0);
            boom(p, 6);
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, p.x, p.y + 2, p.z, 1, 0, 0, 0, 0);
            g.e.discard();
            a.remove("G");
            Actor ng = actor("G", "pdesc_goatevil", 0, 0, 0);
            if (ng.e != null) ng.e.setProp("fase", 1);
            place("G");
            snd("mob.warden.roar", 1, 0.7);
            snd("mob.ravager.roar", 0.6, 1);
            shake(0.6, 1);
        }
        g = a.get("G");
        if (e == 100) {
            fase("G", 2);
            snd("mob.ravager.roar", 0.5, 1);
            snd("stalker.arriba_grito", 1.3, 0.75);
        }
        if (e == 122) {
            fase("U", 3);                                        // el Desconocido ataca
            snd("stalker.unknown_scream", 1.1, 1);
        }
        if (e >= 122 && e < 134 && u != null) {
            u.s = -KA + (e - 122) * 0.12;
            place("U");
        }
        if (e == 128) {
            fase("G", 3);                                        // embiste
            snd("mob.ravager.step", 0.7, 1);
        }
        if (e >= 128 && e < 136 && g != null) {
            g.s = -(e - 128) * 0.28;
            place("G");
        }
        if (e == 136 && u != null) {                             // lo agarra
            fase("G", 4);
            fase("U", 4);
            snd("mob.warden.attack_impact", 0.8, 1);
            snd("stalker.pelea_golpe", 1, 1);
            blood("salpica", sr(u.s, u.h + 1.4, 0.3), new Vec3(-Rx * 0.4, 0.6, -Rz * 0.4), 1);
        }
        if (e >= 136 && e < 150 && u != null && g != null) {   // lo levanta
            double k = (e - 136) / 14.0;
            u.h = u.h0 + 1.6 * k;
            u.s = g.s - 2.5;
            place("U");
        }
        if (e == 150) snd("mob.ravager.bite", 0.8, 1);
        for (int[] lb : LIMBS) {
            if (e == lb[0] - 8) fase("G", 5);
            if (e == lb[0]) arranca(lb[1]);
            if (e == lb[0] + 22) fase("G", 4);
        }
        if (e >= 150 && e < 285 && u != null && e % 4 == 0) blood("gota", sr(u.s, u.h + 1, 0.3), Vec3.ZERO, 1);
        if (e == 285) {
            fase("G", 6);                                        // lo lanza
            snd("mob.ravager.roar", 0.6, 0.9);
        }
        if (e >= 290 && e < 300 && u != null && g != null) {
            double k = (e - 290) / 10.0;
            u.h = u.h0 + 1.6 * (1 - k);
            u.s = g.s - 2.5 - k * 1.5;
            place("U");
        }
        if (e == 300 && u != null) {                             // cae al suelo
            fase("U", 5);
            snd("mob.slime.big", 0.8, 0.8);
            snd("stalker.pelea_golpe", 0.9, 0.8);
            blood("charco", sr(u.s, u.h0 + 0.05, 0), Vec3.ZERO, 1.6);
            blood("salpica", sr(u.s, u.h0 + 0.3, 0), new Vec3(0, 0.6, 0), 1.2);
            shake(0.5, 0.4);
        }
        if (e == 320) {
            fase("G", 7);                                        // victoria
            snd("mob.ravager.roar", 0.7, 0.8);
            snd("stalker.arriba_grito", 1.4, 0.7);
        }
        if (e == 360) siguiente();
        if (e >= FIN) end();
    }
}
