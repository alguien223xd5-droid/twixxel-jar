package com.twixxel.stalker.event;

import com.twixxel.stalker.TwixxelMod;
import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Utilidades chicas para los eventos de la tanda 72 (sonidos, efectos, textos, titeres). */
final class EvUtil {
    private EvUtil() {
    }

    /** Sonido "stalker.*" (con variante de idioma) o "twixxel.*" del mod, o uno de vanilla conocido. */
    static SoundEvent se(String id) {
        if (id.startsWith("twixxel.")) {
            var r = TwixxelMod.SOUND_EVENTS.get(id);
            return r == null ? null : r.get();
        }
        return BedHide.se(id);
    }

    static void play(ServerPlayer p, String id, float vol, float pitch) {
        SoundEvent s = se(id);
        if (s != null && p != null) p.playNotifySound(s, SoundSource.HOSTILE, vol, pitch);
    }

    /** Corta un sonido del mod (todas sus variantes de idioma) para ese jugador. */
    static void stop(ServerPlayer p, String id) {
        if (p == null) return;
        String[] vs = id.startsWith("stalker.") ? TwixxelMod.variants(id) : new String[]{id};
        for (String v : vs) p.connection.send(new ClientboundStopSoundPacket(new ResourceLocation(TwixxelMod.MODID, v), null));
    }

    static void bar(ServerPlayer p, String es, String en) {
        if (p != null) p.displayClientMessage(Component.literal(Lang.es() ? es : en), true);
    }

