package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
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
import java.util.UUID;

/**
 * LA CABRA POR LA VENTANA (goat_cabeza + goat_mano + goat_mano_lado + goat_mano_larga, 7.6.6, main.js P58967-59334, twxGW_*).
 * Sin reloj propio: durante una persecucion de la cabra, si estas dentro de casa y a 2.6 bl o menos de una ventana 2x2, hay un
 * 50 % (una tirada por persecucion). La cabra desaparece y se asoma en la ventana (goat_cabeza) con la mano de lado y "HOLA".
 * Mirarla 10 t -> grietas a 6/14/22 t y rompe el cristal a los 30 t. La mano te busca ("busca", hasta 500 t), si pasa a 1.5 bl
 * se estira (6 t) y te jala por la ventana (18 t) -> jumpscare de la cabra. Si no la miras en 600 t o te alejas 16 bl, se va.
 * La mano cambia de modelo: lado al asomarse, larga si mide mas de 2.6 bl, normal si no. /twixxel event goat_mano.
 */
public final class GoatManoEvent {
    public static final String CAB = "goat_cabeza", MANO = "goat_mano", LADO = "goat_mano_lado", LARGA = "goat_mano_larga";
    private static final double PROB = 0.5;
    private static final Random RND = new Random();
    private static final Map<UUID, Boolean> ROLLED = new HashMap<>();   // tirada por cabra (una por persecucion)

    private static final class Scene {
        ServerLevel level;
        UUID pid;
        Houses.Win w;
        String phase = "asoma";
        int t, look;
        StalkerEntity cab, hand, crack;
        Vec3 cabPos, anc, inC, side, from, start;
        boolean goat;          // salio de una persecucion (si no: comando)
    }

    private static Scene sc;

    public static boolean active() {
        return sc != null;
    }

    private static String txt() {
        return Lang.es() ? "\u00a7cHOLA" : "\u00a7cHELLO";
    }

    private static float ge(double x, double z) {
        return (float) (Math.atan2(-x, z) * 180 / Math.PI);
    }

