package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * STALKER DE LA ESCALERA, CABRA (stalker_hole_goat, 7.6.6, main.js P51309-51479).
 * Busca un pozo con escaleras de mano (bP del addon: escalera pegada a una pared, con hueco delante) y asoma la cabeza de la cabra
 * por el borde de arriba mirando hacia abajo (pitch 55) con la musica hole_music. Fases 0 -> 1 a 172 t, 2 a 332, 3 a 392 y se va a 426.
 * Si te acercas antes de 392 t: oscuridad + ceguera 10 s y desaparece. Natural (CommonEvents): 8-12 min (a 6 bl de la escalera).
 */
public final class HoleGoatEvent {
    public static final String ID = "stalker_hole_goat";
    private static final String MUS = "stalker.hole_music";
    private static final int F1 = 172, F2 = 332, F3 = 392, END = 426, DARK = 200, PITCH = 55;

    private record Spot(Vec3 chin, float yaw) {
    }

    private static StalkerEntity e;
    private static ServerLevel level;
    private static UUID pid;
    private static Spot sp;
    private static int t;
    private static double startD;
    private static final Set<UUID> listeners = new HashSet<>();

    public static boolean active() {
        return e != null;
    }

    private static boolean ladder(BlockState b) {
        return b.getBlock() instanceof LadderBlock;
    }

    /** zP(): bloque solido (no aire, no liquido, no escalera). */
    private static boolean wall(ServerLevel l, int x, int y, int z) {
        BlockState b = l.getBlockState(new BlockPos(x, y, z));
        return !b.isAir() && b.getFluidState().isEmpty() && !ladder(b);
    }

    /** Td(): aire o escalera. */
    private static boolean open(ServerLevel l, int x, int y, int z) {
        BlockState b = l.getBlockState(new BlockPos(x, y, z));
        return b.isAir() || ladder(b);
    }

    /** bP(): el pozo con escaleras mas comodo; natural = a 6 bl como mucho y que el borde no quede por debajo de ti. */
    private static Spot find(ServerPlayer p, boolean egg) {
        ServerLevel l = p.serverLevel();
        int r = egg ? 22 : 7, px = (int) Math.floor(p.getX()), py = (int) Math.floor(p.getY()), pz = (int) Math.floor(p.getZ());
        Set<Long> seen = new HashSet<>();
        Spot best = null;
        double bs = 1e9;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                for (int dy = -6; dy <= 8; dy++) {
                    int x = px + dx, y = py + dy, z = pz + dz;
                    BlockState b = l.getBlockState(new BlockPos(x, y, z));
                    if (!ladder(b)) continue;
                    Direction f = b.getValue(LadderBlock.FACING);
                    int ox = f.getStepX(), oz = f.getStepZ(), wx = -ox, wz = -oz;     // open = hacia donde mira, wall = la pared
                    if (!wall(l, x + wx, y, z + wz) || !open(l, x + ox, y, z + oz)
                            || (!ladder(l.getBlockState(new BlockPos(x, y - 1, z))) && !ladder(l.getBlockState(new BlockPos(x, y + 1, z))))) continue;
                    if (!seen.add(BlockPos.asLong(x, wx * 8 + wz, z))) continue;
                    Integer rim = null;                                     // wP(): sube hasta donde se acaba la pared
                    for (int a = y; a < y + 64; a++) {
                        if (!open(l, x, a, z)) break;
                        if (!wall(l, x + wx, a, z + wz)) {
                            if (!open(l, x + wx, a + 1, z + wz)) break;
                            rim = a;
                            break;
                        }
                    }
                    if (rim == null) continue;
                    double k = Math.hypot(x + .5 - p.getX(), z + .5 - p.getZ()), w = rim - p.getY();
                    if (!egg && (k > 6 || w < -1.5)) continue;
                    double s = k + Math.abs(w - 6) * 0.2;
                    if (s < bs) {
                        bs = s;
                        best = new Spot(new Vec3(x + .5 + wx * .52, rim + .12, z + .5 + wz * .52), (float) (Math.atan2(-ox, oz) * 180 / Math.PI));
                    }
                }
            }
        return best;
    }

    public static boolean start(ServerPlayer p, boolean natural) {
        if (e != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay uno en una escalera" : "there is already one on a ladder";
            return false;
        }
        if (natural && p.isCreative()) return false;
        Spot k = find(p, !natural);
        if (k == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay un pozo con escaleras de mano cerca" : "no ladder shaft nearby";
            return false;
        }
        ServerLevel l = p.serverLevel();
        StalkerEntity ne = SpawnHelper.createScripted(l, ID, k.chin, k.yaw);
        if (ne == null) return false;
        e = ne;
        level = l;
        pid = p.getUUID();
        sp = k;
        t = 0;
        startD = -1;
        e.setProp("pitch", PITCH);
        e.setProp("fase", 0);
        e.setXRot(PITCH);
        StalkerEntity.ACTIVE.add(e);
        listeners.clear();
        for (ServerPlayer q : l.players())
            if (EvUtil.ok(q) && (q == p || Math.hypot(q.getX() - k.chin.x, q.getZ() - k.chin.z) <= 32)) {
                listeners.add(q.getUUID());
                EvUtil.play(q, MUS, 1f, 1f);
            }
        return true;
    }

    /** yv(): se va; dark = te acercaste (oscuridad + ceguera), stop = corta la musica. */
    private static void end(boolean dark, boolean stop) {
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        if (srv != null)
            for (UUID id : listeners) {
                ServerPlayer q = srv.getPlayerList().getPlayer(id);
                if (q == null) continue;
                if (stop) EvUtil.stop(q, MUS);
                if (dark && id.equals(pid)) {
                    EvUtil.dark(q, DARK);
                    EvUtil.blind(q, DARK);
                }
            }
        if (e != null && e.isAlive()) e.discard();
        e = null;
        listeners.clear();
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || e == null) return;
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        if (srv == null) return;
        try {
            ServerPlayer p = srv.getPlayerList().getPlayer(pid);
            if (!EvUtil.ok(p) || !e.isAlive() || p.level() != level) {
                end(false, true);
                return;
            }
            t++;
            double i = p.position().add(0, 1, 0).distanceTo(sp.chin.add(0, 0.4, 0));
            if (startD < 0) startD = i;
            if (t < F3 && i <= Math.max(1.2, Math.min(3, startD - 1))) {
                end(true, true);
                return;
            }
            if (t % 20 == 0) {
                EvUtil.move(e, sp.chin, sp.yaw);
                e.setProp("pitch", PITCH);
            }
            if (t == F1) e.setProp("fase", 1);
            else if (t == F2) e.setProp("fase", 2);
            else if (t == F3) e.setProp("fase", 3);
            else if (t >= END) end(false, false);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] hole_goat: error", ex);
            end(false, true);
        }
    }

    /** Huevo o /summon: busca el pozo con escaleras junto al jugador mas cercano (22 bl). */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        if (!se.getDefId().equals(ID) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = EvUtil.nearest(sl, se.position());
        if (p == null) return;
        sl.getServer().execute(() -> {
            if (e != null) return;
            SpawnHelper.lastFail = null;
            if (!start(p, false))
                p.displayClientMessage(Component.literal(Lang.es() ? "\u00a77(Stalker de la escalera: no hay un pozo con escaleras cerca)"
                        : "\u00a77(Ladder stalker: no ladder shaft nearby)"), false);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        e = null;
        level = null;
        listeners.clear();
    }
}