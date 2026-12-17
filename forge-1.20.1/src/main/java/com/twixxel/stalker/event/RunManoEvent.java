package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * RUN QUE METE LA MANO (stalker_run_mano + _brazo + _doblada + _seg, 7.6.6, main.js P57019-57810, const H0).
 * Estando dentro de casa con una ventana 2x1 junto a una puerta (a 1-3 bloques de pared). Espera (max 2400 t) por fuera
 * de la ventana. Si miras la ventana o te acercas a 8 bl: sube (asomandome, 20 t), abre la puerta a los 50 t y a los 60 t
 * se le tuerce el cuello (cambia a _doblada, puertas_crack) y estira el brazo por la puerta hasta los 330 t. Si estas a
 * 2 bl del brazo te agarra: acostado, camara en 1a persona, te arrastra por la puerta (0.045 bl/t) mientras el brazo se
 * estira con segmentos cada 1.5 bl; al sacarte -> jumpscare del RUN. Otro jugador te suelta con 4 golpes a la mano.
 * A los 413 t (o al soltarte) -> RUN normal desde dentro. No deja acercarse a menos de 2 bl de la ventana o la puerta.
 * Natural 10-20 min (clave "run_mano"). /twixxel event y el huevo arrancan ya asomandose; sin ventana, delante de ti.
 */
public final class RunManoEvent {
    public static final String ID = "stalker_run_mano", BRAZO = "stalker_run_mano_brazo", DOBLADA = "stalker_run_mano_doblada", SEG = "stalker_run_mano_seg";
    private static final String S_CRACK = "stalker.puertas_crack", S_ASOMA = "stalker.asomandome";
    private static final int FIN = 413, SUBE = 20, ABRE = 50, CUELLO = 60, BRAZO_FIN = 330, ESPERA = 2400, GRAB_LIFT_T = 8, HITS = 4;
    private static final double FACE_IN = 0.12, ARM_LEN = 2.25, ARM_OUT = 0.8, NO_ACERCAR = 2, CERCA = 8, MIRA = 0.75, GRAB = 2, ANG = 55,
            DRAG = 0.045, LIFT = 0.45;

    /** Ventana + puerta (wct del addon). ax = 1 si la ventana va a lo largo de X. */
    private static final class Setup {
        int ax, P, S, g, y, yd;
        double fx, fz, J;
        Vec3 win, mid;
        List<BlockPos> doors = new ArrayList<>();
    }

    private static final class Grab {
        UUID pid;
        int t, hits, k;
        List<Vec3> path;
        Vec3 from, start, A, pos;
    }

    private static final class Scene {
        ServerLevel level;
        UUID playerId;
        Setup F;
        StalkerEntity e, h;
        BrazoSeg segs;
        String phase = "wait";
        int t, pt, flipVotes;
        float yawIn, handYaw;
        Double lyaw;
        Vec3 face, D, inside;
        int lx, lz;
        double u = Double.NaN;
        boolean bent, demo;
        Grab g;
        final Map<UUID, Vec3> lastOk = new HashMap<>();
    }

    private static Scene sc;

    public static boolean active() {
        return sc != null;
    }

    // ------------------------------------------------------------------ bloques
    private static String path(BlockState s) {
        var k = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        return k == null ? "" : k.getPath();
    }

    /** Pr() del addon: cristal, panel, rejas o valla. */
    static boolean glass(BlockState s) {
        String id = path(s);
        return id.equals("glass") || id.equals("glass_pane") || id.equals("tinted_glass") || id.endsWith("_stained_glass") || id.endsWith("_stained_glass_pane")
                || id.endsWith("_fence") || id.endsWith("_bars");
    }

    /** ue() del addon: no aire ni liquido. */
    static boolean ue(BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty();
    }

    private static BlockState bs(ServerLevel l, int[] c) {
        return l.getBlockState(new BlockPos(c[0], c[1], c[2]));
    }

    /** Rs() del addon: altura donde pararse en (x,z) cerca de y (suelo solido, 2 de aire). */
    static Integer rs(ServerLevel l, double x, int y, double z, int[] offs) {
        for (int a : offs) {
            int i = y + a;
            if (ue(EvUtil.bs(l, x, i - 1, z)) && !ue(EvUtil.bs(l, x, i, z)) && !ue(EvUtil.bs(l, x, i + 1, z))) return i;
        }
        return null;
    }

