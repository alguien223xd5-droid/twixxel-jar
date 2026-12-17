package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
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
import java.util.Random;
import java.util.UUID;

/**
 * STALKER DE LOS SUENOS 2 (stalker_sueno2 + sueno2_cabeza + sueno2_mano, 7.6.6, main.js P59347-59975, twxS2_*).
 * Ventana 2x1 (o trampilla) a 3-9 bl, mejor si tiene una puerta al lado. La cabeza sube por la ventana en 14 t con
 * atras_musica y "Por que te escondes?". Si te acercas a menos de 1.9 te empuja. A los 60 t abre la puerta (o la
 * trampilla, o rompe el otro cristal) y a los 68 t sale sueno2_mano, que avanza 90 t. Si la mano te toca (1.5 bl) te agarra
 * y te jala (camara en 1a persona, 18 t) -> jumpscare del stalker de los suenos. Si no, recoge la mano a los 514 t y se va.
 * stalker_sueno2 es solo el huevo. Natural: 30 min (clave "sueno2"). Huevo y /twixxel event: sin ventana, delante de ti.
 */
public final class Sueno2Event {
    public static final String EGG = "stalker_sueno2", CAB = "sueno2_cabeza", MANO = "sueno2_mano";
    private static final String MUS = "stalker.atras_musica";
    private static final int TOTAL = 514, ABRE = 60, ENTRA = 90;
    private static final Random RND = new Random();

    private record Door(List<BlockPos> cells, double mx, double mz, int y) {
    }

    private static final class Win {
        int ux, uz, nx, nz, y;
        BlockPos[] cells;
        Door door;
        boolean trap, demo;
        double score;
    }

    private static final class Scene {
        Win w;
        ServerLevel level;
        UUID pid;
        StalkerEntity cab, mano;
        Vec3 head, ho;
        BlockPos hc, hc2;
        double hy, u = -1.4;
        int t;
        String phase = "asoma";
        boolean opened, demoMsg;
        UUID gpid;
        int gt;
        Vec3 gfrom;
        final Map<UUID, Vec3> ok = new HashMap<>();
    }

    private static Scene sc;

    public static boolean active() {
        return sc != null;
    }

    private static String bar(boolean hola) {
        return hola ? (Lang.es() ? "\u00a7c\u00bfPor qu\u00e9 te escondes?" : "\u00a7cWhy are you hiding?") : "";
    }

    // ------------------------------------------------------------------ busqueda
    private static boolean vent(BlockState s) {
        return RunManoEvent.glass(s) || s.getBlock() instanceof TrapDoorBlock;
    }

    private static boolean puerta(BlockState s) {
        return s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
    }

