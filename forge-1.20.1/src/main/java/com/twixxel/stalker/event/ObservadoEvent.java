package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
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
 * TE SIENTES OBSERVADO (stalker_observado, 7.6.6, main.js P56490-57016).
 * Se esconde tras un arbol o bloques a unos 8 bl y se asoma en 3 modos:
 *  - lado (fase 1 asoma, 2 crack, 0 regreso), arriba (3 asoma, 4 crack, 5 baja; prop baja), cabeza (6, 7 crack, 8 sube).
 * "Te sientes observado..." a los 2 y 50 t. Si lo miras 4 t (desde los 18 t) -> crujido run_crack y se esconde.
 * Si un jugador se acerca a 2 bl -> oscuridad 5 s + ceguera + sonido watcher y desaparece. Si lo rodeas cambia de lado.
 * A los 1200 t sin mirarlo se va. Natural: 5 min fijos (CommonEvents, clave "observado").
 */
public final class ObservadoEvent {
    private static final String ID = "stalker_observado", CRACK = "stalker.run_crack";
    private static final double BEHIND = 0.95, SIDE_OUT = 0.3, HEAD_LAT = 1.15, HEAD_UP = 2.55, STAND_H = 2.9, NEAR = 2;
    private static final int DARK = 100, LOOK = 4, SLIDE_END = 32, EXPIRE = 1200, RANGE = 14;
    private static final Random RND = new Random();

    /** Bloque que tapa (columna). */
    private record Cand(double x, double z, int y, double d, boolean tree, double de) {
    }

    /** Escondite elegido (como el objeto que devuelve c_() del addon). */
    private static final class Spot {
        String mode;
        Vec3 h, o, head;           // parado escondido, parado asomado, punto de la cara
        double rx, rz, fx, fz;     // costado y direccion jugador -> bloque
        int s = 1, baja = 0;
        double back = 0;
        Cand c;
    }

    private static StalkerEntity e;
    private static ServerLevel level;
    private static UUID pid;
    private static Spot sp;
    private static float yaw;
    private static String phase;
    private static int t, look, expire, refase, flipVotes;
    private static long flipAt;
    private static Vec3 pos;

    public static boolean active() {
        return e != null;
    }