    private static Setup find(ServerLevel l, Vec3 n) {
        int o = (int) Math.floor(n.x), r = (int) Math.floor(n.y), a = (int) Math.floor(n.z);
        Map<Long, Character> cls = new HashMap<>();                     // 'w' ventana, 'd' puerta (mitad de abajo)
        List<BlockPos> wins = new ArrayList<>();
        for (int dx = -12; dx <= 12; dx++)
            for (int dz = -12; dz <= 12; dz++)
                for (int dy = -4; dy <= 5; dy++) {
                    BlockPos q = new BlockPos(o + dx, r + dy, a + dz);
                    BlockState s = l.getBlockState(q);
                    if (s.isAir()) continue;
                    if (glass(s)) {
                        cls.put(q.asLong(), 'w');
                        wins.add(q);
                    } else if (s.getBlock() instanceof DoorBlock) cls.put(q.asLong(), s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? 'd' : 'u');
                }
        Setup best = null;
        double bestScore = 1e9;
        for (BlockPos wp : wins) {
            int m = wp.getX(), _y = wp.getY(), gz = wp.getZ();
            for (int x : new int[]{1, 0}) {
                final int fm = m, fg = gz;
                java.util.function.BiFunction<Integer, Integer, int[]> w = (Z, Y) -> x == 1 ? new int[]{Z, Y, fg} : new int[]{fm, Y, Z};
                java.util.function.BiPredicate<Integer, Integer> s = (Z, Y) -> {
                    int[] c = w.apply(Z, Y);
                    return Character.valueOf('w').equals(cls.get(BlockPos.asLong(c[0], c[1], c[2])));
                };
                java.util.function.BiPredicate<Integer, Integer> f = (Z, Y) -> {
                    int[] c = w.apply(Z, Y);
                    return Character.valueOf('d').equals(cls.get(BlockPos.asLong(c[0], c[1], c[2])));
                };
                java.util.function.BiPredicate<Integer, Integer> so = (Z, Y) -> ue(bs(l, w.apply(Z, Y)));
                int b = x == 1 ? m : gz;
                if (!s.test(b + 1, _y) || s.test(b - 1, _y) || s.test(b + 2, _y) || s.test(b, _y + 1) || s.test(b + 1, _y + 1) || s.test(b, _y - 1) || s.test(b + 1, _y - 1)
                        || !so.test(b, _y - 1) || !so.test(b + 1, _y - 1) || !so.test(b, _y + 1) || !so.test(b + 1, _y + 1)) continue;
                int A = x == 1 ? gz : m;
                double N = x == 1 ? b + 1 : A + 0.5, V = x == 1 ? A + 0.5 : b + 1;
                double D = x == 1 ? 0 : 1, C = x == 1 ? 1 : 0;
                if ((n.x - N) * D + (n.z - V) * C < 0) {
                    D = -D;
                    C = -C;
                }
                double j = Math.hypot(n.x - N, n.z - V);
                if (j < 2.5) continue;
                for (int Z : new int[]{1, -1})
                    for (int Y : new int[]{1, 2, 3})
                        for (int T = -3; T <= 0; T++) {
                            int H = _y + T, W = Z > 0 ? b - 1 - Y : b + 2 + Y;
                            if (!f.test(W, H)) continue;
                            boolean ok = true;
                            for (int Q = 1; Q <= Y && ok; Q++) {
                                int Jc = W + Z * Q;
                                if (!so.test(Jc, H) || !so.test(Jc, H + 1)) ok = false;
                            }
                            if (!ok) continue;
                            int U = W - Z;
                            boolean et = f.test(U, H);
                            int rt = Math.min(W, et ? U : W), ft = Math.max(W, et ? U : W) + 1;
                            double pt = (rt + ft) / 2.0;
                            double X = j + Math.abs(T + 1) + (et ? 0 : 2) + (Y == 1 ? 3 : 0);
                            if (best != null && X >= bestScore) continue;
                            Setup st = new Setup();
                            st.ax = x;
                            st.P = A;
                            st.fx = D;
                            st.fz = C;
                            st.S = Z;
                            st.g = Y;
                            st.y = _y;
                            st.yd = H;
                            st.J = Z > 0 ? W + 1 : W;
                            st.win = new Vec3(N, _y, V);
                            int[] d0 = w.apply(W, H);
                            st.doors.add(new BlockPos(d0[0], d0[1], d0[2]));
                            if (et) {
                                int[] d1 = w.apply(U, H);
                                st.doors.add(new BlockPos(d1[0], d1[1], d1[2]));
                            }
                            st.mid = x == 1 ? new Vec3(pt, H, A + 0.5) : new Vec3(A + 0.5, H, pt);
                            best = st;
                            bestScore = X;
                        }
            }
        }
        return best;
    }

