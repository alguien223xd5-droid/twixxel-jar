package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/**
 * PELEA: EL CREADOR CONTRA EL VENDADO (pcv_creador + pcv_vendado; 7.6.6, main.js P53431-53575 y P54546-54590). Si un creador
 * (que no se esta yendo) y un vendado (griton/parpadeo/atras/imitador) estan a 48 bl o menos en el overworld, se quitan y en el
 * punto medio se monta una cinematica de 395 t (fases 0-9): el vendado grita (40 t), el Creador saluda "Hola" (75 t), el vendado
 * ataca y el Creador lo empuja (105-120 t), el vendado retrocede con crujidos (135 t), el Creador embiste (170 t), lo agarra y lo
 * levanta (178 t), lo golpea contra el suelo 3 veces (200-262 t), lo lanza 9.5 bl (268-284 t), cae en un charco (285 t), el
 * Creador saluda otra vez (295 t), el vendado desaparece (340 t) y el Creador se va (350 t). Los dos se colocan de lado,
 * perpendiculares al jugador mas cercano (a 72 bl).
 * Tambien con /twixxel event pcv_creador (delante de ti).
 */
public final class CreadorVsVendado extends GoreFight {
    private static final Set<String> VENDADOS = Set.of("vendado_griton", "vendado_parpadeo", "vendado_atras", "vendado_imitador");

    private StalkerEntity C, V;
    private double uc = -1.9, uv = 1.9, vy = 0, Lx = 1, Lz = 0;
    private float fyaw = 0;

    private CreadorVsVendado(ServerLevel l, Vec3 c) {
        super(l, c);
    }

    @Override
    double range() {
        return 72;
    }

    /** F(): punto en el eje L. */
    private Vec3 f(double u, double y) {
        return new Vec3(A.x + Lx * u, A.y + y, A.z + Lz * u);
    }

    /** et(): suelo bajo (x, y+6, z) con rayo hacia abajo (24 bl). */
    private static double suelo(ServerLevel l, double x, double y, double z) {
        int fy = (int) Math.floor(y);
        for (int i = fy + 6; i >= fy + 6 - 24; i--) if (EvUtil.solid(l, x, i, z)) return i + 1;
        return Math.floor(y);
    }

    /** rt(): quita el creador y el vendado y monta la pelea en el punto medio (o en c si se pasa). */
    static boolean start(ServerLevel l, Vec3 c, StalkerEntity creador, StalkerEntity vendado) {
        if (cur != null) return false;
        quita(creador);
        if (vendado != null && vendado.isAlive()) {
            vendado.smokePuff();
            quita(vendado);
        }
        CreadorVsVendado f = new CreadorVsVendado(l, c);
        for (ServerPlayer q : f.players()) {
            q.displayClientMessage(net.minecraft.network.chat.Component.literal(" "), true);
            q.connection.send(new net.minecraft.network.protocol.game.ClientboundClearTitlesPacket(true));
            q.removeEffect(MobEffects.DARKNESS);
            EvUtil.stop(q, "stalker.creador_chase");
            EvUtil.stop(q, "stalker.vendado_chase");
        }
        f.orient();
        f.yaw = f.fyaw;
        f.C = f.spawn("pcv_creador", f.f(f.uc, 0));
        f.V = f.spawn("pcv_vendado", f.f(f.uv, 0));
        if (f.C == null || f.V == null) {
            f.end();
            return false;
        }
        EvUtil.smoke(l, f.f(f.uc, 0), 4);
        EvUtil.smoke(l, f.f(f.uv, 0), 4);
        cur = f;
        return true;
    }

    /** Cada segundo (overworld): un creador y un vendado a 48 bl o menos. */
    static void autoCheck(MinecraftServer server) {
        if (otherFight()) return;
        ServerLevel l = server.getLevel(Level.OVERWORLD);
        if (l == null) return;
        for (StalkerEntity M : StalkerEntity.ACTIVE) {
            if (!M.isAlive() || M.isScripted() || M.level() != l || !"creador".equals(M.getDefId()) || M.fieldPhase() == 7) continue;
            for (StalkerEntity S : VendadoEvent.entities()) {
                if (!S.isAlive() || S.level() != l || !VENDADOS.contains(S.getDefId()) || S.distanceTo(M) > 48) continue;
                double x = (M.getX() + S.getX()) / 2, z = (M.getZ() + S.getZ()) / 2;
                Vec3 c = new Vec3(x, suelo(l, x, Math.max(M.getY(), S.getY()), z), z);
                start(l, c, M, S);
                return;
            }
        }
    }

