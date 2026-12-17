package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.ChaseNav;
import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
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
 * BOY BATH (stalker_boybath, 7.6.6, main.js P49091-49493) y su ventana (stalker_boybath_ventana + stalker_glass_crack_bb, P49494-49789).
 * - Campo: aparece a 16-28 bl (detras/a los lados). Suena boybath_aparece cada 270 t. Solo camina (fase 1, 0.17 bl/t) cuando nadie
 *   lo mira; si lo miran se queda quieto (fase 0) y se acumula la mirada (a menos de 40 bl). A los 160 t -> "NO ME MIRES", dash de 140 t
 *   (fase 2, 0.42) con boybath_chase (3 veces 247 t) + boybath_grito. Si te toca (1.5 bl) -> jumpscare propio (fase 3, 34 t) y mueres.
 *   Vida 3000 t (9000 con musica); se va a mas de 120 bl.
 * - Ventana: estando dentro con una ventana 2x2. "Te sientes observado..." (cada 40 t). Mirar la ventana 4 t -> sube 30 t por fuera,
 *   40 t despues grita (fase 4, o 5 si es panel) con grietas a 66/132/198 t; a los 264 rompe el cristal, entra y caza (0.3 bl/t, musica).
 * Natural (CommonEvents): boybath 12-18 min, ventana 15-25 min.
 */
public final class BoyBathEvent {
    public static final String ID = "stalker_boybath", WIN_ID = "stalker_boybath_ventana", CRACK_ID = "stalker_glass_crack_bb";
    private static final int LIFE = 3000, MUS_LEN = 247, MUS_PLAYS = 3, STARE = 160, DASH = 140;
    private static final double WALK = 0.17, RUSH = 0.42, HUNT = 0.3, CATCH = 1.5;
    private static final int W_WAIT = 2400, W_GAZE = 4, W_RISE = 30, W_PAUSE = 40, W_BREAK = 264;
    private static final int[] W_CRACKS = {66, 132, 198};

    // ---- boybath en campo
    private static StalkerEntity e;
    private static ChaseNav nav;
    private static ServerLevel level;
    private static UUID pid;
    private static int t, stare, dash, snd, plays;
    private static boolean hunt, music;
    // jumpscare propio
    private static UUID jsP;
    private static int jsT;
    private static Vec3 jsEye, jsF;
    private static float jsYaw;
    private static double jsD;

    // ---- ventana
    private static Houses.Win w;
    private static boolean wActive, thin;
    private static String wPhase;
    private static int wt, at, gaze;
    private static Vec3 peek, hide, glass;
    private static float wYaw;
    private static StalkerEntity crack;
    private static final Set<UUID> listeners = new HashSet<>();

    public static boolean active() {
        return e != null || wActive;
    }

    private static boolean es() {
        return Lang.es();
    }

    // ------------------------------------------------------------------ inicio
    /** Kat(): punto a 28/24/20/16 bl detras del jugador (o a los lados) con suelo. */
    private static Vec3 spot(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        Vec3 v = p.getLookAngle();
        double r = Math.max(1e-4, Math.hypot(v.x, v.z)), a = -v.x / r, i = -v.z / r;
        for (int c : new int[]{28, 24, 20, 16})
            for (int s : new int[]{0, 35, -35, 70, -70, 110, -110}) {
                double k = Math.toRadians(s);
                double x = p.getX() + (a * Math.cos(k) - i * Math.sin(k)) * c, z = p.getZ() + (a * Math.sin(k) + i * Math.cos(k)) * c;
                Integer y = EvUtil.stand(l, x, z, p.getY(), 10, 6);
                if (y != null) return new Vec3(x, y, z);
            }
        return null;
    }

    public static boolean start(ServerPlayer p, boolean natural) {
        if (active()) {
            SpawnHelper.lastFail = es() ? "ya hay un Boy Bath" : "Boy Bath is already out";
            return false;
        }
        if (natural && (p.isCreative() || p.level().dimension() != Level.OVERWORLD)) return false;
        Vec3 at = spot(p);
        if (at == null) {
            SpawnHelper.lastFail = es() ? "no hay suelo libre alrededor" : "no free ground around";
            return false;
        }
        StalkerEntity ne = SpawnHelper.createScripted(p.serverLevel(), ID, at, EvUtil.yawTo(at.x, at.z, p.getX(), p.getZ()));
        if (ne == null) return false;
        begin(ne, p, false);
        return true;
    }

