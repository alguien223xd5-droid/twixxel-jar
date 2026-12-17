package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * RUN QUE TOCA LA PUERTA (stalker_run_toca, 7.6.6, main.js P54900-55420, const o_).
 * Busca (repartido en varios ticks, radio 100) una puerta doble 2x2 a 7-100 bl. El RUN se pone por fuera, al lado de la
 * puerta, y la toca: fase 1/2 alternando cada 168 t con stalker.run_toca_puerta. Las puertas quedan cerradas y no se abren
 * ("La puerta no se abre..."). Si pasas al otro lado, cambia de lado. Si te acercas a 5 bl (tras 168 t o despues de
 * alejarte a mas de 6): no te puedes mover, abre las puertas (fase 3) y se asoma girando; a los 12 t "te estoy viendo"
 * (voz + chat). A los 72 t se echa atras (fase 4) y a los 96 t se va: 11 s de oscuridad + ceguera.
 * Natural: 5 min (clave "run_toca"). El lugar (lugar()) y el buscador (DoubleDoors) los usa tambien RunPuerta2Event.
 */
public final class RunTocaEvent {
    public static final String ID = "stalker_run_toca";
    static final String KNOCK = "stalker.run_toca_puerta";
    private static final Pattern NOT_SOLID = Pattern.compile("(^|_)(grass|fern|flower|dandelion|poppy|tulip|orchid|allium|bluet|daisy|lily|rose|peony|lilac|sapling|torch|rail|carpet|vine|vines|sign|button|lever|pressure_plate|tripwire|redstone_wire|snow|mushroom|bush|banner|cobweb|web|door|fence_gate|trapdoor|valley|ladder)$");
    private static final Random RND = new Random();

    /** H() del addon: donde se pone el RUN junto a la puerta doble (afuera, del lado contrario al jugador). */
    static final class Lugar {
        DoubleDoors.Pair par;
        Vec3 mid, c0, e;
        float yaw0;
        int s, c, tx, tz;
        double giro, nx, nz;
        BlockPos[] doors;

        /** Posicion girada (W del addon): k = 0 escondido al lado, 1 asomado 40 grados hacia la puerta. */
        Vec3 pos(double k) {
            double b = Math.toRadians(giro * k), vx = e.x - c0.x, vz = e.z - c0.z;
            return new Vec3(c0.x + vx * Math.cos(b) - vz * Math.sin(b), e.y, c0.z + vx * Math.sin(b) + vz * Math.cos(b));
        }

        float yaw(double k) {
            return (float) (yaw0 + giro * k);
        }
    }

    private static final class Scene {
        ServerLevel level;
        UUID pid;
        StalkerEntity e;
        Lugar L;
        String fase = "toca";
        int t, tt, cyc, ab = 1, cambioT;
        boolean armado, congelado;
        final Set<UUID> oyentes = new HashSet<>();
    }

    private static Scene sc;
    private static boolean searching;

    public static boolean active() {
        return sc != null || searching;
    }

    // ------------------------------------------------------------------ bloques
    private static String path(BlockState s) {
        var k = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        return k == null ? "" : k.getPath();
    }

    /** wo() del addon: bloque "solido" (no aire/liquido ni flores, antorchas, puertas...). */
    static boolean wo(BlockState s) {
        if (s.isAir() || !s.getFluidState().isEmpty()) return false;
        return !NOT_SOLID.matcher(path(s)).find();
    }

    /** C(): se puede pasar. */
    static boolean pasable(BlockState s) {
        return s.isAir() || !s.getFluidState().isEmpty() || !wo(s);
    }

    /** j(): pared (solido y no puerta). */
    static boolean pared(BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty() && !(s.getBlock() instanceof DoorBlock) && wo(s);
    }

    private static BlockState at(ServerLevel l, double x, double y, double z) {
        return l.getBlockState(BlockPos.containing(x, y, z));
    }

