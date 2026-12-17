package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * SILENT DOOR 1 y 2 (silent_door.js / silent_door2.js de la 7.6.6).
 * Se asoma por una ventana 1x2 (la 2 tambien 2x2 de ancho) que esta al lado de una puerta, abre la puerta y mete media
 * mano (silent_door_mano / silent_door2_mano) por el marco. El cuerpo te sigue con las props yaw_rel/pitch. Musica
 * silent_door en bucle (340 t). No deja acercarse a menos de 2 bl (empuja). Si lo miras (1: 100 t, 2: 40 t) corta la
 * musica, saca la mano, cierra la puerta y se va hacia atras y abajo.
 * 2: a los 30 t "Dejame entrar..." (voz sd2_voz), abre a los 118 y la mano llega a los 175. Si sales afuera hasta 10 s
 * despues de que se fue: oscuridad 10 s, "No debiste salir..." y la cabra aparece a 20 bl y te persigue.
 * Natural: 1 = 10-20 min, 2 = 10-15 min, estando dentro de casa (CommonEvents, claves "silent_door"/"silent_door2").
 */
public final class SilentDoorEvent {
    private static final String SOUND = "stalker.silent_door";
    private static final int SONG_TICKS = 340, NO_ACERCAR = 2;
    private static final Pattern NOT_WALL = Pattern.compile("torch|sign|button|lever|carpet|vine|flower|grass|fern|lantern|candle|rail|banner|ladder|slab|stairs|trapdoor|leaves");

    /** Puerta + ventana encontradas (findSetup del addon). */
    private record Setup(BlockPos door, BlockPos win, int inX, int inZ) {
    }

    private static final class Scene {
        boolean v2;
        ServerLevel level;
        BlockPos door;
        UUID pid;
        float yaw, armYaw;
        int t, gaze, tLeave, lastSong;
        String phase = "aparece";
        Vec3 bodyStart, bodyFinal, bodyGone, armHidden, armPeek;
        StalkerEntity body, arm;
        final Map<UUID, Vec3> okPos = new HashMap<>();
    }

    private static final Scene[] SCENES = new Scene[2];
    private static final Map<UUID, Long> VIGILA = new HashMap<>();      // silent door 2: hasta cuando no puedes salir
    private static final Map<UUID, Integer> ENOJO = new HashMap<>();    // ticks desde "No debiste salir"

    public static boolean active() {
        return SCENES[0] != null || SCENES[1] != null;
    }

    // ------------------------------------------------------------------ bloques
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

    private static BlockState at(ServerLevel l, int x, int y, int z) {
        return l.getBlockState(new BlockPos(x, y, z));
    }

    private static boolean roofed(ServerLevel l, int x, int y, int z) {
        for (int dy = 0; dy < 12; dy++) if (!at(l, x, y + dy, z).isAir()) return true;
        return false;
    }