    /** twxS2_Busca: ventana 2x1 (o trampilla) a minD..rad+1 bl, con aire a los dos lados; mejor si tiene puerta a 1-5 bl. */
    private static Win busca(ServerPlayer pl, int rad, double minD) {
        ServerLevel l = pl.serverLevel();
        Vec3 L = pl.position();
        int px = (int) Math.floor(L.x), py = (int) Math.floor(L.y), pz = (int) Math.floor(L.z);
        Map<Long, BlockState> C = new HashMap<>();
        java.util.function.Function<BlockPos, BlockState> B = q -> C.computeIfAbsent(q.asLong(), k -> l.getBlockState(q));
        Win best = null;
        for (int dy = -1; dy <= 3; dy++)
            for (int dx = -rad; dx <= rad; dx++)
                for (int dz = -rad; dz <= rad; dz++) {
                    int x = px + dx, y = py + dy, z = pz + dz;
                    BlockPos p0 = new BlockPos(x, y, z);
                    if (!vent(B.apply(p0))) continue;
                    for (int ax = 0; ax <= 1; ax++) {
                        int ux = ax == 1 ? 0 : 1, uz = ax == 1 ? 1 : 0;
                        BlockPos p1 = p0.offset(ux, 0, uz), pm = p0.offset(-ux, 0, -uz), pp = p1.offset(ux, 0, uz);
                        if (!vent(B.apply(p1)) || vent(B.apply(pm)) || vent(B.apply(pp))) continue;
                        if (!RunManoEvent.ue(B.apply(p0.above())) || !RunManoEvent.ue(B.apply(p1.above())) || !RunManoEvent.ue(B.apply(p0.below())) || !RunManoEvent.ue(B.apply(p1.below())))
                            continue;
                        if (vent(B.apply(p0.above())) || vent(B.apply(p1.above())) || vent(B.apply(p0.below())) || vent(B.apply(p1.below()))) continue;
                        if (!RunManoEvent.ue(B.apply(pm)) || !RunManoEvent.ue(B.apply(pp))) continue;
                        double cx = x + (ax == 1 ? 0.5 : 1), cz = z + (ax == 1 ? 1 : 0.5);
                        int nx = ax == 1 ? 1 : 0, nz = ax == 1 ? 0 : 1;
                        double dot = (L.x - cx) * nx + (L.z - cz) * nz;
                        if (Math.abs(dot) < 1) continue;
                        if (dot < 0) {
                            nx = -nx;
                            nz = -nz;
                        }
                        double dist = Math.hypot(L.x - cx, L.z - cz);
                        if (dist < minD || dist > rad + 1) continue;
                        if (!EvUtil.free(l, x - nx, y, z - nz) || !EvUtil.free(l, p1.getX() - nx, y, p1.getZ() - nz)
                                || !EvUtil.free(l, x + nx, y, z + nz) || !EvUtil.free(l, p1.getX() + nx, y, p1.getZ() + nz)) continue;
                        Door door = null;
                        for (int sg : new int[]{-1, 1})
                            for (int k = 1; k <= 5 && door == null; k++) {
                                int bx = sg < 0 ? x - ux * k : p1.getX() + ux * k, bz = sg < 0 ? z - uz * k : p1.getZ() + uz * k;
                                for (int yy = y - 2; yy <= y && door == null; yy++) {
                                    BlockPos b = new BlockPos(bx, yy, bz);
                                    if (!puerta(B.apply(b))) continue;
                                    List<BlockPos> cells = new ArrayList<>();
                                    cells.add(b);
                                    BlockPos o2 = b.offset(ux * sg, 0, uz * sg);
                                    if (puerta(B.apply(o2))) cells.add(o2);
                                    double mx = 0, mz = 0;
                                    for (BlockPos c : cells) {
                                        mx += c.getX() + 0.5;
                                        mz += c.getZ() + 0.5;
                                    }
                                    door = new Door(cells, mx / cells.size(), mz / cells.size(), yy);
                                }
                            }
                        double score = dist + (door != null ? -3 : 0);
                        if (best == null || score < best.score) {
                            Win w = new Win();
                            w.score = score;
                            w.ux = ux;
                            w.uz = uz;
                            w.nx = nx;
                            w.nz = nz;
                            w.y = y;
                            w.cells = new BlockPos[]{p0, p1};
                            w.door = door;
                            w.trap = B.apply(p0).getBlock() instanceof TrapDoorBlock;
                            best = w;
                        }
                    }
                }
        return best;
    }

    /** twxS2_Demo: sin ventana, delante de ti a 4.5 bl. */
    private static Win demo(ServerPlayer pl) {
        Vec3 L = pl.position(), v = pl.getLookAngle();
        boolean alZ = Math.abs(v.z) >= Math.abs(v.x);
        int fx = alZ ? 0 : (v.x < 0 ? -1 : 1), fz = alZ ? (v.z < 0 ? -1 : 1) : 0, ux = alZ ? 1 : 0, uz = alZ ? 0 : 1;
        int y = (int) Math.floor(L.y) + 1, x = (int) Math.floor(L.x + fx * 4.5) - ux, z = (int) Math.floor(L.z + fz * 4.5) - uz;
        Win w = new Win();
        w.ux = ux;
        w.uz = uz;
        w.nx = -fx;
        w.nz = -fz;
        w.y = y;
        w.cells = new BlockPos[]{new BlockPos(x, y, z), new BlockPos(x + ux, y, z + uz)};
        w.demo = true;
        return w;
    }