    static Lugar lugar(ServerLevel l, DoubleDoors.Pair par, Vec3 player) {
        BlockPos a = par.a();
        int X = par.ax(), Q = par.az();
        Vec3 J = new Vec3(a.getX() + 0.5 + X * 0.5, a.getY(), a.getZ() + 0.5 + Q * 0.5);
        double ut = Q, yt = -X;
        double pt = (player.x - J.x) * ut + (player.z - J.z) * yt;
        if (Math.abs(pt) < 0.3) pt = RND.nextBoolean() ? 1 : -1;
        if (pt < 0) {
            ut = -ut;
            yt = -yt;
        }
        for (int ke = 0; ke <= 1; ke++)
            for (int v = 0; v <= 1; v++)
                if (!pasable(at(l, a.getX() + X * ke + 0.5 - ut, a.getY() + v, a.getZ() + Q * ke + 0.5 - yt))) return null;
        List<Integer> on = new ArrayList<>();
        for (int ke : new int[]{1, -1}) {
            int vx = ke > 0 ? a.getX() + X * 2 : a.getX() - X, vz = ke > 0 ? a.getZ() + Q * 2 : a.getZ() - Q;
            if (pared(at(l, vx, a.getY(), vz)) && pared(at(l, vx, a.getY() + 1, vz))) on.add(ke);
        }
        if (on.isEmpty()) {
            on.add(1);
            on.add(-1);
        }
        int ze = on.get(RND.nextInt(on.size()));
        Lugar L = new Lugar();
        L.par = par;
        L.mid = J;
        L.c0 = new Vec3(J.x + X * ze - ut * 0.6, J.y, J.z + Q * ze - yt * 0.6);
        L.e = new Vec3(L.c0.x + X * ze * 1.2, J.y, L.c0.z + Q * ze * 1.2);
        L.yaw0 = (float) (Math.atan2(-ut, yt) * 180 / Math.PI);
        L.s = yt * (-ze * X) + -ut * (-ze * Q) > 0 ? 1 : -1;
        double jx = -ze * X * 0.84, jz = -ze * Q * 0.84;
        double g = Math.toRadians(40);
        double rx = jx * Math.cos(g) - jz * Math.sin(g), rz = jx * Math.sin(g) + jz * Math.cos(g);
        L.giro = rx * ut + rz * yt < 0 ? -40 : 40;
        L.nx = ut;
        L.nz = yt;
        L.tx = X;
        L.tz = Q;
        L.c = ze;
        L.doors = new BlockPos[]{a, a.offset(X, 0, Q)};
        return L;
    }

    /** Humo negro (D del addon). */
    static void humo(ServerLevel l, Vec3 p) {
        EvUtil.smoke(l, p, 5);
    }

