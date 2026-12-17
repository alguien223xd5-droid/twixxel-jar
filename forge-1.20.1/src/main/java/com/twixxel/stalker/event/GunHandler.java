package com.twixxel.stalker.event;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.twixxel.stalker.TwixxelMod;
import com.twixxel.stalker.entity.StalkerEntity;
import com.twixxel.stalker.item.GunItem;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundClearTitlesPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Tanda 79 (G11): armas de la 7.6.6 (main.js P49790-50815 pistola/MP5, P60618 escopeta, P65858 sangre/marcas/caida).
 * - Disparo por rayo IN_base(): bloques hasta 48 bl y un cilindro por entidad (alturas twxAltos, radio 0.75; mobs normales 0.6).
 * - Pistola: cargador 6, 5 de dano, 4 balazos seguidos = aturdido 5 s. MP5: cargador 20, rafagas de 4 (1.6 t), mantener = automatica,
 *   10 de dano, cada balazo cuenta 2. Escopeta: cargador 20, 1 por segundo, 20/7 de dano, a 5.5 bl aturde de un tiro, a 10.5 con 3.
 * - Cada balazo a un stalker: grito (cada 30 t), sangre, marca_balazo pegada al cuerpo mirando al tirador y charco_sangre (30 s, max 40).
 * - Cada aturdimiento (tambien la linterna) sangra 2 s; al 3.o cae: se tira hacia ti, levanta la cabeza, grita y se va con humo.
 */
public class GunHandler {
    static final Random RND = new Random();
    static final int[] CAP = {6, 20, 20};
    static final int XS = 400, KN = 4, KG = 100, VIDA = 600, MAXM = 40;
    static final int C_GRITO = 36, C_ALIENTO = 70, C_FIN = 92;
    static final double RANGE = 48;

    static final class St {
        String mode = "idle";
        int until, slot = -1, mag, t0, k, next, lastUse = -99;
        boolean auto;
    }

    static final class Marca {
        StalkerEntity m, e;
        UUID pid;
        double dy, lat;
        int t;
        boolean congelada;
    }

    static final class Charco {
        StalkerEntity c;
        int t;
    }

    static final class Muere {
        StalkerEntity e;
        int t0;
        UUID pid;
        Vec3 pos;
        String grito;
    }

    static final class Hit {
        Entity e;
        Vec3 P;
        boolean mod;
    }

    private static final Map<UUID, St[]> ST = new HashMap<>();
    private static final Map<UUID, int[]> HITS = new HashMap<>();       // {n, t} (sc del addon)
    private static final Map<UUID, int[]> HITS_ESC = new HashMap<>();   // twxEsc_Hits
    private static final Map<UUID, Integer> SCREAM = new HashMap<>();   // hu: ultimo grito
    private static final Map<UUID, Integer> CUENTA = new HashMap<>();   // aturdimientos
    private static final Map<UUID, Integer> SANGRA = new HashMap<>();   // sangra hasta
    private static final Map<UUID, StalkerEntity> SANGRA_E = new HashMap<>();
    private static final Map<UUID, Muere> MUERE = new HashMap<>();
    private static final List<Marca> MARCAS = new ArrayList<>();
    private static final List<Charco> CHARCOS = new ArrayList<>();
    private static final List<Object[]> LATER = new ArrayList<>();       // {tick, Runnable}
    private static final Set<UUID> MP5_SND = new HashSet<>();
    private static boolean spawning = false;
    private static MinecraftServer server;

    private static Map<String, Double> ALTOS;
    private static Map<String, String> GRITOS;
    private static Set<String> EXCL;
    private static List<String> EXCL_PRE;

