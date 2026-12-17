package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * LA CABRA DE LA CAMA (goat_bed + goat_cama_huevo, 7.6.6, main.js P66795-67282, twxGC_*).
 * 25 % cada noche al tocar la cama para dormir (una tirada por noche): no te deja dormir.
 * 1.er toque "Sientes que hay algo bajo tu cama", 2.o "Deberia salir de aqui", 3.o "Mira tu cama" + voz goatcama_voz.
 * A los 34 t goat_bed se asoma bajo la cama (fase 0, 30 t), sale gateando (fase 1, 70 t) y se para (fase 2, 24 t). Entonces se
 * cambia por la cabra normal (fase 15): dobla los huesos 82 t con aura negra, tsin_run_sfx, temblor, lentitud y nausea, y el
 * texto RUN/CORRE que crece; despues te persigue con su musica. Esa noche ya no se puede dormir.
 * Huevo (goat_cama_huevo): la proxima vez que te acuestes de noche sale al 100 % (necesita una cama a 12 bl).
 * /twixxel event goat_bed: empieza ya en el 3.er toque con la cama mas cercana (o frente a ti).
 */
public final class GoatBedEvent {
    public static final String ENT = "goat_bed", EGG = "goat_cama_huevo";
    private static final double PROB = 0.25, ATRAS = 5.2, AFUERA = 0.5;
    private static final int VOZ_T = 34, PEEK = 30, CRAWL = 70, PARA = 24, HUESOS = 82;
    private static final Random RND = new Random();
    private static final Map<Integer, String> RUN = Map.of(0, "RUN", 9, "RUNN", 18, "RUNNN", 27, "RUNNNN", 36, "RUNNNNN", 45, "RUNNNNNN", 54, "RUNNNNNNN");
    private static final Map<Integer, String> CORRE = Map.of(0, "CORRE", 9, "CORREE", 18, "CORREEE", 27, "CORREEEE", 36, "CORREEEEE", 45, "CORREEEEEE", 54, "CORREEEEEEE");

    private static final class St {
        UUID pid;
        ServerLevel level;
        BlockPos bed;
        int stage = 1, t, txt = 1, txtT, ct;
        long lastClick;
        StalkerEntity ent, goat;
        String phase;          // null = aun en los textos; peek / crawl / para / huesos
        Vec3 from, to;
        float yaw;
    }

    private static St st;
    private static boolean forzar;
    private static long rolledNight = Long.MIN_VALUE, blockNight = Long.MIN_VALUE;

    public static boolean active() {
        return st != null;
    }

    private static String txt(int n) {
        boolean es = Lang.es();
        if (n == 1) return "\u00a7f" + (es ? "Sientes que hay algo bajo tu cama" : "You feel something under your bed");
        if (n == 2) return "\u00a7c" + (es ? "Deber\u00eda salir de aqu\u00ed" : "I should get out of here");
        if (n == 3) return "\u00a7c" + (es ? "Mira tu cama" : "Look at your bed");
        return "\u00a7c" + (es ? "No puedes dormir esta noche" : "You can't sleep tonight");
    }

    private static void bar(ServerPlayer p, String s) {
        if (p != null) p.displayClientMessage(Component.literal(s), true);
    }

    static boolean night(ServerLevel l) {
        long dt = l.getDayTime() % 24000L;
        return dt >= 12542 && dt <= 23459;
    }

    private static long nightIdx(ServerLevel l) {
        return l.getDayTime() / 24000L;
    }

    private static boolean blocked(ServerLevel l) {
        return blockNight == nightIdx(l);
    }

    private static long now(ServerLevel l) {
        return l.getServer().getTickCount();
    }

    private static void inicia(ServerPlayer p, BlockPos bed, boolean bloquea) {
        if (st != null) return;
        St s = new St();
        s.pid = p.getUUID();
        s.level = p.serverLevel();
        s.bed = bed;
        s.lastClick = now(s.level);
        st = s;
        if (bloquea) blockNight = nightIdx(s.level);
        bar(p, txt(1));
    }

    private static void voz(ServerPlayer p) {
        EvUtil.play(p, Lang.es() ? "stalker.goatcama_voz_es" : "stalker.goatcama_voz_en", 1f, 1f);
    }