    /** Ict(): sin ventana, se muestra 4.5 bl delante de ti (sin puertas). */
    private static Setup demo(ServerPlayer t) {
        Vec3 n = t.position(), o = t.getLookAngle();
        int r = Math.abs(o.z) >= Math.abs(o.x) ? 1 : 0;
        int a = r == 1 ? 0 : (o.x < 0 ? -1 : 1), i = r == 1 ? (o.z < 0 ? -1 : 1) : 0;
        int l = (int) Math.floor(n.y);
        int f = (int) Math.floor(r == 1 ? n.z + i * 4.5 : n.x + a * 4.5);
        int u = r == 1 ? (int) Math.floor(n.x) + 1 : (int) Math.floor(n.z) + 1;
        Setup d = new Setup();
        d.ax = r;
        d.P = f;
        d.fx = -a;
        d.fz = -i;
        d.S = 1;
        d.g = 2;
        d.y = l + 1;
        d.yd = l;
        d.J = u - 2;
        d.win = r == 1 ? new Vec3(u + 0.5, l + 1, f + 0.5) : new Vec3(f + 0.5, l + 1, u + 0.5);
        d.mid = r == 1 ? new Vec3(u - 3, l, f + 0.5) : new Vec3(f + 0.5, l, u - 3);
        return d;
    }

    // ------------------------------------------------------------------ geometria
    private static float ge(double x, double z) {
        return (float) (Math.atan2(-x, z) * 180 / Math.PI);
    }

    /** g9(): cara, direccion del brazo y punto de dentro segun el lado. */
    private static void layout(Scene t) {
        Setup n = t.F;
        t.yawIn = ge(n.fx, n.fz);
        t.face = new Vec3(n.win.x - n.fx * FACE_IN, n.win.y, n.win.z - n.fz * FACE_IN);
        t.lx = n.ax == 1 ? 1 : 0;
        t.lz = n.ax == 1 ? 0 : 1;
        double o = Math.cos(Math.toRadians(ANG)), r = Math.sin(Math.toRadians(ANG));
        t.D = new Vec3(-n.S * t.lx * o + n.fx * r, 0, -n.S * t.lz * o + n.fz * r);
        t.handYaw = ge(t.D.z, -t.D.x);
        t.inside = null;
        for (double a : new double[]{1.5, 2.5, 1}) {
            double i = n.mid.x + n.fx * a, c = n.mid.z + n.fz * a;
            Integer s = rs(t.level, i, (int) Math.floor(n.mid.y), c, new int[]{0, 1, -1, -2});
            if (s != null) {
                t.inside = new Vec3(i, s, c);
                break;
            }
        }
        if (t.inside == null) t.inside = new Vec3(n.mid.x + n.fx * 1.5, n.mid.y, n.mid.z + n.fz * 1.5);
    }

    /** s_(): punto del brazo a e bl desde el borde de la puerta. */
    private static Vec3 arm(Scene t, double e) {
        Setup n = t.F;
        double ox = n.ax == 1 ? n.J : n.P + 0.5, oz = n.ax == 1 ? n.P + 0.5 : n.J;
        return new Vec3(ox + t.D.x * e, n.yd + 1, oz + t.D.z * e);
    }

