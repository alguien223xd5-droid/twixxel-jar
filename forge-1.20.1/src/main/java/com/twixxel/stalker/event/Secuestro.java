package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Tanda 80 (7.6.6, Rat()/Lat() P48660-49090): el RUN secuestra mascotas. Si un RUN te persigue y pasa a 8 bloques de una
 * mascota (2-6), deja la persecucion, la agarra (prop secuestro 1, modelo sec_hold) y dice "El sufrimiento que descubri
 * secuestrando a tu mascota..."; luego se la lleva caminando hacia atras y a los 20 s desaparecen los dos (la pierdes).
 * Tres golpes en la cabeza la sueltan (corre 16 bl): "NO DEBISTE HACER ESO", cuenta 5..1 y viene el evil (o el RUN rojo).
 */
public final class Secuestro {
    private static final Set<String> MASCOTAS = Set.of("mascota2", "mascota3", "mascota4", "mascota5", "mascota6");
    private static final double ALCANCE = 8, CERCA = 1.6, VEL = 0.32, VEL_IR = 0.13, CABEZA = 4.3, HUYE = 16, MATA = 1.4;
    private static final int GOLPES = 3, IR = 400, CUENTA = 55, CUENTA_FIN = 115, PERSIGUE = 1200;
    private static final int[] CU_ES = {1, 24, 44, 63, 84}, CU_EN = {1, 21, 41, 63, 86};

    private static final class St {
        ServerLevel l;
        StalkerEntity e, pet;
        UUID pid, hitBy;
        String phase = "walk";
        int t, heads;
        Vec3 ppos, hold, fa, fb;
        double fk = 1;
    }

    private static St st;

    public static boolean active() {
        return st != null;
    }

    private static boolean es() {
        return Lang.es();
    }

    private static String bs(String k) {
        return "stalker." + k + (es() ? "_es" : "");
    }

    private static List<ServerPlayer> cerca(St s, Vec3 at, double r) {
        List<ServerPlayer> out = new ArrayList<>();
        for (Player q : s.l.players())
            if (q instanceof ServerPlayer sp && Math.hypot(sp.getX() - at.x, sp.getZ() - at.z) <= r) out.add(sp);
        return out;
    }

    /** Cat(): la mascota (2-6) mas cercana a 8 bl del RUN. */
    private static StalkerEntity mascota(StalkerEntity run) {
        StalkerEntity best = null;
        double bd = 1e9;
        for (StalkerEntity m : run.level().getEntitiesOfClass(StalkerEntity.class, run.getBoundingBox().inflate(ALCANCE, 4, ALCANCE))) {
            if (!m.isAlive() || m.isScripted() || !MASCOTAS.contains(m.getDefId()) || Math.abs(m.getY() - run.getY()) > 4) continue;
            double d = Math.hypot(m.getX() - run.getX(), m.getZ() - run.getZ());
            if (d <= ALCANCE && d < bd) {
                bd = d;
                best = m;
            }
        }
        return best;
    }

    /** Cada 10 ticks: un RUN de verdad (no el del sueno) persiguiendo cerca de una mascota. */
    private static void busca(MinecraftServer sv) {
        for (StalkerEntity r : StalkerEntity.ACTIVE) {
            if (!r.isAlive() || r.isScripted() || !"stalker_run".equals(r.getDefId()) || r.fieldPhase() != 2 || r.getProp("skin") != 0) continue;
            if (!(r.level() instanceof ServerLevel)) continue;
            StalkerEntity m = mascota(r);
            if (m == null) continue;
            ServerPlayer v = EvUtil.nearest((ServerLevel) r.level(), r.position());
            inicia(r.position(), r.getYRot(), (ServerLevel) r.level(), m, v);
            r.silence();
            r.discard();
            return;
        }
    }

    /** Rat(): el RUN titere va por la mascota. */
    private static boolean inicia(Vec3 at, float yaw, ServerLevel l, StalkerEntity pet, ServerPlayer v) {
        StalkerEntity e = SpawnHelper.createScripted(l, "stalker_run", at, yaw);
        if (e == null) return false;
        StalkerEntity.ACTIVE.add(e);
        e.addTag("twx_sec");
        e.setProp("fase", 2);
        e.setProp("secuestro", 0);
        pet.freezeForScene();
        pet.addTag("sentada");
        St s = new St();
        s.l = l;
        s.e = e;
        s.pet = pet;
        s.pid = v != null ? v.getUUID() : null;
        s.ppos = pet.position();
        st = s;
        return true;
    }

