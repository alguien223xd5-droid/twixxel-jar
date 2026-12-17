package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/**
 * Tanda 80 (7.6.6, vrt()/vS()/ES() P46860-47090): "Nuestra diversion" (el gigante) contra el RUN. Si el RUN te persigue
 * con una diversion a 40 bl (o al aparecer una diversion natural), 30 %: el gigante camina hasta el RUN, lo levanta, lo
 * parte por la mitad (prop mitad: sin piernas), lo deja caer y empieza a hablarte.
 */
public final class GiganteRun {
    private static final double PROB = 0.3, RADIO = 40, VEL = 0.3, DG = 0.9, BRT = 9.7, IRT = 5.06;
    private static final int MAXA = 200, CG = 12, IS = 32, IO = 68, I0 = 96, FIN = 106;
    private static final Random RND = new Random();
    private static final Set<String> TIRADAS = new HashSet<>();
    private static final DustParticleOptions SANGRE = new DustParticleOptions(new Vector3f(0.55f, 0f, 0f), 1.2f);

    private static final class St {
        ServerLevel l;
        StalkerEntity div, run;
        String phase = "approach";
        int t;
        Vec3 rpos, gpos;
        boolean divGrav, divPhys;
    }

    private static St st;

    public static boolean active() {
        return st != null;
    }

    private static boolean esRun(StalkerEntity r) {
        return r.isAlive() && !r.isScripted() && "stalker_run".equals(r.getDefId()) && r.fieldPhase() == 2 && r.getProp("skin") == 0;
    }

    private static boolean esDiv(StalkerEntity d) {
        return d.isAlive() && !d.isScripted() && "stalker_diversion".equals(d.getDefId()) && d.hasFieldProfile() && d.fieldPhase() == 0;
    }

    private static ServerPlayer jugador(ServerLevel l, Vec3 at) {
        ServerPlayer best = null;
        double bd = 80;
        for (Player q : l.players()) {
            if (!(q instanceof ServerPlayer sp) || !sp.isAlive() || sp.isSpectator()) continue;
            double d = Math.hypot(sp.getX() - at.x, sp.getZ() - at.z);
            if (d < bd) {
                bd = d;
                best = sp;
            }
        }
        return best;
    }

    /** Cada 10 ticks: RUN persiguiendo con una diversion cerca (una tirada por pareja), o diversion recien aparecida. */
    private static void busca() {
        for (StalkerEntity d : StalkerEntity.ACTIVE) {
            if (!esDiv(d) || !(d.level() instanceof ServerLevel l)) continue;
            for (StalkerEntity r : StalkerEntity.ACTIVE) {
                if (!esRun(r) || r.level() != l || Math.hypot(r.getX() - d.getX(), r.getZ() - d.getZ()) > RADIO) continue;
                if (!TIRADAS.add(d.getUUID() + "|" + r.getUUID())) continue;
                if (RND.nextDouble() < PROB) {
                    inicia(l, d, r);
                    return;
                }
            }
            if (d.tickCount >= 20 && d.tickCount < 30 && TIRADAS.add(d.getUUID() + "|nat")) {   // vrt(): al aparecer, 30 %
                if (RND.nextDouble() >= PROB || StalkerEntity.ACTIVE.size() > 1 || Secuestro.active()) continue;   // K/Wt del addon: nada mas en marcha
                ServerPlayer p = jugador(l, d.position());
                if (p == null) continue;
                double rx = p.getX() - d.getX(), rz = p.getZ() - d.getZ(), i = Math.hypot(rx, rz);
                if (i < 1e-3) continue;
                double cx = -rz / i, cz = rx / i;
                for (int k : new int[]{7, 6, 8, -7, -6, -8}) {
                    double x = d.getX() + cx * k, z = d.getZ() + cz * k;
                    Integer y = EvUtil.ground(l, x, z, d.getY());
                    if (y == null) continue;
                    StalkerEntity r = SpawnHelper.spawnChaseAtE(p, "stalker_run", new Vec3(x, y, z), false);
                    if (r != null) inicia(l, d, r);
                    return;
                }
            }
        }
        if (TIRADAS.size() > 500) TIRADAS.clear();
    }

    /** /twixxel event gigante_run: diversion a 20 bl delante y el RUN a su lado. */
    public static boolean command(ServerPlayer p) {
        if (st != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay una" : "there is already one";
            return false;
        }
        ServerLevel l = p.serverLevel();
        Vec3 lk = p.getLookAngle();
        double len = Math.max(1e-3, Math.hypot(lk.x, lk.z)), fx = lk.x / len, fz = lk.z / len;
        double x = p.getX() + fx * 20, z = p.getZ() + fz * 20;
        Integer y = EvUtil.ground(l, x, z, p.getY());
        if (y == null) {
            SpawnHelper.lastFail = Lang.es() ? "sin suelo delante" : "no ground ahead";
            return false;
        }
        StalkerEntity d = SpawnHelper.createScripted(l, "stalker_diversion", new Vec3(x, y, z), EvUtil.yawTo(x, z, p.getX(), p.getZ()));
        if (d == null) return false;
        d.setScripted(false);
        d.setFieldProfile(com.twixxel.stalker.entity.FieldProfile.ALL.get("stalker_diversion"));
        double rx = x - fz * 7, rz = z + fx * 7;
        Integer ry = EvUtil.ground(l, rx, rz, y);
        StalkerEntity r = SpawnHelper.spawnChaseAtE(p, "stalker_run", new Vec3(rx, ry != null ? ry : y, rz), false);
        if (r == null) {
            d.discard();
            return false;
        }
        inicia(l, d, r);
        return true;
    }