    // ------------------------------------------------------------------ bloques (gu / ko / kv / wv / _u del addon)
    private static boolean cover(ServerLevel l, double x, double y, double z) {
        var q = net.minecraft.core.BlockPos.containing(x, y, z);
        BlockState s = l.getBlockState(q);
        if (s.isAir() || !s.getFluidState().isEmpty()) return false;
        if (s.is(BlockTags.LEAVES) || s.getBlock() instanceof DoorBlock || s.getBlock() instanceof TrapDoorBlock) return false;
        var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock());
        if (key != null && key.getPath().contains("glass")) return false;
        if (s.is(BlockTags.LOGS)) return true;
        return s.isCollisionShapeFullBlock(l, q);
    }

    private static boolean leaves(ServerLevel l, double x, double y, double z) {
        return EvUtil.bs(l, x, y, z).is(BlockTags.LEAVES);
    }

    private static boolean ground(ServerLevel l, double x, double y, double z) {
        return !EvUtil.free(l, x, y, z) && !leaves(l, x, y, z);
    }

    /** Altura del suelo (n, n-1 o n+1) con r bloques libres encima; null si no hay. */
    private static Integer kv(ServerLevel l, double x, int n, double z, int r) {
        for (int a : new int[]{0, -1, 1}) {
            int i = n + a;
            if (!ground(l, x, i - 1, z)) continue;
            boolean okk = true;
            for (int k = 0; k < r; k++)
                if (!EvUtil.free(l, x, i + k, z)) {
                    okk = false;
                    break;
                }
            if (okk) return i;
        }
        return null;
    }

    private static boolean wv(ServerLevel l, double x, double z, int n) {
        if (!ground(l, x, n - 1, z)) return false;
        for (int k = 0; k < 4; k++) if (!EvUtil.free(l, x, n + k, z)) return false;
        return true;
    }

    /** Linea de vista (los bloques que tapan y las hojas la cortan; el cristal no). */
    private static boolean sight(ServerLevel l, Vec3 a, Vec3 b) {
        double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int n = Math.max(1, (int) Math.ceil(len / 0.2));
        long last = Long.MIN_VALUE;
        for (int i = 1; i < n; i++) {
            double f = i / (double) n;
            double x = a.x + dx * f, y = a.y + dy * f, z = a.z + dz * f;
            long key = net.minecraft.core.BlockPos.asLong((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
            if (key == last) continue;
            last = key;
            if (cover(l, x, y, z) || leaves(l, x, y, z)) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ busqueda (nct / c_ / a9 del addon)
    private static Spot find(ServerPlayer p, Vec3 ref) {
        ServerLevel l = p.serverLevel();
        Vec3 r = p.position(), eye = p.getEyePosition(), i0 = ref != null ? ref : r;
        int cx = (int) Math.floor(i0.x), cy = (int) Math.floor(i0.y), cz = (int) Math.floor(i0.z);
        int f = ref != null ? 9 : RANGE;
        List<Cand> u = new ArrayList<>();
        for (int y = -f; y <= f; y++)
            for (int m = -f; m <= f; m++) {
                double bx = cx + y + 0.5, bz = cz + m + 0.5, d = Math.hypot(bx - r.x, bz - r.z);
                if (d < (ref != null ? 2.5 : 4) || d > RANGE + 2) continue;
                double dx = (bx - r.x) / (d == 0 ? 1 : d), dz = (bz - r.z) / (d == 0 ? 1 : d);
                double wx = bx + dx * BEHIND, wz = bz + dz * BEHIND;
                for (int a = -4; a <= 4; a++) {
                    int L = cy + a;
                    if (!cover(l, bx, L, bz) || !cover(l, bx, L + 1, bz) || !EvUtil.free(l, wx, L, wz) || EvUtil.free(l, wx, L - 1, wz)) continue;
                    boolean tree = EvUtil.bs(l, bx, L, bz).is(BlockTags.LOGS);
                    u.add(new Cand(bx, bz, L, d, tree, ref != null ? Math.hypot(bx - ref.x, bz - ref.z) : 0));
                    break;
                }
            }
        if (u.isEmpty()) return null;
        List<double[]> scored = new ArrayList<>();
        for (int k = 0; k < u.size(); k++) {
            Cand c = u.get(k);
            double sc = ref != null ? c.de : (c.tree ? 0 : 4) + Math.abs(c.d - 8) * 0.6 + RND.nextDouble() * 5;
            scored.add(new double[]{sc, k});
        }
        scored.sort((a, b) -> Double.compare(a[0], b[0]));
        for (int pass = 0; pass < (ref != null ? 2 : 1); pass++) {
            int n = 0;
            for (double[] s : scored) {
                if (++n > 60) break;
                Cand c = u.get((int) s[1]);
                Spot spot = spotFor(l, eye, r, c, pass == 1);
                if (spot != null) {
                    spot.c = c;
                    return spot;
                }
            }
        }
        return null;
    }

    private static Spot cabeza(ServerLevel l, Vec3 eye, Cand o, double a, double i, double sx, double sz, int hgt, boolean force) {
        if (hgt < 3) return null;
        int top = o.y + hgt;
        if (!EvUtil.free(l, o.x, top, o.z) || !EvUtil.free(l, o.x, top + 1, o.z)) return null;
        Vec3 lp = new Vec3(o.x - a * 0.62, top, o.z - i * 0.62);
        for (int k = 1; k <= 2; k++) if (!EvUtil.free(l, lp.x, top - k, lp.z)) return null;
        Vec3 head = new Vec3(lp.x - a * 0.15, top - 1, lp.z - i * 0.15);
        if (!force && !sight(l, eye, head)) return null;
        Spot s = new Spot();
        s.mode = "cabeza";
        s.h = lp;
        s.o = lp;
        s.rx = sx;
        s.rz = sz;
        s.fx = a;
        s.fz = i;
        s.s = 1;
        s.head = head;
        s.back = 0;
        return s;
    }

    private static boolean hiddenStand(ServerLevel l, Vec3 eye, Vec3 d) {
        for (double o : new double[]{0.6, 1.4, 2.2, 2.75}) if (sight(l, eye, d.add(0, o, 0))) return false;
        return true;
    }

    private static Spot spotFor(ServerLevel l, Vec3 eye, Vec3 r, Cand o, boolean force) {
        double a = o.x - r.x, i = o.z - r.z, c = Math.hypot(a, i);
        if (c == 0) c = 1;
        a /= c;
        i /= c;
        double sx = -i, sz = a;
        int hgt = 0;
        for (int g = 0; g < 8 && cover(l, o.x, o.y + g, o.z); g++) hgt++;
        if (hgt < 2) return null;
        double fx = o.x + a * BEHIND, fz = o.z + i * BEHIND;
        Integer uu = kv(l, fx, o.y, fz, 3);
        if (uu == null) return null;
        int u = uu;
        Vec3 d = new Vec3(fx, u, fz);
        if (!wv(l, d.x, d.z, u)) return null;
        double yx = o.x - a, yz = o.z - i;
        if (!force && (!EvUtil.free(l, yx, o.y + 1, yz) || !EvUtil.free(l, yx, o.y + 2, yz))) return null;
        double m = 0;
        for (double g : new double[]{1.8, 1.2, 0.6}) {
            boolean okk = true;
            for (double z = 0.3; z <= g + 0.01; z += 0.3)
                if (!wv(l, d.x + a * z, d.z + i * z, u)) {
                    okk = false;
                    break;
                }
            if (okk) {
                m = g;
                break;
            }
        }
        boolean triedHead = false;
        if (RND.nextDouble() < 0.35) {
            triedHead = true;
            Spot g = cabeza(l, eye, o, a, i, sx, sz, hgt, force);
            if (g != null) return g;
        }
        if (hgt >= 3 && (force || hiddenStand(l, eye, d))) {
            int[] order = RND.nextBoolean() ? new int[]{1, -1} : new int[]{-1, 1};
            for (int x : order) {
                Vec3 z = new Vec3(d.x + sx * x * SIDE_OUT, u, d.z + sz * x * SIDE_OUT);
                Integer kz = kv(l, z.x, u, z.z, 3);
                if (kz == null || kz != u || !wv(l, z.x, z.z, u)) continue;
                Vec3 k = new Vec3(z.x + sx * x * HEAD_LAT, z.y + HEAD_UP, z.z + sz * x * HEAD_LAT);
                if (!EvUtil.free(l, k.x, k.y, k.z)) continue;
                if (!EvUtil.free(l, z.x + sx * x * 0.6, z.y + 1.6, z.z + sz * x * 0.6)) continue;
                if (EvUtil.free(l, z.x + sx * x * 1.6, z.y + 1, z.z + sz * x * 1.6) && (force || sight(l, eye, k))) {
                    Spot s = new Spot();
                    s.mode = "lado";
                    s.h = d;
                    s.o = z;
                    s.rx = sx;
                    s.rz = sz;
                    s.fx = a;
                    s.fz = i;
                    s.s = x;
                    s.head = k;
                    s.back = m;
                    return s;
                }
            }
        }
        if (!triedHead) {
            Spot g = cabeza(l, eye, o, a, i, sx, sz, hgt, force);
            if (g != null) return g;
        }
        if (!o.tree && hgt >= 2 && hgt <= 5) {
            int g = o.y + hgt;
            if (!force)
                for (int z : new int[]{1, -1}) {
                    if (!cover(l, o.x + sx * z, g - 1, o.z + sz * z) || cover(l, o.x + sx * z, g, o.z + sz * z)) return null;
                }
            Integer kk = kv(l, d.x, u, d.z, Math.min(6, g - u + 1));
            if (kk == null || kk != u) return null;
            int x = RND.nextBoolean() ? 1 : -1;
            for (double z : new double[]{0.25, 0.45, 0.7}) {
                double k = g - u + z;
                Vec3 w = new Vec3(d.x, u + k, d.z);
                if (!EvUtil.free(l, w.x, w.y, w.z)) break;
                if (!force && !sight(l, eye, w)) continue;
                if (!force && sight(l, eye, new Vec3(d.x, g - 0.25, d.z))) break;
                int b = (int) Math.round((STAND_H - k) * 16);
                if (!(b > 40 || b < -100)) {
                    Spot s = new Spot();
                    s.mode = "arriba";
                    s.h = d;
                    s.o = d;
                    s.rx = sx;
                    s.rz = sz;
                    s.fx = a;
                    s.fz = i;
                    s.s = x;
                    s.head = w;
                    s.baja = b;
                    s.back = m;
                    return s;
                }
            }
        }
        return null;
    }

    private static int faseIn(Spot s) {
        return s.mode.equals("arriba") ? 3 : s.mode.equals("cabeza") ? 6 : 1;
    }

    // ------------------------------------------------------------------ inicio / fin
    /** ref = posicion del huevo (busca cerca de ahi); natural = comprueba creativo y overworld. */
    public static boolean start(ServerPlayer p, Vec3 ref, boolean natural) {
        if (e != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay uno observandote" : "one is already watching";
            return false;
        }
        if (natural && (p.isCreative() || p.level().dimension() != Level.OVERWORLD)) return false;
        Spot s = find(p, ref);
        if (s == null) {
            SpawnHelper.lastFail = Lang.es() ? "necesita un arbol o bloques cerca para esconderse" : "it needs a tree or blocks nearby to hide behind";
            return false;
        }
        ServerLevel l = p.serverLevel();
        float y = EvUtil.yawTo(s.h.x, s.h.z, p.getX(), p.getZ());
        StalkerEntity ne = SpawnHelper.createScripted(l, ID, s.h, y);
        if (ne == null) return false;
        e = ne;
        level = l;
        pid = p.getUUID();
        sp = s;
        yaw = y;
        phase = "in";
        t = look = refase = flipVotes = 0;
        flipAt = 0;
        expire = EXPIRE;
        pos = s.h;
        e.setProp("lado", s.s > 0 ? 0 : 1);
        e.setProp("baja", s.mode.equals("arriba") ? s.baja : 0);
        e.setProp("fase", faseIn(s));
        StalkerEntity.ACTIVE.add(e);
        return true;
    }

    /** zu() del addon: desaparece; si "p" se acerco, oscuridad + ceguera + sonido watcher. */
    private static void end(ServerPlayer p) {
        if (e != null && e.isAlive()) e.discard();
        e = null;
        level = null;
        sp = null;
        phase = null;
        if (p != null) {
            EvUtil.dark(p, DARK);
            EvUtil.blind(p, 30);
            EvUtil.stop(p, CRACK);
            EvUtil.play(p, "stalker.watcher", 1f, 1f);
        }
    }

    private static void moveTo(Vec3 at) {
        pos = at;
        EvUtil.move(e, at, yaw);
    }

    private static Vec3 headPoint() {
        if (sp.mode.equals("cabeza")) return sp.head;
        if (sp.mode.equals("arriba")) return new Vec3(pos.x, sp.head.y, pos.z);
        return new Vec3(pos.x + sp.rx * sp.s * HEAD_LAT, pos.y + HEAD_UP, pos.z + sp.rz * sp.s * HEAD_LAT);
    }

    private static boolean sees(ServerPlayer p) {
        Vec3 n = headPoint(), o = p.getEyePosition(), d = n.subtract(o);
        double c = d.length();
        if (c < 0.1 || c > 64) return false;
        return p.getLookAngle().dot(d) / c >= 0.965 && sight(level, o, n);
    }

    /** cct(): si lo rodeas (2 votos seguidos, cada 5 t, minimo 20 t entre cambios) busca el otro lado del mismo bloque. */
    private static boolean flip(ServerPlayer p, long now) {
        Cand o = sp.c;
        if (o == null || now - flipAt < 20) return false;
        double a = o.x - p.getX(), i = o.z - p.getZ(), c = Math.hypot(a, i);
        if (c < 0.6) return false;
        a /= c;
        i /= c;
        double s = a * sp.fx + i * sp.fz;
        boolean bad = sp.mode.equals("lado") ? s < 0.35 : s < 0;
        if (!bad) {
            flipVotes = 0;
            return false;
        }
        if (++flipVotes < 2) return false;
        flipVotes = 0;
        flipAt = now;
        Vec3 eye = p.getEyePosition();
        Spot d = spotFor(level, eye, p.position(), o, false);
        if (d == null) d = spotFor(level, eye, p.position(), o, true);
        if (d == null) {
            phase = "leave";
            t = 0;
            return true;
        }
        d.c = o;
        sp = d;
        yaw = EvUtil.yawTo(d.h.x, d.h.z, p.getX(), p.getZ());
        phase = "in";
        t = look = 0;
        expire = EXPIRE;
        moveTo(d.h);
        e.setProp("fase", 0);
        e.setProp("lado", d.s > 0 ? 0 : 1);
        e.setProp("baja", d.mode.equals("arriba") ? d.baja : 0);
        refase = faseIn(d);
        return true;
    }

    private static void crack(ServerPlayer p) {
        phase = "crack";
        t = 0;
        e.setProp("fase", sp.mode.equals("arriba") ? 4 : sp.mode.equals("cabeza") ? 7 : 2);
        EvUtil.play(p, CRACK, 1f, 1f);
        for (ServerPlayer q : level.players())
            if (q != p && Math.hypot(q.getX() - pos.x, q.getZ() - pos.z) <= 24) EvUtil.play(q, CRACK, 0.8f, 1f);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || e == null) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        try {
            tick(server, server.getTickCount());
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] observado: error", ex);
            end(null);
        }
    }

    private static void tick(MinecraftServer server, long now) {
        if (!e.isAlive()) {
            end(null);
            return;
        }
        ServerPlayer p = server.getPlayerList().getPlayer(pid);
        if (!EvUtil.ok(p) || p.level() != level) {
            end(null);
            return;
        }
        t++;
        if (t == 2 || t == 50) EvUtil.bar(p, "\u00a77\u00a7oTe sientes observado...", "\u00a77\u00a7oYou feel watched...");
        for (ServerPlayer q : level.players()) {                  // alguien se acerca a 2 bl: desaparece
            if (!EvUtil.ok(q) || Math.abs(q.getY() - pos.y) > 3.5) continue;
            if (Math.hypot(q.getX() - pos.x, q.getZ() - pos.z) <= NEAR) {
                end(q);
                return;
            }
        }
        if (refase != 0) {
            e.setProp("fase", refase);
            refase = 0;
            return;
        }
        boolean watching = phase.equals("in") || phase.equals("look");
        if (watching && t % 5 == 0 && flip(p, now)) return;
        if (watching) {
            if (sp.mode.equals("lado") && t <= SLIDE_END) {          // se corre al costado
                double k = EvUtil.ease((t - 6) / 20.0);
                moveTo(new Vec3(sp.h.x + (sp.o.x - sp.h.x) * k, sp.h.y, sp.h.z + (sp.o.z - sp.h.z) * k));
            }
            if (t >= SLIDE_END && phase.equals("in")) phase = "look";
            if (t >= 18 && sees(p)) look++;
            else look = Math.max(0, look - 1);
            if (look >= LOOK) {
                crack(p);
                return;
            }
            if (t >= expire) {
                phase = "leave";
                t = 0;
            }
            return;
        }
        if (phase.equals("crack")) {                              // cruje y se mete detras
            if (t > 18) {
                double k = EvUtil.ease((t - 18) / 24.0);
                Vec3 c = new Vec3(sp.h.x + sp.fx * sp.back, sp.h.y, sp.h.z + sp.fz * sp.back);
                moveTo(new Vec3(sp.o.x + (c.x - sp.o.x) * k, sp.h.y, sp.o.z + (c.z - sp.o.z) * k));
            }
            if (t >= (sp.mode.equals("lado") ? 46 : 34)) end(null);
            return;
        }
        // leave: se esconde y se va
        if (sp.mode.equals("arriba")) {
            if (t == 1) e.setProp("fase", 5);
        } else if (sp.mode.equals("cabeza")) {
            if (t == 1) e.setProp("fase", 8);
        } else {
            double k = EvUtil.ease(t / 16.0);
            moveTo(new Vec3(sp.o.x + (sp.h.x - sp.o.x) * k, sp.h.y, sp.o.z + (sp.h.z - sp.o.z) * k));
        }
        if (t >= 18) end(null);
    }

    /** Huevo o /summon: se quita y arranca el evento junto al jugador mas cercano (busca cerca del huevo). */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        if (!se.getDefId().equals(ID) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !(ev.getLevel() instanceof ServerLevel sl)) return;
        Vec3 at = se.position();
        ServerPlayer p = EvUtil.nearest(sl, at);
        if (p == null) return;
        sl.getServer().execute(() -> {
            if (e != null) end(null);
            SpawnHelper.lastFail = null;
            if (!start(p, at, false))
                p.displayClientMessage(Component.literal("\u00a74" + (SpawnHelper.lastFail != null ? SpawnHelper.lastFail : "?")), true);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        e = null;
        level = null;
        sp = null;
        phase = null;
    }
}