    /** /twixxel event secuestro: el RUN sale a 6 bl de tu mascota (2-6) mas cercana (24 bl). */
    public static boolean command(ServerPlayer p) {
        if (st != null) {
            SpawnHelper.lastFail = es() ? "ya hay uno" : "there is already one";
            return false;
        }
        StalkerEntity best = null;
        double bd = 1e9;
        for (StalkerEntity m : p.level().getEntitiesOfClass(StalkerEntity.class, p.getBoundingBox().inflate(24))) {
            if (!m.isAlive() || m.isScripted() || !MASCOTAS.contains(m.getDefId())) continue;
            double d = m.distanceTo(p);
            if (d < bd) {
                bd = d;
                best = m;
            }
        }
        if (best == null) {
            SpawnHelper.lastFail = es() ? "no hay mascota (2-6) a 24 bloques" : "no pet (2-6) within 24 blocks";
            return false;
        }
        ServerLevel l = p.serverLevel();
        Vec3 d = best.position().subtract(p.position());
        double len = Math.hypot(d.x, d.z);
        if (len < 1e-3) d = p.getLookAngle();
        len = Math.max(1e-3, Math.hypot(d.x, d.z));
        double x = best.getX() + d.x / len * 6, z = best.getZ() + d.z / len * 6;
        Integer y = EvUtil.ground(l, x, z, best.getY());
        Vec3 at = new Vec3(x, y != null ? y : best.getY(), z);
        return inicia(at, EvUtil.yawTo(x, z, best.getX(), best.getZ()), l, best, p);
    }

    private static void suelta(StalkerEntity pet) {
        if (pet == null || !pet.isAlive()) return;
        pet.setScripted(false);
        pet.noPhysics = false;
        pet.setNoGravity(false);
    }

    private static void fin(St s, boolean pierdeMascota) {
        if (st == s) st = null;
        for (ServerPlayer q : s.l.getServer().getPlayerList().getPlayers())
            for (String k : new String[]{"sec_voz", "sec_nodebiste", "sec_cuenta"}) EvUtil.stop(q, "stalker." + k);
        if (pierdeMascota && s.pet != null && s.pet.isAlive()) {
            EvUtil.smoke(s.l, s.pet.position(), 20);
            s.pet.discard();
        } else suelta(s.pet);
        if (s.e != null && s.e.isAlive()) s.e.discard();
    }

    private static ServerPlayer jugador(St s, UUID id) {
        if (id == null) return null;
        ServerPlayer p = s.l.getServer().getPlayerList().getPlayer(id);
        return p != null && p.isAlive() && p.level() == s.l ? p : null;
    }

    private static double suelo(St s, double x, double y, double z) {
        Integer g = EvUtil.stand(s.l, x, z, y, 4, 2);
        return g != null ? g : y;
    }