    /** et() del addon: los golpes en la puerta; cerca (40 bl) suenan en la puerta, lejos (120) bajito. */
    static void golpes(ServerLevel l, Vec3 mid, Set<UUID> oyentes) {
        Vec3 b = mid.add(0, 1.2, 0);
        var se = EvUtil.se(KNOCK);
        for (ServerPlayer q : l.players()) {
            double d = q.position().distanceTo(b);
            if (d > 120) continue;
            if (d <= 40) {
                if (se != null) q.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                        net.minecraft.core.Holder.direct(se), net.minecraft.sounds.SoundSource.HOSTILE, b.x, b.y, b.z, 1.6f, 1f, l.random.nextLong()));
            } else EvUtil.play(q, KNOCK, 0.35f, 1f);
            oyentes.add(q.getUUID());
        }
    }

    /** U() del addon: corta los golpes a los que los oyeron. */
    static void callar(ServerLevel l, Set<UUID> oyentes) {
        for (UUID id : oyentes) EvUtil.stop(l.getServer().getPlayerList().getPlayer(id), KNOCK);
        oyentes.clear();
    }

    private static double hd(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private static boolean creativo(ServerPlayer p) {
        return p.isCreative() || p.isSpectator();
    }

    // ------------------------------------------------------------------ inicio / fin
    /** Natural o /twixxel event: busca puertas dobles a 7-100 bl del jugador (repartido en ticks). */
    public static boolean start(ServerPlayer p, boolean natural) {
        if (active()) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay un RUN tocando la puerta" : "a knocking RUN is already out";
            return false;
        }
        if (natural && (creativo(p) || p.level().dimension() != Level.OVERWORLD)) return false;
        ServerLevel l = p.serverLevel();
        searching = true;
        UUID pid = p.getUUID();
        Vec3 c = p.position();
        DoubleDoors.search(l, c, 100, -10, 10, list -> {
            searching = false;
            ServerPlayer pl = l.getServer().getPlayerList().getPlayer(pid);
            if (sc != null || !EvUtil.ok(pl) || pl.level() != l) return;
            List<DoubleDoors.Pair> ok = new ArrayList<>();
            for (DoubleDoors.Pair q : list) {
                double d = Math.hypot(q.a().getX() + 0.5 - pl.getX(), q.a().getZ() + 0.5 - pl.getZ());
                if (d >= 7 && d <= 100) ok.add(q);
            }
            Collections.shuffle(ok, RND);
            for (DoubleDoors.Pair q : ok.subList(0, Math.min(12, ok.size()))) {
                Lugar L = lugar(l, q, pl.position());
                if (L != null && begin(l, L, pl, false)) return;
            }
            if (natural) CommonEvents.retryLater(ID, 600);       // sin puerta doble: reintenta en 30 s
            else pl.displayClientMessage(Component.literal(Lang.es() ? "\u00a7cNecesita una puerta doble (2x2) cerca" : "\u00a7cIt needs a double door (2x2) nearby"), false);
        });
        return true;
    }

    /** Huevo: busca a 16 bl del huevo, la mas cercana. */
    private static void startEgg(ServerPlayer p, Vec3 egg) {
        if (active()) return;
        ServerLevel l = p.serverLevel();
        searching = true;
        UUID pid = p.getUUID();
        DoubleDoors.search(l, egg, 16, -10, 10, list -> {
            searching = false;
            ServerPlayer pl = l.getServer().getPlayerList().getPlayer(pid);
            if (sc != null || !EvUtil.ok(pl) || pl.level() != l) return;
            List<DoubleDoors.Pair> ok = new ArrayList<>(list);
            ok.sort(Comparator.comparingDouble(q -> Math.hypot(q.a().getX() - egg.x, q.a().getZ() - egg.z)));
            for (DoubleDoors.Pair q : ok) {
                Lugar L = lugar(l, q, pl.position());
                if (L != null && begin(l, L, pl, true)) return;
            }
            pl.displayClientMessage(Component.literal(Lang.es() ? "\u00a7cNecesita una puerta doble (2x2) cerca" : "\u00a7cIt needs a double door (2x2) nearby"), false);
        });
    }

    private static boolean begin(ServerLevel l, Lugar L, ServerPlayer p, boolean egg) {
        StalkerEntity e = SpawnHelper.createScripted(l, ID, L.pos(0), L.yaw(0));
        if (e == null) return false;
        Scene s = new Scene();
        s.level = l;
        s.pid = p.getUUID();
        s.e = e;
        s.L = L;
        s.armado = !egg;
        e.setProp("lado", L.s > 0 ? 0 : 1);
        StalkerEntity.ACTIVE.add(e);
        for (BlockPos d : L.doors) EvUtil.door(l, d, false);
        humo(l, new Vec3(L.mid.x - L.nx * 1.2, L.mid.y, L.mid.z - L.nz * 1.2));
        sc = s;
        CommonEvents.retryLater(ID, -1);                          // aparecio: el reloj natural empieza de nuevo
        return true;
    }

    /** rt() del addon. */
    private static void finish(Scene s, boolean oscuridad) {
        if (sc == s) sc = null;
        callar(s.level, s.oyentes);
        ServerPlayer p = s.level.getServer().getPlayerList().getPlayer(s.pid);
        if (s.congelado) EvUtil.unhold(p);
        if (s.e != null && s.e.isAlive()) {
            humo(s.level, s.e.position());
            s.e.discard();
        }
        if (oscuridad && p != null) {
            EvUtil.dark(p, 220);
            EvUtil.blind(p, 200);
        }
    }

    private static void place(Scene s, double k) {
        EvUtil.move(s.e, s.L.pos(k), s.L.yaw(k));
    }

    private static void tick(Scene s) {
        ServerPlayer p = s.level.getServer().getPlayerList().getPlayer(s.pid);
        if (s.e == null || !s.e.isAlive() || !EvUtil.ok(p) || p.level() != s.level) {
            finish(s, false);
            return;
        }
        s.t++;
        s.tt++;
        Vec3 B = s.L.mid;
        ServerLevel l = s.level;
        switch (s.fase) {
            case "toca" -> {
                if (s.t >= s.cyc) {
                    s.cyc = s.t + 168 + (s.ab == 1 ? 0 : 1);
                    s.ab = s.ab == 1 ? 2 : 1;
                    s.e.setProp("fase", s.ab);
                    golpes(l, B, s.oyentes);
                }
                place(s, 0);
                if (hd(p.position(), B) > 120 || s.tt >= 4800) {
                    finish(s, false);
                    return;
                }
                for (BlockPos d : s.L.doors)
                    if (EvUtil.door(l, d, false)) EvUtil.at(l, B.add(0, 1, 0), SoundEvents.WOODEN_DOOR_CLOSE, 1f, 1f);
                double X = hd(p.position(), B), Q = Math.abs(p.getY() - B.y);
                double J = (p.getX() - B.x) * s.L.nx + (p.getZ() - B.z) * s.L.nz;
                if (J < -0.6 && s.t >= s.cambioT) {                  // pasaste al otro lado: cambia de lado
                    s.cambioT = s.t + 20;
                    Lugar u = lugar(l, s.L.par, p.position());
                    if (u != null) {
                        humo(l, s.e.position());
                        s.L = u;
                        s.e.setProp("lado", u.s > 0 ? 0 : 1);
                        place(s, 0);
                        humo(l, s.e.position());
                    }
                    return;
                }
                if (J < 0.3) return;
                if (!s.armado && (X > 6 || s.t >= 168)) s.armado = true;
                if (s.armado && X <= 5 && Q < 4) {
                    callar(l, s.oyentes);
                    EvUtil.hold(p, 200);
                    s.congelado = true;
                    for (BlockPos d : s.L.doors) EvUtil.door(l, d, true);
                    EvUtil.at(l, B.add(0, 1, 0), SoundEvents.WOODEN_DOOR_OPEN, 1f, 0.6f);
                    s.e.setProp("fase", 3);
                    s.fase = "apunta";
                    s.t = 0;
                }
            }
            case "apunta" -> {
                if (s.t <= 10) place(s, s.t / 10.0);
                if (s.t == 12) {
                    Vec3 v = B.add(0, 1.3, 0);
                    for (ServerPlayer q : l.players()) {
                        if (hd(q.position(), B) > 32) continue;
                        var se = EvUtil.se(Lang.es() ? "stalker.run_te_estoy_viendo" : "stalker.run_te_estoy_viendo_en");
                        if (se != null) q.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                                net.minecraft.core.Holder.direct(se), net.minecraft.sounds.SoundSource.HOSTILE, v.x, v.y, v.z, 3f, 1f, l.random.nextLong()));
                        q.sendSystemMessage(Component.literal(Lang.es() ? "\u00a74Stalker: te estoy viendo" : "\u00a74Stalker: I'm watching you"));
                    }
                }
                if (s.t >= 72) {
                    s.fase = "atras";
                    s.t = 0;
                    s.e.setProp("fase", 4);
                }
            }
            default -> {                                              // atras
                place(s, Math.max(0, 1 - s.t / 14.0));
                if (s.t >= 24) finish(s, true);
            }
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || sc == null) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        Scene s = sc;
        try {
            tick(s);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] run toca: error", ex);
            finish(s, false);
        }
    }

    /** Mientras toca, sus puertas no se abren. */
    @SubscribeEvent
    public void onUse(PlayerInteractEvent.RightClickBlock ev) {
        Scene s = sc;
        if (s == null || !s.fase.equals("toca") || ev.getLevel() != s.level) return;
        BlockPos b = ev.getPos();
        for (BlockPos d : s.L.doors) {
            if (b.getX() == d.getX() && b.getZ() == d.getZ() && (b.getY() == d.getY() || b.getY() == d.getY() + 1)) {
                ev.setCanceled(true);
                if (ev.getEntity() instanceof ServerPlayer sp) EvUtil.bar(sp, "\u00a77La puerta no se abre...", "\u00a77The door won't open...");
                return;
            }
        }
    }

    /** Huevo o /summon: arranca junto al jugador mas cercano (busca a 16 bl del huevo). */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        if (!ID.equals(se.getDefId()) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !(ev.getLevel() instanceof ServerLevel sl)) return;
        Vec3 pos = se.position();
        ServerPlayer p = EvUtil.nearest(sl, pos);
        if (p == null) return;
        sl.getServer().execute(() -> startEgg(p, pos));
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        sc = null;
        searching = false;
    }
}
