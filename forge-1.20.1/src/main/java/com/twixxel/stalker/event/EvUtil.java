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
}