    /** V0(): la cara sube (e 0..1) y gira hacia el jugador (max 55 grados). */
    private static void face(Scene t, double e, ServerPlayer n) {
        float o = t.yawIn;
        if (n != null) {
            double i = Math.atan2(-(n.getX() - t.face.x), n.getZ() - t.face.z) * 180 / Math.PI - t.yawIn;
            while (i > 180) i -= 360;
            while (i < -180) i += 360;
            i = Math.max(-55, Math.min(55, i));
            t.lyaw = t.lyaw == null ? i : t.lyaw + (i - t.lyaw) * 0.2;
            o = (float) (t.yawIn + t.lyaw);
        }
        if (t.e != null && t.e.isAlive()) EvUtil.move(t.e, new Vec3(t.face.x, t.face.y - (1 - e), t.face.z), o);
    }

    // ------------------------------------------------------------------ inicio / fin
    public static boolean start(ServerPlayer p, boolean natural) {
        if (sc != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay uno" : "there is already one";
            return false;
        }
        ServerLevel l = p.serverLevel();
        if (natural) {
            if (p.isCreative() || !Houses.isInsideHouse(p)) return false;
            Setup F = find(l, p.position());
            return F != null && begin(p, F, false);
        }
        Setup F = find(l, p.position());                       // /twixxel event y huevo (I9): ya asomandose
        boolean demo = F == null;
        if (demo) F = demo(p);
        if (!begin(p, F, demo)) return false;
        if (demo) EvUtil.bar(p, "\u00a77(No hay ventana 2x1 con puerta al lado: se muestra frente a ti)", "\u00a77(No 2x1 window with a door: shown in front of you)");
        anim(sc, p);
        return true;
    }

    private static boolean begin(ServerPlayer p, Setup F, boolean demo) {
        Scene t = new Scene();
        t.level = p.serverLevel();
        t.playerId = p.getUUID();
        t.F = F;
        t.demo = demo;
        layout(t);
        t.e = SpawnHelper.createScripted(t.level, ID, new Vec3(t.face.x, t.face.y - 1, t.face.z), t.yawIn);
        if (t.e == null) return false;
        StalkerEntity.ACTIVE.add(t.e);
        t.segs = new BrazoSeg(t.level, SEG);
        sc = t;
        face(t, 0, p);
        return true;
    }

    /** wu() del addon. */
    private static void finish(Scene t) {
        if (sc == t) sc = null;
        if (t.e != null && t.e.isAlive()) t.e.discard();
        if (t.h != null && t.h.isAlive()) t.h.discard();
        t.segs.clear();
    }

    /** l_(): empieza a subir. */
    private static void anim(Scene t, ServerPlayer e) {
        t.phase = "anim";
        t.pt = 0;
        t.playerId = e.getUUID();
        for (ServerPlayer n : t.level.players())
            if (Math.hypot(n.getX() - t.F.win.x, n.getZ() - t.F.win.z) <= 48) EvUtil.play(n, S_ASOMA, 1f, 1f);
    }

    /** k9(): abre la puerta (o las dos). */
    private static void openDoors(Scene t) {
        for (BlockPos d : t.F.doors) EvUtil.door(t.level, d, true);
        if (!t.F.doors.isEmpty()) EvUtil.at(t.level, t.F.mid.add(0, 1, 0), SoundEvents.WOODEN_DOOR_OPEN, 1f, 0.6f);
    }

    private static void crack(Scene t, float pitch) {
        for (ServerPlayer r : t.level.players())
            if (Math.hypot(r.getX() - t.F.win.x, r.getZ() - t.F.win.z) <= 48) EvUtil.play(r, S_CRACK, 1f, pitch);
    }

    private static void stopAsoma(Scene t) {
        for (ServerPlayer e : t.level.players()) EvUtil.stop(e, S_ASOMA);
    }

