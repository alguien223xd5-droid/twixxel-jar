package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * DOCTOR NOWHERE (7.6.6, main.js P52736-53140).
 * - doctor_nowhere_ventana: estando dentro de casa se asoma por una ventana 2x2. Si miras la ventana 6 t: "Sal afuera" (voz
 *   saf_voz, fase 1); a los 50 t deja una grieta en el cristal (stalker_glass_crack_vd, grieta 2, dura 3 min), tiembla, se
 *   asoma (fase 2, 40 t) y se va (fase 3, 40 t). Te deja MARCADO 3 min. Si nadie mira en 2 min, se va.
 * - Si sales afuera estando marcado: aparece doctor_nowhere a 18-26 bl (perfil de campo "doctor_nowhere": espera, a 5 bl se
 *   dobla y te persigue 65.6 s con vendado_chase + smiler_chase, "VEN AQUI"; jumpscare doctor).
 * Natural: 15-30 min (CommonEvents, clave "doctor"), solo si estas dentro de casa con ventana 2x2.
 */
public final class DoctorEvent {
    private static final int GAZE = 6, VOICE = 50, PEEK = 40, LEAVE = 40, UNSEEN = 2400, MARK = 3600, CRACK_LIFE = 3600;

    private static StalkerEntity e;
    private static ServerLevel level;
    private static Houses.Win w;
    private static boolean thin;
    private static Vec3 pos;
    private static float yaw;
    private static String fase;
    private static int t, gaze, sinVer;
    private static UUID pid;
    private static final List<Object[]> CRACKS = new ArrayList<>();      // {StalkerEntity grieta, Long hasta}
    private static final Map<UUID, Long> MARKED = new HashMap<>();
    private static final Random RND = new Random();

    public static boolean active() {
        return e != null;
    }

    /** Esta marcado (le dijo "sal afuera" hace menos de 3 min)? */
    public static boolean marked(ServerPlayer p) {
        return MARKED.containsKey(p.getUUID());
    }

    private static void place() {
        e.moveTo(pos.x, pos.y, pos.z, yaw, 0f);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
    }

    public static boolean startWindow(ServerPlayer p) {
        if (e != null) {
            SpawnHelper.lastFail = Lang.es() ? "ya hay un Doctor Nowhere en una ventana" : "Doctor Nowhere is already at a window";
            return false;
        }
        Houses.Win win = Houses.find2x2(p, false);
        if (win == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay una ventana 2x2 cerca" : "no 2x2 window nearby";
            return false;
        }
        ServerLevel l = p.serverLevel();
        var key = BuiltInRegistries.BLOCK.getKey(l.getBlockState(win.blocks.get(0)).getBlock());
        boolean th = key != null && (key.getPath().contains("pane") || key.getPath().contains("bars") || key.getPath().contains("fence"));
        double out = th ? 0.55 : 0.95;
        float y = (float) (Math.atan2(-win.qx, win.qz) * 180 / Math.PI);
        Vec3 at = new Vec3(win.cx - win.qx * out, win.y + 2.15 - 4.25 * 0.75, win.cz - win.qz * out);     // igual que el addon (modelo grande)
        StalkerEntity ne = SpawnHelper.createScripted(l, "doctor_nowhere_ventana", at, y);
        if (ne == null) return false;
        e = ne;
        level = l;
        w = win;
        thin = th;
        pos = at;
        yaw = y;
        fase = "mira";
        t = gaze = sinVer = 0;
        pid = p.getUUID();
        e.setProp("fase", 0);
        StalkerEntity.ACTIVE.add(e);
        return true;
    }

    private static void end() {
        if (e != null && e.isAlive()) {
            e.smokePuff();
            e.discard();
        }
        e = null;
        level = null;
        w = null;
        fase = null;
    }

