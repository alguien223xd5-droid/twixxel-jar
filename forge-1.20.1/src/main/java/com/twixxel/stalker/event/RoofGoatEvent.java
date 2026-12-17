package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * LA CABRA DEL TEJADO (tejado_grieta + cabra_tejado_huevo, 7.6.6, main.js P64052-64487, twxRT_*).
 * Se acumula el tiempo que pasas bajo un techo de madera (overworld). A los 40 min (configurable, clave "cabra_tejado") la
 * cabra camina sobre el techo 200 t (pasos de madera cada 9 t), luego pisa fuerte y lo agrieta 0-9 cada 14 t (las grietas de
 * vanilla con destroyBlockProgress, astillas y temblor creciente). A los 340 t rompe 2x2 bloques de madera y cae dentro (golpe
 * de caida). Voz tejado_voz a los 372 t + "Estar adentro no te salvara". A los 445 t te persigue la cabra normal.
 * Huevo (cabra_tejado_huevo) y /twixxel event cabra_tejado_huevo: empieza ya si hay techo de madera encima.
 */
public final class RoofGoatEvent {
    public static final String GRIETA = "tejado_grieta", EGG = "cabra_tejado_huevo";
    private static final String KEY = "twx_tejado_t";
    private static final int CAMINA = 200, ROMPE = 340, VOZ = 372, FIN = 445;
    private static final int[][] Q4 = {{0, 0}, {1, 0}, {0, 1}, {1, 1}};
    private static final Pattern M1 = Pattern.compile("(oak|spruce|birch|jungle|acacia|mangrove|cherry|bamboo|crimson|warped|wooden)");
    private static final Pattern M2 = Pattern.compile("(planks|_log|_wood|slab|stairs|hyphae|_stem|mosaic)");
    private static final Pattern M3 = Pattern.compile("(door|fence|sign|button|pressure|sapling|leaves)");
    private static final Random RND = new Random();

    private record Techo(int x0, int z0, int y, int floor) {
    }

    private static final class St {
        UUID pid;
        ServerLevel level;
        Techo r;
        Vec3 c;
        int t;
        double ang;
        StalkerEntity goat;
        boolean crack;
    }

    private static St st;

    public static boolean active() {
        return st != null;
    }

    private static String txt() {
        return Lang.es() ? "\u00a7cEstar adentro no te salvar\u00e1" : "\u00a7cBeing inside won't save you";
    }

    static boolean madera(BlockState b) {
        if (b == null || b.isAir()) return false;
        String id = BuiltInRegistries.BLOCK.getKey(b.getBlock()).getPath();
        return M1.matcher(id).find() && M2.matcher(id).find() && !M3.matcher(id).find();
    }

    private static boolean libre(ServerLevel l, BlockPos q) {
        BlockState s = l.getBlockState(q);
        return s.isAir() || s.getCollisionShape(l, q).isEmpty();
    }

