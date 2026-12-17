package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Tanda 80 (7.6.6, P48183-48420): humo negro al aparecer y al desaparecer cualquier stalker, y el 10 % de las apariciones
 * deja oscuridad 5 s con "El esta aqui y no quiere amigar...". Tambien el aura negra (twxGS_Aura / tsin_roar).
 */
public final class Humo {
    private Humo() {
    }

    // aat del addon (sin humo) + titeres que en el mod son partes sueltas
    private static final Set<String> SIN = Set.of("goat_bed", "goat_cama_huevo", "marca_balazo", "charco_sangre", "tejado_grieta",
            "cabra_tejado_huevo", "silent_door_mano", "verity", "vhs", "cassette", "armario_vista", "dk_cara", "stalker_crack1", "stalker_crack2",
            "stalker_bed", "stalker_bedscene", "stalker_puertas_mano", "stalker_puertas_cuerpo", "stalker_miron_cabeza", "goat_mano",
            "goat_mano_larga", "goat_mano_lado", "goat_cabeza", "sueno2_cabeza", "stalker_screamer2", "sueno2_mano", "stalker_sueno2",
            "stalker_ice_crack", "jumpscare");
    // aN + ZO del addon: sin la oscuridad del 10 %
    private static final Set<String> SIN_OSCURO = Set.of("silent_door", "stalker_hole_goat", "stalker_hole", "stalker_watcher", "stalker_watcher2",
            "stalker_observer", "stalker_boybath_ventana", "evilblack");
    private static final Pattern GRANDE = Pattern.compile("goat|evil|hello|diversion|quad|watcher|run\\b|stalker_run$|locust");
    private static final Map<String, Integer> RECIENTE = new HashMap<>();
    private static final Map<UUID, Integer> OSCURO = new HashMap<>();

    /** Gg() del addon: lleva humo negro? */
    public static boolean conHumo(String id) {
        return !(SIN.contains(id) || id.startsWith("mascota") || id.startsWith("twx_tele") || id.startsWith("twx_popup") || id.startsWith("tele")
                || id.startsWith("js_") || id.contains("jumpscare") || id.startsWith("stalker_glass") || id.endsWith("_parte") || id.endsWith("_limb")
                || id.endsWith("_mano") || id.endsWith("_brazo") || id.endsWith("_seg") || id.endsWith("_doblada") || id.contains("_mano_")
                || id.endsWith("_cabeza") || id.startsWith("twx_"));
    }

    private static int now(ServerLevel l) {
        return l.getServer().getTickCount();
    }

    /** XO(): bocanada de humo negro (una por sitio cada 10 ticks). */
    public static void puff(ServerLevel l, Vec3 at, String id) {
        String k = Math.round(at.x) + "|" + Math.round(at.y) + "|" + Math.round(at.z);
        int t = now(l);
        Integer last = RECIENTE.get(k);
        if (last != null && t - last < 10) return;
        RECIENTE.put(k, t);
        if (RECIENTE.size() > 200) RECIENTE.clear();
        double s = GRANDE.matcher(id).find() ? 1.35 : 1;
        double y = at.y;                                        // iat(): sube hasta salir de bloques solidos
        for (int i = 0; i < 16; i++) {
            BlockPos b = BlockPos.containing(at.x, at.y + i, at.z);
            if (l.getBlockState(b).getCollisionShape(l, b).isEmpty()) {
                y = b.getY();
                break;
            }
        }
        l.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, y + 1.3 * s, at.z, (int) (30 * s), 0.35 * s, 1.0 * s, 0.35 * s, 0.015);
        l.sendParticles(ParticleTypes.SQUID_INK, at.x, y + 1.1 * s, at.z, (int) (10 * s), 0.3 * s, 0.8 * s, 0.3 * s, 0.01);
    }

    /** Al aparecer un stalker: humo y, el 10 %, oscuridad "no quiere amigar" a los que estan a 64 bloques. */
    public static void appear(StalkerEntity e) {
        if (!(e.level() instanceof ServerLevel l)) return;
        String id = e.getDefId();
        if (!conHumo(id)) return;
        puff(l, e.position(), id);
        if (SIN_OSCURO.contains(id) || id.startsWith("pelea") || l.random.nextDouble() >= 0.1) return;
        if (com.twixxel.stalker.Config.NO_DARK.get() || GoreFight.active()) return;
        int t = now(l);
        for (Player q : l.players()) {
            if (!(q instanceof ServerPlayer sp) || sp.isCreative() || sp.isSpectator() || !sp.isAlive() || sp.distanceTo(e) > 64) continue;
            Integer last = OSCURO.get(sp.getUUID());
            if (last != null && t - last < 900) continue;
            if (JumpScare.active(sp.getUUID())) continue;
            OSCURO.put(sp.getUUID(), t);
            EvUtil.dark(sp, 100);
            EvUtil.bar(sp, "\u00a7c\u00c9l est\u00e1 aqu\u00ed y no quiere amigar...", "\u00a7cHe is here and doesn't want friends...");
        }
    }

    /** Al desaparecer: humo si hay alguien a 96 bloques. */
    public static void vanish(StalkerEntity e) {
        if (!(e.level() instanceof ServerLevel l) || !conHumo(e.getDefId())) return;
        for (Player q : l.players()) {
            if (Math.hypot(q.getX() - e.getX(), q.getZ() - e.getZ()) < 96) {
                puff(l, e.position(), e.getDefId());
                return;
            }
        }
    }

    /** twxGS_Aura: aura negra (tsin_roar) a 0.45 de la altura de la criatura. */
    public static void aura(StalkerEntity g, double alto) {
        if (!(g.level() instanceof ServerLevel l)) return;
        double y = g.getY() + alto * 0.45;
        l.sendParticles(ParticleTypes.LARGE_SMOKE, g.getX(), y, g.getZ(), 6, 0.5, 1.2, 0.5, 0.01);
        l.sendParticles(ParticleTypes.SQUID_INK, g.getX(), y, g.getZ(), 4, 0.4, 1.0, 0.4, 0.02);
    }

    /** Sonido para los jugadores a r bloques. */
    public static void soundNear(StalkerEntity g, double r, String id, float vol) {
        if (!(g.level() instanceof ServerLevel l)) return;
        for (Player q : l.players())
            if (q instanceof ServerPlayer sp && sp.distanceTo(g) <= r) EvUtil.play(sp, id, vol, 1f);
    }

    /** Temblor para los jugadores a r bloques (horizontal). */
    public static void shakeNear(StalkerEntity g, double r, float amp, int ticks) {
        if (!(g.level() instanceof ServerLevel l)) return;
        for (Player q : l.players())
            if (q instanceof ServerPlayer sp && Math.hypot(sp.getX() - g.getX(), sp.getZ() - g.getZ()) <= r) Net.shake(sp, amp, ticks);
    }
}
