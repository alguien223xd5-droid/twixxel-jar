package com.twixxel.stalker.event;

import com.twixxel.stalker.block.ArmarioBlock;
import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * LA CABRA DEL CLOSET (closet_puerta + closet_mano + cabra_closet_huevo, 7.6.6, main.js P61876-62350, twxCC_*).
 * Al meterte en un armario hay un 10 % (si no hay otro evento en marcha) de que no te deje: "Sientes que hay algo en tu closet,
 * no te puedes meter". Voz closet_voz a los 30 t. A los 122 t se abre (closet_puerta con la madera del armario) y a los 166 t sale
 * closet_mano (closet_grace, 352 t). Luego dos manos por los lados, la cabra sale del armario (grito a 44, puerta a 84) y a los
 * SALE+102 t te persigue la cabra normal. El armario queda cerrado y no se puede romper mientras tanto.
 * Huevo (cabra_closet_huevo): 100 % la proxima vez que te metas (necesita un armario a 12 bl).
 * /twixxel event cabra_closet_huevo: empieza ya con el armario mas cercano (12 bl).
 */
public final class ClosetGoatEvent {
    public static final String PUERTA = "closet_puerta", MANO = "closet_mano", EGG = "cabra_closet_huevo";
    private static final String[] W = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "bamboo", "crimson", "warped", "pale_oak"};
    private static final int VOZ = 30, ABRE = 122, MANO_T = 166, GRACE = 352, MANOFIN = MANO_T + GRACE, SALE = MANOFIN + 52;
    private static final Random RND = new Random();

    private record Mano(StalkerEntity e, double lx, double lz, int sd) {
    }

    private static final class St {
        UUID pid;
        ServerLevel level;
        BlockPos base;
        int dx, dz, madera, t;
        float yaw, gyaw;
        Vec3 c, face;
        StalkerEntity door, hand, goat;
        List<Mano> manos;
    }

    /** Armario que se cierra despues de que sale la cabra (puerta fase 2 a los 30 t, cerrado a los 72 t). */
    private static final class Cierre {
        ServerLevel level;
        BlockPos base;
        StalkerEntity door;
        Vec3 c;
        int t;
    }

    private static St st;
    private static boolean forzar;
    private static final List<Cierre> CERR = new ArrayList<>();

    public static boolean active() {
        return st != null;
    }

    private static String txt() {
        return Lang.es() ? "\u00a7cSientes que hay algo en tu closet, no te puedes meter" : "\u00a7cYou feel something is in your closet, you can't get in";
    }

    private static boolean armario(ServerLevel l, BlockPos b) {
        return l.getBlockState(b).getBlock() instanceof ArmarioBlock;
    }

    /** pg() del addon: abre o cierra las dos mitades del armario. */
    private static void abrir(ServerLevel l, BlockPos base, boolean open) {
        for (BlockPos q : new BlockPos[]{base, base.above()}) {
            BlockState s = l.getBlockState(q);
            if (s.getBlock() instanceof ArmarioBlock && s.getValue(ArmarioBlock.OPEN) != open) l.setBlock(q, s.setValue(ArmarioBlock.OPEN, open), 10);
        }
    }

    /** Llamado por BedHide.enterArmario (antes de meterte): true si la cabra no te deja entrar. */
    public static boolean intenta(ServerPlayer p, ServerLevel l, BlockPos base, Direction f) {
        try {
            if (st != null) {
                p.displayClientMessage(Component.literal(txt()), true);
                return true;
            }
            if (!forzar) {
                if (p.isCreative() || !com.twixxel.stalker.Config.NATURAL_SPAWNS.get() || RND.nextDouble() >= 0.1 || CommonEvents.anyBusy()) return false;
            }
            forzar = false;
            return inicia(p, l, base, f);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] cabra del closet: error", ex);
            return false;
        }
    }

    private static boolean inicia(ServerPlayer p, ServerLevel l, BlockPos base, Direction f) {
        String path = String.valueOf(BuiltInRegistries.BLOCK.getKey(l.getBlockState(base).getBlock()).getPath()).replace("armario_", "");
        int mi = 0;
        for (int i = 0; i < W.length; i++) if (W[i].equals(path)) mi = i;
        St s = new St();
        s.pid = p.getUUID();
        s.level = l;
        s.base = base;
        s.dx = f.getStepX();
        s.dz = f.getStepZ();
        s.yaw = (float) (Math.atan2(-s.dx, s.dz) * 180 / Math.PI);
        s.c = new Vec3(base.getX() + 0.5, base.getY(), base.getZ() + 0.5);
        s.face = new Vec3(s.c.x + s.dx * 0.5, base.getY(), s.c.z + s.dz * 0.5);
        s.madera = mi;
        st = s;
        p.displayClientMessage(Component.literal(txt()), true);
        p.playNotifySound(SoundEvents.WOODEN_DOOR_CLOSE, net.minecraft.sounds.SoundSource.BLOCKS, 0.4f, 0.6f);
        return true;
    }

    private static void limpia(boolean cerrar) {
        St s = st;
        st = null;
        if (s == null) return;
        List<StalkerEntity> all = new ArrayList<>(java.util.Arrays.asList(s.door, s.hand, s.goat));
        if (s.manos != null) for (Mano m : s.manos) all.add(m.e());
        for (StalkerEntity e : all) if (e != null && e.isAlive()) e.discard();
        if (cerrar) abrir(s.level, s.base, false);
        ServerPlayer p = s.level.getServer().getPlayerList().getPlayer(s.pid);
        if (p != null) for (String k : new String[]{"stalker.closet_grace", "stalker.closet_voz_es", "stalker.closet_voz_en", "stalker.closet_puerta"}) EvUtil.stop(p, k);
    }

    private static StalkerEntity sp(ServerLevel l, String id, Vec3 pos, float yaw) {
        StalkerEntity e = SpawnHelper.createScripted(l, id, pos, yaw);
        if (e != null) StalkerEntity.ACTIVE.add(e);
        return e;
    }

    private static void tick(St s) {
        ServerLevel d = s.level;
        ServerPlayer pl = d.getServer().getPlayerList().getPlayer(s.pid);
        if (!EvUtil.ok(pl) || pl.level() != d) {
            limpia(true);
            return;
        }
        s.t++;
        int T = s.t;
        if (T < MANOFIN && T % 20 == 0) pl.displayClientMessage(Component.literal(txt()), true);
        if (!armario(d, s.base) && T < SALE) {
            limpia(false);
            return;
        }
        if (T == VOZ) EvUtil.play(pl, Lang.es() ? "stalker.closet_voz_es" : "stalker.closet_voz_en", 1f, 1f);
        if (T == ABRE) {
            s.door = sp(d, PUERTA, s.face, s.yaw);
            if (s.door != null) {
                s.door.setProp("madera", s.madera);
                s.door.setProp("fase", 1);
            }
            abrir(d, s.base, true);
            EvUtil.at(d, s.c.add(0, 1, 0), "stalker.closet_puerta", 1.6f, 1f);
            EvUtil.play(pl, "stalker.closet_puerta", 0.6f, 1f);
        }
        if (T > ABRE && T % 40 == 0 && s.door != null && s.door.isAlive()) EvUtil.move(s.door, s.face, s.yaw);
        if (T == MANO_T) {
            s.hand = sp(d, MANO, new Vec3(s.c.x, s.base.getY() + 0.75, s.c.z), s.yaw);
            EvUtil.play(pl, "stalker.closet_grace", 1f, 1f);
        }
        if (s.hand != null && T > MANO_T && T <= MANOFIN + 40) {
            double k;
            if (T <= MANO_T + 160) {
                double u = (T - MANO_T) / 160.0;
                k = u * u * (3 - 2 * u) * 1.6;
            } else if (T <= MANOFIN) k = 1.6 + Math.sin(T * 0.15) * 0.05;
            else {
                double u = (T - MANOFIN) / 40.0;
                k = 1.6 * (1 - u * u * (3 - 2 * u));
            }
            if (s.hand.isAlive()) EvUtil.move(s.hand, new Vec3(s.c.x + s.dx * (k - 0.05), s.base.getY() + 0.75, s.c.z + s.dz * (k - 0.05)), s.yaw);
            if (T == MANOFIN + 40) {
                s.hand.discard();
                s.hand = null;
            }
        }
        if (T == SALE) {
            s.manos = new ArrayList<>();
            for (int sd : new int[]{1, -1}) {
                double lx = -s.dz * sd, lz = s.dx * sd;
                StalkerEntity m = sp(d, MANO, new Vec3(s.c.x + lx * 0.4, s.base.getY() + 1.25, s.c.z + lz * 0.4), s.yaw + sd * 28);
                if (m != null) s.manos.add(new Mano(m, lx, lz, sd));
            }
            EvUtil.at(d, s.face, "stalker.goat_crawl_scream", 0.7f, 0.55f);
        }
        if (s.manos != null && T > SALE && T <= SALE + 90) {
            double u = Math.min(1, (T - SALE) / 30.0), k = u * u * (3 - 2 * u) * 0.85;
            for (Mano m : s.manos)
                if (m.e().isAlive()) EvUtil.move(m.e(), new Vec3(s.c.x + m.lx() * 0.42 + s.dx * k, s.base.getY() + 1.25, s.c.z + m.lz() * 0.42 + s.dz * k), s.yaw + m.sd() * 28);
        }
        if (T == SALE + 20) {
            Vec3 hid = new Vec3(s.c.x - s.dx * 2.2, s.base.getY(), s.c.z - s.dz * 2.2);
            s.gyaw = (float) (Math.atan2(-s.dx, s.dz) * 180 / Math.PI);
            s.goat = sp(d, "stalker_goat", hid, s.gyaw);
            if (s.goat != null) {
                s.goat.setProp("fase", 5);                         // sale agachada (gateando) del armario
            }
        }
        if (s.goat != null && T > SALE + 20 && T < SALE + 102) {
            int r = T - SALE;
            double k = -2.2;
            if (r >= 44) k = 0.3;
            if (r >= 82) {
                double u = Math.min(1, (r - 82) / 18.0);
                k = 0.3 + u * u * (3 - 2 * u) * 1.6;
            }
            if (s.goat.isAlive()) EvUtil.move(s.goat, new Vec3(s.face.x + s.dx * k, s.base.getY(), s.face.z + s.dz * k), s.gyaw);
            if (r == 44) {
                if (s.goat.isAlive()) GoatBedEvent.alto(s.goat);
                EvUtil.at(d, s.face, "stalker.goat_crawl_scream", 1.4f, 0.5f);
                EvUtil.play(pl, "stalker.goat_crawl_scream", 0.8f, 0.5f);
                EvUtil.at(d, s.face, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 0.8f, 0.5f);
            }
            if (r == 84) {
                if (s.manos != null) for (Mano m : s.manos) if (m.e().isAlive()) m.e().discard();
                s.manos = null;
                EvUtil.at(d, s.face, SoundEvents.WOODEN_DOOR_OPEN, 1f, 0.5f);
            }
        }
        if (T == SALE + 102) {
            StalkerEntity g = s.goat;
            s.goat = null;
            Vec3 pos = g != null ? g.position() : s.face.add(s.dx * 1.9, 0, s.dz * 1.9);
            if (g != null && g.isAlive()) g.discard();
            GoatManoEvent.eo(d, pos);
            EvUtil.play(pl, "stalker.goat_crawl_scream", 1f, 0.45f);
            Cierre c = new Cierre();
            c.level = d;
            c.base = s.base;
            c.door = s.door;
            c.c = s.c;
            CERR.add(c);
            if (c.door != null) StalkerEntity.ACTIVE.remove(c.door);
            s.door = null;
            st = null;
            SpawnHelper.spawnChaseAtE(pl, "stalker_goat", pos, false);
        }
    }

    private static void cierres() {
        for (var it = CERR.iterator(); it.hasNext(); ) {
            Cierre c = it.next();
            c.t++;
            if (c.t == 30) {
                if (c.door != null && c.door.isAlive()) c.door.setProp("fase", 2);
                EvUtil.at(c.level, c.c.add(0, 1, 0), "stalker.closet_puerta", 1.6f, 1f);
                for (ServerPlayer q : c.level.players())
                    if (EvUtil.ok(q) && Math.hypot(q.getX() - c.c.x, q.getZ() - c.c.z) < 24) EvUtil.play(q, "stalker.closet_puerta", 0.5f, 1f);
            }
            if (c.t >= 72) {
                abrir(c.level, c.base, false);
                if (c.door != null && c.door.isAlive()) c.door.discard();
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || (st == null && CERR.isEmpty())) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        try {
            if (!CERR.isEmpty()) cierres();
        } catch (Exception ex) {
            CERR.clear();
        }
        St s = st;
        if (s == null) return;
        try {
            tick(s);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] cabra del closet: error", ex);
            limpia(true);
        }
    }

    /** No se puede romper el armario mientras la cabra esta dentro (ni mientras se cierra). */
    @SubscribeEvent
    public void onBreak(BlockEvent.BreakEvent ev) {
        if (!(ev.getLevel() instanceof ServerLevel l) || !(ev.getState().getBlock() instanceof ArmarioBlock)) return;
        BlockPos L = ev.getPos();
        boolean hit = false;
        St s = st;
        if (s != null && s.level == l && L.getX() == s.base.getX() && L.getZ() == s.base.getZ() && (L.getY() == s.base.getY() || L.getY() == s.base.getY() + 1)) hit = true;
        for (Cierre c : CERR)
            if (c.level == l && L.getX() == c.base.getX() && L.getZ() == c.base.getZ() && (L.getY() == c.base.getY() || L.getY() == c.base.getY() + 1)) hit = true;
        if (!hit) return;
        ev.setCanceled(true);
        if (ev.getPlayer() instanceof ServerPlayer p)
            p.displayClientMessage(Component.literal(Lang.es() ? "\u00a7cNo puedes romper el closet, hay algo dentro" : "\u00a7cYou can't break the closet, something is inside"), true);
    }

    private static BlockPos armarioCerca(ServerLevel l, BlockPos c, int r) {
        BlockPos best = null;
        double bd = 1e9;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = -4; y <= 4; y++) {
            BlockPos q = c.offset(x, y, z);
            BlockState s = l.getBlockState(q);
            if (!(s.getBlock() instanceof ArmarioBlock) || s.getValue(ArmarioBlock.HALF) != net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) continue;
            double d = x * x + z * z + y * y * 2;
            if (d < bd) {
                bd = d;
                best = q;
            }
        }
        return best;
    }

    /** /twixxel event cabra_closet_huevo: empieza ya con el armario mas cercano. */
    public static boolean command(ServerPlayer p) {
        if (st != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay uno" : "there is already one";
            return false;
        }
        ServerLevel l = p.serverLevel();
        BlockPos b = armarioCerca(l, p.blockPosition(), 12);
        if (b == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay un armario cerca" : "no wardrobe nearby";
            return false;
        }
        return inicia(p, l, b, l.getBlockState(b).getValue(ArmarioBlock.FACING));
    }

    /** Huevo: 100 % la proxima vez. closet_puerta/closet_mano sueltas se quitan. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        String id = se.getDefId();
        if (!(id.equals(PUERTA) || id.equals(MANO) || id.equals(EGG)) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !id.equals(EGG) || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = EvUtil.nearest(sl, se.position());
        if (p == null) return;
        BlockPos at = se.blockPosition();
        sl.getServer().execute(() -> {
            if (armarioCerca(sl, at, 12) == null) {
                p.displayClientMessage(Component.literal(Lang.es() ? "\u00a7cTiene que haber un closet cerca" : "\u00a7cThere has to be a closet nearby"), true);
                return;
            }
            forzar = true;
            p.displayClientMessage(Component.literal(Lang.es() ? "\u00a74La cabra del closet: 100% la pr\u00f3xima vez que te metas al closet"
                    : "\u00a74The closet goat: 100% the next time you get in the closet"), true);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        st = null;
        forzar = false;
        CERR.clear();
    }
}
