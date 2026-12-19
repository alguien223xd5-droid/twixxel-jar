package com.twixxel.stalker.event;

import com.twixxel.stalker.TwixxelMod;
import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Base de las peleas con despiece de la 7.6.6 (G8): PeleaDesc (cabra contra el Desconocido) y PeleaSufrimiento (cabra contra
 * "Nuestra diversion"). Ayudantes del addon (main.js P54596-54898): Sr = punto en el eje de la pelea, Te = sonido a todos
 * (a 96 bl), oi = sangre twixxel:sangre_<tipo> (aqui particulas de vanilla), n_ = explosiones, zo = fase del actor.
 * Los trozos (pdesc_limb / psuf_parte) vuelan con fisica simple (vy -0.045/t) y al tocar el suelo ponen la prop suelo.
 * Solo hay una pelea con despiece a la vez.
 */
public abstract class GoreFight {
    static final int RANGE = 96;
    static final Random RND = new Random();
    /** Entidades de las dos peleas: sueltas (huevo, comando /summon o guardadas al cerrar) se quitan. */
    static final Set<String> PUPPETS = Set.of("pdesc_goat", "pdesc_goatevil", "pdesc_unknown", "pdesc_limb", "psuf_cabra", "psuf_victima", "psuf_parte",
            "prg_run", "prg_parte", "pcv_creador", "pcv_vendado");                       // Tanda 77 (G9)
    /** Huevos de las peleas que lleva esta base (pelea_gritante va en PeleaEvent). */
    static final Set<String> EGGS = Set.of("pelea_desc", "pelea_sufrimiento", "pelea_rg", "pelea_hello", "pelea_ansiedad");

    static final class Actor {
        StalkerEntity e;
        double s, h, h0, d;
    }

    static final class Trozo {
        StalkerEntity e;
        double x, y, z, vx, vy, vz;
        boolean suelo;
    }

    final ServerLevel level;
    final Vec3 A;
    double vx, vz, Rx, Rz;
    float yaw;
    int t;
    final Map<String, Actor> a = new HashMap<>();
    final List<Trozo> trozos = new ArrayList<>();
    final List<StalkerEntity> extra = new ArrayList<>();

    static GoreFight cur;

    /** Tanda 77: para las peleas que arman su propio eje (PeleaRG, PeleaHello, PeleaAnsiedad, CreadorVsVendado, LocustBoiled). */
    GoreFight(ServerLevel l, Vec3 anchor) {
        level = l;
        A = anchor;
    }

    /** Distancia a la que se oye/ve la pelea (Te() del addon: 96; Creador 72, Locust 80). */
    double range() {
        return RANGE;
    }

    /** Arma el eje: v hacia el jugador mas cercano, R perpendicular (del lado con suelo a ka bloques). */
    GoreFight(ServerLevel l, Vec3 anchor, ServerPlayer near, double ka) {
        level = l;
        A = anchor;
        double dx = near.getX() - anchor.x, dz = near.getZ() - anchor.z, len = Math.hypot(dx, dz);
        if (len < 1e-4) {
            dx = 0;
            dz = 1;
            len = 1;
        }
        vx = dx / len;
        vz = dz / len;
        Rx = vz;
        Rz = -vx;
        int side = 1;
        for (int f : new int[]{1, -1}) {
            Integer g = EvUtil.ground(l, anchor.x + Rx * -ka * f, anchor.z + Rz * -ka * f, anchor.y);
            if (g != null && Math.abs(g - anchor.y) <= 2.5) {
                side = f;
                break;
            }
        }
        Rx *= side;
        Rz *= side;
        yaw = (float) (Math.atan2(-vx, vz) * 180 / Math.PI - 90 + (side < 0 ? 180 : 0));
    }

    public static boolean active() {
        return cur != null || PeleaDesc.pending();
    }

    /** Otra pelea (de las de antes o de esta base) en marcha. */
    static boolean otherFight() {
        return active() || PeleaEvent.active() || DuoFight.active();
    }