    private static void load() {
        if (ALTOS != null) return;
        ALTOS = new HashMap<>();
        GRITOS = new HashMap<>();
        EXCL = new HashSet<>();
        EXCL_PRE = new ArrayList<>();
        try (var in = GunHandler.class.getResourceAsStream("/data/twixxel/armas.json")) {
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var en : o.getAsJsonObject("altos").entrySet()) ALTOS.put(en.getKey(), en.getValue().getAsDouble());
            for (var en : o.getAsJsonObject("gritos").entrySet()) GRITOS.put(en.getKey(), en.getValue().getAsString());
            for (var el : o.getAsJsonArray("excl")) EXCL.add(el.getAsString());
            for (var el : o.getAsJsonArray("exclPre")) EXCL_PRE.add(el.getAsString());
        } catch (Exception ex) {
            TwixxelMod.LOGGER.warn("No se pudo leer armas.json: {}", ex.toString());
        }
    }

    private static int now() {
        return server != null ? server.getTickCount() : 0;
    }

    private static St st(ServerPlayer p, int kind) {
        St[] a = ST.computeIfAbsent(p.getUUID(), k -> new St[3]);
        if (a[kind] == null) a[kind] = new St();
        return a[kind];
    }

    private static boolean es() {
        return Lang.es();
    }

    // ------------------------------------------------------------------ inventario

    private static Item ammoOf(int kind) {
        return ForgeRegistries.ITEMS.getValue(new ResourceLocation(TwixxelMod.MODID, kind == GunItem.ESCOPETA ? "bala_escopeta" : "bala"));
    }

    /** xu() / twxEsc_Res(): balas en el inventario. */
    static int reserve(ServerPlayer p, int kind) {
        Item a = ammoOf(kind);
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && s.getItem() == a) n += s.getCount();
        }
        return n;
    }

    /** wN() / twxEsc_Usa(): saca hasta n balas. */
    static int take(ServerPlayer p, int kind, int n) {
        Item a = ammoOf(kind);
        int got = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && got < n; i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty() || s.getItem() != a) continue;
            int k = Math.min(s.getCount(), n - got);
            got += k;
            s.shrink(k);
        }
        if (got > 0) inv.setChanged();
        return got;
    }

    private static ItemStack gunAt(ServerPlayer p, int slot, int kind) {
        if (slot < 0 || slot >= p.getInventory().getContainerSize()) return ItemStack.EMPTY;
        ItemStack s = p.getInventory().getItem(slot);
        return s.getItem() instanceof GunItem g && g.kind == kind ? s : ItemStack.EMPTY;
    }

    /** Kr(): guarda el cargador (y si recarga) en el arma. */
    private static void setMag(ItemStack s, int mag, boolean rel) {
        if (s.isEmpty()) return;
        CompoundTag t = s.getOrCreateTag();
        t.putInt("twx_cargador", mag);
        if (rel) t.putBoolean("twx_rel", true);
        else t.remove("twx_rel");
    }

    // ------------------------------------------------------------------ sonidos y efectos

    private static SoundEvent snd(String id) {
        switch (id) {
            case "random.click": return SoundEvents.UI_BUTTON_CLICK.get();
            case "random.fizz": return SoundEvents.FIRE_EXTINGUISH;
            case "damage.fallbig": return SoundEvents.PLAYER_BIG_FALL;
            case "mob.slime.big": return SoundEvents.SLIME_SQUISH;
            default:
        }
        if (id.startsWith("twx.")) {
            var r = TwixxelMod.SOUND_EVENTS.get(id);
            return r == null ? null : r.get();
        }
        return BedHide.se(id);
    }

    static void at(ServerLevel l, Vec3 p, String id, float vol, float pitch) {
        SoundEvent s = snd(id);
        if (s != null) l.playSound(null, p.x, p.y, p.z, s, SoundSource.PLAYERS, vol, pitch);
    }

    private static void later(int ticks, Runnable r) {
        LATER.add(new Object[]{now() + ticks, r});
    }

    private static void smokeAt(ServerPlayer p, double dist) {
        Vec3 h = p.getEyePosition(), v = p.getViewVector(1f);
        ((ServerLevel) p.level()).sendParticles(ParticleTypes.SMOKE, h.x + v.x * dist, h.y - 0.25 + v.y * dist, h.z + v.z * dist, 2, 0.02, 0.02, 0.02, 0.01);
    }

    private static void crit(ServerLevel l, Vec3 P, int n, double spread) {
        l.sendParticles(ParticleTypes.CRIT, P.x, P.y, P.z, 4 * n, spread, spread, spread, 0.2);
    }

    private static void bar(ServerPlayer p, String es, String en) {
        p.displayClientMessage(Component.literal(es() ? es : en), true);
    }

    // ------------------------------------------------------------------ rayo

    /** Gg() + aat del addon: los que no reciben balazos (titeres de escena, partes, marcas...). */
    static boolean hittable(StalkerEntity s) {
        load();
        String id = s.getDefId();
        if (EXCL.contains(id) || id.contains("jumpscare")) return false;
        for (String p : EXCL_PRE) if (id.startsWith(p)) return false;
        return true;
    }

    /** IN_base(): primera entidad que corta el rayo antes que un bloque. */
    static Hit ray(ServerPlayer p) {
        load();
        ServerLevel l = (ServerLevel) p.level();
        Vec3 n = p.getEyePosition(), o = p.getViewVector(1f);
        double r = RANGE;
        BlockHitResult bh = l.clip(new ClipContext(n, n.add(o.scale(RANGE)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (bh.getType() == HitResult.Type.BLOCK) r = bh.getLocation().distanceTo(n);
        Hit best = null;
        double bi = Double.MAX_VALUE;
        double c = o.x * o.x + o.z * o.z;
        AABB box = new AABB(n, n.add(o.scale(r))).inflate(1.5, 13, 1.5);
        for (Entity s : l.getEntities(p, box, x -> x.isAlive() && !x.isSpectator())) {
            boolean f = s instanceof StalkerEntity;
            if (f && !hittable((StalkerEntity) s)) continue;
            if (!f && !(s instanceof LivingEntity)) continue;
            Vec3 u = s.position();
            double d = 2.8, y = 0.75;
            if (f) {
                String id = ((StalkerEntity) s).getDefId();
                if (id.equals("stalker_boybath")) d = 3.4;
                else if (id.equals("stalker_sufrimiento")) d = 5;
                else if (id.equals("estrella_ojo")) d = 3.8;
                else if (id.equals("run_poste")) d = 5.5;
                Double a = ALTOS.get(id);
                if (a != null) d = a;
            } else {
                d = Math.max(0.5, s.getEyeY() - u.y + 0.35);
                y = Math.max(0.6, s.getBbWidth() / 2 + 0.1);
            }
            double m;
            if (c < 1e-4) m = Math.hypot(u.x - n.x, u.z - n.z) < y ? Math.abs(u.y + d / 2 - n.y) : -1;
            else m = ((u.x - n.x) * o.x + (u.z - n.z) * o.z) / c;
            if (m <= 0 || m > r || m >= bi) continue;
            Vec3 P = new Vec3(n.x + o.x * m, n.y + o.y * m, n.z + o.z * m);
            if (Math.hypot(P.x - u.x, P.z - u.z) > y || P.y < u.y - 0.2 || P.y > u.y + d + 0.3) continue;
            Hit h = new Hit();
            h.e = s;
            h.P = P;
            h.mod = f;
            best = h;
            bi = m;
        }
        if (best == null && bh.getType() == HitResult.Type.BLOCK) {     // polvo del bloque (el addon no hace nada aqui)
            BlockState bs = l.getBlockState(bh.getBlockPos());
            if (!bs.isAir()) {
                Vec3 q = bh.getLocation();
                l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, bs), q.x, q.y, q.z, 4, 0.05, 0.05, 0.05, 0.05);
            }
        }
        return best;
    }

    /** IN(): rayo + sangre y marca si es un stalker (__twxSangreGolpe). */
    static Hit shoot(ServerPlayer p) {
        Hit h = ray(p);
        if (h != null && h.mod) {
            try {
                sangreGolpe(p, h);
            } catch (Exception ex) {
                TwixxelMod.LOGGER.debug("sangreGolpe: {}", ex.toString());
            }
        }
        return h;
    }

    /** git() / twxEsc_Dano(): dano a un mob normal (sin los ticks de invulnerabilidad, para la rafaga). */
    static void damage(Entity t, ServerPlayer p, float amount) {
        if (!(t instanceof LivingEntity le)) return;
        le.invulnerableTime = 0;
        le.hurt(p.damageSources().playerAttack(p), amount);
    }

    /** bN(): grito del stalker. */
    static String scream(String defId) {
        load();
        String g = GRITOS.get(defId);
        if (g != null) return g;
        if (defId.equals("stalker_screamer") || defId.equals("stalker_miron") || defId.equals("stalker_ignore")) return "stalker.gritante_grito";
        return JumpScare.screamOf(defId);
    }

    private static void screamHit(ServerLevel l, StalkerEntity e, String s, int now, float vol, float pitch, boolean force) {
        if (s == null) return;
        Integer last = SCREAM.get(e.getUUID());
        if (!force && last != null && now - last < 30) return;
        SCREAM.put(e.getUUID(), now);
        SoundEvent se = BedHide.se(s);
        if (se != null) l.playSound(null, e.getX(), e.getY(), e.getZ(), se, SoundSource.HOSTILE, vol, pitch);
    }

    /** Aturde 5 s (Ot.stun + aturdido + lentitud del addon). */
    static void aturde(ServerPlayer p, StalkerEntity e, String s) {
        ServerLevel l = (ServerLevel) e.level();
        int now = now();
        HITS.remove(e.getUUID());
        HITS_ESC.remove(e.getUUID());
        e.stun(KG);
        at(l, e.position(), "random.fizz", 1f, 0.6f);
        screamHit(l, e, s, now, 2.2f, 1f, true);
        bar(p, "§e¡Aturdido por 5 segundos!", "§eStunned for 5 seconds!");
    }

    /** lit()/_it(): balazo a un stalker con la pistola (add 1) o la MP5 (add 2). */
    private static void stalkerHit(ServerPlayer p, StalkerEntity e, int add) {
        ServerLevel l = (ServerLevel) e.level();
        int now = now();
        String s = scream(e.getDefId());
        screamHit(l, e, s, now, 2f, 1.05f, false);
        if (e.isStunned()) return;
        int[] c = HITS.get(e.getUUID());
        if (c == null || now - c[1] > XS) c = new int[]{0, now};
        c[0] += add;
        c[1] = now;
        HITS.put(e.getUUID(), c);
        if (c[0] >= KN) aturde(p, e, s);
    }

    // ------------------------------------------------------------------ usar

    /** itemUse del addon (clic derecho; mantener lo repite cada 4 t). */
    public static void use(ServerPlayer p, ItemStack stack, int kind) {
        try {
            if (kind == GunItem.PISTOLA) usePistola(p, stack);
            else if (kind == GunItem.MP5) useMp5(p, stack);
            else useEscopeta(p, stack);
        } catch (Exception ex) {
            TwixxelMod.LOGGER.warn("Arma: {}", ex.toString());
        }
    }

    private static void click(ServerPlayer p) {
        at((ServerLevel) p.level(), p.position(), "random.click", 1f, 1.6f);
    }

    // ---- pistola

    private static void usePistola(ServerPlayer p, ItemStack stack) {
        St o = st(p, GunItem.PISTOLA);
        if (!o.mode.equals("idle")) return;
        int slot = p.getInventory().selected, a = GunItem.mag(stack);
        if (a > 0) {
            firePistola(p, slot, stack, a);
            return;
        }
        if (reserve(p, GunItem.PISTOLA) > 0) {
            reloadPistola(p, slot, stack, a);
            return;
        }
        click(p);
    }

    private static void firePistola(ServerPlayer p, int slot, ItemStack stack, int a) {
        St o = st(p, GunItem.PISTOLA);
        ServerLevel l = (ServerLevel) p.level();
        o.mode = "fire";
        o.until = now() + 5;
        o.slot = slot;
        o.mag = a - 1;
        setMag(stack, o.mag, false);
        at(l, p.position(), "twx.pistola_disparo", 2.5f, 0.95f + RND.nextFloat() * 0.1f);
        Net.shake(p, 0.12f, 3);
        smokeAt(p, 1.1);
        Hit h = shoot(p);
        if (h == null) return;
        crit(l, h.P, 1, 0.05);
        if (!h.mod) {
            damage(h.e, p, 5);
            return;
        }
        stalkerHit(p, (StalkerEntity) h.e, 1);
    }

    private static void reloadPistola(ServerPlayer p, int slot, ItemStack stack, int a) {
        St o = st(p, GunItem.PISTOLA);
        o.mode = "rel";
        o.until = now() + 30;
        o.slot = slot;
        o.mag = a;
        setMag(stack, a, true);
        ServerLevel l = (ServerLevel) p.level();
        at(l, p.position(), "random.click", 0.8f, 0.7f);
        later(21, () -> at(l, p.position(), "random.click", 0.9f, 1.2f));
        later(25, () -> at(l, p.position(), "random.click", 1f, 0.9f));
    }

    private static void tickPistola(ServerPlayer p, int now) {
        St[] arr = ST.get(p.getUUID());
        St n = arr == null ? null : arr[GunItem.PISTOLA];
        if (n != null && !n.mode.equals("idle") && now >= n.until) {
            ItemStack s = gunAt(p, n.slot, GunItem.PISTOLA);
            if (n.mode.equals("fire")) n.mode = "idle";
            else {
                n.mode = "idle";
                if (!s.isEmpty()) setMag(s, n.mag + take(p, GunItem.PISTOLA, CAP[0] - n.mag), false);
            }
        }
        ItemStack a = p.getMainHandItem();
        if (!(a.getItem() instanceof GunItem g) || g.kind != GunItem.PISTOLA) return;
        St i = st(p, GunItem.PISTOLA);
        int c = GunItem.mag(a);
        if (i.mode.equals("idle") && GunItem.reloading(a)) setMag(a, c, false);       // recarga cortada (cambio de ranura)
        if (i.mode.equals("idle") && c == 0 && reserve(p, GunItem.PISTOLA) > 0) reloadPistola(p, p.getInventory().selected, a, c);
    }

    // ---- MP5

    private static void rafaga(ServerPlayer p, boolean on) {
        if (on) {
            at((ServerLevel) p.level(), p.position(), "twx.mp5_rafaga", 2.3f, 1f);
            MP5_SND.add(p.getUUID());
            return;
        }
        if (!MP5_SND.remove(p.getUUID())) return;
        var pk = new ClientboundStopSoundPacket(new ResourceLocation(TwixxelMod.MODID, "twx.mp5_rafaga"), null);
        for (ServerPlayer q : ((ServerLevel) p.level()).players()) if (q.distanceTo(p) <= 64) q.connection.send(pk);
    }

    /** PN(): tocar = rafaga de 4; si el uso se repite (boton apretado) pasa a automatica. */
    private static void useMp5(ServerPlayer p, ItemStack stack) {
        St o = st(p, GunItem.MP5);
        int now = now();
        boolean held = now - o.lastUse <= 6;
        o.lastUse = now;
        if (!o.mode.equals("idle")) {
            if (o.mode.equals("fire")) o.auto = true;
            return;
        }
        int slot = p.getInventory().selected, a = GunItem.mag(stack);
        if (a <= 0) {
            if (reserve(p, GunItem.MP5) > 0) reloadMp5(p, slot, stack, a);
            else click(p);
            return;
        }
        o.mode = "fire";
        o.slot = slot;
        o.mag = a;
        o.auto = held;
        o.t0 = now;
        o.k = 0;
        rafaga(p, true);
        burst(p, o, stack);
    }

    /** DN(): los tiros que tocan en este tick (uno cada 1.6 t). */
    private static void burst(ServerPlayer p, St e, ItemStack stack) {
        int now = now();
        while (e.mag > 0 && now >= e.t0 + Math.round(e.k * 1.6) && !(!e.auto && e.k >= KN)) {
            if (e.k > 0 && e.k % 50 == 0) {
                rafaga(p, false);
                rafaga(p, true);
            }
            e.k++;
            e.mag--;
            shotMp5(p);
        }
        setMag(stack, e.mag, false);
    }

    /** CN(): fin de la rafaga. */
    private static void stopMp5(ServerPlayer p, St e) {
        e.mode = "idle";
        e.auto = false;
        rafaga(p, false);
        setMag(gunAt(p, e.slot, GunItem.MP5), e.mag, false);
    }

    private static void shotMp5(ServerPlayer p) {
        ServerLevel l = (ServerLevel) p.level();
        Net.shake(p, 0.08f, 2);
        smokeAt(p, 1.3);
        Hit h = shoot(p);
        if (h == null) return;
        crit(l, h.P, 1, 0.05);
        if (!h.mod) {
            damage(h.e, p, 10);
            return;
        }
        stalkerHit(p, (StalkerEntity) h.e, 2);
    }

    private static void reloadMp5(ServerPlayer p, int slot, ItemStack stack, int a) {
        St o = st(p, GunItem.MP5);
        o.mode = "rel";
        o.until = now() + 40;
        o.slot = slot;
        o.mag = a;
        o.t0 = 0;
        o.k = 0;
        setMag(stack, a, true);
        ServerLevel l = (ServerLevel) p.level();
        at(l, p.position(), "random.click", 0.8f, 0.6f);
        later(24, () -> at(l, p.position(), "random.click", 0.9f, 1.1f));
        later(31, () -> at(l, p.position(), "random.click", 1f, 0.8f));
    }

    private static void tickMp5(ServerPlayer p, int now) {
        St[] arr = ST.get(p.getUUID());
        St n = arr == null ? null : arr[GunItem.MP5];
        if (n != null && n.mode.equals("fire")) {
            ItemStack s = gunAt(p, n.slot, GunItem.MP5);
            if (s.isEmpty() || p.getInventory().selected != n.slot) stopMp5(p, n);
            else {
                if (n.auto && now - n.lastUse > 6) n.auto = false;      // solto el boton
                burst(p, n, s);
                if (n.mag <= 0 || (!n.auto && n.k >= KN)) {
                    boolean empty = n.mag <= 0;
                    stopMp5(p, n);
                    if (empty && reserve(p, GunItem.MP5) > 0) reloadMp5(p, n.slot, s, 0);
                }
            }
        } else if (n != null && n.mode.equals("rel") && now >= n.until) {
            n.mode = "idle";
            ItemStack s = gunAt(p, n.slot, GunItem.MP5);
            if (!s.isEmpty()) setMag(s, n.mag + take(p, GunItem.MP5, CAP[1] - n.mag), false);
        }
        ItemStack a = p.getMainHandItem();
        if (!(a.getItem() instanceof GunItem g) || g.kind != GunItem.MP5) return;
        St i = st(p, GunItem.MP5);
        int c = i.mode.equals("idle") ? GunItem.mag(a) : i.mag;
        if (i.mode.equals("idle") && GunItem.reloading(a)) setMag(a, c, false);
        if (i.mode.equals("idle") && c == 0 && reserve(p, GunItem.MP5) > 0) reloadMp5(p, p.getInventory().selected, a, c);
    }

    // ---- escopeta

    private static void useEscopeta(ServerPlayer p, ItemStack stack) {
        St n = st(p, GunItem.ESCOPETA);
        int now = now();
        if (n.mode.equals("rel") || now < n.next) return;
        int r = p.getInventory().selected, a = GunItem.mag(stack);
        if (a <= 0) {
            if (reserve(p, GunItem.ESCOPETA) > 0) reloadEscopeta(p, r, stack, 0);
            else click(p);
            return;
        }
        fireEscopeta(p, r, stack, a);
    }

    private static void reloadEscopeta(ServerPlayer p, int slot, ItemStack stack, int a) {
        St o = st(p, GunItem.ESCOPETA);
        o.mode = "rel";
        o.slot = slot;
        o.mag = a;
        o.until = now() + 50;
        setMag(stack, a, true);
        ServerLevel l = (ServerLevel) p.level();
        at(l, p.position(), "twx.escopeta_recarga", 1.5f, 1f);
        later(40, () -> at(l, p.position(), "twx.escopeta_recarga", 1.5f, 1f));
    }

    private static void fireEscopeta(ServerPlayer p, int slot, ItemStack stack, int a) {
        int o = now();
        ServerLevel l = (ServerLevel) p.level();
        St s = st(p, GunItem.ESCOPETA);
        s.mode = "fire";
        s.slot = slot;
        s.mag = a - 1;
        s.until = o + 15;
        s.next = o + 20;
        setMag(stack, s.mag, false);
        at(l, p.position(), "twx.escopeta_disparo", 2.5f, 1f);
        Net.shake(p, 0.3f, 4);
        for (int u = 0; u < 3; u++) smokeAt(p, 1.2 + u * 0.3);
        Hit i = shoot(p);
        if (i == null) return;
        double d = i.P.distanceTo(p.getEyePosition());
        crit(l, i.P, 4, 0.3);
        if (!i.mod) {
            damage(i.e, p, d <= 5.5 ? 20 : 7);
            return;
        }
        StalkerEntity c = (StalkerEntity) i.e;
        String f = scream(c.getDefId());
        screamHit(l, c, f, o, 2f, 1.05f, false);
        if (c.isStunned()) return;
        if (d <= 5.5) {
            aturde(p, c, f);
            return;
        }
        if (d > 10.5) return;
        int[] u = HITS_ESC.get(c.getUUID());
        if (u == null || o - u[1] > XS) u = new int[]{0, o};
        u[0]++;
        u[1] = o;
        HITS_ESC.put(c.getUUID(), u);
        if (u[0] >= 3) aturde(p, c, f);
        else p.displayClientMessage(Component.literal("§7" + u[0] + "/3"), true);
    }

    private static void tickEscopeta(ServerPlayer p, int t) {
        St[] arr = ST.get(p.getUUID());
        St o = arr == null ? null : arr[GunItem.ESCOPETA];
        if (o != null && !o.mode.equals("idle") && t >= o.until) {
            ItemStack s = gunAt(p, o.slot, GunItem.ESCOPETA);
            if (o.mode.equals("fire")) o.mode = "idle";
            else {
                o.mode = "idle";
                if (!s.isEmpty()) setMag(s, o.mag + take(p, GunItem.ESCOPETA, CAP[2] - o.mag), false);
            }
        }
        ItemStack a = p.getMainHandItem();
        if (!(a.getItem() instanceof GunItem g) || g.kind != GunItem.ESCOPETA) {
            if (o != null && !o.mode.equals("idle")) {
                ItemStack s = gunAt(p, o.slot, GunItem.ESCOPETA);
                setMag(s, o.mag, false);
                o.mode = "idle";
            }
            return;
        }
        St i = st(p, GunItem.ESCOPETA);
        int r = p.getInventory().selected;
        if (!i.mode.equals("idle") && i.slot != r) {
            setMag(gunAt(p, i.slot, GunItem.ESCOPETA), i.mag, false);
            i.mode = "idle";
        }
        int c = i.mode.equals("idle") ? GunItem.mag(a) : i.mag;
        if (i.mode.equals("idle") && GunItem.reloading(a)) setMag(a, c, false);
        if (i.mode.equals("idle") && c == 0 && reserve(p, GunItem.ESCOPETA) > 0 && t >= i.next) reloadEscopeta(p, r, a, 0);
    }

    // ------------------------------------------------------------------ sangre, marcas y charcos

    private static StalkerEntity spawnMarker(ServerLevel l, String id, Vec3 at, float yaw) {
        spawning = true;
        try {
            return SpawnHelper.createScripted(l, id, at, yaw);
        } finally {
            spawning = false;
        }
    }

    private static void part(ServerLevel l, String kind, Vec3 p) {
        if (kind.equals("golpe")) GoreFight.blood(l, "salpica", p, Vec3.ZERO, 0.5);
        else GoreFight.blood(l, "chorro", p, new Vec3(0, 0.3, 0), 0.6);
    }

    /** __twxSangreGolpe(): sangre, marca de balazo pegada al stalker y charco debajo. */
    static void sangreGolpe(ServerPlayer pl, Hit hit) {
        StalkerEntity e = (StalkerEntity) hit.e;
        ServerLevel dim = (ServerLevel) e.level();
        Vec3 P = hit.P;
        int now = now();
        part(dim, "golpe", P);
        part(dim, "golpe", P.add(0, 0.3, 0));
        crit(dim, P, 1, 0.25);
        at(dim, P, "mob.slime.big", 0.8f, 0.6f);
        Vec3 L = e.position(), eye = pl.getEyePosition();
        double fx = eye.x - L.x, fz = eye.z - L.z, fl = Math.hypot(fx, fz);
        if (fl < 1e-6) fl = 1;
        fx /= fl;
        fz /= fl;
        double rx = -fz, rz = fx, lat = (P.x - L.x) * rx + (P.z - L.z) * rz;
        StalkerEntity m = spawnMarker(dim, "marca_balazo", P, EvUtil.yawTo(P.x, P.z, eye.x, eye.z));
        if (m != null) {
            Marca o = new Marca();
            o.m = m;
            o.e = e;
            o.pid = pl.getUUID();
            o.dy = P.y - L.y;
            o.lat = Math.max(-0.6, Math.min(0.6, lat));
            o.t = now;
            MARCAS.add(o);
            while (MARCAS.size() > MAXM) {
                Marca x = MARCAS.remove(0);
                if (x.m.isAlive()) x.m.discard();
            }
        }
        charco(dim, P, e.getY());
    }

    /** twxSB_Charco(): charco en el suelo bajo P (tam 2-7, gira al azar). */
    static void charco(ServerLevel dim, Vec3 P, double feetY) {
        Integer gy = EvUtil.ground(dim, P.x, P.z, P.y);
        if (gy == null) gy = EvUtil.ground(dim, P.x, P.z, feetY);
        if (gy == null || P.y - gy >= 8) return;
        Vec3 cp = new Vec3(P.x + (RND.nextDouble() - 0.5) * 0.8, gy + 0.03, P.z + (RND.nextDouble() - 0.5) * 0.8);
        StalkerEntity c = spawnMarker(dim, "charco_sangre", cp, RND.nextFloat() * 360f);
        if (c == null) return;
        c.setProp("tam", 2 + RND.nextInt(6));
        Charco o = new Charco();
        o.c = c;
        o.t = now();
        CHARCOS.add(o);
        while (CHARCOS.size() > MAXM) {
            Charco x = CHARCOS.remove(0);
            if (x.c.isAlive()) x.c.discard();
        }
    }

    /** Lo llama StalkerEntity.stun() cuando un stalker queda aturdido (balas, linterna...): sangra 2 s y al 3.o cae. */
    public static void onStun(StalkerEntity e) {
        try {
            UUID id = e.getUUID();
            if (MUERE.containsKey(id)) return;
            SANGRA.put(id, now() + 40);
            SANGRA_E.put(id, e);
            int n = CUENTA.getOrDefault(id, 0) + 1;
            CUENTA.put(id, n);
            if (n >= 3) later(0, () -> {        // como el addon: la caida se ve en el intervalo (despues del grito del aturdido)
                if (e.isAlive() && !MUERE.containsKey(id)) caer(e);
            });
        } catch (Exception ex) {
            TwixxelMod.LOGGER.warn("Caida: {}", ex.toString());
        }
    }

    private static List<ServerPlayer> cerca(ServerLevel l, Vec3 pos, double r) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer q : l.players()) if (Math.hypot(q.getX() - pos.x, q.getZ() - pos.z) <= r) out.add(q);
        return out;
    }

    private static void stopAll(ServerPlayer q) {
        q.connection.send(new ClientboundStopSoundPacket(null, null));
    }

    private static void mira(StalkerEntity e, Player pl) {
        float yaw = EvUtil.yawTo(e.getX(), e.getZ(), pl.getX(), pl.getZ());
        e.setYRot(yaw);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
    }

    /** twxSB_Caer(): se cae hacia ti con mucha sangre (al 3.er aturdimiento). */
    static void caer(StalkerEntity e) {
        ServerLevel dim = (ServerLevel) e.level();
        int now = now();
        Vec3 L = e.position();
        ServerPlayer pl = null;
        double bd = 1e9;
        for (ServerPlayer q : cerca(dim, L, 96)) {
            double d = Math.hypot(q.getX() - L.x, q.getZ() - L.z);
            if (d < bd) {
                bd = d;
                pl = q;
            }
        }
        String gr = scream(e.getDefId());
        if (gr == null) gr = "stalker.run_grito";
        Muere m = new Muere();
        m.e = e;
        m.t0 = now;
        m.pid = pl != null ? pl.getUUID() : null;
        m.pos = L;
        m.grito = gr;
        MUERE.put(e.getUUID(), m);
        CUENTA.remove(e.getUUID());
        for (Iterator<Marca> it = MARCAS.iterator(); it.hasNext(); ) {
            Marca o = it.next();
            if (o.e == e) {
                if (o.m.isAlive()) o.m.discard();
                it.remove();
            }
        }
        e.freezeFor(C_FIN + 20);
        e.setProp("aturdido", 0);
        e.setProp("caido", 1);
        if (pl != null) mira(e, pl);
        for (ServerPlayer q : cerca(dim, L, 96)) {        // para la musica y todo
            stopAll(q);
            q.connection.send(new ClientboundClearTitlesPacket(true));
            Net.title(q, "", 1);
            Net.shake(q, 0.5f, 12);
        }
        later(10, () -> {
            at(dim, L, "damage.fallbig", 2f, 0.6f);
            at(dim, L, "mob.slime.big", 1.5f, 0.5f);
        });
        for (double y : new double[]{0.5, 1.2, 2, 2.8, 3.6}) part(dim, "golpe", L.add(0, y, 0));
        part(dim, "chorro", L.add(0, 1, 0));
        double fx = 0, fz = 1;
        if (pl != null) {
            fx = pl.getX() - L.x;
            fz = pl.getZ() - L.z;
            double l = Math.hypot(fx, fz);
            if (l < 1e-6) l = 1;
            fx /= l;
            fz /= l;
        }
        for (int i = 0; i < 8; i++) {
            double k = RND.nextDouble() * 4, s = (RND.nextDouble() - 0.5) * 2.2;
            charco(dim, new Vec3(L.x + fx * k - fz * s, L.y + 1, L.z + fz * k + fx * s), L.y);
        }
    }

    /** twxSB_MuereTick(): tirado mirandote; grita a los 36 t, ultimo aliento a los 70 y se va con humo a los 92. */
    private static void muereTick(int now) {
        for (Iterator<Muere> it = MUERE.values().iterator(); it.hasNext(); ) {
            Muere m = it.next();
            StalkerEntity e = m.e;
            if (e == null || !e.isAlive()) {
                it.remove();
                continue;
            }
            int t = now - m.t0;
            ServerLevel dim = (ServerLevel) e.level();
            Vec3 L = m.pos;
            e.freezeFor(20);
            e.setProp("aturdido", 0);
            e.setProp("caido", 1);
            if (e.position().distanceTo(L) > 0.05) e.moveTo(L.x, L.y, L.z, e.getYRot(), 0f);
            ServerPlayer pl = m.pid != null ? server.getPlayerList().getPlayer(m.pid) : null;
            if (pl != null && pl.level() == dim && t % 2 == 0) mira(e, pl);
            if (t % 5 == 0) part(dim, "golpe", L.add(0, 0.4, 0));
            if (t == C_GRITO) {
                boolean esRun = m.grito.equals("stalker.run_grito");
                SoundEvent se = BedHide.se(m.grito);
                if (se != null) dim.playSound(null, L.x, L.y, L.z, se, SoundSource.HOSTILE, 3f, esRun ? 0.85f : 1f);
                if (esRun && se != null) dim.playSound(null, L.x, L.y, L.z, se, SoundSource.HOSTILE, 2.5f, 0.75f);
                part(dim, "chorro", L.add(0, 0.6, 0));
                for (ServerPlayer q : cerca(dim, L, 48)) Net.shake(q, 0.4f, 24);
            }
            if (t == C_ALIENTO && m.grito.equals("stalker.run_grito")) {
                SoundEvent se = BedHide.se(m.grito);
                if (se != null) dim.playSound(null, L.x, L.y, L.z, se, SoundSource.HOSTILE, 1.2f, 0.45f);
            }
            if (t >= C_FIN) {
                it.remove();
                dim.sendParticles(ParticleTypes.LARGE_SMOKE, L.x, L.y + 0.6, L.z, 30, 0.4, 0.6, 0.4, 0.02);
                List<ServerPlayer> qs = cerca(dim, L, 96);
                for (ServerPlayer q : qs) {
                    stopAll(q);
                    q.displayClientMessage(Component.empty(), true);
                    q.connection.send(new ClientboundClearTitlesPacket(true));
                    q.removeEffect(MobEffects.DARKNESS);
                }
                SANGRA.remove(e.getUUID());
                SANGRA_E.remove(e.getUUID());
                e.silence();
                e.discard();
                later(5, () -> {
                    for (ServerPlayer q : qs) if (!q.hasDisconnected()) stopAll(q);
                });
            }
        }
    }

    /** Las marcas siguen al stalker (quietas mientras esta aturdido) y todo se borra a los 30 s. */
    private static void marcasTick(int now) {
        for (Iterator<Marca> it = MARCAS.iterator(); it.hasNext(); ) {
            Marca o = it.next();
            if (!o.m.isAlive() || !o.e.isAlive() || now - o.t >= VIDA || o.m.level() != o.e.level()) {
                if (o.m.isAlive()) o.m.discard();
                it.remove();
                continue;
            }
            if (o.e.isStunned()) {
                o.congelada = true;
                continue;
            }
            if (o.congelada) {
                o.congelada = false;
                o.dy = o.m.getY() - o.e.getY();
            }
            Vec3 L = o.e.position();
            double fx = 0, fz = 1;
            ServerPlayer pl = server.getPlayerList().getPlayer(o.pid);
            if (pl != null && pl.level() == o.e.level()) {
                Vec3 ey = pl.getEyePosition();
                fx = ey.x - L.x;
                fz = ey.z - L.z;
                double fl = Math.hypot(fx, fz);
                if (fl < 1e-6) fl = 1;
                fx /= fl;
                fz /= fl;
            }
            Vec3 at = new Vec3(L.x + fx * 0.12 - fz * o.lat, L.y + o.dy, L.z + fz * 0.12 + fx * o.lat);
            EvUtil.move(o.m, at, EvUtil.yawTo(at.x, at.z, at.x + fx, at.z + fz));
        }
        for (Iterator<Charco> it = CHARCOS.iterator(); it.hasNext(); ) {
            Charco o = it.next();
            if (!o.c.isAlive() || now - o.t >= VIDA) {
                if (o.c.isAlive()) o.c.discard();
                it.remove();
            }
        }
        // sangra 2 s al quedar aturdido
        for (Iterator<Map.Entry<UUID, Integer>> it = SANGRA.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            int hasta = en.getValue();
            StalkerEntity e = SANGRA_E.get(en.getKey());
            if (now > hasta || e == null || !e.isAlive()) {
                it.remove();
                SANGRA_E.remove(en.getKey());
                continue;
            }
            if ((now - hasta) % 8 != 0) continue;
            double y = e.getDefId().contains("run") ? 4.2 : 2;
            Vec3 L = e.position();
            if ((now - hasta) % 40 == 0) part((ServerLevel) e.level(), "chorro", L.add(0, y, 0));
            part((ServerLevel) e.level(), "golpe", L.add(0, y * 0.8, 0));
        }
    }

    // ------------------------------------------------------------------ comando de prueba

    /** /twixxel event marca_balazo|charco_sangre|armas. */
    public static boolean command(ServerPlayer p, String type) {
        if (type.equals("armas")) {
            for (String id : new String[]{"pistola", "mp5", "escopeta", "manual_pistola", "manual_mp5", "manual_escopeta"}) give(p, id, 1);
            give(p, "bala", 64);
            give(p, "bala_escopeta", 64);
            return true;
        }
        ServerLevel l = (ServerLevel) p.level();
        Hit h = ray(p);
        if (type.equals("marca_balazo")) {
            if (h == null || !h.mod) {
                SpawnHelper.lastFail = es() ? "apunta a un stalker" : "aim at a stalker";
                return false;
            }
            sangreGolpe(p, h);
            return true;
        }
        Vec3 v = p.getViewVector(1f);
        Vec3 P = h != null ? h.P : p.position().add(v.x * 3, 1, v.z * 3);
        charco(l, P, p.getY());
        return true;
    }

    private static void give(ServerPlayer p, String id, int n) {
        Item it = ForgeRegistries.ITEMS.getValue(new ResourceLocation(TwixxelMod.MODID, id));
        if (it == null) return;
        ItemStack s = new ItemStack(it, n);
        if (!p.getInventory().add(s)) p.drop(s, false);
    }

    // ------------------------------------------------------------------ eventos

    /** Manuales: el addon los da al activar el mod (pistola/MP5) y al reaparecer (escopeta); aqui una vez al entrar. */
    private static void manuales(ServerPlayer p) {
        CompoundTag d = p.getPersistentData();
        if (d.getBoolean("twx_manuales")) return;
        d.putBoolean("twx_manuales", true);
        String[][] m = {{"manual_pistola", "§eRecibiste el §lManual de la pistola§r§e. ¡Léelo!", "§eYou got the §lPistol manual§r§e. Read it!"},
                {"manual_mp5", "§eRecibiste el §lManual de la MP5§r§e. ¡Léelo!", "§eYou got the §lMP5 manual§r§e. Read it!"},
                {"manual_escopeta", "§eRecibiste el §lManual de la escopeta§r§e. ¡Léelo!", "§eYou got the §lShotgun manual§r§e. Read it!"}};
        for (String[] x : m) {
            give(p, x[0], 1);
            p.sendSystemMessage(Component.literal(es() ? x[1] : x[2]));
        }
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent ev) {
        if (ev.getEntity() instanceof ServerPlayer p) {
            UUID id = p.getUUID();
            later(120, () -> {
                ServerPlayer q = server == null ? null : server.getPlayerList().getPlayer(id);
                if (q != null) manuales(q);
            });
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent ev) {
        if (ev.getEntity() instanceof ServerPlayer p) {
            St[] a = ST.remove(p.getUUID());
            if (a != null && a[GunItem.MP5] != null) rafaga(p, false);
            MP5_SND.remove(p.getUUID());
        }
    }

    /** Las marcas y charcos que no puso este codigo (guardados al cerrar, /summon) se quitan. */
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide || spawning) return;
        if (ev.getEntity() instanceof StalkerEntity s && (s.getDefId().equals("marca_balazo") || s.getDefId().equals("charco_sangre"))) ev.setCanceled(true);
    }

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        server = ev.getServer();
        int now = server.getTickCount();
        try {
            if (!LATER.isEmpty()) {
                List<Object[]> due = new ArrayList<>();
                for (Iterator<Object[]> it = LATER.iterator(); it.hasNext(); ) {
                    Object[] o = it.next();
                    if ((int) o[0] <= now) {
                        due.add(o);
                        it.remove();
                    }
                }
                for (Object[] o : due) ((Runnable) o[1]).run();
            }
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (!p.isAlive()) continue;
                tickPistola(p, now);
                tickMp5(p, now);
                tickEscopeta(p, now);
            }
            if (!MARCAS.isEmpty() || !CHARCOS.isEmpty() || !SANGRA.isEmpty()) marcasTick(now);
            if (!MUERE.isEmpty()) muereTick(now);
            if (now % 200 == 0) {
                HITS.entrySet().removeIf(en -> now - en.getValue()[1] > XS);
                HITS_ESC.entrySet().removeIf(en -> now - en.getValue()[1] > XS);
                SCREAM.entrySet().removeIf(en -> now - en.getValue() > 200);
            }
        } catch (Exception ex) {
            TwixxelMod.LOGGER.warn("GunHandler: {}", ex.toString());
        }
    }

    @SubscribeEvent
    public void onStopped(ServerStoppedEvent ev) {
        ST.clear();
        HITS.clear();
        HITS_ESC.clear();
        SCREAM.clear();
        CUENTA.clear();
        SANGRA.clear();
        SANGRA_E.clear();
        MUERE.clear();
        MARCAS.clear();
        CHARCOS.clear();
        LATER.clear();
        MP5_SND.clear();
        server = null;
    }
}
