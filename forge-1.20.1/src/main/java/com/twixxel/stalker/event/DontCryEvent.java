package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * DON'T CRY (dontcry + dontcry_mano_corta/larga, dontcry_door.js de la 7.6.6).
 * Afuera de una puerta doble 2x2 (a 1-20 bl) toca (dontcry_knock cada 70 t). Si alguien mira la puerta (o la abre) la abre,
 * asoma la cabeza y el cuello (k 2-18) y pone la mano en la pared de al lado (k 22). En k 30: zoom (FOV 52) y los que lo
 * vieron no se pueden mover (solo la camara) mientras suena dontcry_saw (171 t). Luego se asoma hacia atras, se va de lado
 * (dontcry_run). Si hay una ventana 2x2 cerca: pasos hacia ella y aparece la cabra malvada en la ventana; al romperla, en
 * vez de perseguirte: oscuridad + musica dontcry_grace. Si nadie mira la puerta en 1 min se va.
 * Natural: 15-20 min (clave "dontcry_door").
 */
public final class DontCryEvent {
    public static final String BODY = "dontcry";
    private static final String S_KNOCK = "stalker.dontcry_knock", S_OPEN = "stalker.dontcry_door_open", S_SAW = "stalker.dontcry_saw",
            S_RUN = "stalker.dontcry_run", S_RUN_POS = "stalker.dontcry_run_pos", S_GRACE = "stalker.dontcry_grace";
    private static final int GRACE_TICKS = 352, K_GOAT = 56, SAW_TICKS = 171, KNOCK_EVERY = 70, WAIT_MAX = 1200;
    private static final int[] STEP_TIMES = {14, 28, 42};
    private static final float ZOOM_FOV = 52;
    private static final int K_PEEK = 2, K_PEEK_DONE = 18, K_HAND = 22, K_MUSIC = 30, K_END_MUSIC = K_MUSIC + SAW_TICKS,
            K_STEP = K_END_MUSIC + 8, K_STEP_DONE = K_STEP + 18, K_RUN = K_STEP_DONE + 1, K_FINISH = K_RUN + 20;
    private static final Pattern NOT_WALL = Pattern.compile("torch|sign|button|lever|carpet|vine|flower|grass|fern|lantern|candle|rail|banner|ladder|trapdoor|leaves|snow");

    /** Plan de la puerta (makeCandidate del addon). */
    private static final class Setup {
        BlockPos[] doors;
        Vec3 center;
        int ex, ez, hx, hz, handDistance, score;
        BlockPos bodyDoor;
        Vec3 bodyAnchor, handAnchor;
        float handYaw;
    }

    private static final class Scene {
        Setup st;
        ServerLevel level;
        Vec3 bodyHidden, stepEnd, winOut;
        float yawIn;
        String phase = "toca";
        int t, k, w;
        final Set<UUID> seen = new HashSet<>();
        final Set<UUID> frozen = new HashSet<>();
        StalkerEntity body, hand, goat;
        UUID winPlayer;
    }

    private static Scene sc;

    public static boolean active() {
        return sc != null;
    }

    // ------------------------------------------------------------------ bloques
    private static BlockState at(ServerLevel l, double x, double y, double z) {
        return l.getBlockState(BlockPos.containing(x, y, z));
    }

    private static String path(BlockState s) {
        var k = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        return k == null ? "" : k.getPath();
    }

    private static boolean isGlass(BlockState s) {
        String id = path(s);
        return id.contains("glass") || id.contains("iron_bars") || (id.contains("fence") && !id.contains("gate"));
    }

    private static boolean isDoor(BlockState s) {
        return s.getBlock() instanceof DoorBlock;
    }

    private static boolean isWall(BlockState s) {
        if (s.isAir() || !s.getFluidState().isEmpty() || isGlass(s) || isDoor(s)) return false;
        return !NOT_WALL.matcher(path(s)).find();
    }

    private static boolean passable(BlockState s) {
        return s.isAir() || (s.getFluidState().isEmpty() && !isWall(s) && !isDoor(s));
    }

    private static boolean roofed(ServerLevel l, double x, double y, double z) {
        for (int dy = 0; dy < 12; dy++) if (!at(l, x, y + dy, z).isAir()) return true;
        return false;
    }

    private static boolean doorAt(ServerLevel l, int x, int y, int z) {
        return isDoor(at(l, x, y, z)) && isDoor(at(l, x, y + 1, z)) && !isDoor(at(l, x, y - 1, z));
    }

    private static float yawOf(double x, double z) {
        return (float) (Math.atan2(-x, z) * 180 / Math.PI);
    }