    // ------------------------------------------------------------------ inicio / fin
    public static boolean start(ServerPlayer p, boolean natural) {
        if (sc != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay uno" : "there is already one";
            return false;
        }
        if (natural) {
            if (p.isCreative()) return false;
            Win w = busca(p, 9, 3);
            return w != null && inicia(p, w);
        }
        Win w = busca(p, 12, 2.6);
        if (w != null) return inicia(p, w);
        if (!inicia(p, demo(p))) return false;
        sc.demoMsg = true;                                         // aviso del modo demo a los 100 t
        return true;
    }

    private static float ge(double x, double z) {
        return (float) (Math.atan2(-x, z) * 180 / Math.PI);
    }

    private static boolean inicia(ServerPlayer pl, Win w) {
        BlockPos hc = w.cells[0], hc2 = w.cells[1];
        if (w.door != null) {
            double d0 = Math.hypot(w.cells[0].getX() - w.door.mx, w.cells[0].getZ() - w.door.mz), d1 = Math.hypot(w.cells[1].getX() - w.door.mx, w.cells[1].getZ() - w.door.mz);
            if (d0 < d1) {
                hc = w.cells[1];
                hc2 = w.cells[0];
            }
        } else if (RND.nextBoolean()) {
            hc = w.cells[1];
            hc2 = w.cells[0];
        }
        Scene s = new Scene();
        s.w = w;
        s.level = pl.serverLevel();
        s.pid = pl.getUUID();
        s.hc = hc;
        s.hc2 = hc2;
        s.head = new Vec3(hc.getX() + 0.5 + w.nx * 0.3, w.y, hc.getZ() + 0.5 + w.nz * 0.3);
        if (w.door != null) {
            s.ho = new Vec3(w.door.mx, 0, w.door.mz);
            s.hy = w.door.y + 0.35;
        } else {
            s.ho = new Vec3(hc2.getX() + 0.5, 0, hc2.getZ() + 0.5);
            s.hy = w.y - 0.55;
        }
        s.cab = SpawnHelper.createScripted(s.level, CAB, s.head.add(0, -1, 0), ge(-w.nx, -w.nz));
        if (s.cab == null) return false;
        StalkerEntity.ACTIVE.add(s.cab);
        sc = s;
        for (ServerPlayer o : s.level.players()) if (Math.hypot(o.getX() - s.head.x, o.getZ() - s.head.z) <= 48) EvUtil.play(o, MUS, 1f, 1f);
        pl.displayClientMessage(Component.literal(bar(true)), true);
        return true;
    }

    private static Vec3 manoPos(Scene s, double u) {
        return new Vec3(s.ho.x + s.w.nx * u, s.hy, s.ho.z + s.w.nz * u);
    }

    private static void trap(Scene s) {
        for (BlockPos c : s.w.cells) {
            BlockState b = s.level.getBlockState(c);
            if (b.getBlock() instanceof TrapDoorBlock) s.level.setBlock(c, b.setValue(TrapDoorBlock.OPEN, !b.getValue(TrapDoorBlock.OPEN)), 10);
        }
    }

    /** twxS2_Fin. */
    private static void fin(Scene s, boolean musica, boolean cerrar) {
        if (sc == s) sc = null;
        for (StalkerEntity e : new StalkerEntity[]{s.cab, s.mano}) if (e != null && e.isAlive()) e.discard();
        if (musica) for (ServerPlayer o : s.level.players()) EvUtil.stop(o, MUS);
        if (cerrar && s.opened && s.w.trap && !s.w.demo) trap(s);
        if (cerrar && s.opened && s.w.door != null && !s.w.demo) {
            for (BlockPos c : s.w.door.cells) EvUtil.door(s.level, c, false);
            EvUtil.at(s.level, new Vec3(s.ho.x, s.w.door.y + 1, s.ho.z), SoundEvents.WOODEN_DOOR_CLOSE, 1f, 0.6f);
        }
    }