    /** qS(): el titere empieza a moverse; hunt = viene de la ventana (caza con musica desde el principio). */
    private static void begin(StalkerEntity ne, ServerPlayer p, boolean h) {
        e = ne;
        nav = new ChaseNav(ne);
        level = p.serverLevel();
        pid = p.getUUID();
        t = stare = plays = 0;
        jsP = null;
        e.setProp("fase", 0);
        StalkerEntity.ACTIVE.add(e);
        if (h) {
            snd = 1;
            dash = LIFE;
            hunt = true;
            music = true;
            return;
        }
        hunt = false;
        music = false;
        dash = 0;
        snd = 270;
        playNear(p, "stalker.boybath_aparece");
    }

    /** Cf()+mN(): ventana 2x2 con el jugador dentro. */
    public static boolean startWindow(ServerPlayer p, boolean natural) {
        if (active()) {
            SpawnHelper.lastFail = es() ? "ya hay un Boy Bath" : "Boy Bath is already out";
            return false;
        }
        if (natural && (p.isCreative() || p.level().dimension() != Level.OVERWORLD || !Houses.isInsideHouse(p))) return false;
        Houses.Win k = Houses.find2x2(p, false);
        if (k == null) {
            SpawnHelper.lastFail = es() ? "no hay una ventana 2x2 cerca" : "no 2x2 window nearby";
            return false;
        }
        ServerLevel l = p.serverLevel();
        var key = BuiltInRegistries.BLOCK.getKey(l.getBlockState(k.blocks.get(0)).getBlock());
        thin = key != null && (key.getPath().contains("pane") || key.getPath().contains("bars") || key.getPath().contains("fence"));
        double i = thin ? 0.6 : 0.9;
        w = k;
        wYaw = (float) (Math.atan2(-k.qx, k.qz) * 180 / Math.PI);
        peek = new Vec3(k.cx - k.qx * i, k.y + 1.3 - 3.25, k.cz - k.qz * i);
        hide = peek.add(0, -3.2, 0);
        glass = new Vec3(k.cx, k.y + 1, k.cz);
        level = l;
        pid = p.getUUID();
        wPhase = "wait";
        wt = at = gaze = 0;
        crack = null;
        listeners.clear();
        wActive = true;
        EvUtil.bar(p, "\u00a77Te sientes observado...", "\u00a77You feel watched...");
        return true;
    }

    // ------------------------------------------------------------------ final
    private static void stopAll(MinecraftServer srv) {
        for (ServerPlayer q : srv.getPlayerList().getPlayers())
            for (String s : new String[]{"aparece", "chase", "grito"}) EvUtil.stop(q, "stalker.boybath_" + s);
    }

    /** cc(): se va el boybath. */
    private static void end() {
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        boolean wasJs = jsP != null;
        if (nav != null) nav.finish();
        if (e != null && e.isAlive()) e.discard();
        e = null;
        nav = null;
        jsP = null;
        if (srv != null) {
            if (wasJs) stopLater = srv.getTickCount() + 60;
            else stopAll(srv);
        }
    }

    private static long stopLater = -1;

    /** _s(): se acaba la ventana (keep = el boybath sigue, ya cazando). */
    private static void endWindow(boolean keep) {
        if (!keep) {
            MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
            if (srv != null) for (UUID id : listeners) EvUtil.stop(srv.getPlayerList().getPlayer(id), "stalker.boybath_aparece");
            if (e != null && e.isAlive()) e.discard();
            e = null;
            nav = null;
        }
        if (crack != null && crack.isAlive()) crack.discard();
        crack = null;
        wActive = false;
        w = null;
        wPhase = null;
        listeners.clear();
    }

    private static void playNear(ServerPlayer p, String id) {
        for (ServerPlayer q : level.players())
            if (EvUtil.ok(q) && (q == p || Math.hypot(q.getX() - e.getX(), q.getZ() - e.getZ()) <= 64)) EvUtil.play(q, id, 1f, 1f);
    }