    /** w9(): nadie se acerca a menos de 2 bl de la ventana o la puerta (te regresa). */
    private static void noAcercar(Scene t) {
        for (ServerPlayer n : t.level.players()) {
            if (!EvUtil.ok(n) || n.isCreative() || (t.g != null && n.getUUID().equals(t.g.pid))) continue;
            Vec3 o = n.position();
            double r = Math.hypot(o.x - t.F.win.x, o.z - t.F.win.z);
            Vec3 i = Math.hypot(o.x - t.F.mid.x, o.z - t.F.mid.z) < r ? t.F.mid : t.F.win;
            double c = o.x - i.x, s = o.z - i.z, len = Math.hypot(c, s);
            if (len > 16) continue;
            if (len < NO_ACERCAR - 0.05) {
                double f = len > 0.01 ? c / len : t.F.fx, u = len > 0.01 ? s / len : t.F.fz;
                Vec3 d = new Vec3(i.x + f * NO_ACERCAR, o.y, i.z + u * NO_ACERCAR);
                Vec3 m = EvUtil.free(t.level, d.x, d.y + 0.1, d.z) && EvUtil.free(t.level, d.x, d.y + 1.1, d.z) ? d : t.lastOk.get(n.getUUID());
                if (m != null) n.connection.teleport(m.x, m.y, m.z, n.getYRot(), n.getXRot());
            } else t.lastOk.put(n.getUUID(), o);
        }
    }

    /** Mct(): si el jugador esta del otro lado 8 ticks, se da la vuelta. */
    private static void flip(Scene t, ServerPlayer n) {
        if (n == null || n.level() != t.level) return;
        double a = (n.getX() - t.F.win.x) * t.F.fx + (n.getZ() - t.F.win.z) * t.F.fz;
        t.flipVotes = a < -0.6 ? t.flipVotes + 1 : 0;
        if (t.flipVotes < 8) return;
        t.flipVotes = 0;
        t.F.fx = -t.F.fx;
        t.F.fz = -t.F.fz;
        layout(t);
    }

    /** Ect(): distancia del jugador al brazo (segmento de 2.25 bl desde la mano). */
    private static double[] armDist(Scene t, Vec3 e) {
        Vec3 n = arm(t, Double.isNaN(t.u) ? 0 : t.u);
        double a = t.D.x * ARM_LEN, i = t.D.z * ARM_LEN, c = a * a + i * i;
        if (c == 0) c = 1;
        double s = Math.max(0, Math.min(1, ((e.x - n.x) * a + (e.z - n.z) * i) / c));
        return new double[]{Math.hypot(e.x - (n.x + a * s), e.z - (n.z + i * s)), e.y - (n.y - 1)};
    }

    /** Act(): te agarra. */
    private static void grab(Scene t, ServerPlayer e) {
        Setup o = t.F;
        double i = o.mid.y;
        Vec3 c = new Vec3(o.mid.x - o.fx * 2.6, i, o.mid.z - o.fz * 2.6);
        Integer s = rs(t.level, c.x, (int) Math.floor(i), c.z, new int[]{0, 1, -1, -2});
        Vec3 r = arm(t, 0);
        Grab g = new Grab();
        g.pid = e.getUUID();
        g.path = List.of(new Vec3(o.mid.x + o.fx * 0.6, i, o.mid.z + o.fz * 0.6), new Vec3(o.mid.x, i, o.mid.z), new Vec3(c.x, s == null ? i : s, c.z));
        g.from = arm(t, Double.isNaN(t.u) ? 0 : t.u);
        g.start = e.position();
        g.A = new Vec3(r.x - o.fx * 1.2, o.yd + 1, r.z - o.fz * 1.2);
        t.g = g;
        t.phase = "grab";
        openDoors(t);
        crack(t, 0.8f);
        Net.view(e, 0, 1);                                           // camara en primera persona
        e.setPose(Pose.SLEEPING);
    }

    /** Pv(): te suelta (pose y camara normales). */
    private static void unpose(ServerPlayer e) {
        if (e == null) return;
        e.setPose(Pose.STANDING);
        Net.view(e, 0, 2);
    }

    private static float jc(double ax, double az, double bx, double bz) {
        return (float) (Math.atan2(-(bx - ax), bz - az) * 180 / Math.PI);
    }