    /** twxS2_Abre: abre la puerta, la trampilla o rompe el otro cristal. */
    private static void abre(Scene s) {
        if (s.opened) return;
        s.opened = true;
        Win w = s.w;
        if (w.demo) return;
        if (w.door != null) {
            for (BlockPos c : w.door.cells) EvUtil.door(s.level, c, true);
            EvUtil.at(s.level, new Vec3(w.door.mx, w.door.y + 1, w.door.mz), SoundEvents.WOODEN_DOOR_OPEN, 1f, 0.6f);
            return;
        }
        if (w.trap) {
            trap(s);
            EvUtil.at(s.level, Vec3.atCenterOf(s.hc2), SoundEvents.WOODEN_TRAPDOOR_OPEN, 1f, 0.6f);
        } else {
            EvUtil.at(s.level, Vec3.atCenterOf(s.hc2), SoundEvents.GLASS_BREAK, 1f, 1f);
            EvUtil.breakAll(s.level, List.of(s.hc2));
        }
    }

    private static void agarra(Scene s, ServerPlayer pl) {
        s.phase = "jala";
        s.gpid = pl.getUUID();
        s.gt = 0;
        s.gfrom = pl.position();
        EvUtil.at(s.level, pl.position(), "stalker.puertas_crack", 1f, 0.8f);
        EvUtil.at(s.level, pl.position(), SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.7f, 0.5f);
        Net.view(pl, 0, 1);
    }