    /** Jugador mas cercano (horizontal, misma dimension, cualquier distancia): Jt() del addon. */
    static ServerPlayer nearestAny(ServerLevel l, Vec3 at) {
        ServerPlayer best = null;
        double bd = Double.MAX_VALUE;
        for (ServerPlayer q : l.players()) {
            if (!EvUtil.ok(q)) continue;
            double d = Math.hypot(q.getX() - at.x, q.getZ() - at.z);
            if (d < bd) {
                bd = d;
                best = q;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ ayudantes

    Vec3 sr(double s, double h, double d) {
        return new Vec3(A.x + Rx * s + vx * d, A.y + h, A.z + Rz * s + vz * d);
    }

    List<ServerPlayer> players() {
        List<ServerPlayer> out = new ArrayList<>();
        double r = range();
        for (ServerPlayer q : level.players()) if (EvUtil.ok(q) && Math.hypot(q.getX() - A.x, q.getZ() - A.z) < r) out.add(q);
        return out;
    }

    static SoundEvent sound(String id) {
        switch (id) {
            case "mob.ravager.roar": return SoundEvents.RAVAGER_ROAR;
            case "mob.ravager.step": return SoundEvents.RAVAGER_STEP;
            case "mob.ravager.bite": return SoundEvents.RAVAGER_ATTACK;
            case "mob.warden.roar": return SoundEvents.WARDEN_ROAR;
            case "mob.warden.attack_impact": return SoundEvents.WARDEN_ATTACK_IMPACT;
            case "mob.ravager.hurt": return SoundEvents.RAVAGER_HURT;
            case "mob.irongolem.hit": return SoundEvents.IRON_GOLEM_HURT;
            case "damage.fallbig": return SoundEvents.PLAYER_BIG_FALL;
            case "random.bow": return SoundEvents.ARROW_SHOOT;
            case "random.explode": return SoundEvents.GENERIC_EXPLODE;
            case "random.hurt": return SoundEvents.PLAYER_HURT;
            case "ambient.weather.thunder": return SoundEvents.LIGHTNING_BOLT_THUNDER;
            case "mob.zombie.wood": return SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR;
            default: return EvUtil.se(id);
        }
    }

    /** Te(): sonido a todos los jugadores de la pelea. */
    void snd(String id, double vol, double pitch) {
        SoundEvent s = sound(id);
        if (s == null) return;
        for (ServerPlayer q : players()) q.playNotifySound(s, SoundSource.HOSTILE, (float) vol, (float) pitch);
    }

    /** dim.playSound(): sonido en una posicion (lo oye quien este cerca). */
    void sndAt(String id, Vec3 p, double vol, double pitch) {
        SoundEvent s = sound(id);
        if (s != null) level.playSound(null, p.x, p.y, p.z, s, SoundSource.HOSTILE, (float) vol, (float) pitch);
    }

    /** twixxel:humo_negro (humo de vanilla) en una columna de 4 bl. */
    void humo(Vec3 p, int n) {
        level.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y + 2, p.z, n * 3, 0.6, 1.3, 0.6, 0.01);
    }

    /** Quita un actor con humo (twxRG_Fin / twxHG_Fin / ft() del addon). */
    void fuera(StalkerEntity e, int n) {
        if (e == null || !e.isAlive()) return;
        humo(e.position(), n);
        e.discard();
    }

    /** Quita los textos de los stalkers que se pasan a la pelea (setActionBar("") + title clear del addon). */
    static void limpia(ServerLevel l, String... sonidos) {
        for (ServerPlayer q : l.players()) {
            q.displayClientMessage(net.minecraft.network.chat.Component.empty(), true);
            q.connection.send(new net.minecraft.network.protocol.game.ClientboundClearTitlesPacket(true));
            for (String s : sonidos) EvUtil.stop(q, s);
        }
    }

    /** camerashake add @s amp seg positional. */
    void shake(double amp, double secs) {
        for (ServerPlayer q : players()) Net.shake(q, (float) amp, (int) Math.round(secs * 20));
    }

    void fase(String key, int v) {
        Actor ac = a.get(key);
        if (ac != null && ac.e != null && ac.e.isAlive()) ac.e.setProp("fase", v);
    }

    void place(String key) {
        Actor ac = a.get(key);
        if (ac == null || ac.e == null || !ac.e.isAlive()) return;
        EvUtil.move(ac.e, sr(ac.s, ac.h, ac.d), yaw);
    }

    StalkerEntity spawn(String id, Vec3 at) {
        StalkerEntity e = SpawnHelper.createScripted(level, id, at, yaw);
        if (e != null) e.noCulling = true;
        return e;
    }

    Actor actor(String key, String id, double s, double h, double d) {
        Actor ac = new Actor();
        ac.s = s;
        ac.h = h;
        ac.h0 = h;
        ac.d = d;
        ac.e = spawn(id, sr(s, h, d));
        a.put(key, ac);
        return ac;
    }

    /** n_(): columna de explosiones. */
    void boom(Vec3 v, int n) {
        for (int i = 0; i < n; i++) level.sendParticles(ParticleTypes.EXPLOSION, v.x, v.y + 0.5 + i * 0.9, v.z, 1, 0, 0, 0, 0);
    }

    private static final Vector3f RED = new Vector3f(.55f, 0f, 0f);

    /** oi(): sangre twixxel:sangre_<tipo> (chorro, trozos, salpica, gota, charco) con particulas de vanilla. */
    void blood(String kind, Vec3 p, Vec3 dir, double size) {
        blood(level, kind, p, dir, size);
    }

    public static void blood(ServerLevel l, String kind, Vec3 p, Vec3 dir, double size) {
        DustParticleOptions dust = new DustParticleOptions(RED, (float) Math.max(.6, Math.min(2.5, size * 1.1)));
        BlockParticleOption block = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState());
        switch (kind) {
            case "gota":
                l.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.REDSTONE_BLOCK.defaultBlockState()), p.x, p.y, p.z, 1, .06, .06, .06, 0);
                break;
            case "salpica":
                l.sendParticles(dust, p.x, p.y, p.z, (int) (12 * size), .3 * size, .25 * size, .3 * size, .05);
                l.sendParticles(block, p.x, p.y, p.z, (int) (5 * size), .2, .2, .2, .1);
                break;
            case "chorro":
                for (int i = 0, n = (int) (9 * size); i < n; i++)
                    l.sendParticles(block, p.x, p.y, p.z, 0, dir.x + (RND.nextDouble() - .5) * .3, dir.y + (RND.nextDouble() - .5) * .3, dir.z + (RND.nextDouble() - .5) * .3, .9);
                l.sendParticles(dust, p.x, p.y, p.z, (int) (14 * size), .12, .12, .12, .1);
                break;
            case "trozos":
                l.sendParticles(block, p.x, p.y, p.z, (int) (14 * size), .3, .3, .3, .2);
                break;
            case "charco":
                l.sendParticles(dust, p.x, p.y + .05, p.z, (int) (18 * Math.max(.6, size)), .45 * Math.max(.6, size), 0, .45 * Math.max(.6, size), 0);
                break;
            default:
                l.sendParticles(dust, p.x, p.y, p.z, 6, .08, .08, .08, .1);
        }
    }

    /** Trozo que sale volando (velocidad inicial del addon). */
    void fly(StalkerEntity e, Vec3 at, double vx0, double vy0, double vz0) {
        Trozo tr = new Trozo();
        tr.e = e;
        tr.x = at.x;
        tr.y = at.y;
        tr.z = at.z;
        tr.vx = vx0;
        tr.vy = vy0;
        tr.vz = vz0;
        trozos.add(tr);
    }

    /** Fisica de los trozos. eps/landDy: el de la diversion aterriza 0.2 antes y queda 0.1 arriba; gotaDy: altura de la gota. */
    void physics(double eps, double landDy, double gotaDy, double charco) {
        for (Trozo tr : trozos) {
            if (tr.suelo || tr.e == null || !tr.e.isAlive()) continue;
            tr.vy -= 0.045;
            tr.x += tr.vx;
            tr.y += tr.vy;
            tr.z += tr.vz;
            Integer g = EvUtil.ground(level, tr.x, tr.z, tr.y + 1);
            if (g != null && tr.y <= g + eps && tr.vy < 0) {
                tr.y = g + landDy;
                tr.suelo = true;
                tr.e.setProp("suelo", 1);
                blood("charco", new Vec3(tr.x, g + 0.05, tr.z), Vec3.ZERO, charco);
                snd("mob.slime.big", 0.5, 1);
            } else if (t % 3 == 0) blood("gota", new Vec3(tr.x, tr.y + gotaDy, tr.z), Vec3.ZERO, 1);
            EvUtil.move(tr.e, new Vec3(tr.x, tr.y, tr.z), yaw);
        }
    }

    /** "Eres el siguiente" + goat_next_voice (titulo si+25 t). */
    void siguiente() {
        boolean es = Lang.es();
        for (ServerPlayer q : players()) {
            EvUtil.play(q, es ? "stalker.goat_next_voice_es" : "stalker.goat_next_voice", 1f, 1f);
            Net.title(q, es ? "Eres el siguiente" : "You're next", (es ? 42 : 34) + 31);
        }
    }

    /** JN() / twxPS_Fin(): explosion en cada actor y se quita todo. */
    void end() {
        if (cur == this) cur = null;
        for (Actor ac : a.values()) {
            if (ac.e != null && ac.e.isAlive()) {
                boom(ac.e.position(), 3);
                ac.e.discard();
            }
        }
        for (StalkerEntity e : extra) if (e != null && e.isAlive()) {
            boom(e.position(), 2);
            e.discard();
        }
        for (Trozo tr : trozos) if (tr.e != null && tr.e.isAlive()) tr.e.discard();
    }

    /** Quita un stalker real que entra en la pelea (la cabra, el Desconocido, la diversion) sin su musica. */
    static void quita(StalkerEntity e) {
        if (e == null || !e.isAlive()) return;
        e.silence();
        e.discard();
    }

    /** Un tick de la escena (t ya incrementado). */
    abstract void step();

    // ------------------------------------------------------------------ eventos

    /** Se registra en TwixxelMod: lleva las dos peleas, los huevos y la limpieza. */
    public static final class GoreFightEvents {
        @SubscribeEvent
        public void onTick(TickEvent.ServerTickEvent ev) {
            if (ev.phase != TickEvent.Phase.END) return;
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server == null) return;
            try {
                PeleaDesc.tickPending(server);
                GoreFight f = cur;
                if (f != null) {
                    f.t++;
                    if (f.players().isEmpty() && f.t > 40) {
                        f.end();
                        return;
                    }
                    f.step();
                } else if (server.getTickCount() % 20 == 0) {
                    PeleaSufrimiento.autoCheck(server);
                    if (cur == null) PeleaRG.autoCheck(server);             // Tanda 77 (G9)
                    if (cur == null) PeleaHello.autoCheck(server);
                    if (cur == null) CreadorVsVendado.autoCheck(server);
                    if (cur == null) LocustBoiled.autoCheck(server);
                }
                if (server.getTickCount() % 20 == 0) PeleaAnsiedad.watch(server);     // 10 % de cada "te gusta la vida"
            } catch (Exception ex) {
                TwixxelMod.LOGGER.error("[twixxel] pelea con despiece: error", ex);
                if (cur != null) cur.end();
                cur = null;
            }
        }

        /** Huevos pelea_desc / pelea_sufrimiento; los titeres sueltos se quitan. */
        @SubscribeEvent
        public void onJoin(EntityJoinLevelEvent ev) {
            if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se) || se.isScripted()) return;
            String id = se.getDefId();
            boolean egg = EGGS.contains(id);
            if (!egg && !PUPPETS.contains(id)) return;
            ev.setCanceled(true);
            if (ev.loadedFromDisk() || !egg || !(ev.getLevel() instanceof ServerLevel sl)) return;
            Vec3 at = se.position();
            sl.getServer().execute(() -> {
                if (active()) {
                    ServerPlayer q = nearestAny(sl, at);
                    if (q != null && !id.equals("pelea_desc") && !id.equals("pelea_sufrimiento"))
                        EvUtil.bar(q, "\u00a7cYa hay una pelea en curso", "\u00a7cA fight is already happening");
                    return;
                }
                switch (id) {
                    case "pelea_desc" -> PeleaDesc.start(sl, at, null, null);
                    case "pelea_sufrimiento" -> PeleaSufrimiento.start(sl, at, null, null);
                    case "pelea_rg" -> PeleaRG.egg(sl, at);
                    case "pelea_hello" -> PeleaHello.egg(sl, at);
                    default -> PeleaAnsiedad.egg(sl, at);
                }
            });
        }

        @SubscribeEvent
        public void onStopped(ServerStoppedEvent ev) {
            cur = null;
            PeleaDesc.clearPending();
            PeleaAnsiedad.clear();
        }
    }
}