    /** doorSideExteriorScore: cuantos bloques libres y con cielo hay hacia ese lado. */
    private static int outsideScore(ServerLevel l, BlockPos[] doors, int ex, int ez) {
        int score = 0;
        for (BlockPos d : doors)
            for (int step = 1; step <= 4; step++) {
                int x = d.getX() + ex * step, z = d.getZ() + ez * step;
                score += passable(at(l, x, d.getY(), z)) ? (step == 1 ? 4 : 2) : (step == 1 ? -8 : -3);
                score += passable(at(l, x, d.getY() + 1, z)) ? (step == 1 ? 4 : 2) : (step == 1 ? -8 : -3);
                if (!roofed(l, x, d.getY() + 2, z)) score += 7 - step;
            }
        return score;
    }

    private static Setup candidate(ServerLevel l, BlockPos[] doors, Vec3 center, int ex, int ez, Vec3 ref) {
        int hx = ez, hz = -ex;                                         // ccw(E): lado donde se esconde
        BlockPos bodyDoor = doors[0].getX() * hx + doors[0].getZ() * hz >= doors[1].getX() * hx + doors[1].getZ() * hz ? doors[0] : doors[1];
        Vec3 bodyAnchor = new Vec3(bodyDoor.getX() + 0.5 + ex * 0.74 + hx * 0.22, bodyDoor.getY() + 0.78, bodyDoor.getZ() + 0.5 + ez * 0.74 + hz * 0.22);
        BlockPos handWall = null;
        int handDistance = 0;
        for (int dist : new int[]{1, 2}) {
            BlockPos w = bodyDoor.offset(hx * dist, 0, hz * dist);
            if (isWall(l.getBlockState(w)) || isWall(l.getBlockState(w.above()))) {
                handWall = w;
                handDistance = dist;
                break;
            }
        }
        if (handWall == null) return null;
        double proj = (ref.x - center.x) * ex + (ref.z - center.z) * ez;
        if (proj > 0.08) return null;                                  // el jugador no puede estar del lado de afuera
        if (!passable(at(l, bodyAnchor.x, bodyAnchor.y, bodyAnchor.z)) || !passable(at(l, bodyAnchor.x, bodyAnchor.y + 1, bodyAnchor.z))) return null;
        Setup s = new Setup();
        s.doors = doors;
        s.center = center;
        s.ex = ex;
        s.ez = ez;
        s.hx = hx;
        s.hz = hz;
        s.bodyDoor = bodyDoor;
        s.bodyAnchor = bodyAnchor;
        s.handDistance = handDistance;
        s.handAnchor = new Vec3(handWall.getX() + 0.5 - ex * 0.54, handWall.getY() + 0.92, handWall.getZ() + 0.5 - ez * 0.54);
        double fx = -ex + hx * 0.16, fz = -ez + hz * 0.16, fl = Math.hypot(fx, fz);
        s.handYaw = yawOf(fx / fl, fz / fl);
        s.score = outsideScore(l, doors, ex, ez);
        return s;
    }

