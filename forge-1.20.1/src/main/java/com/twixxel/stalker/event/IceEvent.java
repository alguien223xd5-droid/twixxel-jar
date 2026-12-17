package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * ICE RUN CLEKER (stalker_ice + stalker_ice_crack, 7.6.6, main.js P51480-51874).
 * Solo sale si llevas 2400 t sobre hielo (acumulado; se reinicia tras 10 s fuera). Busca hielo 2x2 a 1.6-5 bl y pone al RUN debajo (fase 3).
 * Barra "Mira abajo tuyo". Mirarlo 10 t -> stalker_ice_crack con grieta 1/2/3 a 1/30/60 t (wb_crack + golpe + temblor). A los 92 t rompe
 * el hielo (aire), sale (fase 1, ice_sale) y a los 76-112 t se arrastra hacia ti. A los 124 t -> RUN normal con el crack del cuello.
 * Si rompes tu el hielo, sale antes. Vida 3600 t; se va si te alejas 32 bl. Natural (CommonEvents): 8-12 min.
 */
public final class IceEvent {
    public static final String ID = "stalker_ice", CRACK_ID = "stalker_ice_crack";
    private static final int ON_ICE = 2400, LIFE = 3600, FAR = 32, GAZE = 10, BREAK = 92, RUN_AT = 124;
    private static final int[] CRACKS = {1, 30, 60};

    private static final Map<UUID, int[]> TIME = new HashMap<>();     // jugador -> {ticks sobre hielo, ticks fuera}

    private static StalkerEntity e, crack;
    private static ServerLevel level;
    private static UUID pid;
    private static BlockPos sp;
    private static Vec3 pos, top, exit;
    private static float exitYaw;
    private static String phase;
    private static int t, pt, gaze;

    public static boolean active() {
        return e != null;
    }

    private static boolean isIce(BlockState b) {
        return b.is(Blocks.ICE) || b.is(Blocks.PACKED_ICE) || b.is(Blocks.BLUE_ICE);
    }

    /** e_(): hielo con 2 bloques libres encima. */
    private static boolean iceCell(ServerLevel l, int x, int y, int z) {
        return isIce(l.getBlockState(new BlockPos(x, y, z))) && EvUtil.free(l, x, y + 1, z) && EvUtil.free(l, x, y + 2, z);
    }

    /** $N(): hielo 2x2 (esquina minima) a 1.6-5 bl del jugador (o cerca del huevo), con hueco o agua debajo. */
    private static BlockPos find(ServerPlayer p, Vec3 center, int rad) {
        ServerLevel l = p.serverLevel();
        Vec3 c = center != null ? center : p.position();
        int cx = (int) Math.floor(c.x), cy = (int) Math.floor(c.y), cz = (int) Math.floor(c.z);
        BlockPos best = null;
        double bs = 1e9;
        for (int u = -rad; u <= rad; u++)
            for (int d = -rad; d <= rad; d++) {
                int x = cx + u, z = cz + d;
                double hd = Math.hypot(x + 1 - p.getX(), z + 1 - p.getZ());
                if (center == null && (hd < 1.6 || hd > 5)) continue;
                for (int g : new int[]{-1, -2, 0, -3, 1}) {
                    int y = cy + g;
                    if (!iceCell(l, x, y, z) || !iceCell(l, x + 1, y, z) || !iceCell(l, x, y, z + 1) || !iceCell(l, x + 1, y, z + 1)) continue;
                    BlockState under = l.getBlockState(new BlockPos(x, y - 1, z));
                    boolean ok = under.isAir() || !under.getFluidState().isEmpty() || isIce(under) || under.is(Blocks.SNOW_BLOCK) || under.is(Blocks.SNOW);
                    if (!ok) continue;
                    double s = Math.abs(hd - 2.6) + Math.abs(y - (cy - 1)) * 0.5;
                    if (s < bs) {
                        bs = s;
                        best = new BlockPos(x, y, z);
                    }
                    break;
                }
            }
        return best;
    }

    /** Aparicion natural: hace falta llevar 2 min sobre hielo. */
    public static boolean start(ServerPlayer p, boolean natural) {
        if (e != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay uno debajo del hielo" : "there is already one under the ice";
            return false;
        }
        if (natural) {
            int[] tm = TIME.get(p.getUUID());
            if (p.isCreative() || tm == null || tm[0] < ON_ICE || BedHide.isHidden(p.getUUID())) return false;
        }
        BlockPos k = find(p, null, 9);
        if (k == null) {
            SpawnHelper.lastFail = Lang.es() ? "necesita hielo de 2x2 cerca (hielo, compacto o azul) a 2-5 bloques" : "it needs 2x2 ice 2-5 blocks away";
            return false;
        }
        return begin(p, k);
    }

