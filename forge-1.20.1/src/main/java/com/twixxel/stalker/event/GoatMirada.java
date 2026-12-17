package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Tanda 80 (7.6.6, twxGM_Ventana/PasoVentana P58340): en la persecucion de la mirada, si estas dentro de casa y miras una
 * ventana 2x2, la cabra aparece en ella ("Te encontre"), agrieta el cristal (8/15/22 t), lo rompe (28 t), se lanza sobre ti
 * (29-36 t) y te mata con su jumpscare (37 t).
 */
public final class GoatMirada {
    private static final double RP = 0.6, WD = 4.0844, MD = 1.2, QU = 2.0501;
    private static final String[] GRIETA = {"stalker.wb_crack1", "stalker.wb_crack2", "stalker.wb_crack3"};

    private static final class St {
        ServerLevel l;
        StalkerEntity g, crack;
        UUID pid;
        Houses.Win w;
        int t;
        Vec3 from;
    }

    private static St st;

    public static boolean active() {
        return st != null;
    }

    private static String t2() {
        return Lang.es() ? "\u00a74\u00a7lTe encontr\u00e9" : "\u00a74\u00a7lI found you";
    }

    /** Cada 4 ticks de la persecucion de la mirada: estas dentro y miras (16 bl) un cristal de una ventana 2x2? */
    public static boolean tryWindow(StalkerEntity g, ServerPlayer p) {
        if (st != null || !Houses.isInsideHouse(p)) return false;
        HitResult h = p.pick(16, 0, false);
        if (!(h instanceof BlockHitResult bh) || h.getType() != HitResult.Type.BLOCK) return false;
        ServerLevel l = p.serverLevel();
        BlockPos hb = bh.getBlockPos();
        if (!vidrio(l, hb)) return false;
        Houses.Win w = ventana(l, hb, p);
        if (w == null) return false;
        inicia(g, p, w);
        return true;
    }

    private static boolean vidrio(ServerLevel l, BlockPos b) {
        return Houses.isGlass(l, b) || RunManoEvent.glass(l.getBlockState(b));
    }

    /** La ventana 2x2 de vidrio que contiene ese bloque, con la normal hacia el jugador. */
    private static Houses.Win ventana(ServerLevel l, BlockPos hb, ServerPlayer p) {
        for (int axis = 0; axis < 2; axis++) {
            int ax = axis == 0 ? 1 : 0, az = axis == 0 ? 0 : 1;
            for (int sh = 0; sh >= -1; sh--) for (int up = 0; up >= -1; up--) {
                BlockPos q = hb.offset(ax * sh, up, az * sh);
                BlockPos b1 = q.offset(ax, 0, az), b2 = q.above(), b3 = q.offset(ax, 1, az);
                if (!vidrio(l, q) || !vidrio(l, b1) || !vidrio(l, b2) || !vidrio(l, b3)) continue;
                double cx = axis == 0 ? q.getX() + 1 : q.getX() + .5, cz = axis == 0 ? q.getZ() + .5 : q.getZ() + 1;
                double along = axis == 0 ? p.getZ() - cz : p.getX() - cx;
                if (Math.abs(along) < .3) continue;
                int in = along > 0 ? 1 : -1;
                Houses.Win w = new Houses.Win();
                w.blocks = List.of(q, b1, b2, b3);
                w.cx = cx;
                w.cz = cz;
                w.y = q.getY();
                w.qx = axis == 0 ? 0 : in;
                w.qz = axis == 0 ? in : 0;
                w.axisX = axis == 0;
                return w;
            }
        }
        return null;
    }