    /** Tct(): te arrastra por la puerta. */
    private static void drag(Scene t) {
        Grab n = t.g;
        ServerPlayer o = t.level.getServer().getPlayerList().getPlayer(n.pid);
        if (!EvUtil.ok(o) || o.level() != t.level) {
            unpose(o);
            stopAsoma(t);
            finish(t);
            return;
        }
        n.t++;
        o.setPose(Pose.SLEEPING);
        if (n.t <= GRAB_LIFT_T) {
            double u = EvUtil.ease(n.t / (double) GRAB_LIFT_T);
            EvUtil.place(o, n.start.x, n.start.y + LIFT * u, n.start.z, jc(n.start.x, n.start.z, n.A.x, n.A.z) + 180, -18);
            Vec3 d = new Vec3(n.from.x + (n.start.x - n.from.x) * u, n.from.y + (n.start.y + 0.25 - n.from.y) * u, n.from.z + (n.start.z - n.from.z) * u);
            t.segs.update(t.h, d, n.A);
            if (n.t == GRAB_LIFT_T) {
                n.pos = n.start;
                EvUtil.at(t.level, n.pos, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.6f, 0.5f);
            }
            return;
        }
        double a = DRAG;
        while (a > 0 && n.k < n.path.size()) {
            Vec3 f = n.path.get(n.k);
            double ux = f.x - n.pos.x, dy = f.y - n.pos.y, uz = f.z - n.pos.z, m = Math.hypot(ux, uz);
            if (m <= a) {
                n.pos = f;
                a -= m;
                n.k++;
            } else {
                n.pos = new Vec3(n.pos.x + ux / m * a, n.pos.y + dy * (a / Math.max(m, 0.001)), n.pos.z + uz / m * a);
                a = 0;
            }
        }
        Vec3 i = n.path.get(Math.min(n.k, n.path.size() - 1));
        float c = (Math.hypot(i.x - n.pos.x, i.z - n.pos.z) > 0.05 ? jc(n.pos.x, n.pos.z, i.x, i.z) : jc(n.pos.x, n.pos.z, n.A.x, n.A.z)) + 180;
        double bob = Math.sin(n.t * 0.5) * 0.06;
        EvUtil.place(o, n.pos.x, n.pos.y + LIFT + bob, n.pos.z, c, -18);
        if (n.t % 16 == 0) EvUtil.at(t.level, n.pos, SoundEvents.STONE_STEP, 0.8f, 0.6f);
        double l = Math.toRadians(c - 180);
        t.segs.update(t.h, new Vec3(n.pos.x - Math.sin(l) * 0.6, n.pos.y + 0.45, n.pos.z + Math.cos(l) * 0.6), n.A);
        if (n.k >= n.path.size()) {                                  // te saco: jumpscare del RUN
            unpose(o);
            stopAsoma(t);
            finish(t);
            JumpScare.kill(o, "stalker_run");
        }
    }

    /** b9(): RUN normal desde dentro (con el crack del cuello). */
    private static void toRun(Scene t) {
        ServerPlayer n = t.level.getServer().getPlayerList().getPlayer(t.playerId);
        Vec3 o = t.inside;
        finish(t);
        if (n == null || n.level() != t.level) n = EvUtil.nearest(t.level, o);
        if (!EvUtil.ok(n)) return;
        StalkerEntity run = SpawnHelper.spawnChaseAtE(n, "stalker_run", o, true);
        if (run != null) {
            float yaw = EvUtil.yawTo(o.x, o.z, n.getX(), n.getZ());
            run.setYRot(yaw);
            run.setYHeadRot(yaw);
            run.setYBodyRot(yaw);
        }
    }