    /** vS(): el RUN se queda quieto y el gigante va por el. */
    private static void inicia(ServerLevel l, StalkerEntity d, StalkerEntity r) {
        ServerPlayer v = jugador(l, r.position());
        r.freezeForScene();
        r.setProp("fase", 0);
        if (v != null) {
            Net.title(v, " ", 0);
            v.displayClientMessage(Component.literal(" "), true);
        }
        St s = new St();
        s.l = l;
        s.div = d;
        s.run = r;
        s.rpos = r.position();
        s.divGrav = d.isNoGravity();
        s.divPhys = d.noPhysics;
        d.freezeForScene();
        d.setProp("fase", 3);
        StalkerEntity.ACTIVE.add(d);
        StalkerEntity.ACTIVE.add(r);
        st = s;
    }

    private static void fin(St s, boolean ok) {
        if (st == s) st = null;
        if (s.run != null && s.run.isAlive()) s.run.discard();
        StalkerEntity d = s.div;
        if (d == null || !d.isAlive()) return;
        d.setScripted(false);
        d.setNoGravity(s.divGrav);
        d.noPhysics = s.divPhys;
        ServerPlayer p = jugador(s.l, d.position());
        if (!ok || p == null) {
            d.setProp("fase", 0);
            return;
        }
        d.startSteps(p);                                    // ES(true): "Tu sufrimiento es nuestra diversion"
    }

    private static float hacia(Vec3 a, Vec3 b) {
        return EvUtil.yawTo(a.x, a.z, b.x, b.z);
    }

    private static void tick(St s) {
        if (s.div == null || !s.div.isAlive() || s.run == null || !s.run.isAlive()) {
            fin(s, false);
            return;
        }
        s.t++;
        ServerLevel l = s.l;
        Vec3 r = s.div.position();
        ServerPlayer a = jugador(l, r);
        double i = 0, c = 1;
        if (a != null) {
            double y = a.getX() - r.x, m = a.getZ() - r.z, len = Math.hypot(y, m);
            if (len > 1e-3) {
                i = y / len;
                c = m / len;
            }
        }
        if (s.phase.equals("approach")) {
            EvUtil.move(s.run, s.rpos, hacia(s.rpos, r));
            double tx = s.rpos.x - i * DG, tz = s.rpos.z - c * DG, dx = tx - r.x, dz = tz - r.z, x = Math.hypot(dx, dz);
            if (x > 0.3 && s.t < MAXA) {
                double st2 = Math.min(VEL, x), k = r.x + dx / x * st2, w = r.z + dz / x * st2;
                double b = r.y < s.rpos.y ? Math.min(s.rpos.y, r.y + 0.4) : r.y > s.rpos.y ? Math.max(s.rpos.y, r.y - 0.6) : r.y;
                EvUtil.move(s.div, new Vec3(k, b, w), EvUtil.yawTo(0, 0, dx, dz));
                return;
            }
            s.gpos = new Vec3(tx, s.rpos.y, tz);
            EvUtil.move(s.div, s.gpos, s.div.getYRot());
            s.div.setProp("fase", 4);
            s.phase = "fight";
            s.t = 0;
            return;
        }
        int t = s.t;
        EvUtil.move(s.div, s.gpos, s.div.getYRot());
        Vec3 sp = new Vec3(s.gpos.x + i * DG, 0, s.gpos.z + c * DG);
        double top = s.gpos.y + BRT - IRT, f = s.rpos.y;
        if (t >= CG && t < IS) {
            double y = (t - CG) / (double) (IS - CG);
            f = s.rpos.y + (top - s.rpos.y) * (y * y * (3 - 2 * y));
        } else if (t >= IS && t < I0) f = top + Math.sin(t * 0.9) * 0.05;
        else if (t >= I0) f = Math.max(s.rpos.y, top - (t - I0) * 0.8);
        if (t == CG) {
            s.run.setProp("fase", 4);
            l.playSound(null, r.x, r.y, r.z, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2f, 0.5f);
        }
        float u = a != null ? EvUtil.yawTo(sp.x, sp.z, a.getX(), a.getZ()) : 0;
        EvUtil.move(s.run, new Vec3(sp.x, f, sp.z), u);
        Vec3 d = new Vec3(sp.x, f + 3.2, sp.z);
        if (t == IO) {                                      // lo parte por la mitad
            s.run.setProp("mitad", 1);
            GoatManoEvent.eo(l, d);
            GoatManoEvent.eo(l, d);
            GoatManoEvent.eo(l, d.add(0, -1, 0));
            for (Player q : l.players())
                if (q instanceof ServerPlayer pq && pq.distanceTo(s.div) <= 80) {
                    EvUtil.play(pq, "stalker.run_crack_1", 1f, 0.9f + RND.nextFloat() * 0.2f);
                    EvUtil.play(pq, "stalker.js_crack2", 1f, 0.7f);
                }
            l.playSound(null, r.x, r.y, r.z, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2f, 0.4f);
        }
        if (t > IO && t < I0 && t % 3 == 0)
            l.sendParticles(SANGRE, d.x + (RND.nextDouble() - 0.5) * 0.6, d.y - RND.nextDouble() * 1.2, d.z + (RND.nextDouble() - 0.5) * 0.6, 3, 0.05, 0.05, 0.05, 0);
        if (t == I0 + 6) GoatManoEvent.eo(l, new Vec3(sp.x, s.rpos.y + 0.5, sp.z));
        if (t >= FIN) fin(s, true);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        MinecraftServer sv = ServerLifecycleHooks.getCurrentServer();
        if (sv == null) {
            st = null;
            return;
        }
        if (st != null) tick(st);
        else if (sv.getTickCount() % 10 == 0 && !StalkerEntity.ACTIVE.isEmpty()) busca();
    }
}