    private static void snd(SoundEvent s, ServerPlayer p, float vol, float pitch) {
        if (s != null) p.playNotifySound(s, SoundSource.HOSTILE, vol, pitch);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        long now = server.getTickCount();
        for (Iterator<Object[]> it = CRACKS.iterator(); it.hasNext(); ) {      // grietas que dejo (3 min)
            Object[] c = it.next();
            StalkerEntity ce = (StalkerEntity) c[0];
            if (now >= (Long) c[1] || !ce.isAlive()) {
                if (ce.isAlive()) ce.discard();
                it.remove();
            }
        }
        if (e != null) {
            try {
                windowTick(server, now);
            } catch (Exception ex) {
                com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] doctor: error en la ventana", ex);
                end();
            }
        }
        if (MARKED.isEmpty() || now % 10 != 0) return;
        for (Iterator<Map.Entry<UUID, Long>> it = MARKED.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> m = it.next();
            if (now >= m.getValue()) {
                it.remove();
                continue;
            }
            ServerPlayer p = server.getPlayerList().getPlayer(m.getKey());
            if (p == null || !p.isAlive() || p.isSpectator() || p.level().dimension() != Level.OVERWORLD) continue;
            if (Houses.isInsideHouse(p) || JumpScare.active(p.getUUID())) continue;    // sigue dentro: espera
            boolean already = false;
            for (StalkerEntity s : StalkerEntity.ACTIVE) if (s.isAlive() && s.getDefId().equals("doctor_nowhere")) already = true;
            if (already) continue;
            int d = 18 + RND.nextInt(9);
            if (SpawnHelper.spawnAround(p, "doctor_nowhere", d)) it.remove();       // salio afuera: aparece el doctor
        }
    }

    private static void windowTick(MinecraftServer server, long now) {
        if (!e.isAlive()) {
            end();
            return;
        }
        t++;
        if (!fase.equals("vete") && t % 5 == 0) place();
        switch (fase) {
            case "mira" -> {
                ServerPlayer look = null;
                for (ServerPlayer q : level.players()) if (q.isAlive() && !q.isSpectator() && VendadoEvent.lookingWin(q, w)) {
                    look = q;
                    break;
                }
                if (look != null) {
                    gaze++;
                    sinVer = 0;
                } else {
                    gaze = Math.max(0, gaze - 1);
                    sinVer++;
                }
                if (gaze >= GAZE && look != null) {
                    pid = look.getUUID();
                    fase = "habla";
                    t = 0;
                    e.setProp("fase", 1);
                    SoundEvent voz = BedHide.se("stalker.saf_voz");
                    for (ServerPlayer q : level.players()) {
                        if (q.position().distanceTo(e.position()) > 40) continue;
                        snd(voz, q, 1f, 0.85f);
                        q.sendSystemMessage(Component.literal(Lang.es() ? "\u00a7c<Doctor Nowhere> Sal afuera" : "\u00a7c<Doctor Nowhere> Go outside"));
                    }
                    return;
                }
                if (sinVer >= UNSEEN) {
                    fase = "vete";
                    t = 0;
                    e.setProp("fase", 3);
                }
            }
            case "habla" -> {
                if (t < VOICE) return;
                Vec3 cp = new Vec3(w.cx + w.qx * (thin ? 0.12 : 0.53), w.y, w.cz + w.qz * (thin ? 0.12 : 0.53));
                StalkerEntity c = SpawnHelper.createScripted(level, "stalker_glass_crack_vd", cp, yaw);
                if (c != null) {
                    c.setProp("grieta", 2);
                    CRACKS.add(new Object[]{c, now + CRACK_LIFE});
                }
                level.playSound(null, w.cx, w.y + 1, w.cz, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1f, 0.7f);
                ServerPlayer p = server.getPlayerList().getPlayer(pid);
                if (p != null) {
                    Net.shake(p, 0.4f, 6);
                    MARKED.put(p.getUUID(), now + MARK);
                }
                fase = "asoma";
                t = 0;
                e.setProp("fase", 2);
            }
            case "asoma" -> {
                if (t >= PEEK) {
                    fase = "vete";
                    t = 0;
                    e.setProp("fase", 3);
                }
            }
            default -> {   // vete
                if (t >= LEAVE) end();
            }
        }
    }

    /** Huevo o /summon de doctor_nowhere_ventana: se quita y arranca el evento junto al jugador mas cercano. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se)) return;
        if (!se.getDefId().equals("doctor_nowhere_ventana") || se.isScripted()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer near = null;
        double bd = 64 * 64;
        for (ServerPlayer q : sl.players()) {
            double d = q.distanceToSqr(se.position());
            if (d < bd) {
                bd = d;
                near = q;
            }
        }
        if (near == null) return;
        final ServerPlayer p = near;
        sl.getServer().execute(() -> {
            SpawnHelper.lastFail = null;
            if (!startWindow(p))
                p.displayClientMessage(Component.literal("\u00a77(Doctor Nowhere: " + (SpawnHelper.lastFail != null ? SpawnHelper.lastFail : "?") + ")"), true);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        e = null;
        level = null;
        w = null;
        fase = null;
        CRACKS.clear();
        MARKED.clear();
    }
}