    /** twxRT_Techo: la capa de madera mas ancha (y mas alta) con aire encima, y un 2x2 de esa capa a unos 2.5 bl de ti. */
    private static Techo techo(ServerPlayer pl) {
        ServerLevel d = pl.serverLevel();
        Vec3 L = pl.position();
        int px = (int) Math.floor(L.x), pz = (int) Math.floor(L.z), hy = (int) Math.floor(L.y) + 2;
        List<int[]> lv = new ArrayList<>();
        for (int y = hy; y <= hy + 14; y++) {
            int n = 0;
            for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
                BlockPos q = new BlockPos(px + dx, y, pz + dz);
                if (madera(d.getBlockState(q)) && libre(d, q.above())) n++;
            }
            if (n >= 6) lv.add(new int[]{y, n});
        }
        lv.sort((a, b) -> b[1] != a[1] ? b[1] - a[1] : b[0] - a[0]);
        for (int[] e : lv) {
            int y = e[0];
            int[] best = null;
            double bd = 1e9;
            for (int dx = -4; dx <= 3; dx++) for (int dz = -4; dz <= 3; dz++) {
                int x0 = px + dx, z0 = pz + dz;
                boolean ok = true;
                for (int[] a : Q4) {
                    BlockPos q = new BlockPos(x0 + a[0], y, z0 + a[1]);
                    if (!madera(d.getBlockState(q)) || !libre(d, q.above()) || !libre(d, q.below())) {
                        ok = false;
                        break;
                    }
                }
                if (!ok) continue;
                double dd = Math.abs(Math.hypot(x0 + 1 - L.x, z0 + 1 - L.z) - 2.5);
                if (dd < bd) {
                    bd = dd;
                    best = new int[]{x0, z0};
                }
            }
            if (best != null) {
                int fy = y - 1;
                for (int k = 0; k < 20; k++) {
                    if (!libre(d, new BlockPos(best[0], fy - 1, best[1]))) break;
                    fy--;
                }
                return new Techo(best[0], best[1], y, fy);
            }
        }
        return null;
    }

    private static boolean inicia(ServerPlayer pl, Techo r) {
        ServerLevel d = pl.serverLevel();
        Vec3 c = new Vec3(r.x0() + 1, r.y(), r.z0() + 1), top = new Vec3(c.x + 1.8, r.y() + 1, c.z);
        StalkerEntity g = SpawnHelper.createScripted(d, "stalker_goat", top, 0);
        if (g == null) return false;
        g.setProp("fase", 0);
        StalkerEntity.ACTIVE.add(g);
        St s = new St();
        s.pid = pl.getUUID();
        s.level = d;
        s.r = r;
        s.c = c;
        s.goat = g;
        st = s;
        pl.getPersistentData().putInt(KEY, 0);
        return true;
    }

    /** Grieta 0-9 sobre los 4 bloques del techo (las de vanilla); -1 la quita. */
    private static void grieta(St s, int stage) {
        for (int i = 0; i < 4; i++)
            s.level.destroyBlockProgress(-7510 - i, new BlockPos(s.r.x0() + Q4[i][0], s.r.y(), s.r.z0() + Q4[i][1]), stage);
    }

    private static void astillas(ServerLevel d, Vec3 pos, int n, BlockState bs) {
        BlockState b = bs == null || bs.isAir() ? Blocks.OAK_PLANKS.defaultBlockState() : bs;
        d.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, b), pos.x, pos.y, pos.z, n * 2, 0.4, 0.1, 0.4, 0.15);
    }

    private static void fin() {
        St s = st;
        st = null;
        if (s == null) return;
        if (s.goat != null && s.goat.isAlive()) s.goat.discard();
        if (s.crack) grieta(s, -1);
        ServerPlayer p = s.level.getServer().getPlayerList().getPlayer(s.pid);
        if (p != null) {
            EvUtil.stop(p, "stalker.tejado_voz_es");
            EvUtil.stop(p, "stalker.tejado_voz_en");
        }
    }

    private static float yawTo(Vec3 from, ServerPlayer p) {
        return EvUtil.yawTo(from.x, from.z, p.getX(), p.getZ());
    }

    private static void tick(St s) {
        ServerLevel d = s.level;
        ServerPlayer pl = d.getServer().getPlayerList().getPlayer(s.pid);
        if (!EvUtil.ok(pl) || pl.level() != d || s.goat == null || !s.goat.isAlive()) {
            fin();
            return;
        }
        StalkerEntity g = s.goat;
        Vec3 c = s.c;
        Techo r = s.r;
        s.t++;
        int T = s.t;
        if (T < CAMINA) {                                          // camina por el techo: se oyen sus pasos arriba
            s.ang += 0.035;
            double rad = 1.8 + Math.sin(T * 0.05) * 0.6;
            Vec3 pos = new Vec3(c.x + Math.cos(s.ang) * rad, r.y() + 1, c.z + Math.sin(s.ang) * rad);
            EvUtil.move(g, pos, (float) Math.toDegrees(Math.atan2(Math.sin(s.ang), Math.cos(s.ang))));
            if (T % 9 == 0) EvUtil.at(d, pos, SoundEvents.WOOD_STEP, 2.5f, 0.5f + RND.nextFloat() * 0.15f);
            if (T % 45 == 0) EvUtil.at(d, pos, SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.5f, 0.4f);
        } else if (T < ROMPE) {                                    // pisa fuerte y agrieta el techo poco a poco
            int k = T - CAMINA;
            Vec3 pos = new Vec3(c.x, r.y() + 1, c.z);
            double salto = k % 14 < 3 ? 0.18 : 0;
            EvUtil.move(g, pos.add(0, salto, 0), yawTo(pos, pl));
            if (k % 14 == 0) {
                int st9 = Math.min(9, k / 14);
                s.crack = true;
                grieta(s, st9);
                Vec3 cc = new Vec3(c.x, r.y(), c.z);
                EvUtil.at(d, cc, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 2f, 0.45f + st9 * 0.02f);
                EvUtil.at(d, cc, SoundEvents.WOOD_BREAK, 1.5f, 0.6f);
                astillas(d, new Vec3(c.x + (RND.nextDouble() - 0.5), r.y() - 0.15, c.z + (RND.nextDouble() - 0.5)), 6 + st9,
                        d.getBlockState(new BlockPos(r.x0(), r.y(), r.z0())));
                Net.shake(pl, 0.08f + st9 * 0.015f, 5);
            }
        } else if (T == ROMPE) {                                   // se rompe el techo
            grieta(s, -1);
            s.crack = false;
            for (int[] a : Q4) {
                BlockPos bp = new BlockPos(r.x0() + a[0], r.y(), r.z0() + a[1]);
                BlockState b = d.getBlockState(bp);
                if (madera(b)) d.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
                astillas(d, new Vec3(bp.getX() + 0.5, r.y() + 0.3, bp.getZ() + 0.5), 14, b);
            }
            Vec3 cc = new Vec3(c.x, r.y(), c.z);
            EvUtil.at(d, cc, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 3f, 0.6f);
            EvUtil.at(d, cc, SoundEvents.ITEM_BREAK, 3f, 0.6f);
            Net.shake(pl, 0.5f, 12);
        } else if (T < FIN) {                                      // cae dentro de la casa, habla y se queda mirandote
            int k = T - ROMPE;
            double u = Math.min(1, k / 14.0), y = r.y() + 1 - (r.y() + 1 - r.floor()) * u * u;
            Vec3 pos = new Vec3(c.x, y, c.z);
            EvUtil.move(g, pos, yawTo(pos, pl));
            if (k == 14) {
                GoatBedEvent.alto(g);
                EvUtil.at(d, pos, SoundEvents.GENERIC_BIG_FALL, 2f, 0.6f);
                EvUtil.at(d, pos, "stalker.goat_crawl_scream", 1.2f, 0.5f);
                Net.shake(pl, 0.3f, 6);
            }
            if (T == VOZ) EvUtil.play(pl, Lang.es() ? "stalker.tejado_voz_es" : "stalker.tejado_voz_en", 1f, 1f);
            if (T >= VOZ && (T - VOZ) % 10 == 0) pl.displayClientMessage(Component.literal(txt()), true);
        } else {                                                   // se convierte en la cabra normal y te persigue
            Vec3 pos = g.position();
            st = null;
            g.discard();
            GoatManoEvent.eo(d, pos);
            EvUtil.play(pl, "stalker.goat_crawl_scream", 1f, 0.45f);
            SpawnHelper.spawnChaseAtE(pl, "stalker_goat", pos, false);
        }
    }

    /** Cada segundo: suma el tiempo bajo techo de madera; al llegar a 40 min (o lo configurado) sale la cabra. */
    private static void cuenta(MinecraftServer server) {
        int need = (int) SpawnConfig.ticks("cabra_tejado", 48000, 48001, RND);
        for (ServerPlayer pl : server.getPlayerList().getPlayers()) {
            if (!EvUtil.ok(pl) || pl.isCreative() || pl.level().dimension() != Level.OVERWORLD || SuenoEvent.isDreaming(pl)) continue;
            ServerLevel d = pl.serverLevel();
            BlockPos b = pl.blockPosition();
            boolean dentro = false;
            for (int y = 2; y <= 15 && !dentro; y++) if (madera(d.getBlockState(b.above(y)))) dentro = true;
            if (!dentro) continue;
            int t = pl.getPersistentData().getInt(KEY) + 20;
            pl.getPersistentData().putInt(KEY, t);
            if (t < need || CommonEvents.anyBusy()) continue;
            Techo r = techo(pl);
            if (r != null && inicia(pl, r)) return;
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        St s = st;
        if (s != null) {
            try {
                tick(s);
            } catch (Exception ex) {
                com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] cabra del tejado: error", ex);
                fin();
            }
            return;
        }
        if (server.getTickCount() % 20 != 0 || !com.twixxel.stalker.Config.NATURAL_SPAWNS.get()) return;
        try {
            cuenta(server);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] cabra del tejado (cuenta): error", ex);
        }
    }

    /** /twixxel event cabra_tejado_huevo (y el huevo): empieza ya si hay techo de madera arriba. */
    public static boolean start(ServerPlayer p) {
        if (st != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay uno" : "there is already one";
            return false;
        }
        Techo t = techo(p);
        if (t == null) {
            p.displayClientMessage(Component.literal(Lang.es() ? "\u00a7cTiene que haber un techo de madera arriba tuyo" : "\u00a7cThere has to be a wooden roof above you"), true);
            SpawnHelper.lastFail = Lang.es() ? "sin techo de madera" : "no wooden roof";
            return false;
        }
        return inicia(p, t);
    }

    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        String id = se.getDefId();
        if (!(id.equals(GRIETA) || id.equals(EGG)) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !id.equals(EGG) || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = EvUtil.nearest(sl, se.position());
        if (p == null) return;
        sl.getServer().execute(() -> start(p));
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        st = null;
    }
}