    // ------------------------------------------------------------------ tick
    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        if (srv == null) return;
        if (stopLater >= 0 && srv.getTickCount() >= stopLater) {
            stopLater = -1;
            stopAll(srv);
        }
        if (wActive) {
            try {
                windowTick(srv);
            } catch (Exception ex) {
                com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] boybath ventana: error", ex);
                endWindow(false);
            }
            return;
        }
        if (e == null) return;
        try {
            bathTick(srv);
        } catch (Exception ex) {
            com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] boybath: error", ex);
            end();
        }
    }

    /** jat(): el jugador ve al boybath (cabeza 3.2, pecho 1.8 o pies 0.6), cono 0.82 y sin bloques en medio. */
    private static boolean sees(ServerPlayer q) {
        Vec3 eye = q.getEyePosition(), v = q.getLookAngle();
        for (double h : new double[]{3.2, 1.8, 0.6}) {
            Vec3 a = e.position().add(0, h, 0), d = a.subtract(eye);
            double len = d.length();
            if (len < 0.1 || len > 96) continue;
            if (v.dot(d) / len >= 0.82 && EvUtil.sight(level, eye, a, q)) return true;
        }
        return false;
    }

    private static void bathTick(MinecraftServer srv) {
        if (!e.isAlive()) {
            end();
            return;
        }
        if (jsP != null) {
            jsTick(srv);
            return;
        }
        t++;
        ServerPlayer p = srv.getPlayerList().getPlayer(pid);
        if (!EvUtil.ok(p) || p.level() != level || (!music && t >= LIFE) || t >= LIFE * 3) {
            end();
            return;
        }
        double c = Math.hypot(p.getX() - e.getX(), p.getZ() - e.getZ()), s = p.position().distanceTo(e.position());
        if (s > 120) {
            end();
            return;
        }
        if (soundTick(p)) return;
        if (c <= CATCH && Math.abs(p.getY() - e.getY()) <= 3 && !BedHide.isHidden(p.getUUID())) {
            startJs(p);
            return;
        }
        boolean seen = false;
        for (ServerPlayer q : level.players()) if (EvUtil.ok(q) && sees(q)) {
            seen = true;
            break;
        }
        if (dash > 0) {
            dash--;
            e.setProp("fase", 2);
            e.setProp("mov", nav.tickChase(p, hunt ? HUNT : RUSH, 0f));
            if (dash == 0) stare = 0;
            return;
        }
        if (seen) {
            e.setProp("fase", 0);
            if (s < 40) stare++;
            if (stare >= STARE) {
                dash = DASH;
                if (!music) {
                    music = true;
                    snd = 1;
                    plays = 0;
                    for (ServerPlayer q : srv.getPlayerList().getPlayers()) EvUtil.stop(q, "stalker.boybath_aparece");
                }
                EvUtil.bar(p, "\u00a74NO ME MIRES", "\u00a74DON'T LOOK AT ME");
            }
            return;
        }
        stare = Math.max(0, stare - 2);
        if (c > 1) {
            e.setProp("fase", 1);
            e.setProp("mov", nav.tickChase(p, WALK, 0f));
        }
    }

    /** Xat(): sonido de aparicion cada 270 t; con musica, boybath_chase 3 veces (247 t) y luego se va. true = se acabo. */
    private static boolean soundTick(ServerPlayer p) {
        snd--;
        if (!music) {
            if (snd <= 0) {
                snd = 270;
                playNear(p, "stalker.boybath_aparece");
            }
            return false;
        }
        if (snd <= 0) {
            if (plays >= MUS_PLAYS) {
                end();
                return true;
            }
            plays++;
            snd = MUS_LEN;
            playNear(p, "stalker.boybath_chase");
            if (plays == 1) playNear(p, "stalker.boybath_grito");
        }
        return false;
    }

    /** Fat(): jumpscare propio. La camara queda fija mirando al frente y el boybath (grande, fase 3) se te viene encima. */
    private static void startJs(ServerPlayer p) {
        jsP = p.getUUID();
        jsT = 0;
        EvUtil.stop(p, "stalker.boybath_aparece");
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 255, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 10, false, false));
        jsEye = p.getEyePosition();
        jsYaw = p.getYRot();
        double r = Math.toRadians(jsYaw);
        jsF = new Vec3(-Math.sin(r), 0, Math.cos(r));
        var hit = level.clip(new ClipContext(jsEye, jsEye.add(jsF.scale(3)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        double s = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().distanceTo(jsEye) : 3;
        jsD = Math.max(0.9, Math.min(2.4, s));
        e.setProp("fase", 3);
        EvUtil.stop(p, "stalker.boybath_chase");
        EvUtil.stop(p, "stalker.boybath_grito");
        EvUtil.play(p, "stalker.boybath_grito", 1f, 1f);
        Net.shake(p, 2.6f, 24);
    }

    private static void jsTick(MinecraftServer srv) {
        ServerPlayer p = srv.getPlayerList().getPlayer(jsP);
        jsT++;
        if (p != null && p.isAlive()) {
            Vec3 feet = jsEye.subtract(0, p.getEyeHeight(), 0);
            p.connection.teleport(feet.x, feet.y, feet.z, jsYaw, 0f);      // camara fija (camera set free del addon)
            double o = Math.min(1, jsT / 4.0), r = 4 + (jsD - 4) * o;
            EvUtil.move(e, new Vec3(jsEye.x + jsF.x * r, jsEye.y - 0.1, jsEye.z + jsF.z * r), jsYaw + 180f);
        }
        if (jsT == 28 && p != null) Net.fade(p, 0.05f, 0.5f, 0.3f, 0, 0, 0);
        if (jsT >= 34) {
            end();
            if (p != null && p.isAlive()) {
                p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
                p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
                if (p.isAlive()) p.kill();
            }
        }
    }

    // ------------------------------------------------------------------ ventana
    private static void windowTick(MinecraftServer srv) {
        wt++;
        ServerPlayer p = srv.getPlayerList().getPlayer(pid);
        if (!EvUtil.ok(p) || p.level() != level) {
            endWindow(false);
            return;
        }
        if (wPhase.equals("wait")) {
            if (wt % 40 == 0 && wt <= 200) EvUtil.bar(p, "\u00a77Te sientes observado...", "\u00a77You feel watched...");
            if (wt >= W_WAIT) {
                endWindow(false);
                return;
            }
            ServerPlayer look = null;
            for (ServerPlayer q : level.players()) if (EvUtil.ok(q) && VendadoEvent.lookingWin(q, w)) {
                look = q;
                break;
            }
            if (look != null) {
                gaze++;
                pid = look.getUUID();
            } else gaze = Math.max(0, gaze - 2);
            if (gaze >= W_GAZE) {
                e = SpawnHelper.createScripted(level, ID, hide, wYaw);
                if (e == null) {
                    endWindow(false);
                    return;
                }
                e.setProp("fase", 0);
                StalkerEntity.ACTIVE.add(e);
                Vec3 cp = new Vec3(w.cx + w.qx * (thin ? 0.12 : 0.53), w.y, w.cz + w.qz * (thin ? 0.12 : 0.53));
                crack = SpawnHelper.createScripted(level, CRACK_ID, cp, wYaw);
                if (crack != null) crack.setProp("grieta", 0);
                wPhase = "rise";
                at = 0;
            }
            return;
        }
        if (e == null || !e.isAlive()) {
            endWindow(false);
            return;
        }
        at++;
        if (wPhase.equals("rise")) {
            double k = EvUtil.ease(Math.min(1, at / (double) W_RISE));
            EvUtil.move(e, new Vec3(peek.x, hide.y + (peek.y - hide.y) * k, peek.z), wYaw);
            if (at >= W_RISE + W_PAUSE) {
                wPhase = "scream";
                at = 0;
                e.setProp("fase", thin ? 5 : 4);
                for (ServerPlayer q : level.players()) {
                    if (!EvUtil.ok(q) || Math.hypot(q.getX() - glass.x, q.getZ() - glass.z) > 48) continue;
                    EvUtil.play(q, "stalker.boybath_aparece", 1f, 1f);
                    listeners.add(q.getUUID());
                }
            }
            return;
        }
        // scream: golpea el cristal hasta romperlo
        if (at % 5 == 0) EvUtil.move(e, peek, wYaw);
        for (int i = 0; i < W_CRACKS.length; i++) {
            if (at != W_CRACKS[i]) continue;
            EvUtil.at(level, glass, SoundEvents.GLASS_BREAK, 0.7f, 0.6f + i * 0.1f);
            if (crack != null && crack.isAlive()) crack.setProp("grieta", i + 1);
            Net.shake(p, 0.4f, 4);
        }
        if (at % 18 == 8) EvUtil.at(level, glass, SoundEvents.GLASS_HIT, 0.6f, 0.6f);
        if (at >= W_BREAK) {
            EvUtil.breakAll(level, w.blocks);
            EvUtil.at(level, glass, SoundEvents.GLASS_BREAK, 1f, 0.8f);
            for (UUID id : listeners) EvUtil.play(srv.getPlayerList().getPlayer(id), "stalker.wb_shatter", 1f, 1f);
            double x = w.cx + w.qx * 1.2, z = w.cz + w.qz * 1.2;
            Integer gy = EvUtil.stand(level, x, z, w.y + 1, 1, 4);
            EvUtil.move(e, new Vec3(x, gy != null ? gy : w.y, z), wYaw);
            StalkerEntity keep = e;
            endWindow(true);
            begin(keep, p, true);
        }
    }

    // ------------------------------------------------------------------ huevo / limpieza
    /** Huevo o /summon: el de campo arranca junto al jugador mas cercano; el de la ventana busca una ventana 2x2. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        String id = se.getDefId();
        boolean field = id.equals(ID), win = id.equals(WIN_ID);
        if (!(field || win || id.equals(CRACK_ID)) || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || id.equals(CRACK_ID) || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer p = EvUtil.nearest(sl, se.position());
        if (p == null) return;
        sl.getServer().execute(() -> {
            if (wActive) endWindow(false);
            if (e != null) end();
            SpawnHelper.lastFail = null;
            boolean ok = field ? start(p, false) : startWindow(p, false);
            if (!ok)
                p.displayClientMessage(Component.literal("\u00a77[Boy Bath] " + (SpawnHelper.lastFail != null ? SpawnHelper.lastFail : "?")), true);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        e = null;
        nav = null;
        level = null;
        jsP = null;
        wActive = false;
        w = null;
        crack = null;
        listeners.clear();
        stopLater = -1;
    }
}