    private static void tick(Scene t) {
        if (t.e == null || !t.e.isAlive()) {
            finish(t);
            return;
        }
        ServerPlayer n = t.level.getServer().getPlayerList().getPlayer(t.playerId);
        t.t++;
        if (t.phase.equals("grab")) {
            face(t, 1, t.g != null ? t.level.getServer().getPlayerList().getPlayer(t.g.pid) : null);
            noAcercar(t);
            if (t.g != null) drag(t);
            return;
        }
        flip(t, n);
        if (t.phase.equals("wait")) {
            face(t, 0, n);
            if (t.t >= ESPERA) {
                finish(t);
                return;
            }
            for (ServerPlayer r : t.level.players()) {
                if (!EvUtil.ok(r) || r.isCreative()) continue;
                Vec3 a = r.position();
                double i = Math.min(Math.hypot(a.x - t.F.win.x, a.z - t.F.win.z), Math.hypot(a.x - t.F.mid.x, a.z - t.F.mid.z));
                if (i > 32) continue;
                if (i <= CERCA) {
                    anim(t, r);
                    return;
                }
                Vec3 c = r.getEyePosition(), v = r.getLookAngle();
                double lx = t.F.win.x - c.x, ly = t.F.win.y + 0.5 - c.y, lz = t.F.win.z - c.z, d = Math.sqrt(lx * lx + ly * ly + lz * lz);
                if (d == 0) d = 1;
                if ((lx * v.x + ly * v.y + lz * v.z) / d >= MIRA) {
                    anim(t, r);
                    return;
                }
            }
            return;
        }
        // ---------- anim ----------
        t.pt++;
        double o = Math.min(1, t.pt / (double) SUBE);
        face(t, 1 - (1 - o) * (1 - o), n);
        noAcercar(t);
        if (t.pt == ABRE) openDoors(t);
        if (t.pt >= CUELLO) {
            double r = t.F.g >= 2 ? -1.9 : -1, i = Math.min(1, (t.pt - CUELLO) / (double) (BRAZO_FIN - CUELLO)), s = r + (ARM_OUT - r) * EvUtil.ease(i);
            if (t.h == null) t.h = SpawnHelper.createScripted(t.level, BRAZO, arm(t, s), t.handYaw);
            t.u = s;
            if (t.h != null && t.h.isAlive()) {
                Vec3 hp = arm(t, s);
                if (i >= 1) hp = hp.add(0, Math.sin(t.pt * 0.9) * 0.015, 0);
                EvUtil.move(t.h, hp, t.handYaw);
            }
            if (t.h != null && t.pt >= CUELLO + 20)
                for (ServerPlayer l : t.level.players()) {
                    if (!EvUtil.ok(l) || l.isCreative() || l.level() != t.level) continue;
                    double[] f = armDist(t, l.position());
                    if (f[0] <= GRAB && Math.abs(f[1]) < 2) {
                        grab(t, l);
                        return;
                    }
                }
        }
        if (t.pt == CUELLO && !t.bent) {                              // se le tuerce el cuello
            t.bent = true;
            StalkerEntity old = t.e;
            StalkerEntity a = SpawnHelper.createScripted(t.level, DOBLADA, old.position(), old.getYRot());
            if (a != null) {
                StalkerEntity.ACTIVE.add(a);
                t.e = a;
                face(t, 1, n);
                old.discard();
            }
            crack(t, 1f);
        }
        if (t.pt >= FIN) toRun(t);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || sc == null) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        Scene t = sc;
        try {
            tick(t);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] run mano: error", ex);
            if (t.g != null) unpose(server.getPlayerList().getPlayer(t.g.pid));
            finish(t);
        }
    }

    /** Otro jugador le pega a la mano o al brazo: 4 golpes y te suelta (el RUN entra a perseguirte). */
    @SubscribeEvent
    public void onHit(LivingAttackEvent ev) {
        Scene e = sc;
        if (e == null || !(ev.getEntity() instanceof StalkerEntity n)) return;
        if (n != e.h && !e.segs.owns(n) && n != e.e) return;
        ev.setCanceled(true);
        if (e.g == null || !e.phase.equals("grab") || n == e.e || !(ev.getSource().getEntity() instanceof ServerPlayer o) || o.getUUID().equals(e.g.pid)) return;
        e.g.hits++;
        EvUtil.at(e.level, n.position(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 0.7f, 1.4f);
        o.displayClientMessage(Component.literal("\u00a7c" + e.g.hits + " / " + HITS), true);
        if (e.g.hits < HITS) return;
        UUID a = e.g.pid;
        e.playerId = a;
        unpose(e.level.getServer().getPlayerList().getPlayer(a));
        stopAsoma(e);
        e.g = null;
        e.level.getServer().execute(() -> toRun(e));
    }

    /** Huevo o /summon: arranca junto al jugador mas cercano; las partes sueltas se quitan. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        String id = se.getDefId();
        if (!id.startsWith(ID) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !id.equals(ID) || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = EvUtil.nearest(sl, se.position());
        if (p == null) return;
        sl.getServer().execute(() -> {
            SpawnHelper.lastFail = null;
            if (!start(p, false)) p.displayClientMessage(Component.literal("\u00a74" + (SpawnHelper.lastFail != null ? SpawnHelper.lastFail : "?")), true);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        sc = null;
    }
}