    /** Puerta (1x2) con una ventana de 1 de ancho y 2 de alto al lado (v2: tambien 2 de ancho). Una pasada por la zona. */
    private static Setup find(ServerLevel l, Vec3 center, Vec3 ref, int radius, boolean v2) {
        int cx = (int) Math.floor(center.x), cy = (int) Math.floor(center.y), cz = (int) Math.floor(center.z);
        Setup best = null;
        int bestD = Integer.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++)
                for (int dy = -3; dy <= 3; dy++) {
                    int x = cx + dx, y = cy + dy, z = cz + dz;
                    if (!isDoor(at(l, x, y, z)) || isDoor(at(l, x, y - 1, z)) || !isDoor(at(l, x, y + 1, z))) continue;
                    int dist = Math.abs(dx) + Math.abs(dz) + Math.abs(dy);
                    if (dist >= bestD) continue;
                    for (int[] ax : new int[][]{{1, 0}, {0, 1}}) {
                        int nx = ax[1], nz = ax[0];
                        if (isWall(at(l, x + nx, y, z + nz)) || isWall(at(l, x - nx, y, z - nz))) continue;
                        for (int s : new int[]{-1, 1})
                            for (int k : new int[]{1, 2}) {
                                int wx = x + ax[0] * s * k, wz = z + ax[1] * s * k;
                                if (k == 2 && !isWall(at(l, x + ax[0] * s, y, z + ax[1] * s))) continue;
                                for (int wo : new int[]{0, 1, -1}) {
                                    int wy = y + wo;
                                    if (!isGlass(at(l, wx, wy, wz)) || !isGlass(at(l, wx, wy + 1, wz))) continue;
                                    int nx2 = wx + ax[0] * s, nz2 = wz + ax[1] * s;
                                    if (isGlass(at(l, nx2, wy, nz2))) {
                                        if (!v2) continue;                                   // 1 de ancho
                                        if (!isGlass(at(l, nx2, wy + 1, nz2))) continue;     // v2: 2 de ancho
                                        if (isGlass(at(l, nx2 + ax[0] * s, wy, nz2 + ax[1] * s))) continue;
                                        if (isGlass(at(l, nx2, wy + 2, nz2)) || isGlass(at(l, nx2, wy - 1, nz2))) continue;
                                    }
                                    if (isGlass(at(l, wx, wy + 2, wz)) || isGlass(at(l, wx, wy - 1, wz))) continue;   // 2 de alto
                                    boolean rA = roofed(l, x + nx * 2, y + 2, z + nz * 2), rB = roofed(l, x - nx * 2, y + 2, z - nz * 2);
                                    int in;
                                    if (rA && !rB) in = 1;
                                    else if (rB && !rA) in = -1;
                                    else {
                                        double side = (ref.x - (x + 0.5)) * nx + (ref.z - (z + 0.5)) * nz;
                                        if (Math.abs(side) < 0.4) continue;
                                        in = side > 0 ? 1 : -1;
                                    }
                                    int inX = nx * in, inZ = nz * in;
                                    if (isWall(at(l, x - inX, y, z - inZ))) continue;          // afuera de la puerta libre
                                    bestD = dist;
                                    best = new Setup(new BlockPos(x, y, z), new BlockPos(wx, wy, wz), inX, inZ);
                                }
                            }
                    }
                }
        return best;
    }

    // ------------------------------------------------------------------ inicio / fin
    public static boolean start(ServerPlayer p, boolean v2, boolean natural) {
        return start(p, v2, natural, null);
    }

    private static boolean start(ServerPlayer p, boolean v2, boolean natural, Vec3 eggAt) {
        int idx = v2 ? 1 : 0;
        if (SCENES[idx] != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay un Silent Door" : "Silent Door is already out";
            return false;
        }
        if (natural && (p.isCreative() || p.level().dimension() != Level.OVERWORLD || !Houses.isInsideHouse(p))) return false;
        ServerLevel l = p.serverLevel();
        Setup st = find(l, eggAt != null ? eggAt : p.position(), p.position(), eggAt != null ? 10 : 12, v2);
        if (st == null) {
            SpawnHelper.lastFail = Lang.es() ? (v2 ? "no hay ninguna puerta con ventana 1x2 o 2x2 cerca" : "no hay ninguna puerta con ventana 1x2 cerca")
                    : (v2 ? "no door with a 1x2 or 2x2 window nearby" : "no door with a 1x2 window nearby");
            return false;
        }
        Scene sc = new Scene();
        sc.v2 = v2;
        sc.level = l;
        sc.door = st.door;
        sc.pid = p.getUUID();
        int outX = -st.inX, outZ = -st.inZ;
        sc.yaw = (float) (Math.atan2(-st.inX, st.inZ) * 180 / Math.PI);
        Vec3 winC = new Vec3(st.win.getX() + 0.5, st.win.getY() - 0.05, st.win.getZ() + 0.5);
        sc.bodyFinal = new Vec3(winC.x + outX * 0.9, winC.y, winC.z + outZ * 0.9);
        sc.bodyStart = sc.bodyFinal.add(0, -2.2, 0);
        sc.bodyGone = new Vec3(sc.bodyFinal.x + outX * 1.3, sc.bodyFinal.y - 2.6, sc.bodyFinal.z + outZ * 1.3);
        // la mano entra por la puerta abierta; el brazo cruza el hueco casi derecho (15 grados hacia la ventana)
        double handY = st.door.getY() + 1.0;
        int latX = Integer.signum(st.win.getX() - st.door.getX()), latZ = Integer.signum(st.win.getZ() - st.door.getZ());
        double A = Math.toRadians(15);
        double dOx = outX * Math.cos(A) + latX * Math.sin(A), dOz = outZ * Math.cos(A) + latZ * Math.sin(A);
        double fx = -dOz, fz = dOx;                         // su izquierda (donde va el brazo) queda hacia afuera
        sc.armYaw = (float) (Math.atan2(-fx, fz) * 180 / Math.PI);
        sc.armPeek = new Vec3(st.door.getX() + 0.5 + st.inX * 1.2 - latX * 0.3, handY, st.door.getZ() + 0.5 + st.inZ * 1.2 - latZ * 0.3);
        sc.armHidden = new Vec3(sc.armPeek.x + dOx * 1.9, handY, sc.armPeek.z + dOz * 1.9);
        StalkerEntity b = SpawnHelper.createScripted(l, v2 ? "silent_door2" : "silent_door", sc.bodyStart, sc.yaw);
        if (b == null) return false;
        sc.body = b;
        StalkerEntity.ACTIVE.add(b);
        SCENES[idx] = sc;
        EvUtil.play(p, SOUND, 1f, 1f);
        return true;
    }

    private static void finish(Scene sc, ServerPlayer p) {
        if (p != null) EvUtil.stop(p, SOUND);
        if (sc.arm != null && sc.arm.isAlive()) sc.arm.discard();
        if (sc.body != null && sc.body.isAlive()) sc.body.discard();
        Houses.setDoor(sc.level, sc.door, false);
        SCENES[sc.v2 ? 1 : 0] = null;
    }

    private static boolean doorOpen(Scene sc) {
        BlockState s = sc.level.getBlockState(sc.door);
        return isDoor(s) && s.getValue(DoorBlock.OPEN);
    }

    /** Mirando a ese punto (0.965) y sin pared en medio (el cristal no tapa). */
    private static boolean looking(ServerPlayer p, Vec3 target) {
        Vec3 h = p.getEyePosition(), v = p.getLookAngle(), d = target.subtract(h);
        double len = d.length();
        if (len < 0.5 || len > 48) return false;
        if (v.dot(d) / len < 0.965) return false;
        Vec3 end = h.add(v.scale(Math.max(0.1, len - 0.9)));
        BlockHitResult hit = p.level().clip(new ClipContext(h, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() != HitResult.Type.BLOCK || !isWall(p.level().getBlockState(hit.getBlockPos()));
    }

    private static void moveArm(Scene sc, Vec3 to) {
        if (sc.arm != null && sc.arm.isAlive()) EvUtil.move(sc.arm, to, sc.armYaw);
    }

    /** No deja que ningun jugador se acerque a menos de 2 bl (ni del cuerpo ni de la mano): lo empuja y, si insiste, lo regresa. */
    private static void noAcercar(Scene sc) {
        Vec3[] anchors = {sc.body != null && sc.body.isAlive() ? sc.body.position() : null, sc.arm != null && sc.arm.isAlive() ? sc.arm.position() : null};
        for (ServerPlayer o : sc.level.players()) {
            if (!EvUtil.ok(o)) continue;
            Vec3 L = o.position(), near = null;
            double nd = 1e9;
            for (Vec3 a : anchors) {
                if (a == null || Math.abs(L.y - a.y) > 3) continue;
                double d = Math.hypot(L.x - a.x, L.z - a.z);
                if (d < nd) {
                    nd = d;
                    near = a;
                }
            }
            if (near == null || nd >= NO_ACERCAR) {
                if (nd >= NO_ACERCAR + 0.2) sc.okPos.put(o.getUUID(), L);
                continue;
            }
            double ex = L.x - near.x, ez = L.z - near.z, len = Math.hypot(ex, ez);
            if (len == 0) len = 1;
            o.setDeltaMovement(ex / len * 0.6, 0.05, ez / len * 0.6);
            o.hurtMarked = true;
            if (nd < 1.4) {
                Vec3 back = sc.okPos.get(o.getUUID());
                if (back != null) o.connection.teleport(back.x, back.y, back.z, o.getYRot(), o.getXRot());
            }
        }
    }

    private static void openWithArm(Scene sc) {
        Houses.setDoor(sc.level, sc.door, true);
        StalkerEntity a = SpawnHelper.createScripted(sc.level, sc.v2 ? "silent_door2_mano" : "silent_door_mano", sc.armHidden, sc.armYaw);
        if (a != null) {
            sc.arm = a;
            a.setProp("lado", 1);
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        long now = server.getTickCount();
        for (Scene sc : SCENES.clone()) {
            if (sc == null) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(sc.pid);
            try {
                tick(sc, p, now);
            } catch (Exception ex) {
                com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] silent door: error", ex);
                finish(sc, p);
            }
        }
        if (!VIGILA.isEmpty() && now % 5 == 0) {                  // silent door 2: si sales afuera hasta 10 s despues
            for (Iterator<Map.Entry<UUID, Long>> it = VIGILA.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, Long> m = it.next();
                ServerPlayer p = server.getPlayerList().getPlayer(m.getKey());
                if (!EvUtil.ok(p) || now > m.getValue()) {
                    it.remove();
                    continue;
                }
                if (!Houses.isInsideHouse(p)) {
                    it.remove();
                    enojo(p);
                }
            }
        }
        if (!ENOJO.isEmpty()) {
            for (Iterator<Map.Entry<UUID, Integer>> it = ENOJO.entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<UUID, Integer> m = it.next();
                int k = m.getValue() + 1;
                m.setValue(k);
                ServerPlayer p = server.getPlayerList().getPlayer(m.getKey());
                if (!EvUtil.ok(p)) {
                    it.remove();
                    continue;
                }
                if (k == 40 || k == 80) EvUtil.bar(p, "\u00a7cNo debiste salir...", "\u00a7cYou shouldn't have gone outside...");
                if (k == 60) goat(p);
                if (k >= 80) it.remove();
            }
        }
    }

    private static void enojo(ServerPlayer p) {
        EvUtil.stop(p, "twixxel.sd2_voz_es");
        EvUtil.stop(p, "twixxel.sd2_voz_en");
        EvUtil.dark(p, 200);
        EvUtil.blind(p, 30);
        EvUtil.bar(p, "\u00a7cNo debiste salir...", "\u00a7cYou shouldn't have gone outside...");
        ENOJO.put(p.getUUID(), 0);
    }

    /** __twxGoatHole(p, false) del addon: la cabra aparece a 20 bl con su grito y te persigue. */
    private static void goat(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        Vec3 pos = null;
        for (int i = 0; i < 40 && pos == null; i++) {
            double a = l.random.nextDouble() * Math.PI * 2;
            int x = (int) Math.floor(p.getX() + Math.cos(a) * 20), z = (int) Math.floor(p.getZ() + Math.sin(a) * 20);
            int top = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(top - p.getY()) > 10) continue;
            if (!EvUtil.free(l, x, top, z) || !EvUtil.free(l, x, top + 1, z)) continue;
            pos = new Vec3(x + 0.5, top, z + 0.5);
        }
        if (pos == null) pos = p.position().add(20, 0, 0);
        l.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GOAT_SCREAMING_AMBIENT, SoundSource.HOSTILE, 1.6f, 0.6f);
        SpawnHelper.spawnChaseAt(p, "stalker_goat", pos);
    }

    private static void tick(Scene sc, ServerPlayer p, long now) {
        if (!EvUtil.ok(p) || sc.body == null || !sc.body.isAlive() || p.level() != sc.level) {
            finish(sc, p);
            return;
        }
        Vec3 bl = sc.body.position();
        if (Math.hypot(p.getX() - bl.x, p.getZ() - bl.z) > 64) {
            finish(sc, p);
            return;
        }
        int t = ++sc.t;
        if (t % 2 == 0) {                                          // la cara siempre te mira
            Vec3 h = p.getEyePosition();
            double dx = h.x - bl.x, dy = h.y - (bl.y + 1.6), dz = h.z - bl.z;
            double want = Math.atan2(-dx, dz) * 180 / Math.PI;
            double rel = ((want - sc.yaw + 180) % 360 + 360) % 360 - 180;
            sc.body.setProp("yaw_rel", Math.max(-180, Math.min(180, rel)));
            sc.body.setProp("pitch", Math.max(-90, Math.min(90, -Math.atan2(dy, Math.hypot(dx, dz)) * 180 / Math.PI)));
        }
        if (!sc.phase.equals("se_va") && t - sc.lastSong >= SONG_TICKS) {
            sc.lastSong = t;
            EvUtil.play(p, SOUND, 1f, 1f);
        }
        int abre = sc.v2 ? 118 : 40, fin = sc.v2 ? 175 : 100;
        switch (sc.phase) {
            case "aparece" -> {
                EvUtil.move(sc.body, EvUtil.lerp(sc.bodyStart, sc.bodyFinal, EvUtil.ease(t / 30.0)), sc.yaw);
                if (sc.v2 && t == 30) {
                    EvUtil.play(p, Lang.es() ? "twixxel.sd2_voz_es" : "twixxel.sd2_voz_en", 1f, 1f);
                    EvUtil.bar(p, "\u00a7cD\u00e9jame entrar...", "\u00a7cLet me in...");
                }
                if (sc.v2 && t == 80) EvUtil.bar(p, "\u00a7cD\u00e9jame entrar...", "\u00a7cLet me in...");
                if (t == abre) openWithArm(sc);
                if (t > abre + 5) {                                   // mete la mano despacio
                    moveArm(sc, EvUtil.lerp(sc.armHidden, sc.armPeek, EvUtil.ease((t - abre - 6) / 54.0)));
                    if (!doorOpen(sc)) Houses.setDoor(sc.level, sc.door, true);
                }
                if (t >= fin) sc.phase = "espera";
                noAcercar(sc);
            }
            case "espera" -> {
                if (!doorOpen(sc)) Houses.setDoor(sc.level, sc.door, true);
                noAcercar(sc);
                Vec3 face = bl.add(0, 1.6, 0);
                Vec3 hand = sc.arm != null && sc.arm.isAlive() ? sc.arm.position() : face;
                sc.gaze = looking(p, face) || looking(p, hand) ? sc.gaze + 1 : Math.max(0, sc.gaze - 2);
                if (sc.gaze >= (sc.v2 ? 40 : 100)) {
                    EvUtil.stop(p, SOUND);
                    sc.phase = "se_va";
                    sc.tLeave = t;
                }
            }
            default -> {                                              // se_va
                int k = t - sc.tLeave;
                if (k == 2) EvUtil.stop(p, SOUND);
                if (sc.arm != null && sc.arm.isAlive()) {
                    moveArm(sc, EvUtil.lerp(sc.armPeek, sc.armHidden, EvUtil.ease(k / 20.0)));
                    if (k >= 22) {
                        sc.arm.discard();
                        sc.arm = null;
                        Houses.setDoor(sc.level, sc.door, false);
                    }
                }
                if (k >= 18) EvUtil.move(sc.body, EvUtil.lerp(sc.bodyFinal, sc.bodyGone, EvUtil.ease((k - 18) / 40.0)), sc.yaw);
                if (k >= 60) {
                    finish(sc, p);
                    if (sc.v2) VIGILA.put(p.getUUID(), now + 200);
                }
            }
        }
    }

    /** Huevo o /summon: el cuerpo arranca el evento junto al jugador mas cercano; la mano suelta se quita. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        String id = se.getDefId();
        if (!id.startsWith("silent_door") || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || id.endsWith("_mano") || !(ev.getLevel() instanceof ServerLevel sl)) return;
        Vec3 pos = se.position();
        ServerPlayer p = EvUtil.nearest(sl, pos);
        if (p == null) return;
        boolean v2 = id.equals("silent_door2");
        sl.getServer().execute(() -> {
            SpawnHelper.lastFail = null;
            if (!start(p, v2, false, pos))
                p.displayClientMessage(Component.literal("\u00a74" + (SpawnHelper.lastFail != null ? SpawnHelper.lastFail : "?")), true);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        SCENES[0] = SCENES[1] = null;
        VIGILA.clear();
        ENOJO.clear();
    }
}
