package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * RUN DE LA ALCANTARILLA 2 (stalker_alcantarilla2, 7.6.6, main.js P64932-65530).
 * Una trampilla en el suelo con hueco debajo a 1-10 bl: la abre, asoma la cabeza (fase 1) con alc2_music (339 t) y saca la mano a los
 * 170 t (fase 2). Si te acercas a 4.5 bl -> te agarra y te mete (fase 7, 26 t) -> jumpscare del RUN. Al acabar la musica: "down" (fase 3,
 * 52 t) -> "out" (fase 4, sale, 56 t) -> "lunge" (fase 5, se lanza y pega 3) -> "rise" (fase 6, 37 t) -> RUN normal persiguiendo.
 * La trampilla no se puede abrir ni romper mientras tanto. Natural (CommonEvents): 1-5 min.
 */
public final class Alcantarilla2Event {
    public static final String ID = "stalker_alcantarilla2";
    private static final String MUS = "twixxel.alc2_music";
    private static final int MUS_T = 339, HAND_T = 170;
    private static final double GRAB = 4.5, BODY = 6.2;
    private static final String[] CRACK = {"stalker.run_crack_1", "stalker.run_crack_2", "stalker.run_crack_3"};

    private static StalkerEntity e;
    private static ServerLevel level;
    private static BlockPos T;
    private static double surf;
    private static UUID pid, grabId;
    private static String phase;
    private static int t;
    private static float yaw;
    private static Vec3 grabFrom, dir, from, to;
    private static boolean hit;
    private static final Set<UUID> listeners = new HashSet<>();

    private record Spot(BlockPos t, double surf) {
    }

    public static boolean active() {
        return e != null;
    }

    private static boolean trap(BlockState b) {
        return b.getBlock() instanceof TrapDoorBlock;
    }

    private static void setTrap(ServerLevel l, BlockPos p, boolean open) {
        BlockState b = l.getBlockState(p);
        if (trap(b) && b.getValue(TrapDoorBlock.OPEN) != open) l.setBlock(p, b.setValue(TrapDoorBlock.OPEN, open), 3);
    }