    private static void click(ServerPlayer p) {
        St s = st;
        if (s == null || !s.pid.equals(p.getUUID())) return;
        if (s.stage >= 3) {
            bar(p, txt(3));
            return;
        }
        if (now(s.level) - s.lastClick < 10) {
            bar(p, txt(s.stage));
            return;
        }
        s.lastClick = now(s.level);
        s.stage++;
        s.txt = s.stage;
        s.txtT = 0;
        bar(p, txt(s.stage));
        if (s.stage == 3) {
            s.t = 0;
            voz(p);
        }
    }

    private static void limpia() {
        St s = st;
        st = null;
        if (s == null) return;
        for (StalkerEntity e : new StalkerEntity[]{s.ent, s.goat}) if (e != null && e.isAlive()) e.discard();
        ServerPlayer p = s.level.getServer().getPlayerList().getPlayer(s.pid);
        if (p != null) {
            EvUtil.stop(p, "stalker.goatcama_voz_es");
            EvUtil.stop(p, "stalker.goatcama_voz_en");
        }
    }

    /** Altura libre (alto 0-9) como StalkerEntity.updateAlto, para que la cabra quieta se agache bajo techos bajos. */
    static void alto(StalkerEntity g) {
        BlockPos b = BlockPos.containing(g.getX(), g.getY() + 0.5, g.getZ());
        int c = 0;
        for (int i = 0; i < 8; i++) {
            BlockPos q = b.above(i);
            if (!g.level().getBlockState(q).getCollisionShape(g.level(), q).isEmpty()) {
                if (i == 0) c = 8;
                break;
            }
            c++;
        }
        g.setProp("alto", c >= 8 ? 9 : c);
    }

    /** twxGS_Aura: aura negra alrededor de la cabra (humo y tinta de vanilla). */
    static void aura(ServerLevel l, StalkerEntity g) {
        double y = g.getY() + 2.0;
        l.sendParticles(ParticleTypes.LARGE_SMOKE, g.getX(), y, g.getZ(), 6, 0.5, 1.2, 0.5, 0.01);
        l.sendParticles(ParticleTypes.SQUID_INK, g.getX(), y, g.getZ(), 4, 0.4, 1.0, 0.4, 0.02);
    }

    private static boolean libre(ServerLevel l, BlockPos q) {
        return l.getBlockState(q).getCollisionShape(l, q).isEmpty() && l.getBlockState(q.above()).getCollisionShape(l, q.above()).isEmpty();
    }