    private static void tick(St s) {
        StalkerEntity e = s.e;
        if (e == null || !e.isAlive()) {
            fin(s, false);
            return;
        }
        s.t++;
        Vec3 o = e.position();
        List<ServerPlayer> near = cerca(s, o, 48);
        ServerPlayer a = jugador(s, s.pid);
        if (a == null || a.distanceTo(e) > 48) a = near.isEmpty() ? null : near.get(0);
        switch (s.phase) {
            case "walk": {
                if (s.pet == null || !s.pet.isAlive()) {
                    fin(s, false);
                    return;
                }
                EvUtil.move(s.pet, s.ppos, s.pet.getYRot());
                double dx = s.ppos.x - o.x, dz = s.ppos.z - o.z, d = Math.hypot(dx, dz);
                if (d > CERCA && s.t < 80) {
                    double st2 = Math.min(VEL, d - CERCA + 0.05), x = o.x + dx / d * st2, z = o.z + dz / d * st2;
                    EvUtil.move(e, new Vec3(x, suelo(s, x, o.y, z), z), EvUtil.yawTo(o.x, o.z, s.ppos.x, s.ppos.z));
                    return;
                }
                s.hold = o;
                e.setProp("fase", 0);
                e.setProp("secuestro", 1);
                s.phase = "hold";
                s.t = 0;
                s.heads = 0;
                return;
            }
            case "hold":
            case "leave": {
                if (s.pet == null || !s.pet.isAlive()) {
                    fin(s, false);
                    return;
                }
                Vec3 i = s.hold;
                if (s.phase.equals("leave")) {
                    Vec3 from = a != null ? a.position() : o;
                    double gx = o.x - from.x, gz = o.z - from.z, z0 = Math.hypot(gx, gz);
                    if (z0 < 1e-3) z0 = 1;
                    double x = o.x + gx / z0 * VEL_IR, z = o.z + gz / z0 * VEL_IR;
                    i = new Vec3(x, suelo(s, x, o.y, z), z);
                    s.hold = i;
                    if (s.t >= IR) {
                        fin(s, true);
                        return;
                    }
                }
                Vec3 c = a != null ? a.position() : i.add(1, 0, 0);
                float yaw = EvUtil.yawTo(i.x, i.z, c.x, c.z);
                EvUtil.move(e, i, yaw);
                double lx = c.x - i.x, lz = c.z - i.z, u = Math.hypot(lx, lz);
                if (u < 1e-3) u = 1;
                lx /= u;
                lz /= u;
                double d = Math.sin(s.t * 0.9) * 0.05, y = Math.cos(s.t * 1.3) * 0.06;
                EvUtil.move(s.pet, new Vec3(i.x + lx * 0.3 - lz * d, i.y + 1 + y, i.z + lz * 0.3 + lx * d), yaw + 180 + (float) (Math.sin(s.t * 0.7) * 25));
                if (s.hitBy != null) {
                    huye(s);
                    return;
                }
                if (s.phase.equals("hold")) {
                    if (s.t == 1) for (ServerPlayer q : cerca(s, i, 40)) EvUtil.play(q, bs("sec_voz"), 1f, 1f);
                    int len = es() ? 140 : 112;
                    if (a != null && s.t % 20 == 1 && s.t < len)
                        a.displayClientMessage(Component.literal("\u00a74" + (es() ? "El sufrimiento que descubr\u00ed secuestrando a tu mascota..." : "The suffering I discovered kidnapping your pet...")), true);
                    if (s.t >= len) {
                        s.phase = "leave";
                        s.t = 0;
                    }
                }
                return;
            }
            case "flee": {
                if (s.pet != null && s.pet.isAlive() && s.fk < 1) {          // la mascota sale corriendo
                    s.fk = Math.min(1, s.fk + 0.025);
                    double x = s.fa.x + (s.fb.x - s.fa.x) * s.fk, z = s.fa.z + (s.fb.z - s.fa.z) * s.fk;
                    EvUtil.move(s.pet, new Vec3(x, suelo(s, x, s.pet.getY(), z), z), EvUtil.yawTo(s.fa.x, s.fa.z, s.fb.x, s.fb.z));
                    if (s.fk >= 1) suelta(s.pet);
                }
                ServerPlayer h = jugador(s, s.hitBy);
                if (h == null) h = a;
                if (h != null) EvUtil.move(e, s.hold, EvUtil.yawTo(s.hold.x, s.hold.z, h.getX(), h.getZ()));
                int[] cu = es() ? CU_ES : CU_EN;
                if (s.t == CUENTA) for (ServerPlayer q : cerca(s, s.hold, 48)) EvUtil.play(q, bs("sec_cuenta"), 1f, 1f);
                for (int k = 0; k < cu.length; k++)
                    if (s.t == CUENTA + cu[k])
                        for (ServerPlayer q : cerca(s, s.hold, 48)) {
                            Net.title(q, "\u00a74" + (5 - k), 20);
                            q.sendSystemMessage(Component.literal("\u00a74<???> " + (5 - k)));
                        }
                if (s.t >= CUENTA + CUENTA_FIN) {
                    if (s.fk < 1) {
                        s.fk = 1;
                        suelta(s.pet);
                    }
                    if (h != null && !evilActivo() && SpawnHelper.spawnChase(h, "stalker_evil", true)) {    // viene el evil
                        fin(s, false);
                        return;
                    }
                    s.phase = "chase";                                         // si no, el RUN rojo te persigue
                    s.t = 0;
                    e.setProp("secuestro", 3);
                    e.setProp("fase", 2);
                    if (h != null) {
                        s.pid = h.getUUID();
                        Net.title(h, "\u00a74" + nodebiste(), 50);
                    }
                }
                return;
            }
            default: {                                                         // chase: 0.3 bl/t, mata a 1.4
                ServerPlayer p = jugador(s, s.pid);
                if (p == null || s.t >= PERSIGUE) {
                    fin(s, false);
                    return;
                }
                double dx = p.getX() - o.x, dz = p.getZ() - o.z, u = Math.hypot(dx, dz);
                if (u <= MATA && Math.abs(p.getY() - o.y) <= 3 && !BedHide.isHidden(p.getUUID())) {
                    fin(s, false);
                    JumpScare.kill(p, "stalker_run");
                    return;
                }
                if (u > 1) {
                    double x = o.x + dx / u * 0.3, z = o.z + dz / u * 0.3;
                    Vec3 np = new Vec3(x, suelo(s, x, o.y, z), z);
                    if (!EvUtil.free(s.l, np.x, np.y + 0.1, np.z) || !EvUtil.free(s.l, np.x, np.y + 1.1, np.z)) np = new Vec3(x, o.y, z);
                    EvUtil.move(e, np, EvUtil.yawTo(o.x, o.z, p.getX(), p.getZ()));
                }
            }
        }
    }

