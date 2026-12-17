package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.ChaseNav;
import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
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
 * RUN DEL POSTE (run_poste_asoma + run_poste + run_poste_mano, 7.6.6, main.js P61228-61875; clave del addon "asomado2"): RUN gigante.
 * - Se asoma tras un tronco o columna de 3+ bloques a 10-26 bl (fase 1, prop lado). Mirarlo 60 t (o acercarte a 4) -> crack (fase 2) con
 *   run_poste_grito y a los 16 t lo cambia por run_poste, que te persigue (fase 2, 0.38 bl/t) con el grito cada 459 t.
 * - Si se atasca rompe los bloques de delante. Si estas dentro de casa va a una ventana 2x2 ("vent_ir"), la rompe (fases 4/5/6) y mete
 *   run_poste_mano por dentro buscandote (27-128 t); luego entra por la ventana (140-162 t) y sigue persiguiendo.
 * - Te mata a 2.4 bl (o la mano a 1.4) con el jumpscare del RUN del sueno. Se va a mas de 110 bl o a los 240 s.
 * Natural (CommonEvents): 49 min fijos, solo overworld.
 */
public final class RunPosteEvent {
    public static final String ASO = "run_poste_asoma", ID = "run_poste", MANO = "run_poste_mano";
    private static final String GRITO = "stalker.run_poste_grito";
    private static final int GRITO_LEN = 459, MIRA = 60, LIFE = 20 * 240;
    private static final double SPEED = 0.38;
    private static final Random RND = new Random();

    private record Spot(Vec3 o, Vec3 head, int s) {
    }

    private static StalkerEntity peek, ent, mano;
    private static ChaseNav nav;
    private static ServerLevel level;
    private static UUID pid;
    private static Spot sp;
    private static String phase;
    private static int t, tot, look, gr, ventCd;
    private static float yaw;
    private static Vec3 last, S, B, C, anc, inC;
    private static Houses.Win win;

    public static boolean active() {
        return peek != null || ent != null;
    }

    private static boolean aire(ServerLevel l, double x, double y, double z) {
        return EvUtil.free(l, x, y, z) || EvUtil.bs(l, x, y, z).is(BlockTags.LEAVES);
    }

