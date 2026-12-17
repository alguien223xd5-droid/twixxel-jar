package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.FieldProfile;
import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * EL VENDADO (Sunny's Inspiration 7.6.6, main.js P51876-52734). 6 variantes; la animacion sale de la prop "estado":
 * 0 IDLE, 1 GRITO, 2 CORRER, 3 HUNDIR, 4 COLGADO, 5 SUSTO, 6 SALIR, 7 CAMINAR, 8 OCULTO, 9 CONGELADO, 10 GIRO, 11 VENTANA, 12 GOLPEA.
 * - griton: perfil de campo (FieldProfile "vendado_griton").
 * - parpadeo, atras, colgado, imitador, ventana: titeres de este evento (maquina ut() del addon, mismos tiempos).
 * Cuando persiguen (colgado, ventana) el titere pasa a perseguidor normal (StalkerEntity.toChaser + FieldProfile.vendadoChase).
 * Natural: una variante al azar que tenga sitio, 6-10 min la primera vez y luego 8-15 (CommonEvents, clave "vendado").
 */
public final class VendadoEvent {
    public static final String[] IDS = {"vendado_griton", "vendado_parpadeo", "vendado_atras", "vendado_colgado", "vendado_imitador", "vendado_ventana"};
    private static final int IDLE = 0, GRITO = 1, CORRER = 2, HUNDIR = 3, COLGADO = 4, SALIR = 6, CAMINAR = 7, OCULTO = 8, CONGELADO = 9, GIRO = 10, VENTANA = 11, GOLPEA = 12;
    private static final int[] CRACKS = {20, 50, 80};
    private static final int BREAK = 105;
    private static final String[] AMB = {"minecraft:ambient.cave", "minecraft:block.wooden_door.close", "minecraft:block.stone.step"};
    private static final String[] FRASES = {"\u00bfhay alguien ah\u00ed?", "ay\u00fadame", "no te muevas", "ya te vi", "\u00bfpor qu\u00e9 corres?",
            "estoy detr\u00e1s de ti", "qu\u00e9date quieto...", "ven", "no estoy solo", "\u00bfme escuchas?"};
    private static final String[] FRASES_EN = {"is anyone there?", "help me", "don't move", "I saw you", "why are you running?",
            "I'm behind you", "stay still...", "come", "I'm not alone", "can you hear me?"};

    private static final class St {
        StalkerEntity e;
        ServerLevel level;
        String tipo, fase = "";
        int t, total, mira, sinVista, vistas, quietoT, chatT, espera, crujido, prox = -1;
        double dist = 3;
        Vec3 ancla;
        // ventana
        Houses.Win w;
        boolean thin;
        Vec3 vpos;
        float vyaw;
        int sinVer;
        StalkerEntity crack;
    }

    private static final List<St> LIST = new ArrayList<>();
    private static final Map<UUID, Vec3> LAST = new HashMap<>();
    private static final Map<UUID, Double> SPEED = new HashMap<>();
    private static final Random RND = new Random();

    /** Hay algun vendado en el mundo (titere o persiguiendo)? */
    public static boolean any() {
        if (!LIST.isEmpty()) return true;
        for (StalkerEntity s : StalkerEntity.ACTIVE) if (s.isAlive() && s.getDefId().startsWith("vendado_")) return true;
        return false;
    }

    /** Tanda 77: los vendados en el mundo (titeres del evento y los que persiguen), para la pelea con el Creador. */
    public static List<StalkerEntity> entities() {
        List<StalkerEntity> out = new ArrayList<>();
        for (St s : LIST) if (s.e != null && s.e.isAlive()) out.add(s.e);
        for (StalkerEntity s : StalkerEntity.ACTIVE) if (s.isAlive() && s.getDefId().startsWith("vendado_") && !out.contains(s)) out.add(s);
        return out;
    }

    private static int rint(int a, int b) {
        return a + RND.nextInt(b - a + 1);
    }

    // ------------------------------------------------------------------ utilidades
    private static SoundEvent se(String id) {
        if (id.contains(":")) return net.minecraftforge.registries.ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(id));
        return BedHide.se(id);
    }

    private static void snd(ServerLevel l, String id, Vec3 at, float vol, float pitch) {
        SoundEvent s = se(id);
        if (s != null && l != null) l.playSound(null, at.x, at.y, at.z, s, SoundSource.HOSTILE, vol, pitch);
    }

    /** Sonido solo para un jugador, en su posicion. */
    private static void sndTo(ServerPlayer p, String id, float vol, float pitch) {
        SoundEvent s = se(id);
        if (s != null) p.playNotifySound(s, SoundSource.HOSTILE, vol, pitch);
    }

    private static void bar(ServerPlayer p, String s) {
        p.connection.send(new ClientboundSetActionBarTextPacket(Component.literal(s)));
    }

    /** Barra "Esta a N bloques de ti" / "ESTA MUY CERCA DE TI" (Z() del addon). */
    private static void distBar(ServerPlayer p, double d) {
        boolean es = Lang.es();
        if (d >= 10) bar(p, es ? "\u00a7fEst\u00e1 a " + (int) Math.floor(d) + " bloques de ti" : "\u00a7fIt is " + (int) Math.floor(d) + " blocks away from you");
        else bar(p, es ? "\u00a7c\u26a0EST\u00c1 MUY CERCA DE TI\u26a0" : "\u00a7c\u26a0IT IS VERY CLOSE TO YOU\u26a0");
    }

    private static void smoke(StalkerEntity e) {
        if (e != null && e.isAlive()) e.smokePuff();
    }

    /** Huesos + golpe (T() del addon). */
    private static void bones(ServerLevel l, Vec3 at) {
        snd(l, "stalker.vendado_huesos", at, 1f, 0.7f);
        snd(l, "stalker.vendado_huesos", at, 1f, 1f);
        snd(l, "stalker.js_golpe", at, 1f, 0.6f);
    }

    /** Ruidos sueltos (W() del addon): cada 60-160 t, 35 % huesos y si no cueva/puerta/piedra grave. */
    private static void amb(St s) {
        if (s.prox < 0) s.prox = rint(50, 120);
        if (--s.prox > 0) return;
        s.prox = rint(60, 160);
        Vec3 at = s.e.position();
        if (RND.nextDouble() < 0.35) snd(s.level, "stalker.vendado_huesos", at, 1f, 0.85f + RND.nextFloat() * 0.25f);
        else snd(s.level, AMB[RND.nextInt(AMB.length)], at, 0.8f, 0.4f + RND.nextFloat() * 0.3f);
    }

    private static float yawTo(Vec3 from, Vec3 to) {
        return (float) (Math.atan2(-(to.x - from.x), to.z - from.z) * 180 / Math.PI);
    }

    private static void place(StalkerEntity e, Vec3 p, float yaw) {
        e.moveTo(p.x, p.y, p.z, yaw, 0f);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
    }

    private static void face(St s, ServerPlayer q) {
        place(s.e, s.e.position(), yawTo(s.e.position(), q.position()));
    }

    private static double horiz(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private static boolean solid(ServerLevel l, BlockPos b) {
        BlockState st = l.getBlockState(b);
        return !st.getCollisionShape(l, b).isEmpty() && st.getFluidState().isEmpty();
    }

    private static boolean passable(ServerLevel l, BlockPos b) {
        BlockState st = l.getBlockState(b);
        return st.getCollisionShape(l, b).isEmpty() && st.getFluidState().isEmpty();
    }

    /** Rayo hacia abajo desde y+up, hasta up+down bloques: la cara de arriba del primer bloque solido (D() del addon). */
    private static Double ground(ServerLevel l, double x, double y, double z, double up, double down) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int top = (int) Math.floor(y + up), bot = (int) Math.floor(y + up - (up + down));
        for (int by = top; by >= bot; by--) {
            BlockPos b = new BlockPos(bx, by, bz);
            BlockState st = l.getBlockState(b);
            if (!st.getFluidState().isEmpty()) return null;
            VoxelShape sh = st.getCollisionShape(l, b);
            if (!sh.isEmpty()) return by + sh.max(Direction.Axis.Y);
        }
        return null;
    }

    /** Altura de pie (bloque solido debajo y 2 libres) probando y, y+1..y+up y y-1..y-down (ii() del addon). */
    private static Integer stand(ServerLevel l, double x, double z, int y, int down, int up) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        List<Integer> offs = new ArrayList<>();
        for (int f = 0; f <= up; f++) offs.add(f);
        for (int f = -1; f >= -down; f--) offs.add(f);
        for (int f : offs) {
            int u = y + f;
            if (solid(l, new BlockPos(bx, u - 1, bz)) && passable(l, new BlockPos(bx, u, bz)) && passable(l, new BlockPos(bx, u + 1, bz))) return u;
        }
        return null;
    }

    /** Linea de vision (C() del addon): sin bloques solidos en medio (el vidrio tapa) hasta 0.8 del punto. */
    private static boolean clear(ServerPlayer p, Vec3 target) {
        Vec3 eye = p.getEyePosition();
        double d = eye.distanceTo(target);
        if (d < 0.5) return true;
        BlockHitResult hit = p.level().clip(new ClipContext(eye, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.MISS) return true;
        return Vec3.atCenterOf(hit.getBlockPos()).distanceTo(eye) >= d - 0.8;
    }

    /** Lo esta mirando (j() del addon): coseno desde los ojos al punto a "h" sobre sus pies, y linea de vision. */
    private static boolean looking(ServerPlayer p, StalkerEntity e, double cos, double h) {
        Vec3 eye = p.getEyePosition(), to = new Vec3(e.getX(), e.getY() + h, e.getZ());
        Vec3 d = to.subtract(eye);
        double len = d.length();
        if (len < 1e-3) return true;
        if (p.getLookAngle().dot(d) / len < cos) return false;
        return clear(p, to);
    }

    /** Posicion a "dist" bloques detras de tu vista ($() del addon). */
    private static Vec3 behind(ServerPlayer p, double dist) {
        Vec3 v = p.getLookAngle();
        double h = Math.hypot(v.x, v.z);
        if (h < 1e-4) h = 1;
        double x = p.getX() - v.x / h * dist, z = p.getZ() - v.z / h * dist;
        Double y = ground(p.serverLevel(), x, p.getY() + 1, z, 1.5, 6);
        return new Vec3(x, y != null ? y : p.getY(), z);
    }

    /** Punto en el suelo a min..max bloques en cualquier direccion (Be() del addon). */
    private static Vec3 around(ServerPlayer p, double min, double max) {
        for (int i = 0; i < 12; i++) {
            double a = RND.nextDouble() * Math.PI * 2, r = min + RND.nextDouble() * (max - min);
            double x = p.getX() + Math.cos(a) * r, z = p.getZ() + Math.sin(a) * r;
            Double y = ground(p.serverLevel(), x, p.getY() + 10, z, 0, 30);
            if (y != null && passable(p.serverLevel(), BlockPos.containing(x, y + 0.01, z))) return new Vec3(x, y, z);
        }
        return null;
    }

    /** Sitio con techo de 3 o mas bloques a 6 bl de ti (rn() del addon). */
    private static Vec3 ceilingSpot(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        for (int i = 0; i < 25; i++) {
            double x = Math.floor(p.getX() + (RND.nextDouble() * 12 - 6)) + .5, z = Math.floor(p.getZ() + (RND.nextDouble() * 12 - 6)) + .5;
            int by = (int) Math.floor(p.getY());
            if (!l.getBlockState(BlockPos.containing(x, by, z)).isAir()) continue;
            for (int k = 1; k <= 7; k++) {
                if (solid(l, BlockPos.containing(x, p.getY() + 0.5 + k, z))) {
                    if (Math.floor(p.getY() + 0.5 + k) - p.getY() >= 3) return new Vec3(x, by, z);
                    break;
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ inicio
    /** Natural: una variante al azar que tenga sitio (ke() del addon). */
    public static boolean startRandom(ServerPlayer p, boolean natural) {
        List<String> ids = new ArrayList<>(Arrays.asList(IDS));
        Collections.shuffle(ids, RND);
        for (String id : ids) {
            if (id.equals("vendado_ventana") && natural && !Houses.isInsideHouse(p)) continue;
            if (start(p, id)) return true;
        }
        return false;
    }

    public static boolean start(ServerPlayer p, String id) {
        if (id.equals("vendado_griton")) {
            FieldProfile fp = FieldProfile.ALL.get(id);
            List<Integer> ds = new ArrayList<>();
            for (int d : fp.dist) ds.add(d);
            Collections.shuffle(ds, RND);
            for (int i = 0; i < Math.min(3, ds.size()); i++) if (SpawnHelper.spawnAround(p, id, ds.get(i))) return true;
            SpawnHelper.lastFail = Lang.es() ? "no hay pasto/tierra/arena a 24-32 bloques" : "no grass/dirt/sand 24-32 blocks away";
            return false;
        }
        ServerLevel l = p.serverLevel();
        St s = new St();
        s.tipo = id;
        s.level = l;
        Vec3 pos;
        switch (id) {
            case "vendado_parpadeo" -> pos = around(p, 26, 32);
            case "vendado_imitador" -> pos = around(p, 16, 22);
            case "vendado_atras" -> pos = behind(p, 3);
            case "vendado_colgado" -> pos = ceilingSpot(p);
            case "vendado_ventana" -> {
                return startVentana(p, s);
            }
            default -> {
                return false;
            }
        }
        if (pos == null) {
            SpawnHelper.lastFail = id.equals("vendado_colgado") ? (Lang.es() ? "no hay un techo de 3 bloques o mas cerca" : "no ceiling 3+ blocks high nearby")
                    : (Lang.es() ? "no hay sitio" : "no room");
            return false;
        }
        StalkerEntity e = SpawnHelper.createScripted(l, id, pos, yawTo(pos, p.position()));
        if (e == null) return false;
        s.e = e;
        s.chatT = rint(100, 200);
        StalkerEntity.ACTIVE.add(e);
        LIST.add(s);
        smoke(e);
        switch (id) {
            case "vendado_parpadeo", "vendado_imitador" -> {
                s.fase = "salir";
                e.setProp("estado", SALIR);
                snd(l, "stalker.vendado_huesos", e.position(), 1f, 0.8f);
            }
            case "vendado_atras" -> {
                s.dist = 3;
                s.fase = "detras";
                e.setProp("estado", IDLE);
                bar(p, Lang.es() ? "\u00a77No te des la vuelta..." : "\u00a77Don't turn around...");
            }
            case "vendado_colgado" -> {
                Vec3 a = new Vec3(pos.x, pos.y + 3.2, pos.z);
                for (int k = 1; k <= 9; k++) {
                    BlockPos b = BlockPos.containing(pos.x, pos.y + 0.5 + k, pos.z);
                    if (solid(l, b)) {
                        if (b.getY() - pos.y >= 2.5) a = new Vec3(pos.x, b.getY() - 0.02, pos.z);
                        break;
                    }
                }
                s.ancla = a;
                place(e, a, yawTo(a, p.position()));
                s.fase = "colgado";
                e.setProp("estado", COLGADO);
                s.crujido = rint(60, 140);
            }
            default -> {
            }
        }
        return true;
    }

    /** vendado_ventana: pegado al cristal de una ventana 2x2 por fuera, con la capa de grietas (Ut() del addon). */
    private static boolean startVentana(ServerPlayer p, St s) {
        Houses.Win w = Houses.find2x2(p, false);
        if (w == null) {
            SpawnHelper.lastFail = Lang.es() ? "no hay una ventana 2x2 cerca" : "no 2x2 window nearby";
            return false;
        }
        ServerLevel l = p.serverLevel();
        var key = BuiltInRegistries.BLOCK.getKey(l.getBlockState(w.blocks.get(0)).getBlock());
        boolean thin = key != null && (key.getPath().contains("pane") || key.getPath().contains("bars") || key.getPath().contains("fence"));
        double out = thin ? 0.55 : 0.95;
        double x = w.cx - w.qx * out, z = w.cz - w.qz * out;
        Integer gy = stand(l, x, z, w.y, 4, 1);
        Vec3 pos = new Vec3(x, gy != null ? gy : w.y - 1, z);
        float yaw = (float) (Math.atan2(-w.qx, w.qz) * 180 / Math.PI);
        StalkerEntity e = SpawnHelper.createScripted(l, "vendado_ventana", pos, yaw);
        if (e == null) return false;
        s.e = e;
        s.w = w;
        s.thin = thin;
        s.vpos = pos;
        s.vyaw = yaw;
        Vec3 cp = new Vec3(w.cx + w.qx * (thin ? 0.12 : 0.53), w.y, w.cz + w.qz * (thin ? 0.12 : 0.53));
        s.crack = SpawnHelper.createScripted(l, "stalker_glass_crack_vd", cp, yaw);
        if (s.crack != null) s.crack.setProp("grieta", 0);
        s.fase = "ventana";
        e.setProp("estado", VENTANA);
        StalkerEntity.ACTIVE.add(e);
        LIST.add(s);
        smoke(e);
        return true;
    }

    // ------------------------------------------------------------------ final
    /** Se va con humo (ft() del addon). */
    private static void remove(St s) {
        if (s.crack != null && s.crack.isAlive()) s.crack.discard();
        s.crack = null;
        smoke(s.e);
        if (s.e != null && s.e.isAlive()) s.e.discard();
        LIST.remove(s);
    }

    private static void hundir(St s) {
        s.fase = "hundir";
        s.t = 0;
    }

    /** Te atrapa: jumpscare del vendado (S() del addon). */
    private static void kill(St s, ServerPlayer q) {
        JumpScare.kill(q, s.e);
        if (s.crack != null && s.crack.isAlive()) s.crack.discard();
        if (s.e.isAlive()) s.e.discard();
        LIST.remove(s);
    }

    /** Persecucion comun J(): el titere pasa a ser un perseguidor normal. */
    private static void chase(St s, ServerPlayer q, int ticks) {
        if (s.crack != null && s.crack.isAlive()) s.crack.discard();
        s.crack = null;
        LIST.remove(s);
        s.e.toChaser(FieldProfile.vendadoChase(ticks), q);
    }

    // ------------------------------------------------------------------ tick
    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {      // velocidad de cada jugador (imitador)
            Vec3 now = p.position(), last = LAST.get(p.getUUID());
            SPEED.put(p.getUUID(), last == null ? 0 : Math.hypot(now.x - last.x, now.z - last.z));
            LAST.put(p.getUUID(), now);
        }
        if (LIST.isEmpty()) return;
        for (St s : new ArrayList<>(LIST)) {
            if (s.e == null || !s.e.isAlive()) {
                if (s.crack != null && s.crack.isAlive()) s.crack.discard();
                LIST.remove(s);
                continue;
            }
            try {
                tickOne(s);
            } catch (Exception ex) {
                com.twixxel.stalker.TwixxelMod.LOGGER.error("[twixxel] vendado: error en {}", s.tipo, ex);
                remove(s);
            }
        }
    }

    private static ServerPlayer nearest(St s) {
        ServerPlayer best = null;
        double bd = 128 * 128;
        for (ServerPlayer p : s.level.players()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            double d = p.distanceToSqr(s.e);
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        return best;
    }

    private static void tickOne(St s) {
        s.total++;
        ServerPlayer q = nearest(s);
        if (q == null) {
            if (s.total > 200) remove(s);
            return;
        }
        if (JumpScare.active(q.getUUID()) || s.e.isStunned()) return;    // jumpscare en marcha o aturdido con la linterna
        s.t++;
        double d = q.position().distanceTo(s.e.position());
        if (s.fase.equals("hundir")) {
            if (s.t == 1) {
                s.e.setProp("estado", HUNDIR);
                snd(s.level, "stalker.vendado_huesos", s.e.position(), 1f, 0.7f);
                smoke(s.e);
            }
            if (s.t >= 80) remove(s);
            return;
        }
        switch (s.tipo) {
            case "vendado_parpadeo" -> parpadeo(s, q, d);
            case "vendado_atras" -> atras(s, q);
            case "vendado_colgado" -> colgado(s, q);
            case "vendado_imitador" -> imitador(s, q, d);
            case "vendado_ventana" -> ventana(s, q);
            default -> remove(s);
        }
    }

    /** Parpadeo (Pt()): si lo ves, cada 80 t parpadeas (ceguera) y aparece 4 bl mas cerca; a 2.5 te mata. */
    private static void parpadeo(St s, ServerPlayer q, double d) {
        face(s, q);
        if (s.fase.equals("salir")) {
            if (s.t >= 40) {
                s.fase = "acecha";
                s.t = 0;
                s.e.setProp("estado", IDLE);
            }
            return;
        }
        if (!s.fase.equals("acecha")) return;
        boolean ct = clear(q, new Vec3(s.e.getX(), s.e.getY() + 2.2, s.e.getZ()));
        s.sinVista = ct ? 0 : s.sinVista + 1;
        if (s.t % 5 == 0) distBar(q, d);
        amb(s);
        if (s.sinVista >= 160) {
            bar(q, Lang.es() ? "\u00a77...te encontrar\u00e9." : "\u00a77...I will find you.");
            sndTo(q, "minecraft:ambient.cave", 1f, 0.5f);
            hundir(s);
            return;
        }
        if (s.t >= 2400) {
            hundir(s);
            return;
        }
        int at = s.t % 80;
        if (at == 0 && s.t > 0 && ct) {
            q.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 26, 0, false, false));
            sndTo(q, "minecraft:block.wooden_door.close", 1f, 0.4f);
        }
        if (at == 10 && s.t > 10 && ct) {
            if (d - 4 <= 2.5) {
                kill(s, q);
                return;
            }
            Vec3 l = s.e.position();
            double ix = q.getX() - l.x, iz = q.getZ() - l.z, h = Math.hypot(ix, iz);
            if (h < 1e-3) h = 1;
            double nx = l.x + ix / h * 4, nz = l.z + iz / h * 4;
            Double gy = ground(s.level, nx, Math.max(l.y, q.getY()) + 2, nz, 1.5, 8);
            if (gy != null) {
                Vec3 np = new Vec3(nx, gy, nz);
                place(s.e, np, yawTo(np, q.position()));
            }
            int[] est = {IDLE, CONGELADO, GRITO, CORRER};
            s.e.setProp("estado", est[RND.nextInt(est.length)]);
        }
    }

    /** Atras (on()): te sigue a la espalda; cada vez que lo miras se esconde y vuelve mas cerca; a la 3.a te mata. */
    private static void atras(St s, ServerPlayer q) {
        face(s, q);
        if (s.fase.equals("detras")) {
            s.e.setProp("estado", IDLE);
            if (s.t % 30 == 0) snd(s.level, "minecraft:block.gravel.step", s.e.position(), 0.7f, 0.7f);
            amb(s);
            if (horiz(q.position(), s.e.position()) > 6 && !looking(q, s.e, 0.3, 1.8)) {
                Vec3 b = behind(q, s.dist);
                place(s.e, b, yawTo(b, q.position()));
            }
            if (looking(q, s.e, 0.6, 1.8)) {
                s.vistas++;
                smoke(s.e);
                snd(s.level, "minecraft:block.wooden_door.close", s.e.position(), 1f, 0.5f);
                sndTo(q, "minecraft:ambient.cave", 1f, 1.4f);
                String[] es = {"\u00a77M\u00e1s cerca...", "\u00a78Ya casi...", "\u00a74No mires..."};
                String[] en = {"\u00a77Closer...", "\u00a78Almost...", "\u00a74Don't look..."};
                int i = Math.min(2, s.vistas - 1);
                bar(q, Lang.es() ? es[i] : en[i]);
                s.dist = Math.max(1.6, 3 - s.vistas * 0.5);
                s.espera = rint(100, 200);
                s.fase = "oculto";
                s.t = 0;
                s.e.setProp("estado", OCULTO);
                return;
            }
            if (s.t >= 800) {
                bar(q, Lang.es() ? "\u00a78Cobarde..." : "\u00a78Coward...");
                sndTo(q, "minecraft:ambient.cave", 1f, 0.5f);
                remove(s);
            }
            return;
        }
        if (s.fase.equals("oculto")) {
            s.e.setProp("estado", OCULTO);
            Vec3 b = behind(q, s.dist);
            place(s.e, b, yawTo(b, q.position()));
            if (s.t >= s.espera) {
                if (s.vistas >= 3) {
                    kill(s, q);
                    return;
                }
                smoke(s.e);
                snd(s.level, "minecraft:block.gravel.step", s.e.position(), 1f, 0.6f);
                s.fase = "detras";
                s.t = 0;
                s.e.setProp("estado", IDLE);
            }
        }
    }

    /** Colgado (uc()): pegado al techo; si pasas debajo o lo miras 4 s (gira 34 t) cae, te dana 12 si estas cerca y te persigue 25 s. */
    private static void colgado(St s, ServerPlayer q) {
        switch (s.fase) {
            case "colgado" -> {
                s.e.setProp("estado", COLGADO);
                place(s.e, s.ancla, yawTo(s.ancla, q.position()));
                if (--s.crujido <= 0) {
                    snd(s.level, "minecraft:block.stone.step", s.e.position(), 0.8f, 0.4f);
                    s.crujido = rint(60, 160);
                }
                if (horiz(q.position(), s.ancla) < 2.2 && q.getY() < s.ancla.y) {
                    s.fase = "cae";
                    s.t = 0;
                    return;
                }
                s.mira = looking(q, s.e, 0.8, -1.5) ? s.mira + 1 : Math.max(0, s.mira - 2);
                if (s.mira >= 80) {
                    s.fase = "giro";
                    s.t = 0;
                    return;
                }
                if (s.t >= 4800) remove(s);
            }
            case "giro" -> {
                s.e.setProp("estado", GIRO);
                place(s.e, s.ancla, s.e.getYRot());
                if (s.t == 5 || s.t == 14 || s.t == 23) snd(s.level, "minecraft:entity.item.break", s.e.position(), 1f, 0.5f);
                if (s.t >= 34) {
                    s.fase = "cae";
                    s.t = 0;
                }
            }
            case "cae" -> {
                if (s.t == 1) {
                    smoke(s.e);
                    Double gy = ground(s.level, s.ancla.x, s.ancla.y - 0.5, s.ancla.z, 0, 12);
                    Vec3 np = new Vec3(s.ancla.x, gy != null ? gy : q.getY(), s.ancla.z);
                    place(s.e, np, yawTo(np, q.position()));
                    s.e.setProp("estado", GRITO);
                    bones(s.level, s.e.position());
                    Net.shake(q, 1.2f, 30);
                    if (horiz(q.position(), s.ancla) < 2.6) {
                        q.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 9, false, false));
                        q.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false));
                        q.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 140, 0, false, false));
                        if (!q.isCreative()) q.hurt(s.level.damageSources().mobAttack(s.e), 12f);
                    }
                }
                face(s, q);
                if (s.t >= 50) chase(s, q, 500);
            }
            default -> {
            }
        }
    }

    /** Imitador (Rn()): congelado; solo se mueve cuando tu te mueves y te escribe en el chat con tu nombre. */
    private static void imitador(St s, ServerPlayer q, double d) {
        face(s, q);
        if (s.fase.equals("salir")) {
            if (s.t >= 40) {
                s.fase = "imita";
                s.t = 0;
                s.e.setProp("estado", CONGELADO);
            }
            return;
        }
        if (!s.fase.equals("imita")) return;
        if (s.t % 5 == 0) distBar(q, d);
        double sp = SPEED.getOrDefault(q.getUUID(), 0.0);
        if (sp > 0.04) {
            s.quietoT = 0;
            if (stepToward(s, q.position(), Math.min(0.5, sp * 1.1 + 0.02))) s.e.setProp("estado", CAMINAR);
            if (s.t % 12 == 0) snd(s.level, "minecraft:block.grass.step", s.e.position(), 0.6f, 0.8f);
        } else {
            s.quietoT++;
            s.e.setProp("estado", CONGELADO);
        }
        String name = q.getGameProfile().getName();
        if (--s.chatT <= 0) {
            s.chatT = rint(140, 260);
            String[] fr = Lang.es() ? FRASES : FRASES_EN;
            q.sendSystemMessage(Component.literal("<" + name + "> " + fr[RND.nextInt(fr.length)]));
            if (RND.nextDouble() < 0.4) snd(s.level, "minecraft:block.gravel.step", s.e.position(), 0.8f, 1f);
        }
        if (d < 1.5) {
            kill(s, q);
            return;
        }
        if (s.quietoT >= 200) {
            q.sendSystemMessage(Component.literal("<" + name + "> " + (Lang.es() ? "qu\u00e9 aburrido..." : "how boring...")));
            hundir(s);
            return;
        }
        if (s.t >= 2400) hundir(s);
    }

    /** Un paso hacia el objetivo por el suelo (F() del addon): sube hasta 1 bloque y baja hasta 3; prueba a los lados. */
    private static boolean stepToward(St s, Vec3 target, double step) {
        Vec3 l = s.e.position();
        double cx = target.x - l.x, cz = target.z - l.z, h = Math.hypot(cx, cz);
        if (h < 0.05) return false;
        double base = Math.atan2(cz, cx);
        double[][] dirs = {{cx / h, cz / h}, {Math.cos(base + .8), Math.sin(base + .8)}, {Math.cos(base - .8), Math.sin(base - .8)},
                {Math.cos(base + 1.5), Math.sin(base + 1.5)}, {Math.cos(base - 1.5), Math.sin(base - 1.5)}};
        for (double[] dv : dirs) {
            double nx = l.x + dv[0] * step, nz = l.z + dv[1] * step;
            Double gy = ground(s.level, nx, l.y, nz, 1.2, 8);
            if (gy == null || gy - l.y > 1.05 || l.y - gy > 3) continue;
            if (!passable(s.level, BlockPos.containing(nx, gy + 0.01, nz)) || !passable(s.level, BlockPos.containing(nx, gy + 1.01, nz))) continue;
            Vec3 np = new Vec3(nx, gy, nz);
            place(s.e, np, yawTo(np, target));
            return true;
        }
        return false;
    }

    /** Mira hacia la ventana ($S() del addon): el rayo da en el cristal o cruza el plano de la ventana. */
    static boolean lookingWin(ServerPlayer p, Houses.Win w) {
        Vec3 eye = p.getEyePosition(), dir = p.getLookAngle();
        if (eye.distanceTo(new Vec3(w.cx, w.y + 1, w.cz)) > 48) return false;
        BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(dir.scale(48)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.BLOCK && w.blocks.contains(hit.getBlockPos())) return true;
        double a = dir.x * w.qx + dir.z * w.qz;
        if (Math.abs(a) < 1e-4) return false;
        double i = ((w.cx - eye.x) * w.qx + (w.cz - eye.z) * w.qz) / a;
        if (i <= 0 || i > 48) return false;
        Vec3 c = eye.add(dir.scale(i));
        double f = (c.x - w.cx) * -w.qz + (c.z - w.cz) * w.qx;
        if (Math.abs(f) > 1.02 || c.y < w.y - 0.02 || c.y > w.y + 2.02) return false;
        Vec3 u = eye.add(dir.scale(i - 0.6));
        return i < 0.7 || Houses.sight((ServerLevel) p.level(), eye, u, p);
    }

    /** Ventana (Je()): mientras lo miras golpea el cristal; grietas a 20/50/80 t y a 105 t lo rompe, entra y te persigue 45 s. */
    private static void ventana(St s, ServerPlayer q) {
        if (s.w == null) {
            remove(s);
            return;
        }
        Houses.Win w = s.w;
        if (s.t % 5 == 0) place(s.e, s.vpos, s.vyaw);
        ServerPlayer look = null;
        for (ServerPlayer p : s.level.players()) if (p.isAlive() && !p.isSpectator() && lookingWin(p, w)) {
            look = p;
            break;
        }
        if (look != null) {
            s.mira++;
            s.sinVer = 0;
        } else s.sinVer++;
        s.e.setProp("estado", look != null ? GOLPEA : VENTANA);
        Vec3 wc = new Vec3(w.cx, w.y + 1, w.cz);
        ServerPlayer who = look != null ? look : q;
        if (look != null) {
            if (s.mira % 9 == 4) snd(s.level, "minecraft:block.glass.hit", wc, 0.7f, 0.6f);
            for (int i = 0; i < CRACKS.length; i++) {
                if (s.mira != CRACKS[i]) continue;
                if (s.crack != null && s.crack.isAlive()) s.crack.setProp("grieta", i + 1);
                snd(s.level, "minecraft:block.glass.break", wc, 0.8f, 0.6f + i * 0.1f);
                snd(s.level, "stalker.vendado_huesos", s.e.position(), 0.8f, 0.9f);
                Net.shake(who, 0.4f, 5);
            }
        }
        if (s.mira >= BREAK) {
            for (BlockPos b : w.blocks) if (Houses.isGlass(s.level, b)) s.level.destroyBlock(b, false);
            snd(s.level, "minecraft:block.glass.break", wc, 1f, 0.8f);
            sndTo(who, "stalker.wb_shatter", 1f, 1f);
            if (s.crack != null && s.crack.isAlive()) s.crack.discard();
            s.crack = null;
            double x = w.cx + w.qx * 1.2, z = w.cz + w.qz * 1.2;
            Integer gy = stand(s.level, x, z, w.y + 1, 4, 1);
            place(s.e, new Vec3(x, gy != null ? gy : w.y, z), s.vyaw);
            smoke(s.e);
            bones(s.level, s.e.position());
            chase(s, who, 900);
            return;
        }
        if (s.sinVer >= 2400) remove(s);
    }

    // ------------------------------------------------------------------ huevo / summon y limpieza
    /** Huevo o /summon de una variante con titere: se quita y arranca el evento junto al jugador mas cercano. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity e)) return;
        String id = e.getDefId();
        if (!id.startsWith("vendado_") || e.isScripted() || e.hasFieldProfile()) return;
        ev.setCanceled(true);
        if (ev.loadedFromDisk() || !(ev.getLevel() instanceof ServerLevel sl)) return;
        ServerPlayer near = null;
        double bd = 64 * 64;
        for (ServerPlayer q : sl.players()) {
            double d = q.distanceToSqr(e.position());
            if (d < bd) {
                bd = d;
                near = q;
            }
        }
        if (near == null) return;
        final ServerPlayer p = near;
        sl.getServer().execute(() -> {
            SpawnHelper.lastFail = null;
            if (!start(p, id))
                p.displayClientMessage(Component.literal("\u00a77(" + id + ": " + (SpawnHelper.lastFail != null ? SpawnHelper.lastFail : (Lang.es() ? "no se pudo" : "failed")) + ")"), true);
        });
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        LIST.clear();
        LAST.clear();
        SPEED.clear();
    }

    /** Nivel del overworld (para el programador natural). */
    static boolean overworld(ServerPlayer p) {
        return p.level().dimension() == Level.OVERWORLD;
    }
}