    private static boolean evilActivo() {
        for (StalkerEntity x : StalkerEntity.ACTIVE)
            if (x.isAlive() && (x.getDefId().equals("stalker_evil") || x.getDefId().equals("stalker_goatevil"))) return true;
        return false;
    }

    private static String nodebiste() {
        return es() ? "NO DEBISTE HACER ESO" : "YOU SHOULDN'T HAVE DONE THAT";
    }

    /** Lat(): tres golpes en la cabeza -> suelta la mascota. */
    private static void huye(St s) {
        s.phase = "flee";
        s.t = 0;
        s.hold = s.e.position();
        s.e.setProp("secuestro", 2);
        s.e.setProp("fase", 2);
        if (s.pet != null && s.pet.isAlive()) {
            Vec3 o = s.pet.position();
            double r = o.x - s.hold.x, a = o.z - s.hold.z, i = Math.hypot(r, a);
            if (i < 1e-3) i = 1;
            s.fa = new Vec3(o.x, s.hold.y, o.z);
            s.fb = new Vec3(s.hold.x + r / i * HUYE, s.hold.y, s.hold.z + a / i * HUYE);
            s.fk = 0;
        }
        for (ServerPlayer q : cerca(s, s.hold, 48)) {
            EvUtil.stop(q, "stalker.sec_voz");
            EvUtil.play(q, bs("sec_nodebiste"), 1f, 1f);
            Net.title(q, "\u00a74" + nodebiste(), 56);
        }
    }

    /** Golpes al RUN mientras sostiene la mascota: solo cuentan en la cabeza (a 4.3 bl de sus pies). */
    @SubscribeEvent
    public void onAttack(AttackEntityEvent ev) {
        St s = st;
        if (s == null || ev.getTarget() != s.e) return;
        ev.setCanceled(true);
        if (!(ev.getEntity() instanceof ServerPlayer p) || (!s.phase.equals("hold") && !s.phase.equals("leave")) || s.hitBy != null) return;
        Vec3 eye = p.getEyePosition(), r = p.getLookAngle();
        double i = r.x * r.x + r.z * r.z, c;
        if (i < 0.01) c = r.y > 0 ? 99 : -99;
        else {
            double k = Math.max(0, ((s.e.getX() - eye.x) * r.x + (s.e.getZ() - eye.z) * r.z) / i);
            c = eye.y + r.y * k - s.e.getY();
        }
        if (c < CABEZA) {
            p.displayClientMessage(Component.literal(es() ? "\u00a77\u00a1P\u00e9gale en la cabeza!" : "\u00a77Hit it in the head!"), true);
            return;
        }
        s.heads++;
        p.playNotifySound(SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5f, 1.6f);
        s.l.sendParticles(ParticleTypes.CRIT, s.e.getX(), s.e.getY() + 5.4, s.e.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
        if (s.heads >= GOLPES) {
            s.hitBy = p.getUUID();
            return;
        }
        p.displayClientMessage(Component.literal("\u00a7c" + (es() ? "Golpe en la cabeza " : "Head hit ") + s.heads + "/" + GOLPES), true);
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
        else if (sv.getTickCount() % 10 == 0 && !StalkerEntity.ACTIVE.isEmpty()) busca(sv);
    }

    /** El RUN titere que quedo guardado al cerrar el mundo se quita (Fs del addon). */
    @SubscribeEvent
    public void onJoin(net.minecraftforge.event.entity.EntityJoinLevelEvent ev) {
        if (!ev.getLevel().isClientSide() && ev.getEntity() instanceof StalkerEntity e && e.getTags().contains("twx_sec") && (st == null || st.e != e))
            ev.setCanceled(true);
    }
}