    /** a2Surf(): altura real del piso alrededor de la trampilla. */
    private static double surfAt(ServerLevel l, int x, int y, int z) {
        int n0 = 0, n1 = 0;
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            if (!EvUtil.free(l, x + d[0], y, z + d[1])) n0++;
            if (!EvUtil.free(l, x + d[0], y - 1, z + d[1])) n1++;
        }
        if (n0 >= 2) return y + 1;
        if (n1 >= 2) return y;
        return y + 1;
    }

    /** a2Find(): trampilla con aire debajo y espacio libre arriba; pl != null = a 1-10 bl del jugador y a su altura. */
    private static Spot find(ServerLevel l, Vec3 c, int rad, ServerPlayer pl) {
        int cx = (int) Math.floor(c.x), cy = (int) Math.floor(c.y), cz = (int) Math.floor(c.z);
        Spot best = null;
        double bd = 1e9;
        for (int dx = -rad; dx <= rad; dx++)
            for (int dz = -rad; dz <= rad; dz++) {
                if (dx * dx + dz * dz > rad * rad) continue;
                for (int dy = -4; dy <= 3; dy++) {
                    int x = cx + dx, y = cy + dy, z = cz + dz;
                    if (!trap(l.getBlockState(new BlockPos(x, y, z)))) continue;
                    if (!EvUtil.free(l, x, y - 1, z) || !EvUtil.free(l, x, y + 1, z) || !EvUtil.free(l, x, y + 2, z)) continue;
                    if (pl != null) {
                        double hd = Math.hypot(pl.getX() - (x + .5), pl.getZ() - (z + .5));
                        if (hd < 1 || hd > 10.5 || Math.abs(pl.getY() - (y + 1)) > 3) continue;
                    }
                    double d = Math.sqrt(Math.pow(x + .5 - c.x, 2) + Math.pow(y - c.y, 2) + Math.pow(z + .5 - c.z, 2));
                    if (d < bd) {
                        bd = d;
                        best = new Spot(new BlockPos(x, y, z), surfAt(l, x, y, z));
                    }
                }
            }
        return best;
    }

    public static boolean start(ServerPlayer p, boolean natural) {
        if (e != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay uno en una alcantarilla" : "there is already one in a sewer";
            return false;
        }
        if (natural && (p.isCreative() || BedHide.isHidden(p.getUUID()))) return false;
        Spot f = natural ? find(p.serverLevel(), p.position(), 10, p) : find(p.serverLevel(), p.position(), 12, null);
        if (f == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay ninguna alcantarilla cerca (trampilla en el piso con un hueco abajo)"
                    : "no sewer nearby (a trapdoor in the floor with a hole below)";
            return false;
        }
        return begin(p, f);
    }

    /** a2Start(): abre la alcantarilla, asoma la cabeza y suena la musica. */
    private static boolean begin(ServerPlayer p, Spot f) {
        ServerLevel l = p.serverLevel();
        if (Alcantarilla.reserved(l, f.t)) return false;
        setTrap(l, f.t, false);
        Vec3 pos = new Vec3(f.t.getX() + .5, f.surf, f.t.getZ() + .5);
        StalkerEntity ne = SpawnHelper.createScripted(l, ID, pos, EvUtil.yawTo(pos.x, pos.z, p.getX(), p.getZ()));
        if (ne == null) return false;
        e = ne;
        level = l;
        T = f.t;
        surf = f.surf;
        pid = p.getUUID();
        phase = "peek";
        t = 0;
        listeners.clear();
        StalkerEntity.ACTIVE.add(e);
        setTrap(l, T, true);
        EvUtil.at(l, c(), SoundEvents.WOODEN_TRAPDOOR_OPEN, 0.7f, 0.8f);
        EvUtil.smoke(l, pos.add(0, -0.4, 0), 5);
        e.setProp("fase", 1);
        for (ServerPlayer q : l.players()) {
            if (!EvUtil.ok(q) || Math.hypot(q.getX() - pos.x, q.getZ() - pos.z) > 40) continue;
            EvUtil.play(q, MUS, 1f, 1f);
            listeners.add(q.getUUID());
        }
        return true;
    }

    private static Vec3 c() {
        return new Vec3(T.getX() + .5, surf, T.getZ() + .5);
    }

    private static void snd(String id, float vol, float pitch) {
        EvUtil.at(level, c(), id, vol, pitch);
    }

    private static void stopMusic(MinecraftServer srv) {
        for (UUID id : listeners) EvUtil.stop(srv.getPlayerList().getPlayer(id), MUS);
    }

    /** a2End(). */
    private static void end(boolean smoke) {
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        if (srv != null) stopMusic(srv);
        if (e != null && e.isAlive()) {
            if (smoke) EvUtil.smoke(level, e.position(), 5);
            e.discard();
        }
        if (level != null && T != null) setTrap(level, T, false);
        e = null;
        phase = null;
        listeners.clear();
    }

    private static void grab(ServerPlayer pl) {
        phase = "grab";
        t = 0;
        grabId = pl.getUUID();
        grabFrom = pl.position();
        e.setProp("fase", 7);
        snd("stalker.run_grito", 1.4f, 0.9f);
        Net.shake(pl, 0.5f, 20);
    }

    /** a2Handoff(): se va y aparece el RUN normal, ya persiguiendo (fase 2). */
    private static void handoff(MinecraftServer srv) {
        Vec3 pos = e.position();
        ServerPlayer pl = srv.getPlayerList().getPlayer(pid);
        if (!EvUtil.ok(pl) || pl.level() != level) pl = EvUtil.nearest(level, pos);
        ServerLevel l = level;
        end(false);
        EvUtil.smoke(l, pos, 5);
        if (!EvUtil.ok(pl)) return;
        for (StalkerEntity o : StalkerEntity.ACTIVE) if (o.isAlive() && o.isFieldChasing()) return;   // ya hay una persecucion
        StalkerEntity run = SpawnHelper.spawnChaseAtE(pl, "stalker_run", pos, false);
        if (run != null) EvUtil.move(run, run.position(), yaw);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || e == null) return;
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        if (srv == null) return;
        try {
            tickOne(srv);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] alcantarilla2: error", ex);
            end(false);
        }
    }

    private static void tickOne(MinecraftServer srv) {
        if (!e.isAlive()) {
            end(false);
            return;
        }
        t++;
        Vec3 c = c();
        ServerPlayer near = null;
        double nd = 1e9;
        for (ServerPlayer q : level.players()) {
            if (!EvUtil.ok(q)) continue;
            double d = Math.hypot(q.getX() - c.x, q.getZ() - c.z);
            if (d < nd) {
                nd = d;
                near = q;
            }
        }
        switch (phase) {
            case "peek" -> {
                if (near == null || nd > 40) {
                    end(true);
                    return;
                }
                if (t % 2 == 0) EvUtil.move(e, c, EvUtil.yawTo(c.x, c.z, near.getX(), near.getZ()));
                if (t == HAND_T) {
                    e.setProp("fase", 2);
                    snd("stalker.js_golpe", 0.7f, 0.7f);
                }
                if (t == HAND_T + 20) snd("stalker.js_golpe", 0.6f, 0.9f);
                if (t > 20)
                    for (ServerPlayer q : level.players()) {                     // si te acercas te jala adentro
                        if (!EvUtil.ok(q) || BedHide.isHidden(q.getUUID())) continue;
                        if (Math.hypot(q.getX() - c.x, q.getZ() - c.z) <= GRAB && Math.abs(q.getY() - c.y) <= 2.5) {
                            grab(q);
                            return;
                        }
                    }
                if (t >= MUS_T) {
                    phase = "down";
                    t = 0;
                    stopMusic(srv);
                    e.setProp("fase", 3);
                    snd("stalker.js_golpe", 0.6f, 0.6f);
                }
            }
            case "grab" -> {
                ServerPlayer pl = srv.getPlayerList().getPlayer(grabId);
                if (!EvUtil.ok(pl) || pl.level() != level) {
                    end(false);
                    return;
                }
                if (t >= 5 && t <= 24) {
                    double k = Math.min(1, (t - 5) / 14.0);
                    Vec3 f = grabFrom, tg = new Vec3(c.x, surf - 2, c.z);
                    double x = f.x + (tg.x - f.x) * k, z = f.z + (tg.z - f.z) * k;
                    double y = k < 0.8 ? f.y + 0.15 * Math.sin(k * Math.PI) : f.y + (tg.y - f.y) * ((k - 0.8) / 0.2);
                    double lx = c.x - x, ly = c.y - 0.3 - (y + pl.getEyeHeight()), lz = c.z - z;
                    float yw = EvUtil.yawTo(x, z, c.x, c.z), pt = (float) (-Math.atan2(ly, Math.max(1e-3, Math.hypot(lx, lz))) * 180 / Math.PI);
                    pl.connection.teleport(x, y, z, yw, pt);
                }
                if (t == 10) snd(CRACK[0], 1f, 1f);
                if (t == 26) {
                    stopMusic(srv);
                    end(false);
                    JumpScare.kill(pl, "stalker_run");
                }
            }
            case "down" -> {
                if (t == 30) snd("stalker.js_golpe", 0.9f, 0.6f);
                if (t == 42) snd("stalker.js_golpe", 1f, 0.5f);
                if (t >= 52) {
                    if (near == null || nd > 40) {
                        end(true);
                        return;
                    }
                    phase = "out";
                    t = 0;
                    pid = near.getUUID();
                    e.setProp("fase", 4);
                    EvUtil.smoke(level, c.add(0, -0.5, 0), 5);
                    snd("stalker.js_golpe", 1f, 0.7f);
                    snd("stalker.run_grito", 1.6f, 1f);
                }
            }
            case "out" -> {
                ServerPlayer tg = srv.getPlayerList().getPlayer(pid);
                if (!EvUtil.ok(tg) || tg.level() != level) tg = near;
                if (tg != null && t % 2 == 0) {
                    yaw = EvUtil.yawTo(c.x, c.z, tg.getX(), tg.getZ());
                    EvUtil.move(e, c, yaw);
                }
                if (t == 9) {
                    snd("stalker.js_golpe", 1.2f, 0.6f);
                    Net.shakeNear(level, c, 24, 0.4f, 12);
                }
                if (t == 26 || t == 29 || t == 35) snd(CRACK[t == 26 ? 0 : t == 29 ? 1 : 2], 1f, 1f);
                if (t == 40 && tg != null) {                                      // Un(): grito del RUN y temblor
                    EvUtil.at(level, e.position().add(0, 2.5, 0), "stalker.run_grito", 6f, 1f);
                    Net.shake(tg, 0.35f, 16);
                }
                if (t >= 56) {
                    if (!EvUtil.ok(tg)) {
                        end(true);
                        return;
                    }
                    double dx = tg.getX() - c.x, dz = tg.getZ() - c.z, d = Math.max(1e-3, Math.hypot(dx, dz));
                    dir = new Vec3(dx / d, 0, dz / d);
                    yaw = EvUtil.yawTo(c.x, c.z, tg.getX(), tg.getZ());
                    double tr = Math.max(0, Math.min(8, d - (BODY - 1.2)));
                    double tx = c.x + dir.x * tr, tz = c.z + dir.z * tr, gy = c.y;
                    if (tr > 0.5) {
                        Integer y = EvUtil.ground(level, tx, tz, tg.getY());
                        if (y != null) gy = y;
                    }
                    from = c;
                    to = new Vec3(tx, gy, tz);
                    hit = false;
                    phase = "lunge";
                    t = 0;
                    e.setProp("fase", 5);
                    EvUtil.move(e, c, yaw);
                    snd("stalker.run_grito", 1.6f, 1.15f);
                }
            }
            case "lunge" -> {
                if (t >= 2 && t <= 12) EvUtil.move(e, EvUtil.lerp(from, to, (t - 2) / 10.0), yaw);
                if (t == 11 && !hit) {
                    hit = true;
                    Vec3 o = e.position();
                    EvUtil.at(level, o, "stalker.js_golpe", 1.5f, 0.6f);
                    for (ServerPlayer q : level.players()) {
                        if (!EvUtil.ok(q) || BedHide.isHidden(q.getUUID())) continue;
                        double rx = q.getX() - o.x, rz = q.getZ() - o.z, along = rx * dir.x + rz * dir.z, side = Math.abs(rx * dir.z - rz * dir.x);
                        if (along >= -1 && along <= BODY + 0.8 && side <= 1.8 && Math.abs(q.getY() - o.y) <= 3) {
                            q.hurt(level.damageSources().mobAttack(e), 3f);
                            q.knockback(0.8, -dir.x, -dir.z);
                            q.hurtMarked = true;
                            Net.shake(q, 0.7f, 10);
                        }
                    }
                }
                if (t >= 16) {
                    phase = "rise";
                    t = 0;
                    e.setProp("fase", 6);
                }
            }
            default -> {                                                          // rise
                if (t == 8 || t == 20) snd(CRACK[1], 1f, 1f);
                if (t == 26 || t == 30) snd(CRACK[t == 26 ? 0 : 2], 1f, 1f);
                if (t >= 37) handoff(srv);
            }
        }
    }

    // ------------------------------------------------------------------ la trampilla no se toca
    @SubscribeEvent
    public void onUse(PlayerInteractEvent.RightClickBlock ev) {
        if (e == null || ev.getLevel() != level || !ev.getPos().equals(T)) return;
        ev.setCanceled(true);
        ev.setCancellationResult(InteractionResult.SUCCESS);
    }

    @SubscribeEvent
    public void onBreak(BlockEvent.BreakEvent ev) {
        if (e != null && ev.getLevel() == level && ev.getPos().equals(T)) ev.setCanceled(true);
    }

    /** Huevo o /summon: la alcantarilla mas cercana al huevo (16 bl). */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        if (!se.getDefId().equals(ID) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = EvUtil.nearest(sl, se.position());
        if (p == null) return;
        Vec3 at = se.position();
        sl.getServer().execute(() -> {
            if (e != null) {
                EvUtil.bar(p, "\u00a74Ya hay uno en una alcantarilla", "\u00a74There is already one in a sewer");
                return;
            }
            Spot f = find(sl, at, 16, null);
            if (f == null) p.displayClientMessage(Component.literal(Lang.es() ? "\u00a74No hay ninguna alcantarilla cerca (trampilla en el piso con un hueco abajo)"
                    : "\u00a74No sewer nearby (a trapdoor in the floor with a hole below)"), true);
            else begin(p, f);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        e = null;
        level = null;
        phase = null;
        listeners.clear();
    }
}