    static void dark(ServerPlayer p, int ticks) {
        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, ticks, 0, false, false));
    }

    static void blind(ServerPlayer p, int ticks) {
        p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, ticks, 0, false, false));
    }

    static BlockState bs(ServerLevel l, double x, double y, double z) {
        return l.getBlockState(BlockPos.containing(x, y, z));
    }

    /** Hueco: aire o bloque sin colision (flores, antorchas...), sin liquido. */
    static boolean free(ServerLevel l, double x, double y, double z) {
        BlockPos q = BlockPos.containing(x, y, z);
        BlockState s = l.getBlockState(q);
        if (s.isAir()) return true;
        if (!s.getFluidState().isEmpty()) return false;
        return s.getCollisionShape(l, q).isEmpty();
    }

    static double ease(double k) {
        k = Math.max(0, Math.min(1, k));
        return k * k * (3 - 2 * k);
    }

    static Vec3 lerp(Vec3 a, Vec3 b, double k) {
        return new Vec3(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k, a.z + (b.z - a.z) * k);
    }

    static float yawTo(double fx, double fz, double tx, double tz) {
        return (float) (Math.atan2(-(tx - fx), tz - fz) * 180 / Math.PI);
    }

    static void move(StalkerEntity e, Vec3 at, float yaw) {
        e.moveTo(at.x, at.y, at.z, yaw, 0f);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
    }

    /** Jugador mas cercano (64 bl) a una posicion, para los huevos. */
    static ServerPlayer nearest(ServerLevel sl, Vec3 at) {
        ServerPlayer near = null;
        double bd = 64 * 64;
        for (ServerPlayer q : sl.players()) {
            double d = q.distanceToSqr(at);
            if (d < bd && q.isAlive() && !q.isSpectator()) {
                bd = d;
                near = q;
            }
        }
        return near;
    }

    static boolean ok(ServerPlayer p) {
        return p != null && p.isAlive() && !p.isSpectator() && !p.hasDisconnected();
    }

    // ---- Tanda 73 (G5) ----

    /** Bloque con colision y sin liquido (suelo donde pararse). */
    static boolean solid(ServerLevel l, double x, double y, double z) {
        BlockPos q = BlockPos.containing(x, y, z);
        BlockState s = l.getBlockState(q);
        return !s.isAir() && s.getFluidState().isEmpty() && !s.getCollisionShape(l, q).isEmpty();
    }

    /** ii() del addon: altura donde pararse en (x,z), probando 0..up hacia arriba y luego -1..-down; null si no hay. */
    static Integer stand(ServerLevel l, double x, double z, double y, int down, int up) {
        int by = (int) Math.floor(y);
        for (int f = 0; f <= up; f++) if (standAt(l, x, by + f, z)) return by + f;
        for (int f = -1; f >= -down; f--) if (standAt(l, x, by + f, z)) return by + f;
        return null;
    }

    /** Ct() del addon: altura donde pararse cerca de y (0, 1, -1, 2, -2 ... -5). */
    static Integer ground(ServerLevel l, double x, double z, double y) {
        int by = (int) Math.floor(y);
        for (int f : new int[]{0, 1, -1, 2, -2, 3, -3, 4, -4, -5}) if (standAt(l, x, by + f, z)) return by + f;
        return null;
    }

    static boolean standAt(ServerLevel l, double x, int y, double z) {
        return solid(l, x, y - 1, z) && free(l, x, y, z) && free(l, x, y + 1, z);
    }

    /** Linea de vista (bloques visuales) entre dos puntos. */
    static boolean sight(ServerLevel l, Vec3 a, Vec3 b, net.minecraft.world.entity.Entity ctx) {
        return Houses.sight(l, a, b, ctx);
    }

    /** Sonido en una posicion (lo oyen los que estan cerca). id "stalker.*"/"twixxel.*" o un SoundEvent de vanilla. */
    static void at(ServerLevel l, Vec3 pos, String id, float vol, float pitch) {
        SoundEvent s = se(id);
        if (s != null) l.playSound(null, pos.x, pos.y, pos.z, s, SoundSource.HOSTILE, vol, pitch);
    }

    static void at(ServerLevel l, Vec3 pos, SoundEvent s, float vol, float pitch) {
        if (s != null) l.playSound(null, pos.x, pos.y, pos.z, s, SoundSource.HOSTILE, vol, pitch);
    }

    /** Sonido a todos los jugadores de ese nivel a menos de r bloques (horizontal) de pos. */
    static void near(ServerLevel l, Vec3 pos, double r, String id, float vol, float pitch) {
        for (ServerPlayer q : l.players()) if (ok(q) && Math.hypot(q.getX() - pos.x, q.getZ() - pos.z) <= r) play(q, id, vol, pitch);
    }

    /** Humo negro (twixxel:humo_negro_vendado del addon): humo de vanilla en columna. */
    static void smoke(ServerLevel l, Vec3 pos, int n) {
        l.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, pos.x, pos.y + n * 0.25, pos.z, n * 6, 0.3, n * 0.25, 0.3, 0.02);
    }

    /** Rompe bloques (gn() del addon) sin soltar items. */
    static void breakAll(ServerLevel l, java.util.List<BlockPos> list) {
        for (BlockPos b : list) if (!l.getBlockState(b).isAir()) l.destroyBlock(b, false);
    }

    // ---- Tanda 74 (G6) ----

    /** R_() del addon: no te puedes mover ni saltar (solo la camara). Se renueva llamandolo otra vez; unhold lo quita. */
    static void hold(ServerPlayer p, int ticks) {
        if (p == null) return;
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 10, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.JUMP, ticks, 200, false, false));
        p.setSprinting(false);
    }

    /** Qn() del addon: se puede mover otra vez. */
    static void unhold(ServerPlayer p) {
        if (p == null) return;
        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        p.removeEffect(MobEffects.JUMP);
    }

    /** Abre o cierra la puerta (mitad de abajo) sin sonido; true si cambio (lr() del addon). */
    static boolean door(ServerLevel l, BlockPos lower, boolean open) {
        BlockState s = l.getBlockState(lower);
        if (!(s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock)) return false;
        if (s.getValue(net.minecraft.world.level.block.DoorBlock.OPEN) == open) return false;
        BlockPos base = s.getValue(net.minecraft.world.level.block.DoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER ? lower : lower.below();
        BlockState b = l.getBlockState(base);
        if (!(b.getBlock() instanceof net.minecraft.world.level.block.DoorBlock)) return false;
        l.setBlock(base, b.setValue(net.minecraft.world.level.block.DoorBlock.OPEN, open), 10);
        BlockState u = l.getBlockState(base.above());
        if (u.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) l.setBlock(base.above(), u.setValue(net.minecraft.world.level.block.DoorBlock.OPEN, open), 10);
        return true;
    }

    /** Puerta abierta? */
    static boolean doorOpen(ServerLevel l, BlockPos p) {
        BlockState s = l.getBlockState(p);
        return s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock && s.getValue(net.minecraft.world.level.block.DoorBlock.OPEN);
    }

    /** Coloca a un jugador (teletransporte) sin velocidad ni caida. */
    static void place(ServerPlayer p, double x, double y, double z, float yaw, float pitch) {
        p.connection.teleport(x, y, z, yaw, pitch);
        p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        p.fallDistance = 0;
    }

    /** Mirando a ese punto (coseno minimo cos, hasta range bl) y sin bloque solido en medio (el cristal no tapa). */
    static boolean looking(ServerPlayer p, net.minecraft.world.phys.Vec3 target, double cos, double range) {
        net.minecraft.world.phys.Vec3 h = p.getEyePosition(), v = p.getLookAngle(), d = target.subtract(h);
        double len = d.length();
        if (len < 0.3 || len > range) return false;
        if (v.dot(d) / len < cos) return false;
        net.minecraft.world.phys.Vec3 end = h.add(v.scale(Math.max(0.1, len - 0.9)));
        var hit = p.level().clip(new net.minecraft.world.level.ClipContext(h, end, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return true;
        BlockState s = p.level().getBlockState(hit.getBlockPos());
        String id = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()));
        return id.contains("glass") || id.contains("iron_bars") || s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock;
    }
}