    /** twxRP_Busca(): un poste/tronco de 3+ de alto con hueco a los lados; el RUN queda detras, asomando la cabeza a 5.4 bl. */
    private static Spot find(ServerPlayer pl, Vec3 cerca) {
        ServerLevel l = pl.serverLevel();
        Vec3 L = pl.position(), eye = pl.getEyePosition(), c = cerca != null ? cerca : L;
        int R = cerca != null ? 10 : 26;
        double mn = cerca != null ? 4 : 10, mx = cerca != null ? 40 : R + 2;
        List<double[]> cand = new ArrayList<>();
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++) {
                double x = Math.floor(c.x) + dx + 0.5, z = Math.floor(c.z) + dz + 0.5, dist = Math.hypot(x - L.x, z - L.z);
                if (dist < mn || dist > mx) continue;
                double k = cerca != null ? Math.hypot(x - c.x, z - c.z) : RND.nextDouble() * 8 + Math.abs(dist - 16) * 0.5;
                cand.add(new double[]{x, z, k});
            }
        cand.sort((a, b) -> Double.compare(a[2], b[2]));
        int n = 0;
        for (double[] q : cand) {
            if (++n > 1200) break;
            double fx = q[0] - L.x, fz = q[1] - L.z, fl = Math.max(1e-4, Math.hypot(fx, fz));
            fx /= fl;
            fz /= fl;
            double sx = -fz, sz = fx;
            boolean any = false;
            for (int k : new int[]{-4, -2, 0, 2, 4}) if (EvUtil.solid(l, q[0], Math.floor(L.y) + k, q[1])) {
                any = true;
                break;
            }
            if (!any) continue;
            Integer y0 = EvUtil.ground(l, q[0] + sx, q[1] + sz, L.y);
            if (y0 == null) continue;
            int alto = 0;
            for (int h = 0; h < 12 && EvUtil.solid(l, q[0], y0 + h, q[1]); h++) alto++;
            if (alto < 3) continue;
            boolean libre = true;
            for (int s : new int[]{1, -1}) for (int h = 1; h <= 3; h++) if (!aire(l, q[0] + sx * s, y0 + h, q[1] + sz * s)) libre = false;
            if (!libre) continue;
            double hx = q[0] + fx * 1.2, hz = q[1] + fz * 1.2;
            Integer gy = EvUtil.ground(l, hx, hz, y0);
            if (gy == null || Math.abs(gy - y0) > 2) continue;
            boolean esp = true;
            for (int h = 0; h < 6 && esp; h++) if (!aire(l, hx, gy + h, hz)) esp = false;
            if (!esp) continue;
            for (int s : RND.nextBoolean() ? new int[]{1, -1} : new int[]{-1, 1}) {
                Vec3 O = new Vec3(hx + sx * s * 0.6, gy, hz + sz * s * 0.6);
                Vec3 hd = new Vec3(O.x + sx * s * 0.05, gy + 5.4, O.z + sz * s * 0.05);
                if (!aire(l, O.x, gy + 1, O.z) || !aire(l, O.x, gy + 3, O.z)) continue;
                if (!aire(l, hd.x, hd.y, hd.z) || !aire(l, O.x + sx * s * 0.9, gy + 2.4, O.z + sz * s * 0.9)) continue;
                if (!EvUtil.sight(l, eye, hd, pl)) continue;
                return new Spot(O, hd, s);
            }
        }
        return null;
    }

    public static boolean start(ServerPlayer p, Vec3 cerca, boolean natural) {
        if (active()) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay un RUN del poste" : "the pole RUN is already out";
            return false;
        }
        if (natural && (p.isCreative() || p.level().dimension() != Level.OVERWORLD)) return false;
        Spot k = find(p, cerca);
        if (k == null) {
            SpawnHelper.lastFail = Lang.es() ? "necesita un arbol o un poste de bloques cerca (4 de alto)" : "it needs a tree or a block pole nearby (4 tall)";
            return false;
        }
        ServerLevel l = p.serverLevel();
        yaw = EvUtil.yawTo(k.o.x, k.o.z, p.getX(), p.getZ());
        StalkerEntity ne = SpawnHelper.createScripted(l, ASO, k.o, yaw);
        if (ne == null) return false;
        peek = ne;
        ent = mano = null;
        nav = null;
        level = l;
        pid = p.getUUID();
        sp = k;
        phase = "asoma";
        t = tot = look = gr = ventCd = 0;
        peek.setProp("lado", k.s > 0 ? 0 : 1);
        peek.setProp("baja", 0);
        peek.setProp("fase", 1);
        StalkerEntity.ACTIVE.add(peek);
        return true;
    }

    /** twxRP_Fin(). */
    private static void end(boolean smoke, ServerPlayer p) {
        if (p != null) EvUtil.stop(p, GRITO);
        if (nav != null) nav.finish();
        for (StalkerEntity x : new StalkerEntity[]{peek, ent, mano}) {
            if (x == null || !x.isAlive()) continue;
            if (smoke) EvUtil.smoke(level, x.position(), 6);
            x.discard();
        }
        peek = ent = mano = null;
        nav = null;
        phase = null;
    }

    private static void grito(ServerPlayer p) {
        EvUtil.stop(p, GRITO);
        EvUtil.play(p, GRITO, 1f, 1f);
    }

    /** twxRP_Ve(): mira la cabeza (punto > 0.955, sin bloques en medio). */
    private static boolean sees(ServerPlayer p) {
        Vec3 o = p.getEyePosition(), d = sp.head.subtract(o);
        double c = d.length();
        if (c < 0.1 || c > 80) return false;
        return p.getLookAngle().dot(d) / c >= 0.955 && EvUtil.sight(level, o, sp.head, p);
    }

    /** twxRP_Persigue(): cambia el que se asoma por el gigante que persigue. */
    private static void chase(ServerPlayer p) {
        if (peek != null && peek.isAlive()) peek.discard();
        peek = null;
        ent = SpawnHelper.createScripted(level, ID, sp.o, EvUtil.yawTo(sp.o.x, sp.o.z, p.getX(), p.getZ()));
        if (ent == null) {
            end(false, p);
            return;
        }
        ent.setProp("fase", 2);
        StalkerEntity.ACTIVE.add(ent);
        nav = new ChaseNav(ent);
        phase = "chase";
        t = 0;
        last = ent.position();
        ventCd = 0;
    }

    /** twxRP_Rompe(): rompe los bloques de delante (hacia el objetivo) si esta atascado. */
    private static void rompe(Vec3 target) {
        Vec3 l = ent.position();
        double fx = target.x - l.x, fz = target.z - l.z, n = Math.max(1e-4, Math.hypot(fx, fz));
        fx /= n;
        fz /= n;
        double lx = -fz, lz = fx;
        for (double k : new double[]{1, 1.8}) {
            double cx = l.x + fx * k, cz = l.z + fz * k;
            List<BlockPos> list = new ArrayList<>();
            for (double w : new double[]{-0.5, 0.5})
                for (int hh = 0; hh <= 1; hh++) {
                    BlockPos b = BlockPos.containing(cx + lx * w, Math.floor(l.y) + hh, cz + lz * w);
                    BlockState s = level.getBlockState(b);
                    if (s.isAir() || !s.getFluidState().isEmpty() || s.getDestroySpeed(level, b) < 0 || list.contains(b)) continue;
                    list.add(b);
                }
            if (!list.isEmpty()) {
                EvUtil.breakAll(level, list);
                EvUtil.at(level, new Vec3(cx, l.y + 1, cz), SoundEvents.STONE_BREAK, 1.6f, 0.6f);
                return;
            }
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || phase == null) return;
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        if (srv == null) return;
        ServerPlayer pl = srv.getPlayerList().getPlayer(pid);
        try {
            tickOne(pl);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] run_poste: error", ex);
            end(false, pl);
        }
    }

    private static void tickOne(ServerPlayer pl) {
        if (!EvUtil.ok(pl) || pl.level() != level) {
            end(false, pl);
            return;
        }
        t++;
        tot++;
        if (phase.equals("asoma") || phase.equals("crack")) {
            if (peek == null || !peek.isAlive()) {
                end(false, pl);
                return;
            }
            if (phase.equals("asoma")) {
                double dpl = Math.hypot(pl.getX() - sp.o.x, pl.getZ() - sp.o.z);
                if (t >= 20 && sees(pl)) look++;
                else look = Math.max(0, look - 1);
                if (look >= MIRA || dpl <= 4) {
                    phase = "crack";
                    t = 0;
                    peek.setProp("fase", 2);
                    grito(pl);
                    gr = 0;
                    return;
                }
                if (t >= 2400) end(true, pl);
                return;
            }
            if (t >= 16) chase(pl);
            return;
        }
        if (ent == null || !ent.isAlive()) {
            end(false, pl);
            return;
        }
        if (++gr >= GRITO_LEN) {
            gr = 0;
            grito(pl);
        }
        Vec3 l = ent.position();
        double dist = Math.hypot(pl.getX() - l.x, pl.getZ() - l.z);
        if (dist > 110 || tot > LIFE) {
            end(true, pl);
            return;
        }
        switch (phase) {
            case "chase" -> chaseTick(pl, l, dist);
            case "vent_ir" -> ventIr(pl, l);
            default -> ventRompe(pl);
        }
    }

    private static boolean kill(ServerPlayer pl) {
        if (BedHide.isHidden(pl.getUUID())) return false;
        end(false, pl);
        JumpScare.kill(pl, "stalker_run_sueno");
        return true;
    }

    private static void chaseTick(ServerPlayer pl, Vec3 l, double dist) {
        if (dist <= 2.4 && Math.abs(pl.getY() - l.y) <= 4 && kill(pl)) return;
        if (ventCd > 0) ventCd--;
        if (ventCd <= 0 && t % 10 == 0) {
            if (Houses.isInsideHouse(pl)) {
                Houses.Win w = Houses.find2x2(pl, false);
                if (w != null) {
                    double x = w.cx - w.qx * 1.2, z = w.cz - w.qz * 1.2;
                    Integer sy = EvUtil.ground(level, x, z, w.y);
                    if (sy != null && Math.abs(sy - w.y) <= 3) {
                        win = w;
                        S = new Vec3(x, sy, z);
                        phase = "vent_ir";
                        t = 0;
                        return;
                    }
                }
                ventCd = 60;
            }
        }
        if (dist > 1.6) ent.setProp("mov", nav.tickChase(pl, SPEED, 0f));
        if (t % 60 == 0) {
            double mv = Math.hypot(l.x - last.x, l.z - last.z);
            last = l;
            if (mv < 1.2 && dist > 3) {
                rompe(pl.position());
                nav.replan();
            }
        }
    }

    /** vent_ir: camina a la ventana por fuera. */
    private static void ventIr(ServerPlayer pl, Vec3 l) {
        double dx = S.x - l.x, dz = S.z - l.z, dd = Math.hypot(dx, dz);
        float wy = (float) (Math.atan2(-win.qx, win.qz) * 180 / Math.PI);
        if (dd < 0.45 || t > 260) {
            EvUtil.move(ent, S, wy);
            phase = "vent_rompe";
            t = 0;
            ent.setProp("fase", 4);
            ent.setProp("mov", 0);
            return;
        }
        if (t % 10 == 0 && !Houses.isInsideHouse(pl)) {
            phase = "chase";
            t = 0;
            ventCd = 100;
            return;
        }
        double st = Math.min(SPEED, dd), nx = l.x + dx / dd * st, nz = l.z + dz / dd * st;
        Integer ny = EvUtil.ground(level, nx, nz, l.y);
        double y = ny == null || Math.abs(ny - l.y) > 1.2 ? l.y : ny;
        EvUtil.move(ent, new Vec3(nx, y, nz), EvUtil.yawTo(l.x, l.z, S.x, S.z));
        ent.setProp("mov", 0);
        if (t % 60 == 0) {
            double mv = Math.hypot(l.x - last.x, l.z - last.z);
            last = l;
            if (mv < 1.2) rompe(S);
        }
    }

    /** vent_rompe: rompe la ventana, mete el brazo buscandote y luego entra. */
    private static void ventRompe(ServerPlayer pl) {
        Houses.Win w = win;
        float yw = (float) (Math.atan2(-w.qx, w.qz) * 180 / Math.PI);
        Vec3 i = pl.position();
        if (t == 1) {
            double x = w.cx + w.qx * 1.6, z = w.cz + w.qz * 1.6;
            Integer iy = EvUtil.ground(level, x, z, w.y);
            C = new Vec3(x, iy == null ? w.y - 1 : iy, z);
            B = new Vec3(w.cx, S.y, w.cz);
            anc = new Vec3(w.cx - w.qx * 0.7, w.y + 1.1, w.cz - w.qz * 0.7);
            inC = new Vec3(w.cx + w.qx * 0.4, w.y + 0.7, w.cz + w.qz * 0.4);
        }
        if (t == 15) {
            List<BlockPos> glass = new ArrayList<>();
            for (BlockPos b : w.blocks) if (Houses.isGlass(level, b)) glass.add(b);
            EvUtil.breakAll(level, glass);
            EvUtil.at(level, new Vec3(w.cx, w.y + 1, w.cz), SoundEvents.GLASS_BREAK, 2f, 0.8f);
            pl.playNotifySound(SoundEvents.GLASS_BREAK, net.minecraft.sounds.SoundSource.HOSTILE, 1f, 0.8f);
        }
        if (t == 18) ent.setProp("fase", 5);
        if (t == 27) ent.setProp("fase", 6);
        if (t > 27 && t <= 128) {
            int u = t - 27;
            double qs = Math.atan2(w.qz, w.qx), la = Math.atan2(i.z - inC.z, i.x - inC.x), f = la - qs;
            while (f > Math.PI) f -= 2 * Math.PI;
            while (f < -Math.PI) f += 2 * Math.PI;
            f = Math.max(-0.9, Math.min(0.9, f));
            double v = u * 0.07, dd = qs + f * 0.5 + Math.sin(v) * 0.6 + Math.sin(v * 2.3) * 0.15;
            double rr = -0.9 + Math.min(u / 28.0, 1) * (2.7 + Math.sin(v * 1.7) * 0.7);
            Vec3 m = new Vec3(inC.x + Math.cos(dd) * rr, inC.y + Math.sin(v * 1.3) * 0.35, inC.z + Math.sin(dd) * rr);
            float my = EvUtil.yawTo(anc.x, anc.z, m.x, m.z);
            if (mano == null || !mano.isAlive()) mano = SpawnHelper.createScripted(level, MANO, m, my);
            if (mano != null) EvUtil.move(mano, m, my);
            if (u % 25 == 0) EvUtil.at(level, m, SoundEvents.STONE_STEP, 0.6f, 0.5f);
            double hd2 = Math.hypot(i.x - m.x, i.z - m.z), vd = Math.abs(i.y + 0.9 - m.y);
            if (u > 15 && hd2 <= 1.4 && vd <= 1.6 && kill(pl)) return;
            if (t == 128) {
                if (mano != null && mano.isAlive()) mano.discard();
                mano = null;
                ent.setProp("fase", 5);
            }
        }
        if (t == 134) ent.setProp("fase", 4);
        if (t == 138) EvUtil.move(ent, S, yw);
        if (t >= 140 && t <= 162) {
            double k = EvUtil.ease((t - 140) / 22.0);
            Vec3 q = k < 0.5 ? EvUtil.lerp(S, B, k * 2) : EvUtil.lerp(B, C, (k - 0.5) * 2);
            EvUtil.move(ent, q, yw);
            if (t % 7 == 0) EvUtil.at(level, q, SoundEvents.WOOD_BREAK, 1f, 0.5f);
        } else if (t % 5 == 0) EvUtil.move(ent, t < 140 ? S : C, yw);
        if (t >= 168) {
            ent.setProp("fase", 2);
            phase = "chase";
            t = 0;
            ventCd = 600;
            last = ent.position();
            if (nav != null) nav.finish();
            nav = new ChaseNav(ent);
        }
    }

    /** Huevo del que se asoma: busca un poste cerca del huevo. Los demas (run_poste, mano) se quitan. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        String id = se.getDefId();
        if (!(id.equals(ASO) || id.equals(ID) || id.equals(MANO)) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !id.equals(ASO) || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = EvUtil.nearest(sl, se.position());
        if (p == null) return;
        Vec3 at = se.position();
        sl.getServer().execute(() -> {
            if (active()) end(false, sl.getServer().getPlayerList().getPlayer(pid));
            SpawnHelper.lastFail = null;
            if (!start(p, at, false))
                p.displayClientMessage(Component.literal(SpawnHelper.lastFail != null ? SpawnHelper.lastFail : "?"), true);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        peek = ent = mano = null;
        nav = null;
        level = null;
        phase = null;
    }
}