    /** eo() del addon: polvo rojo + golpe critico. */
    static void eo(ServerLevel l, Vec3 p) {
        l.sendParticles(new DustParticleOptions(new Vector3f(0.6f, 0f, 0f), 1f), p.x, p.y + 0.4, p.z, 14, 0.45, 0.4, 0.45, 0);
        l.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 8, 0.2, 0.2, 0.2, 0.2);
    }

    /** Ventana 2x2 (Wo(t,true)) con el centro a 2.6 bl o menos del jugador (la mas cercana); null si no hay. */
    static Houses.Win near2x2(ServerPlayer p, double maxD) {
        ServerLevel l = p.serverLevel();
        BlockPos pb = p.blockPosition();
        Map<Long, Boolean> set = new HashMap<>();
        int r = (int) Math.ceil(maxD) + 1;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) for (int dy = -2; dy <= 2; dy++) {
            BlockPos q = pb.offset(dx, dy, dz);
            if (Houses.isGlass(l, q) || RunManoEvent.glass(l.getBlockState(q))) set.put(q.asLong(), true);
        }
        if (set.size() < 4) return null;
        Houses.Win best = null;
        double bd = 1e9;
        for (long k : set.keySet()) {
            BlockPos q = BlockPos.of(k);
            for (int axis = 0; axis < 2; axis++) {
                int ax = axis == 0 ? 1 : 0, az = axis == 0 ? 0 : 1;
                BlockPos b1 = q.offset(ax, 0, az), b2 = q.above(), b3 = q.offset(ax, 1, az);
                if (!set.containsKey(b1.asLong()) || !set.containsKey(b2.asLong()) || !set.containsKey(b3.asLong())) continue;
                double cx = axis == 0 ? q.getX() + 1 : q.getX() + .5, cz = axis == 0 ? q.getZ() + .5 : q.getZ() + 1;
                double dxp = p.getX() - cx, dzp = p.getZ() - cz;
                double along = axis == 0 ? dzp : dxp;
                if (Math.abs(along) < .3) continue;
                double hd = Math.hypot(dxp, dzp);
                if (hd > maxD || hd >= bd) continue;
                int out = along > 0 ? -1 : 1;
                Houses.Win w = new Houses.Win();
                w.blocks = List.of(q, b1, b2, b3);
                w.cx = cx;
                w.cz = cz;
                w.y = q.getY();
                w.qx = axis == 0 ? 0 : -out;
                w.qz = axis == 0 ? -out : 0;
                w.bottom = !set.containsKey(q.below().asLong()) && !set.containsKey(b1.below().asLong());
                w.axisX = axis == 0;
                best = w;
                bd = hd;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ inicio / fin
    /** /twixxel event goat_mano: necesita una ventana 2x2 cerca (sin cabra persiguiendo). */
    public static boolean command(ServerPlayer p) {
        if (sc != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay uno" : "there is already one";
            return false;
        }
        Houses.Win w = near2x2(p, 6);
        if (w == null) w = Houses.find2x2(p, false);
        if (w == null) {
            p.displayClientMessage(Component.literal(Lang.es() ? "Necesitas una ventana 2x2 cerca" : "You need a 2x2 window nearby"), true);
            SpawnHelper.lastFail = Lang.es() ? "sin ventana 2x2" : "no 2x2 window";
            return false;
        }
        return inicia(p, w, null);
    }

    /** twxGW_Inicia: la cabra (si viene de una persecucion) se quita y se asoma en la ventana. */
    private static boolean inicia(ServerPlayer pl, Houses.Win w, StalkerEntity goat) {
        ServerLevel l = pl.serverLevel();
        int o = w.qx, r = w.qz, i = -r, c = o;
        if (goat != null) {
            goat.freezeForScene();
            eo(l, goat.position());
            goat.discard();
        }
        Scene s = new Scene();
        s.level = l;
        s.pid = pl.getUUID();
        s.w = w;
        s.goat = goat != null;
        s.cabPos = new Vec3(w.cx - o * 0.75, w.y + 1, w.cz - r * 0.75);
        s.cab = SpawnHelper.createScripted(l, CAB, s.cabPos, ge(o, r));
        if (s.cab == null) return false;
        StalkerEntity.ACTIVE.add(s.cab);
        String gid = String.valueOf(BuiltInRegistries.BLOCK.getKey(l.getBlockState(w.blocks.get(0)).getBlock()));
        boolean thin = gid.contains("pane") || gid.contains("_bars") || gid.contains("_fence");
        Vec3 cp = new Vec3(w.cx + o * (thin ? 0.12 : 0.53), w.y, w.cz + r * (thin ? 0.12 : 0.53));
        s.crack = SpawnHelper.createScripted(l, "stalker_glass_crack", cp, ge(o, r));
        if (s.crack != null) s.crack.setProp("grieta", 0);
        s.anc = new Vec3(w.cx - o * 0.55 + i * 1.05, w.y + 0.75, w.cz - r * 0.55 + c * 1.05);
        s.inC = new Vec3(w.cx + o * 0.4, w.y + 0.6, w.cz + r * 0.4);
        s.side = new Vec3(w.cx - o * 0.35 - i * 0.55, w.y + 0.95, w.cz - r * 0.35 - c * 0.55);
        sc = s;
        eo(l, new Vec3(w.cx - o, w.y + 1, w.cz - r));
        pl.displayClientMessage(Component.literal(txt()), true);
        pl.playNotifySound(SoundEvents.GOAT_SCREAMING_AMBIENT, net.minecraft.sounds.SoundSource.HOSTILE, 0.6f, 0.5f);
        cadena(s, s.side);
        return true;
    }

    /** twxGW_Fin: quita todo; si te jalo, jumpscare de la cabra. */
    private static void fin(Scene s, boolean jalo) {
        if (sc == s) sc = null;
        if (s.cab != null && s.cab.isAlive() && !jalo) eo(s.level, s.cab.position());
        for (StalkerEntity e : new StalkerEntity[]{s.crack, s.hand, s.cab}) if (e != null && e.isAlive()) e.discard();
        if (jalo) {
            ServerPlayer p = s.level.getServer().getPlayerList().getPlayer(s.pid);
            if (p != null) {
                EvUtil.stop(p, "stalker.goat_chase");
                JumpScare.kill(p, "stalker_goat");
            }
        }
    }

    /** twxGW_Cadena: pone la mano en n (el modelo segun la fase y el largo desde el hombro). */
    private static void cadena(Scene s, Vec3 n) {
        double r = n.x - s.anc.x, a = n.z - s.anc.z, len = Math.sqrt(r * r + a * a + (n.y - s.anc.y) * (n.y - s.anc.y));
        float yaw = ge(r, a);
        String id = s.phase.equals("asoma") ? LADO : len > 2.6 ? LARGA : MANO;
        if (s.hand == null || !s.hand.isAlive() || !s.hand.getDefId().equals(id)) {
            if (s.hand != null && s.hand.isAlive()) s.hand.discard();
            s.hand = SpawnHelper.createScripted(s.level, id, n, yaw);
            if (s.hand == null) return;
        }
        EvUtil.move(s.hand, n, yaw);
    }

    /** twxGW_Mira: a menos de 24 bl y mirando casi directo (sin comprobar paredes, como el addon). */
    private static boolean mira(ServerPlayer p, Vec3 at) {
        Vec3 h = p.getEyePosition(), v = p.getLookAngle(), d = at.subtract(h);
        double len = d.length();
        return len < 24 && len > 1e-3 && v.dot(d) / len > 0.955;
    }

    private static void paso(Scene s) {
        ServerLevel l = s.level;
        ServerPlayer e = l.getServer().getPlayerList().getPlayer(s.pid);
        if (!EvUtil.ok(e) || e.level() != l) {
            fin(s, false);
            return;
        }
        s.t++;
        Houses.Win r = s.w;
        double a = Math.hypot(e.getX() - r.cx, e.getZ() - r.cz);
        Vec3 i = e.position();
        if (s.cab == null || !s.cab.isAlive()) {
            s.cab = SpawnHelper.createScripted(l, CAB, s.cabPos, ge(r.qx, r.qz));
            if (s.cab != null) StalkerEntity.ACTIVE.add(s.cab);
        } else EvUtil.move(s.cab, s.cabPos, ge(r.qx, r.qz));
        if (s.phase.equals("asoma")) {
            if (s.t % 10 == 0) e.displayClientMessage(Component.literal(txt()), true);
            double c = Math.sin(s.t * 0.15) * 0.12;
            cadena(s, s.side.add(0, c, 0));
            if (mira(e, s.cabPos)) s.look++;
            else s.look = Math.max(0, s.look - 1);
            if (s.look >= 10) {
                s.phase = "grieta";
                s.t = 0;
            } else if (s.t > 600 || a > 16) fin(s, false);
            return;
        }
        if (s.phase.equals("grieta")) {
            Vec3 G = new Vec3(r.cx - r.qx * 0.15, r.y + 1, r.cz - r.qz * 0.15);
            Vec3 B = new Vec3(s.anc.x + (G.x - s.anc.x) * 0.35, s.anc.y + (G.y - s.anc.y) * 0.35 + 0.2, s.anc.z + (G.z - s.anc.z) * 0.35);
            double K = 1;
            for (int Q : new int[]{6, 14, 22, 29}) {
                double W = Math.abs(s.t - Q);
                if (W < 4) K = Math.min(K, W / 4);
            }
            K = K * K;
            cadena(s, new Vec3(G.x + (B.x - G.x) * K, G.y + (B.y - G.y) * K, G.z + (B.z - G.z) * K));
            int[][] ev = {{6, 1, 1}, {14, 2, 2}, {22, 3, 3}};
            for (int[] x : ev) if (s.t == x[0]) {
                if (s.crack != null && s.crack.isAlive()) s.crack.setProp("grieta", x[1]);
                EvUtil.play(e, "stalker.wb_crack" + x[2], 1f, 1f);
                eo(l, new Vec3(r.cx, r.y + 1, r.cz));
            }
            if (s.t == 30) {
                if (s.crack != null && s.crack.isAlive()) s.crack.discard();
                s.crack = null;
                EvUtil.at(l, new Vec3(r.cx, r.y + 1, r.cz), SoundEvents.GLASS_BREAK, 1f, 1f);
                EvUtil.breakAll(l, r.blocks);
                s.phase = "busca";
                s.t = 0;
                s.anc = new Vec3(r.cx - r.qx * 0.6, r.y + 0.55, r.cz - r.qz * 0.6);
            }
            return;
        }
        double cx = i.x - s.inC.x, cz = i.z - s.inC.z;
        if (s.phase.equals("busca")) {
            double sa = Math.atan2(r.qz, r.qx), la = Math.atan2(cz, cx), f = la - sa;
            while (f > Math.PI) f -= 2 * Math.PI;
            while (f < -Math.PI) f += 2 * Math.PI;
            f = Math.max(-0.9, Math.min(0.9, f));
            double u = s.t * 0.06, d = sa + f * 0.5 + Math.sin(u) * 0.6 + Math.sin(u * 2.3) * 0.15;
            double y = Math.min(s.t / 30.0, 1) * (1.6 + Math.sin(u * 1.7) * 0.6);
            Vec3 m = new Vec3(s.inC.x + Math.cos(d) * y, s.inC.y + Math.sin(u * 1.3) * 0.3, s.inC.z + Math.sin(d) * y);
            cadena(s, m);
            if (s.t % 25 == 0) EvUtil.at(l, m, SoundEvents.STONE_STEP, 0.5f, 0.5f);
            double hd = Math.hypot(i.x - m.x, i.z - m.z), g = Math.abs(i.y + 0.9 - m.y);
            if (hd <= 1.5 && g <= 1.6 && s.t > 20) {
                s.phase = "estira";
                s.t = 0;
                s.from = m;
                EvUtil.play(e, "stalker.puertas_crack", 1f, 0.8f);
            } else if (s.t > 500) fin(s, false);
            return;
        }
        if (s.phase.equals("estira")) {
            double k = Math.min(1, s.t / 6.0);
            cadena(s, new Vec3(s.from.x + (i.x - s.from.x) * k, s.from.y + (i.y + 0.45 - s.from.y) * k, s.from.z + (i.z - s.from.z) * k));
            if (s.t >= 6) {
                s.phase = "jala";
                s.t = 0;
                s.start = i;
            }
            return;
        }
        // jala: te arrastra por la ventana rota hasta afuera
        double k = Math.min(1, s.t / 18.0), lk = k * k * (3 - 2 * k);
        Vec3 f = new Vec3(r.cx - r.qx * 1.2, r.y, r.cz - r.qz * 1.2);
        Vec3 u = new Vec3(s.start.x + (f.x - s.start.x) * lk, s.start.y + (f.y - s.start.y) * lk + Math.sin(lk * Math.PI) * 0.4, s.start.z + (f.z - s.start.z) * lk);
        EvUtil.place(e, u.x, u.y, u.z, ge(r.qx, r.qz), -10);
        cadena(s, u.add(0, 0.45, 0));
        if (s.t % 6 == 0) EvUtil.at(l, u, SoundEvents.STONE_STEP, 0.8f, 0.6f);
        if (s.t >= 18) fin(s, true);
    }

    /** Durante una persecucion de la cabra: dentro de casa y junto a una ventana 2x2 -> 50 % (una vez por persecucion). */
    private static void vigila(MinecraftServer server) {
        List<StalkerEntity> goats = new ArrayList<>();
        for (StalkerEntity e : StalkerEntity.ACTIVE)
            if (e.isAlive() && !e.isScripted() && "stalker_goat".equals(e.getDefId()) && e.isFieldChasing()) goats.add(e);
        ROLLED.keySet().removeIf(id -> goats.stream().noneMatch(g -> g.getUUID().equals(id)));
        for (StalkerEntity g : goats) {
            if (Boolean.FALSE.equals(ROLLED.get(g.getUUID()))) continue;
            ServerPlayer p = g.chasePlayer();
            if (!EvUtil.ok(p) || p.isCreative() || p.level() != g.level() || BedHide.isHidden(p.getUUID())) continue;
            Houses.Win w = near2x2(p, 2.6);
            if (w == null || !Houses.isInsideHouse(p)) continue;
            Boolean roll = ROLLED.get(g.getUUID());
            if (roll == null) {
                roll = RND.nextDouble() < PROB;
                ROLLED.put(g.getUUID(), roll);
            }
            if (!roll) continue;
            ROLLED.put(g.getUUID(), false);
            if (inicia(p, w, g)) return;
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        Scene s = sc;
        if (s != null) {
            try {
                paso(s);
            } catch (Exception ex) {
                com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] cabra por la ventana: error", ex);
                fin(s, false);
            }
            return;
        }
        if (server.getTickCount() % 5 != 0 || !com.twixxel.stalker.Config.NATURAL_SPAWNS.get()) return;
        try {
            vigila(server);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] cabra por la ventana (vigila): error", ex);
        }
    }

    /** La cabeza y las manos sueltas (summon, mundo guardado a medias) se quitan. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        String id = se.getDefId();
        if (!(id.equals(CAB) || id.equals(MANO) || id.equals(LADO) || id.equals(LARGA)) || se.isScripted()) return;
        ev.setCanceled(true);
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        sc = null;
        ROLLED.clear();
    }
}