    /** findSetup: puerta doble 2x2 (dos puertas juntas de 2 de alto) a minD-maxD del jugador. Una pasada (radio 10/20). */
    private static Setup find(ServerLevel l, Vec3 c, Vec3 ref, int radius, double minD, double maxD) {
        int cx = (int) Math.floor(c.x), cy = (int) Math.floor(c.y), cz = (int) Math.floor(c.z);
        Setup best = null;
        int bestD = Integer.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++)
                for (int dy = -2; dy <= 2; dy++) {
                    int x = cx + dx, y = cy + dy, z = cz + dz;
                    if (!doorAt(l, x, y, z)) continue;
                    for (int[] ax : new int[][]{{1, 0}, {0, 1}}) {
                        if (!doorAt(l, x + ax[0], y, z + ax[1])) continue;
                        if (doorAt(l, x - ax[0], y, z - ax[1]) || doorAt(l, x + 2 * ax[0], y, z + 2 * ax[1])) continue;
                        BlockPos[] doors = {new BlockPos(x, y, z), new BlockPos(x + ax[0], y, z + ax[1])};
                        Vec3 center = new Vec3(x + 0.5 + ax[0] * 0.5, y + 1, z + 0.5 + ax[1] * 0.5);
                        double pd = Math.hypot(ref.x - center.x, ref.z - center.z);
                        if (pd < minD || pd > maxD) continue;
                        int nx = ax[1], nz = ax[0];
                        Setup a = candidate(l, doors, center, nx, nz, ref), b = candidate(l, doors, center, -nx, -nz, ref);
                        Setup pick = a == null ? b : b == null ? a : (b.score > a.score ? b : a);
                        if (pick == null) continue;
                        int dist = Math.abs(dx) + Math.abs(dz) + Math.abs(dy);
                        if (dist < bestD) {
                            bestD = dist;
                            best = pick;
                        }
                    }
                }
        return best;
    }

    /** Ventana 2x2 (cristal) a 12 bl del jugador: el centro por fuera (winOut del addon, a 1.5 bl). */
    private static Vec3 window2x2(ServerLevel l, ServerPlayer p) {
        BlockPos b = p.blockPosition();
        Vec3 best = null;
        double bd = 1e9;
        for (int dx = -12; dx <= 12; dx++)
            for (int dz = -12; dz <= 12; dz++)
                for (int dy = -3; dy <= 4; dy++) {
                    BlockPos o = b.offset(dx, dy, dz);
                    if (!Houses.isGlass(l, o) || Houses.isGlass(l, o.below())) continue;
                    for (int[] ax : new int[][]{{1, 0}, {0, 1}}) {
                        if (Houses.isGlass(l, o.offset(-ax[0], 0, -ax[1]))) continue;
                        BlockPos o2 = o.offset(ax[0], 0, ax[1]);
                        if (!Houses.isGlass(l, o2) || !Houses.isGlass(l, o.above()) || !Houses.isGlass(l, o2.above())) continue;
                        if (Houses.isGlass(l, o2.offset(ax[0], 0, ax[1])) || Houses.isGlass(l, o.above(2))) continue;
                        double cx = o.getX() + 0.5 + ax[0] * 0.5, cz = o.getZ() + 0.5 + ax[1] * 0.5;
                        double d = Math.hypot(p.getX() - cx, p.getZ() - cz);
                        if (d >= bd) continue;
                        int nx = ax[1], nz = ax[0];
                        if ((p.getX() - cx) * nx + (p.getZ() - cz) * nz < 0) {
                            nx = -nx;
                            nz = -nz;
                        }
                        bd = d;
                        best = new Vec3(cx - nx * 1.5, o.getY(), cz - nz * 1.5);
                    }
                }
        return best;
    }

    // ------------------------------------------------------------------ inicio / fin
    public static boolean start(ServerPlayer p, boolean natural) {
        return start(p, natural, null);
    }

    private static boolean start(ServerPlayer p, boolean natural, Vec3 egg) {
        if (sc != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay un Don't Cry" : "Don't Cry is already out";
            return false;
        }
        if (natural && p.level().dimension() != Level.OVERWORLD) return false;
        ServerLevel l = p.serverLevel();
        Setup st = egg != null ? find(l, egg, p.position(), 10, 0, 64) : find(l, p.position(), p.position(), 20, 1, 20);
        if (st == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay ninguna puerta doble 2x2 cerca (con pared al lado)" : "no 2x2 double door nearby (with a wall beside it)";
            return false;
        }
        Scene s = new Scene();
        s.st = st;
        s.level = l;
        s.bodyHidden = st.bodyAnchor.add(st.hx * 0.95, 0, st.hz * 0.95);
        s.stepEnd = st.bodyAnchor.add(st.hx * 1.85, 0, st.hz * 1.85);
        s.yawIn = yawOf(-st.ex, -st.ez);
        setDoors(s, false);
        sc = s;
        return true;
    }

    private static void setDoors(Scene s, boolean open) {
        for (BlockPos d : s.st.doors) EvUtil.door(s.level, d, open);
    }

    private static boolean anyDoorOpen(Scene s) {
        for (BlockPos d : s.st.doors) if (EvUtil.doorOpen(s.level, d)) return true;
        return false;
    }

    private static List<ServerPlayer> nearPlayers(Scene s, double r) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : s.level.players())
            if (EvUtil.ok(p) && Math.hypot(p.getX() - s.st.center.x, p.getZ() - s.st.center.z) <= r && Math.abs(p.getY() - s.st.center.y) < 16) out.add(p);
        return out;
    }

    private static void freeze(ServerPlayer p, boolean on) {
        if (p == null) return;
        if (on) {
            EvUtil.hold(p, SAW_TICKS + 10);
            Net.view(p, ZOOM_FOV, 0);
        } else {
            EvUtil.unhold(p);
            Net.view(p, 0, 0);
        }
    }

    private static void unfreezeAll(Scene s) {
        for (UUID id : s.frozen) freeze(s.level.getServer().getPlayerList().getPlayer(id), false);
        s.frozen.clear();
    }

    private static void finish(Scene s) {
        unfreezeAll(s);
        for (StalkerEntity e : new StalkerEntity[]{s.hand, s.body}) if (e != null && e.isAlive()) e.discard();
        if (sc == s) sc = null;
    }

    private static StalkerEntity spawn(Scene s, String id, Vec3 at, float yaw) {
        StalkerEntity e = SpawnHelper.createScripted(s.level, id, at, yaw);
        if (e != null) StalkerEntity.ACTIVE.add(e);
        return e;
    }

    /** face() de DontCry: todo el cuerpo mira al jugador mas cercano. */
    private static float faceYaw(Scene s, List<ServerPlayer> players) {
        if (s.body == null || !s.body.isAlive()) return s.yawIn;
        Vec3 bl = s.body.position();
        ServerPlayer tp = null;
        double td = 1e9;
        for (ServerPlayer p : players) {
            double d = Math.hypot(p.getX() - bl.x, p.getZ() - bl.z);
            if (d < td) {
                td = d;
                tp = p;
            }
        }
        return tp == null ? s.yawIn : yawOf(tp.getX() - bl.x, tp.getZ() - bl.z);
    }

    private static void activate(Scene s) {
        s.phase = "activo";
        s.k = 0;
        setDoors(s, true);
        EvUtil.at(s.level, s.st.center, S_OPEN, 1f, 1f);
        s.body = spawn(s, BODY, s.bodyHidden, s.yawIn);
        if (s.body == null) finish(s);
    }

    private static void tick(Scene s) {
        s.t++;
        List<ServerPlayer> players = nearPlayers(s, 40);
        if (players.isEmpty()) {
            finish(s);
            return;
        }
        ServerLevel l = s.level;
        switch (s.phase) {
            case "toca" -> {
                if (s.t % KNOCK_EVERY == 1) EvUtil.at(l, s.st.center, S_KNOCK, 1f, 1f);
                if (anyDoorOpen(s)) {                                   // si abren la puerta tambien se activa
                    activate(s);
                    return;
                }
                for (ServerPlayer p : nearPlayers(s, 24))
                    if (EvUtil.looking(p, s.st.center, 0.93, 40)) {
                        activate(s);
                        return;
                    }
                if (s.t >= WAIT_MAX) finish(s);
                return;
            }
            case "pasos" -> {                                           // pasos hacia la ventana 2x2
                s.w++;
                for (int i = 0; i < STEP_TIMES.length; i++)
                    if (STEP_TIMES[i] == s.w) EvUtil.at(l, EvUtil.lerp(s.stepEnd, s.winOut, (i + 1) / (double) STEP_TIMES.length), S_RUN_POS, 1f, 1f);
                if (s.w >= K_GOAT) {
                    ServerPlayer wp = l.getServer().getPlayerList().getPlayer(s.winPlayer);
                    s.goat = wp != null ? goatWindow(wp) : null;
                    if (s.goat == null) {
                        finish(s);
                        return;
                    }
                    s.phase = "goat";
                    s.w = 0;
                }
                return;
            }
            case "goat" -> {
                s.w++;
                if (s.goat == null || !s.goat.isAlive() || s.w > 1200) finish(s);   // se cancelo (o algo salio mal)
                return;
            }
            case "grace" -> {
                s.w++;
                if (s.w >= GRACE_TICKS) finish(s);
                return;
            }
            default -> {
            }
        }
        // ---------- activo ----------
        int k = ++s.k;
        if (k < K_STEP_DONE && (s.body == null || !s.body.isAlive())) {
            finish(s);
            return;
        }
        if (k < K_FINISH && k % 5 == 0) setDoors(s, true);              // la puerta se queda abierta mientras esta
        float yaw = faceYaw(s, players);
        if (k >= K_PEEK && k <= K_PEEK_DONE)
            EvUtil.move(s.body, EvUtil.lerp(s.bodyHidden, s.st.bodyAnchor, EvUtil.ease((k - K_PEEK) / (double) (K_PEEK_DONE - K_PEEK))), yaw);
        else if (k > K_PEEK_DONE && k < K_STEP && k % 2 == 0) EvUtil.move(s.body, s.body.position(), yaw);
        if (k == K_HAND) s.hand = spawn(s, s.st.handDistance >= 2 ? "dontcry_mano_larga" : "dontcry_mano_corta", s.st.handAnchor, s.st.handYaw);
        if (k < K_END_MUSIC && s.body != null && s.body.isAlive()) {   // quien lo vio
            Vec3 face = s.body.position().add(0, 0.8, 0);
            Vec3 hand = s.hand != null && s.hand.isAlive() ? s.st.handAnchor.add(0, 0.5, 0) : null;
            for (ServerPlayer p : players) {
                if (s.seen.contains(p.getUUID())) continue;
                if (EvUtil.looking(p, face, 0.94, 40) || (hand != null && EvUtil.looking(p, hand, 0.94, 40))) s.seen.add(p.getUUID());
            }
        }
        if (k == K_MUSIC) for (ServerPlayer p : players) EvUtil.play(p, S_SAW, 1f, 1f);
        if (k >= K_MUSIC && k < K_END_MUSIC) {
            for (ServerPlayer p : players) {
                if (!s.seen.contains(p.getUUID()) || s.frozen.contains(p.getUUID())) continue;
                s.frozen.add(p.getUUID());
                freeze(p, true);
            }
        }
        if (k == K_END_MUSIC) unfreezeAll(s);
        if (k == K_STEP) {                                              // se asoma hacia atras: quita la mano
            if (s.hand != null && s.hand.isAlive()) s.hand.discard();
            s.hand = null;
        }
        if (k > K_STEP && k <= K_STEP_DONE) EvUtil.move(s.body, EvUtil.lerp(s.st.bodyAnchor, s.stepEnd, Math.min(1, (k - K_STEP) / 18.0)), yaw);
        if (k == K_RUN) {
            if (s.body != null && s.body.isAlive()) s.body.discard();
            s.body = null;
            EvUtil.at(l, s.stepEnd, S_RUN, 1f, 1f);
            for (ServerPlayer p : players) EvUtil.play(p, S_RUN, 1f, 1f);
        }
        if (k >= K_FINISH) startWindow(s, players);
    }

    /** Despues de los pasos: si hay una ventana 2x2 cerca, mas pasos hacia ella y aparece la cabra malvada. */
    private static void startWindow(Scene s, List<ServerPlayer> players) {
        ServerPlayer player = null;
        double pd = 1e9;
        for (ServerPlayer p : players) {
            double d = Math.hypot(p.getX() - s.st.center.x, p.getZ() - s.st.center.z);
            if (d < pd) {
                pd = d;
                player = p;
            }
        }
        Vec3 out = player == null ? null : window2x2(s.level, player);
        if (out == null) {
            finish(s);
            return;
        }
        s.winOut = out;
        s.winPlayer = player.getUUID();
        s.phase = "pasos";
        s.w = 0;
    }

    /** __twxGEW_dc: la cabra malvada de la ventana (ScareProfile) pero al romperla no persigue: llama a grace(). */
    private static StalkerEntity goatWindow(ServerPlayer p) {
        Set<StalkerEntity> before = new HashSet<>();
        for (StalkerEntity e : StalkerEntity.ACTIVE) if ("stalker_goatevil_window".equals(e.getDefId())) before.add(e);
        if (!SpawnHelper.spawnScare(p, "stalker_goatevil_window")) return null;
        for (StalkerEntity e : StalkerEntity.ACTIVE) {
            if (!"stalker_goatevil_window".equals(e.getDefId()) || before.contains(e)) continue;
            e.onFollow = DontCryEvent::grace;
            return e;
        }
        return null;
    }

    /** __twxDC_final: oscuridad + musica perturbadora a los que estan cerca de la ventana. */
    private static void grace(ServerPlayer player) {
        Scene s = sc;
        ServerLevel l = player.serverLevel();
        for (ServerPlayer p : l.players()) {
            if (!EvUtil.ok(p) || p.distanceTo(player) > 40) continue;
            EvUtil.dark(p, GRACE_TICKS + 10);
            EvUtil.blind(p, GRACE_TICKS);
            EvUtil.play(p, S_GRACE, 1f, 1f);
        }
        if (s != null) {
            s.phase = "grace";
            s.w = 0;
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
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] dont cry: error", ex);
            finish(s);
        }
    }

    /** Huevo: arranca junto al jugador mas cercano (puerta a 10 bl del huevo); las manos sueltas se quitan. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        String id = se.getDefId();
        if (!id.startsWith("dontcry") || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !id.equals(BODY) || !(ev.getLevel() instanceof ServerLevel sl)) return;
        Vec3 pos = se.position();
        ServerPlayer p = EvUtil.nearest(sl, pos);
        if (p == null) return;
        sl.getServer().execute(() -> {
            SpawnHelper.lastFail = null;
            if (!start(p, false, pos))
                p.displayClientMessage(Component.literal("\u00a74" + (SpawnHelper.lastFail != null ? SpawnHelper.lastFail : "?")), true);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        sc = null;
    }
}