    /** /twixxel event pcv_creador: la pelea delante de ti a unos 9 bl. */
    public static boolean command(ServerPlayer p) {
        if (otherFight()) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay una pelea" : "a fight is already running";
            return false;
        }
        Vec3 at = PeleaDesc.ahead(p, new int[]{9, 8, 10, 7, 12});
        if (at == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay suelo" : "no ground";
            return false;
        }
        return start(p.serverLevel(), at, null, null);
    }

    /** El eje L sigue al jugador mas cercano (de lado). */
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
        if (b != null && bd > 1.5) {
            fyaw = EvUtil.yawTo(A.x, A.z, b.getX(), b.getZ());
            double r = Math.toRadians(fyaw);
            Lx = Math.cos(r);
            Lz = Math.sin(r);
        }
    }

    private static double lerp(double a, double b, double k) {
        return a + (b - a) * Math.max(0, Math.min(1, k));
    }

    private static void fase(StalkerEntity e, int v) {
        if (e != null && e.isAlive()) e.setProp("fase", v);
    }

    private String hola() {
        return Lang.es() ? "stalker.peek_hola" : "stalker.peek_hi";
    }

    @Override
    void step() {
        final int S = this.t;
        if (C == null || !C.isAlive() || ((V == null || !V.isAlive()) && S < 330)) {
            end();
            return;
        }
        orient();
        if (S == 1) snd("stalker.vendado_huesos", 0.8, 0.7);
        if (S == 40) {
            fase(V, 1);
            snd("stalker.unknown_scream", 1, 1.25);
            snd("stalker.vendado_huesos", 1, 0.9);
            shake(0.7, 1.6);
        }
        if (S == 75) {
            fase(V, 0);
            fase(C, 1);
            snd(hola(), 1, 0.85);
        }
        if (S == 105) {
            fase(C, 0);
            fase(V, 2);
        }
        if (S >= 105 && S <= 113) uv = lerp(1.9, 0.9, (S - 105) / 8.0);
        if (S == 113) {
            fase(C, 2);
            snd("stalker.js_golpe", 1, 0.8);
            snd("stalker.pelea_golpe", 1, 1);
            shake(1.2, 0.4);
            blood("salpica", f(uc + 0.3, 1.4), new Vec3(-Lx, 0.4, -Lz), 0.8);
        }
        if (S >= 113 && S <= 120) uc = lerp(-1.9, -2.7, (S - 113) / 7.0);
        if (S == 135) {
            fase(V, 3);
            fase(C, 3);
            snd("stalker.vendado_huesos", 1, 0.75);
        }
        if (S == 137) snd("stalker.js_crack1", 1, 0.85);
        if (S == 147) snd("stalker.js_crack2", 1, 0.85);
        if (S == 157) snd("stalker.js_crack3", 1, 0.85);
        if (S >= 135 && S <= 151) uv = lerp(0.9, 1.7, (S - 135) / 16.0);
        if (S == 170) {
            fase(C, 4);
            snd("stalker.unknown_scream", 0.8, 0.6);
        }
        if (S >= 170 && S <= 178) uc = lerp(-2.7, 0.45, (S - 170) / 8.0);
        if (S == 178) {
            fase(C, 5);
            fase(V, 4);
            snd("stalker.js_golpe", 1, 0.6);
            snd("stalker.vendado_huesos", 1, 1.1);
            shake(1.6, 0.5);
        }
        if (S >= 178 && S < 200) {
            uv = uc + 0.9;
            vy = lerp(0, 1.15, (S - 178) / 10.0);
        }
        if (S == 200) {
            fase(C, 6);
            fase(V, 5);
        }
        if (S >= 200 && S < 262) {
            int J = (S - 200) % 20;
            uv = uc + (J >= 5 && J < 11 ? 1 : 0.9);
            vy = J < 5 ? 1.15 : J < 7 ? lerp(1.15, 0, (J - 5) / 2.0) : J < 11 ? 0 : lerp(0, 1.15, (J - 11) / 9.0);
            if (J == 7 && S < 260) {
                snd("stalker.pelea_golpe", 1, 0.8);
                snd("stalker.js_golpe", 1, 0.7);
                shake(2, 0.35);
                Vec3 ut = f(uv, 0.3);
                blood("salpica", ut, new Vec3(0, 1, 0), 1.1);
                blood("trozos", ut, new Vec3(Lx, 0.8, Lz), 0.8);
                level.sendParticles(ParticleTypes.EXPLOSION, ut.x, ut.y, ut.z, 1, 0, 0, 0, 0);
            }
        }
        if (S == 262) fase(C, 7);
        if (S == 268) {
            fase(V, 6);
            snd("stalker.unknown_scream", 1, 1.4);
        }
        if (S >= 268 && S <= 284) {
            double J = (S - 268) / 16.0;
            uv = lerp(uc + 0.9, 9.5, J);
            vy = 1.15 + Math.sin(J * Math.PI) * 3.2 - 1.15 * J;
        }
        if (S == 285) {
            fase(V, 7);
            vy = 0;
            snd("stalker.pelea_golpe", 1, 0.6);
            snd("stalker.vendado_huesos", 1, 0.6);
            shake(2.4, 0.5);
            blood("charco", f(uv, 0.05), new Vec3(0, 1, 0), 1.4);
        }
        if (S == 295) {
            fase(C, 8);
            snd(hola(), 1, 0.8);
        }
        if (S == 340) {
            EvUtil.smoke(level, f(uv, 0), 4);
            if (V.isAlive()) V.discard();
        }
        if (S == 350) fase(C, 9);
        if (S >= 395) {
            end();
            return;
        }
        EvUtil.move(C, f(uc, 0), fyaw);
        if (V.isAlive()) EvUtil.move(V, f(uv, vy), fyaw);
    }

    /** ft(): humo y se quitan los dos. */
    @Override
    void end() {
        if (cur == this) cur = null;
        for (StalkerEntity e : new StalkerEntity[]{C, V})
            if (e != null && e.isAlive()) {
                EvUtil.smoke(level, e.position(), 4);
                e.discard();
            }
    }
}