    /** twxGC_Escena: sale de debajo de la cama (por el lado libre mas cercano a ti) o, sin cama, frente a ti. */
    private static boolean escena(St s, ServerPlayer p) {
        ServerLevel l = s.level;
        double dx = 0, dz = 0, y = 0;
        BlockPos hc = null;
        if (s.bed != null && l.getBlockState(s.bed).getBlock() instanceof BedBlock) {
            List<BlockPos> cells = new ArrayList<>();
            cells.add(s.bed);
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                BlockPos q = s.bed.offset(d[0], 0, d[1]);
                if (l.getBlockState(q).getBlock() instanceof BedBlock) {
                    cells.add(q);
                    break;
                }
            }
            double bd = 1e9;
            for (BlockPos c : cells) for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                BlockPos q = c.offset(d[0], 0, d[1]);
                if (cells.contains(q) || !libre(l, q)) continue;
                double dist = Math.hypot(q.getX() + .5 - p.getX(), q.getZ() + .5 - p.getZ());
                if (dist < bd) {
                    bd = dist;
                    hc = c;
                    dx = d[0];
                    dz = d[1];
                }
            }
        }
        if (hc != null) {
            double ax = hc.getX() + .5, az = hc.getZ() + .5, lx = ax + dx * 0.5, lz = az + dz * 0.5;
            y = hc.getY();
            s.from = new Vec3(lx - dx * ATRAS, y, lz - dz * ATRAS);
            s.to = new Vec3(lx + dx * AFUERA, y, lz + dz * AFUERA);
        } else {
            Vec3 v = p.getLookAngle();
            double n = Math.hypot(v.x, v.z);
            if (n < 1e-4) n = 1;
            double vx = v.x / n, vz = v.z / n;
            y = Math.floor(p.getY());
            s.from = new Vec3(p.getX() + vx * 9, y, p.getZ() + vz * 9);
            s.to = new Vec3(p.getX() + vx * 4, y, p.getZ() + vz * 4);
            dx = -vx;
            dz = -vz;
        }
        s.yaw = (float) (Math.atan2(-dx, dz) * 180 / Math.PI);
        s.ent = SpawnHelper.createScripted(l, ENT, s.from, s.yaw);
        if (s.ent == null) return false;
        s.ent.setProp("fase", 0);
        StalkerEntity.ACTIVE.add(s.ent);
        s.phase = "peek";
        s.ct = 0;
        return true;
    }

    private static float yawTo(Vec3 from, ServerPlayer p) {
        return EvUtil.yawTo(from.x, from.z, p.getX(), p.getZ());
    }

    private static void tick(St s) {
        ServerLevel l = s.level;
        ServerPlayer p = l.getServer().getPlayerList().getPlayer(s.pid);
        if (!EvUtil.ok(p) || p.level() != l) {
            limpia();
            return;
        }
        s.t++;
        s.txtT++;
        if (s.phase == null && s.txtT % 30 == 0 && s.txtT <= 90) bar(p, txt(s.txt));
        if (s.stage < 3) {
            if (!night(l)) limpia();
            return;
        }
        if (s.phase == null) {
            if (s.t < VOZ_T) return;
            if (!escena(s, p)) st = null;
            return;
        }
        s.ct++;
        int T = s.ct;
        if (!s.phase.equals("huesos")) {
            StalkerEntity e = s.ent;
            if (e == null || !e.isAlive()) {
                limpia();
                return;
            }
            if (s.phase.equals("peek")) {                          // se asoma bajo la cama
                if (T >= PEEK) {
                    s.phase = "crawl";
                    s.ct = 0;
                    e.setProp("fase", 1);
                }
                return;
            }
            if (s.phase.equals("crawl")) {                         // sale gateando (ritmo del RUN de la cama)
                double u = Math.min(1, T / (double) CRAWL), r = (T % 20) / 20.0;
                double a = (Math.floor(T / 20.0) + (r < 0.5 ? r * 2 : 1)) / (CRAWL / 20.0);
                double k = Math.min(1, Math.max(u * 0.35, a));
                EvUtil.move(e, EvUtil.lerp(s.from, s.to, k), s.yaw);
                if (T % 10 == 5) EvUtil.at(l, e.position(), net.minecraft.sounds.SoundEvents.WOOL_STEP, 1.2f, 0.5f);
                if (T >= CRAWL) {
                    s.phase = "para";
                    s.ct = 0;
                    EvUtil.move(e, s.to, s.yaw);
                    e.setProp("fase", 2);
                }
                return;
            }
            if (T < PARA) return;                                  // se para; luego se cambia por la cabra normal
            StalkerEntity g = SpawnHelper.createScripted(l, "stalker_goat", s.to, yawTo(s.to, p));
            e.discard();
            s.ent = null;
            if (g == null) {
                st = null;
                return;
            }
            g.setProp("fase", 15);
            alto(g);
            StalkerEntity.ACTIVE.add(g);
            s.goat = g;
            s.phase = "huesos";
            s.ct = 0;
            EvUtil.play(p, "twixxel.tsin_run_sfx", 1.2f, 1f);
            Net.shake(p, 0.3f, 68);
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 1, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100, 0, false, false));
            return;
        }
        StalkerEntity g = s.goat;                                  // dobla los huesos con el aura negra
        if (g == null || !g.isAlive()) {
            limpia();
            return;
        }
        EvUtil.move(g, s.to, yawTo(s.to, p));
        if (T % 2 == 0) aura(l, g);
        String w = (Lang.es() ? CORRE : RUN).get(T - 1);
        if (w != null) bar(p, ((T - 1) % 18 != 0 ? "\u00a7l\u00a74" : "\u00a7l\u00a7c") + w);
        if (T >= HUESOS) {
            Vec3 pos = g.position();
            st = null;
            g.discard();
            GoatManoEvent.eo(l, pos);
            StalkerEntity gc = SpawnHelper.spawnChaseAtE(p, "stalker_goat", pos, false);
            if (gc != null) gc.setGoatTsin(p);                     // Tanda 80: persecucion "tsin" (wc(g, pl, {tsin}))
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || st == null) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        try {
            tick(st);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] cabra de la cama: error", ex);
            limpia();
        }
    }

    /** Tocar la cama (antes que BedStalker: si sale la cabra, no llegas a acostarte). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent.RightClickBlock ev) {
        if (ev.getLevel().isClientSide || ev.getHand() != InteractionHand.MAIN_HAND || !(ev.getEntity() instanceof ServerPlayer p)) return;
        if (!(ev.getLevel() instanceof ServerLevel l) || !(l.getBlockState(ev.getPos()).getBlock() instanceof BedBlock) || p.isShiftKeyDown()) return;
        BlockPos pos = ev.getPos();
        St s = st;
        if (s != null) {
            if (s.pid.equals(p.getUUID())) {
                cancel(ev);
                click(p);
            } else if (blocked(l)) {
                cancel(ev);
                bar(p, txt(4));
            }
            return;
        }
        if (!night(l) || l.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        if (BedHide.isHidden(p.getUUID()) || BedStalker.active() || "cama".equals(p.getPersistentData().getString(HelloVisit.K_PHASE))) return;
        long night = nightIdx(l);
        if (forzar) {
            forzar = false;
            rolledNight = night;
            cancel(ev);
            inicia(p, pos, true);
            return;
        }
        if (blocked(l)) {
            cancel(ev);
            bar(p, txt(4));
            return;
        }
        if (rolledNight == night || p.isCreative() || !com.twixxel.stalker.Config.NATURAL_SPAWNS.get()) return;
        rolledNight = night;
        if (RND.nextDouble() >= PROB || CommonEvents.anyBusy()) return;
        cancel(ev);
        inicia(p, pos, true);
    }

    private static void cancel(PlayerInteractEvent.RightClickBlock ev) {
        ev.setCanceled(true);
        ev.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static BlockPos camaCerca(ServerLevel l, BlockPos c, int r) {
        BlockPos best = null;
        double bd = 1e9;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = -4; y <= 4; y++) {
            BlockPos q = c.offset(x, y, z);
            if (!(l.getBlockState(q).getBlock() instanceof BedBlock)) continue;
            double d = x * x + z * z + y * y * 2;
            if (d < bd) {
                bd = d;
                best = q;
            }
        }
        return best;
    }

    /** /twixxel event goat_bed: empieza ya en el 3.er toque (voz y luego la cabra), con la cama mas cercana. */
    public static boolean command(ServerPlayer p) {
        if (st != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay uno" : "there is already one";
            return false;
        }
        inicia(p, camaCerca(p.serverLevel(), p.blockPosition(), 12), false);
        St s = st;
        if (s == null) return false;
        s.stage = 3;
        s.txt = 3;
        s.t = 0;
        bar(p, txt(3));
        voz(p);
        return true;
    }

    /** Huevo: la proxima vez que te acuestes de noche sale al 100 %. goat_bed suelta se quita. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        String id = se.getDefId();
        if (!(id.equals(ENT) || id.equals(EGG)) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !id.equals(EGG) || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = EvUtil.nearest(sl, se.position());
        if (p == null) return;
        BlockPos at = se.blockPosition();
        sl.getServer().execute(() -> {
            if (camaCerca(sl, at, 12) == null) {
                bar(p, "\u00a7c" + (Lang.es() ? "Tiene que haber una cama cerca" : "There has to be a bed nearby"));
                return;
            }
            forzar = true;
            blockNight = Long.MIN_VALUE;
            bar(p, "\u00a74" + (Lang.es() ? "Cabra de la cama: 100% la pr\u00f3xima vez que te acuestes de noche" : "Bed Goat: 100% the next time you lie down at night"));
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        st = null;
        forzar = false;
        rolledNight = blockNight = Long.MIN_VALUE;
    }
}