    private static void inicia(StalkerEntity g, ServerPlayer p, Houses.Win w) {
        ServerLevel l = p.serverLevel();
        int r = w.qx, a = w.qz;
        double c = -a, s = r;
        Vec3 i = new Vec3(w.cx - r * RP, w.y + 1, w.cz - a * RP);
        Vec3 pos = new Vec3(i.x - c * WD - r * MD, i.y - QU, i.z - s * WD - a * MD);
        double f = Math.hypot(WD, MD), u = (c * WD + r * MD) / f, d = (s * WD + a * MD) / f;
        float yaw = (float) (Math.atan2(u, -d) * 180 / Math.PI);
        g.freezeForScene();
        EvUtil.move(g, pos, yaw);
        g.setProp("fase", 4);
        St s2 = new St();
        s2.l = l;
        s2.g = g;
        s2.pid = p.getUUID();
        s2.w = w;
        String gid = String.valueOf(BuiltInRegistries.BLOCK.getKey(l.getBlockState(w.blocks.get(0)).getBlock()));
        boolean thin = gid.contains("pane") || gid.contains("_bars") || gid.contains("_fence");
        Vec3 cp = new Vec3(w.cx + r * (thin ? 0.12 : 0.53), w.y, w.cz + a * (thin ? 0.12 : 0.53));
        s2.crack = SpawnHelper.createScripted(l, "stalker_glass_crack", cp, (float) (Math.atan2(-r, a) * 180 / Math.PI));
        if (s2.crack != null) s2.crack.setProp("grieta", 0);
        st = s2;
        p.displayClientMessage(net.minecraft.network.chat.Component.literal(t2()), true);
        p.playNotifySound(SoundEvents.GOAT_SCREAMING_AMBIENT, SoundSource.HOSTILE, 1f, 0.6f);
        EvUtil.play(p, "stalker.goat_crawl_scream", 1f, 1f);
        l.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GOAT_SCREAMING_AMBIENT, SoundSource.HOSTILE, 2f, 0.6f);
    }

    private static void fin(St s, boolean mata) {
        if (st == s) st = null;
        if (s.crack != null && s.crack.isAlive()) s.crack.discard();
        if (s.g != null && s.g.isAlive()) s.g.discard();
        MinecraftServer sv = s.l.getServer();
        for (ServerPlayer q : sv.getPlayerList().getPlayers()) {
            EvUtil.stop(q, "stalker.solocorre_musica");
            if (q.getUUID().equals(s.pid)) q.displayClientMessage(net.minecraft.network.chat.Component.literal(" "), true);
        }
        ServerPlayer p = sv.getPlayerList().getPlayer(s.pid);
        if (mata && p != null && p.isAlive()) {
            for (String id : new String[]{"stalker.goat_chase", "stalker.goat_crawl_scream", "stalker.goat_hole_chase"}) EvUtil.stop(p, id);
            JumpScare.kill(p, "stalker_goat");
        }
    }

    private static void tick(St s) {
        ServerPlayer p = s.l.getServer().getPlayerList().getPlayer(s.pid);
        if (p == null || !p.isAlive() || p.level() != s.l || s.g == null || !s.g.isAlive()) {
            fin(s, false);
            return;
        }
        int t = ++s.t;
        if (t % 10 == 0) p.displayClientMessage(net.minecraft.network.chat.Component.literal(t2()), true);
        int[] at = {8, 15, 22};
        Vec3 wc = new Vec3(s.w.cx, s.w.y + 1, s.w.cz);
        for (int k = 0; k < 3; k++)
            if (t == at[k]) {
                if (s.crack != null) s.crack.setProp("grieta", k + 1);
                EvUtil.play(p, GRIETA[k], 1f, 1f);
                GoatManoEvent.eo(s.l, wc);
            }
        if (t == 28) {
            if (s.crack != null && s.crack.isAlive()) s.crack.discard();
            s.crack = null;
            EvUtil.breakAll(s.l, new ArrayList<>(s.w.blocks));
            EvUtil.play(p, "stalker.wb_shatter", 1f, 1f);
            s.g.setProp("fase", 6);
            p.playNotifySound(SoundEvents.GOAT_SCREAMING_AMBIENT, SoundSource.HOSTILE, 1f, 0.5f);
            s.from = s.g.position();
        }
        if (t > 28 && t <= 36 && s.from != null) {                 // se lanza sobre ti
            Vec3 a = p.position(), i = s.from;
            double cx = a.x - i.x, cz = a.z - i.z, len = Math.hypot(cx, cz);
            if (len < 1e-3) len = 1;
            Vec3 f = new Vec3(a.x - cx / len * 0.8, a.y, a.z - cz / len * 0.8);
            double u = EvUtil.ease((t - 28) / 8.0);
            Vec3 d = new Vec3(i.x + (f.x - i.x) * u, i.y + (f.y - i.y) * u + Math.sin(u * Math.PI) * 0.6, i.z + (f.z - i.z) * u);
            EvUtil.move(s.g, d, EvUtil.yawTo(d.x, d.z, a.x, a.z));
        }
        if (t >= 37) fin(s, true);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || st == null) return;
        if (ServerLifecycleHooks.getCurrentServer() == null) {
            st = null;
            return;
        }
        tick(st);
    }
}