    private static void tick(Scene s) {
        if (s.cab == null || !s.cab.isAlive()) {
            fin(s, true, true);
            return;
        }
        s.t++;
        Win w = s.w;
        ServerLevel l = s.level;
        if (s.t == 100 && s.demoMsg) {
            ServerPlayer p0 = l.getServer().getPlayerList().getPlayer(s.pid);
            if (p0 != null) EvUtil.bar(p0, "\u00a77(No hay ventana 2x1 cerca: se muestra frente a ti)", "\u00a77(No 2x1 window nearby: shown in front of you)");
        }
        List<ServerPlayer> cand = new ArrayList<>();
        for (ServerPlayer o : l.players()) if (EvUtil.ok(o) && !o.isCreative()) cand.add(o);
        ServerPlayer tgt = null;
        for (ServerPlayer o : cand) if (o.getUUID().equals(s.pid)) tgt = o;
        if (tgt == null) {
            double b = 1e9;
            for (ServerPlayer o : cand) {
                double d = Math.hypot(o.getX() - s.head.x, o.getZ() - s.head.z);
                if (d < b) {
                    b = d;
                    tgt = o;
                }
            }
        }
        if (tgt == null && !s.phase.equals("jala")) {
            fin(s, true, true);
            return;
        }
        if (s.phase.equals("jala")) {
            ServerPlayer pl = l.getServer().getPlayerList().getPlayer(s.gpid);
            if (!EvUtil.ok(pl)) {
                if (pl != null) Net.view(pl, 0, 2);
                fin(s, true, true);
                return;
            }
            s.gt++;
            double e2 = EvUtil.ease(Math.min(1, s.gt / 16.0));
            double dstx = s.ho.x + w.nx * 0.55, dstz = s.ho.z + w.nz * 0.55;
            Vec3 np = new Vec3(s.gfrom.x + (dstx - s.gfrom.x) * e2, s.gfrom.y, s.gfrom.z + (dstz - s.gfrom.z) * e2);
            EvUtil.place(pl, np.x, np.y, np.z, ge(-w.nx, -w.nz), -10);
            if (s.mano != null && s.mano.isAlive()) EvUtil.move(s.mano, new Vec3(np.x - w.nx * 0.25, np.y + 0.6, np.z - w.nz * 0.25), ge(w.nx, w.nz));
            if (s.gt == 8) EvUtil.at(l, np, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.8f, 0.4f);
            if (s.gt >= 18) {
                fin(s, true, false);
                Net.view(pl, 0, 2);
                JumpScare.kill(pl, "stalker_run_sueno");
            }
            return;
        }
        float yaw = (float) (Math.atan2(-(tgt.getX() - s.head.x), tgt.getZ() - s.head.z) * 180 / Math.PI);
        double rise = Math.min(1, s.t / 14.0), ry = 1 - (1 - rise) * (1 - rise);
        EvUtil.move(s.cab, new Vec3(s.head.x, s.head.y - (1 - ry), s.head.z), yaw);
        if (s.t <= 80 && s.t % 20 == 0) tgt.displayClientMessage(Component.literal(bar(true)), true);
        for (ServerPlayer o : cand) {
            double d = Math.hypot(o.getX() - s.head.x, o.getZ() - s.head.z), dy = o.getY() - s.head.y;
            if (s.mano != null && s.u > -1) {
                Vec3 mp = manoPos(s, s.u + 0.75);
                double dm = Math.hypot(o.getX() - mp.x, o.getZ() - mp.z), dyy = o.getY() - s.hy;
                if (dm <= 1.5 && dyy > -2.2 && dyy < 1.6) {
                    agarra(s, o);
                    return;
                }
            }
            if (s.t >= 2 && d < 1.9 && dy > -2.5 && dy < 1.5) {           // te empuja
                double vx = o.getX() - s.head.x, vz = o.getZ() - s.head.z, vl = Math.hypot(vx, vz);
                double ex = vl > 0.01 ? vx / vl : w.nx, ez = vl > 0.01 ? vz / vl : w.nz;
                o.setDeltaMovement(ex * 0.55, 0.1, ez * 0.55);
                o.hurtMarked = true;
                if (d < 1.4) {
                    Vec3 q = new Vec3(s.head.x + ex * 2.1, o.getY(), s.head.z + ez * 2.1);
                    boolean okq = EvUtil.free(l, q.x, q.y + 0.1, q.z) && EvUtil.free(l, q.x, q.y + 1.1, q.z);
                    Vec3 dst = okq ? q : s.ok.get(o.getUUID());
                    if (dst != null) o.connection.teleport(dst.x, dst.y, dst.z, o.getYRot(), o.getXRot());
                }
            } else if (d >= 2) s.ok.put(o.getUUID(), o.position());
        }
        if (s.t == ABRE) abre(s);
        if (s.t >= ABRE + 8 && s.mano == null) s.mano = SpawnHelper.createScripted(l, MANO, manoPos(s, -2), ge(w.nx, w.nz));
        if (s.mano != null) {
            int t0 = ABRE + 8;
            if (s.t < TOTAL) s.u = -2 + 2.4 * EvUtil.ease(Math.min(1, (s.t - t0) / (double) ENTRA));
            else s.u = 0.4 - 2.4 * Math.min(1, (s.t - TOTAL) / 20.0);
            if (s.mano.isAlive()) EvUtil.move(s.mano, manoPos(s, s.u), ge(w.nx, w.nz));
        }
        if (s.t >= TOTAL + 22) fin(s, false, true);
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
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] sueno 2: error", ex);
            if (s.gpid != null) {
                ServerPlayer p = server.getPlayerList().getPlayer(s.gpid);
                if (p != null) Net.view(p, 0, 2);
            }
            fin(s, true, true);
        }
    }

    /** Huevo (stalker_sueno2) o /summon: arranca junto al jugador mas cercano; cabeza y mano sueltas se quitan. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        String id = se.getDefId();
        if (!(id.equals(EGG) || id.equals(CAB) || id.equals(MANO)) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !id.equals(EGG) || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = EvUtil.nearest(sl, se.position());
        if (p == null) return;
        sl.getServer().execute(() -> {
            SpawnHelper.lastFail = null;
            if (!start(p, false)) p.displayClientMessage(Component.literal("\u00a74" + (SpawnHelper.lastFail != null ? SpawnHelper.lastFail : "?")), true);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        sc = null;
    }
}