    /** FN(): el RUN debajo del hielo (fase 3). */
    private static boolean begin(ServerPlayer p, BlockPos k) {
        ServerLevel l = p.serverLevel();
        Vec3 at = new Vec3(k.getX() + 1, k.getY() + 1 - 1.5, k.getZ() + 1);
        StalkerEntity ne = SpawnHelper.createScripted(l, ID, at, EvUtil.yawTo(at.x, at.z, p.getX(), p.getZ()));
        if (ne == null) return false;
        e = ne;
        e.setProp("fase", 3);
        StalkerEntity.ACTIVE.add(e);
        level = l;
        pid = p.getUUID();
        sp = k;
        pos = at;
        top = new Vec3(k.getX() + 1, k.getY() + 1, k.getZ() + 1);
        exit = null;
        phase = "wait";
        t = pt = gaze = 0;
        crack = null;
        return true;
    }

    private static void end() {
        for (int[] v : TIME.values()) v[0] = 0;
        if (crack != null && crack.isAlive()) crack.discard();
        if (e != null && e.isAlive()) e.discard();
        crack = null;
        e = null;
        phase = null;
    }

    private static void snd(String id, float pitch, float vol) {
        EvUtil.at(level, top, id, vol, pitch);
    }

    /** Bit(): mira el hielo (bloque del rayo en el 2x2) o hacia el centro (punto > 0.96, a menos de 24 bl). */
    private static boolean looks(ServerPlayer q) {
        Vec3 eye = q.getEyePosition(), v = q.getLookAngle();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(v.scale(24)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, q));
        if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos b = hit.getBlockPos();
            if (b.getY() == sp.getY() && b.getX() >= sp.getX() && b.getX() <= sp.getX() + 1 && b.getZ() >= sp.getZ() && b.getZ() <= sp.getZ() + 1) return true;
        }
        Vec3 d = top.subtract(eye);
        double s = d.length();
        return s <= 24 && s >= 0.3 && v.dot(d) / s >= 0.96;
    }

    /** YN(): hacia donde se arrastra al salir (hasta 1.6 bl hacia el jugador). */
    private static void exitDir(ServerPlayer p) {
        if (p == null) return;
        double n = p.getX() - top.x, o = p.getZ() - top.z, r = Math.max(1e-3, Math.hypot(n, o)), a = Math.min(1.6, Math.max(0, r - 1.2));
        exit = new Vec3(pos.x + n / r * a, pos.y, pos.z + o / r * a);
        exitYaw = EvUtil.yawTo(top.x, top.z, p.getX(), p.getZ());
    }

    private static void goOut(ServerPlayer p) {
        phase = "out";
        pt = 0;
        snd("stalker.ice_sale", 1f, 1.6f);
        exitDir(p);
        e.setProp("fase", 1);
    }

    /** Hit(): rompe el hielo 2x2 (lo pasa a aire). */
    private static void smash() {
        for (int[] o : new int[][]{{0, 0}, {1, 0}, {0, 1}, {1, 1}}) {
            BlockPos b = sp.offset(o[0], 0, o[1]);
            if (isIce(level.getBlockState(b))) {
                level.levelEvent(2001, b, net.minecraft.world.level.block.Block.getId(level.getBlockState(b)));
                level.setBlock(b, Blocks.AIR.defaultBlockState(), 3);
            }
            level.sendParticles(ParticleTypes.CRIT, b.getX() + .5, b.getY() + .6, b.getZ() + .5, 6, .3, .1, .3, .1);
        }
        EvUtil.at(level, top, SoundEvents.GLASS_BREAK, 2f, 0.6f);
        if (crack != null && crack.isAlive()) crack.discard();
        crack = null;
    }

    /** Git(): sale por un lado del hueco y se vuelve el RUN normal (crack del cuello y persecucion). */
    private static void toRun(MinecraftServer srv) {
        ServerPlayer p = srv.getPlayerList().getPlayer(pid);
        if (!EvUtil.ok(p) || p.level() != level) p = EvUtil.nearest(level, top);
        int x0 = sp.getX(), y0 = sp.getY(), z0 = sp.getZ();
        List<int[]> cs = new ArrayList<>();
        for (int[] o : new int[][]{{-1, 0}, {-1, 1}, {2, 0}, {2, 1}, {0, -1}, {1, -1}, {0, 2}, {1, 2}}) cs.add(o);
        final ServerPlayer pp = p;
        if (pp != null) cs.sort((a, b) -> Double.compare(Math.hypot(pp.getX() - (x0 + a[0] + .5), pp.getZ() - (z0 + a[1] + .5)),
                Math.hypot(pp.getX() - (x0 + b[0] + .5), pp.getZ() - (z0 + b[1] + .5))));
        Vec3 out = null;
        for (int[] o : cs) {
            int x = x0 + o[0], z = z0 + o[1];
            if (!EvUtil.free(level, x, y0, z) && EvUtil.free(level, x, y0 + 1, z) && EvUtil.free(level, x, y0 + 2, z)) {
                out = new Vec3(x + .5, y0 + 1, z + .5);
                break;
            }
        }
        if (out == null) out = new Vec3(x0 + 1, y0 + 1, z0 + 1);
        end();
        if (!EvUtil.ok(pp)) return;
        for (StalkerEntity o : StalkerEntity.ACTIVE) if (o.isAlive() && o.isFieldChasing()) return;   // ya hay una persecucion
        SpawnHelper.spawnChaseAtE(pp, "stalker_run", out, true);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        if (srv == null) return;
        if (srv.getTickCount() % 20 == 0) {                               // tiempo sobre hielo de cada jugador
            for (ServerPlayer q : srv.getPlayerList().getPlayers()) {
                int[] tm = TIME.computeIfAbsent(q.getUUID(), k -> new int[2]);
                BlockPos b = q.blockPosition();
                boolean on = isIce(q.level().getBlockState(b.below())) || isIce(q.level().getBlockState(b.below(2)));
                if (on) {
                    tm[0] += 20;
                    tm[1] = 0;
                } else {
                    tm[1] += 20;
                    if (tm[1] > 200) tm[0] = 0;
                }
            }
        }
        if (e == null) return;
        try {
            tickOne(srv);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] ice: error", ex);
            end();
        }
    }

    private static void tickOne(MinecraftServer srv) {
        if (!e.isAlive()) {
            end();
            return;
        }
        t++;
        pt++;
        ServerPlayer p = srv.getPlayerList().getPlayer(pid);
        if (phase.equals("wait")) {
            ServerPlayer near = null;
            double nd = 1e9;
            for (ServerPlayer q : level.players()) {
                if (!EvUtil.ok(q)) continue;
                double a = Math.hypot(q.getX() - top.x, q.getZ() - top.z);
                if (a < nd) {
                    nd = a;
                    near = q;
                }
                if (looks(q)) {
                    gaze++;
                    pid = q.getUUID();
                }
            }
            if (t >= LIFE || near == null || nd > FAR) {
                end();
                return;
            }
            if (t % 10 == 1)
                for (ServerPlayer q : level.players())
                    if (EvUtil.ok(q) && Math.hypot(q.getX() - top.x, q.getZ() - top.z) <= 12) EvUtil.bar(q, "\u00a74Mira abajo tuyo", "\u00a74Look below you");
            if (!isIce(level.getBlockState(sp))) {                       // rompiste el hielo: sale ya
                goOut(p != null ? p : near);
                return;
            }
            if (gaze >= GAZE) {
                phase = "crack";
                pt = 0;
                for (ServerPlayer q : level.players()) q.displayClientMessage(Component.empty(), true);
                crack = SpawnHelper.createScripted(level, CRACK_ID, top, 0f);
                if (crack != null) crack.setProp("grieta", 0);
            }
            return;
        }
        if (phase.equals("crack")) {
            for (int i = 0; i < CRACKS.length; i++) {
                if (pt != CRACKS[i]) continue;
                if (crack != null && crack.isAlive()) crack.setProp("grieta", i + 1);
                snd("stalker.wb_crack" + (i + 1), 0.9f, 1.6f);
                snd("stalker.js_golpe", 0.6f, 1f);
                for (ServerPlayer q : level.players())
                    if (EvUtil.ok(q) && Math.hypot(q.getX() - top.x, q.getZ() - top.z) <= 16) Net.shake(q, 0.35f, 6);
            }
            if (pt == CRACKS[2] + 16) snd("stalker.js_golpe", 0.5f, 1.2f);
            if (pt >= BREAK) {
                smash();
                goOut(p);
            }
            return;
        }
        // out: sale del agujero y se arrastra hacia ti
        if (pt == 32 || pt == 36) snd("stalker.js_golpe", 0.8f, 0.9f);
        if (exit != null && pt >= 76) {
            double k = EvUtil.ease(Math.min(1, (pt - 76) / 36.0));
            EvUtil.move(e, new Vec3(pos.x + (exit.x - pos.x) * k, pos.y, pos.z + (exit.z - pos.z) * k), exitYaw);
        }
        if (pt >= RUN_AT) toRun(srv);
    }

    /** Huevo o /summon: busca hielo 2x2 cerca del huevo. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        String id = se.getDefId();
        if (!(id.equals(ID) || id.equals(CRACK_ID)) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || id.equals(CRACK_ID) || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = EvUtil.nearest(sl, se.position());
        if (p == null) return;
        Vec3 at = se.position();
        sl.getServer().execute(() -> {
            if (e != null) {
                EvUtil.bar(p, "\u00a7bYa hay uno debajo del hielo", "\u00a7bThere is already one under the ice");
                return;
            }
            BlockPos k = find(p, at, 8);
            if (k == null) EvUtil.bar(p, "\u00a7bNecesita hielo de 2x2 cerca (hielo, hielo compacto o azul)", "\u00a7bIt needs 2x2 ice nearby");
            else begin(p, k);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        e = null;
        crack = null;
        level = null;
        phase = null;
        TIME.clear();
    }
}