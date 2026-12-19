package com.twixxel.stalker.event;

import com.twixxel.stalker.entity.StalkerEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * PAGA O MUERE (7.6.6, main.js `twxPM_ID` P58513-58965) y PAGA O MUERE 2 (`twxP2_ID` P64489-64930): minijuego de "virus".
 * En el addon los popups son entidades invisibles (render controller twx_invis) que se recolocan cada tick delante de la camara
 * para poder pegarles, y la imagen la dibuja la UI del RP leyendo un titulo codificado (twxp~R05a~P03 / twxq~S05n~Y03y).
 * Aqui el servidor lleva la misma logica y manda ese mismo codigo al cliente (Net.Popup); el cliente (PopupClient) dibuja los
 * popups en el HUD y abre una pantalla con cursor para cerrarlos con clic (Net.PopupHit). Las entidades twx_popup* no se usan.
 *  - 1: 7 rojos (5 b + 2 a) y 1 pay en sitios fijos de pantalla; cerrar todos = ronda nueva; a los 400 t con rojos: -5 de vida y
 *    ronda nueva; pagar = 16 lingotes de hierro; a los 1484 t sin pagar: "DEBISTE PAGAR", 10 de dano y oscuridad 10 s.
 *    Musica paga_virus (742 t, se repite una vez). Natural: 120 min fijos.
 *  - 2: 7-8 rojos (n 50 %, a 25 %, b 25 %), cada 100 t se quitan 1-2 y salen 1-3 (max 10), el pay cambia de sitio (30 %),
 *    glitches de 40 t; pagar = 1 diamante; a los 1142 t sin pagar te mata. Musica paga_virus2. Natural: 180 min fijos.
 */
public final class PagaOMuere {
    private static final int DUR1 = 1484, DUR2 = 1142, RONDA = 400, CAMBIO = 100, MUSLEN1 = 742, MAXR2 = 10;
    private static final String MUS1 = "stalker.paga_virus", MUS2 = "stalker.paga_virus2", GL = "stalker.paga_glitch";
    static final Set<String> TIPOS = Set.of("twx_popup_a", "twx_popup_b", "twx_popup_pay", "twx_popup2_a", "twx_popup2_b", "twx_popup2_n", "twx_popup2_pay");

    /** Sitios de pantalla (x, y) en fracciones del alto, iguales a la UI del addon (twxPM_SR/SP, twxP2_SR/SP). */
    public static final double[][] SR1 = {{-0.04, -0.32}, {-0.382, -0.259}, {-0.553, -0.263}, {-0.261, -0.324}, {-0.295, 0.256}, {-0.372, 0.006},
            {0.505, -0.349}, {0.327, 0.031}, {-0.676, 0.281}, {0.425, -0.287}, {0.664, 0.056}, {0.194, -0.207}, {-0.676, 0.148}, {0.307, -0.229},
            {-0.671, 0.054}, {-0.277, -0.112}, {0.53, 0.047}, {-0.55, 0.143}, {0.318, 0.049}, {0.653, -0.017}, {0.216, -0.32}, {-0.287, -0.144},
            {-0.101, 0.008}, {-0.555, 0.138}, {-0.642, -0.178}, {0.123, -0.343}, {-0.247, 0.223}, {0.333, -0.09}, {-0.48, 0.18}, {0.532, -0.301},
            {-0.118, 0.034}, {0.278, -0.214}, {0.464, 0.078}, {0.43, 0.323}, {0.264, 0.123}, {-0.292, -0.163}, {-0.182, 0.224}, {0.138, -0.16},
            {0.58, 0.012}, {0.69, 0.11}};
    public static final double[][] SP1 = {{0.282, -0.093}, {0.59, -0.012}, {0.208, -0.058}, {0.028, -0.194}, {-0.158, -0.052}, {0.291, -0.205},
            {-0.363, 0.086}, {-0.032, 0.229}, {-0.577, -0.034}, {0.398, 0.153}, {-0.177, 0.01}, {-0.124, -0.297}};
    public static final double[][] SR2 = {{-0.472, -0.013}, {0.015, 0.212}, {-0.493, -0.189}, {0.125, 0.021}, {0.351, 0.015}, {0.286, 0.154},
            {-0.483, 0.185}, {0.595, 0.255}, {0.378, 0.3}, {0.017, -0.282}, {-0.198, 0.021}, {0.529, -0.028}, {0.48, -0.265}, {0.21, -0.136},
            {-0.083, -0.145}, {-0.286, -0.309}, {-0.227, 0.248}, {-0.603, -0.33}, {0.221, -0.286}, {-0.259, -0.132}, {0.583, 0.098}, {0.191, 0.293}};
    public static final double[][] SP2 = {{0.351, -0.058}, {-0.274, -0.104}, {-0.474, -0.092}, {-0.403, 0.119}, {0.096, -0.023}, {-0.369, -0.225},
            {0.306, -0.184}, {0.417, 0.175}, {0.159, -0.141}, {0.262, 0.201}};

    private static final Random RND = new Random();

    private static final class Pop {
        int s;
        char k;
        int g;

        Pop(int s, char k) {
            this.s = s;
            this.k = k;
        }
    }

    private static final class Game {
        boolean v2;
        UUID pid;
        int t, ronda, rt, lastPay = -99, hudT;
        List<Pop> reds = new ArrayList<>();
        Pop pay;
        String hud = "";
    }

    private static Game G;

    private PagaOMuere() {
    }

    public static boolean active() {
        return G != null;
    }

    private static ServerPlayer player(Game g) {
        MinecraftServer s = ServerLifecycleHooks.getCurrentServer();
        return s == null ? null : s.getPlayerList().getPlayer(g.pid);
    }

    // ---------------------------------------------------------------- inicio
    /** Empieza el minijuego (v2 = paga o muere 2). natural = lo pide el programador. */
    public static boolean start(ServerPlayer p, boolean v2, boolean natural) {
        if (G != null || p == null || !p.isAlive() || p.isSpectator() || SuenoEvent.isDreaming(p)) return false;
        Game g = new Game();
        g.v2 = v2;
        g.pid = p.getUUID();
        if (v2) g.pay = new Pop(0, 'y');
        G = g;
        ronda(g);
        for (ServerPlayer q : p.serverLevel().players()) EvUtil.play(q, v2 ? MUS2 : MUS1, 1f, 1f);
        hud(g, p, true);
        return true;
    }

    // ---------------------------------------------------------------- rondas
    private static void ronda(Game g) {
        g.ronda++;
        g.rt = 0;
        g.reds.clear();
        if (!g.v2) {
            List<Integer> idx = new ArrayList<>();
            for (int i = 0; i < SR1.length; i++) idx.add(i);
            Collections.shuffle(idx, RND);
            for (int i = 0; i < 7; i++) g.reds.add(new Pop(idx.get(i), i < 5 ? 'b' : 'a'));
            Collections.shuffle(g.reds, RND);
            g.pay = new Pop(RND.nextInt(SP1.length), 'p');
            return;
        }
        g.pay = new Pop(RND.nextInt(SP2.length), 'y');
        List<Integer> L = libres(g);
        int n = 7 + RND.nextInt(2);
        for (int i = 0; i < Math.min(n, L.size()); i++) g.reds.add(new Pop(L.get(i), kind2()));
    }

    private static char kind2() {
        double r = RND.nextDouble();
        return r < 0.5 ? 'n' : r < 0.75 ? 'a' : 'b';
    }

    /** twxP2_Libres: sitios sin rojo y que no tapen el pay. */
    private static List<Integer> libres(Game g) {
        Set<Integer> u = new HashSet<>();
        for (Pop a : g.reds) u.add(a.s);
        double[] P = SP2[g.pay.s];
        List<Integer> L = new ArrayList<>();
        for (int i = 0; i < SR2.length; i++) {
            if (u.contains(i)) continue;
            if (Math.abs(SR2[i][0] - P[0]) < 0.3 && Math.abs(SR2[i][1] - P[1]) < 0.24) continue;
            L.add(i);
        }
        Collections.shuffle(L, RND);
        return L;
    }

    /** twxP2_Cambia: cada 5 s se quitan 1-2 rojos y salen 1-3 nuevos; 30 % el pay cambia de sitio. */
    private static void cambia(Game g, ServerPlayer p) {
        int q = Math.min(g.reds.size(), 1 + RND.nextInt(2));
        for (int i = 0; i < q; i++) {
            Pop a = g.reds.remove(RND.nextInt(g.reds.size()));
            Net.popupGlitch(p, g.v2, a.s, a.k);
        }
        if (RND.nextDouble() < 0.3) {
            int old = g.pay.s, ns = old;
            for (int i = 0; i < 6 && ns == old; i++) ns = RND.nextInt(SP2.length);
            g.pay.s = ns;
            g.pay.g = 0;
        }
        List<Integer> L = libres(g);
        int add = Math.min(MAXR2 - g.reds.size(), 1 + RND.nextInt(3));
        for (int i = 0; i < Math.min(Math.max(0, add), L.size()); i++) g.reds.add(new Pop(L.get(i), kind2()));
    }

    // ---------------------------------------------------------------- HUD (mismo codigo que el titulo del addon)
    private static String tok(Game g) {
        StringBuilder b = new StringBuilder(g.v2 ? "twxq" : "twxp");
        for (Pop a : g.reds) {
            b.append(g.v2 ? "~S" : "~R").append(String.format("%02d", a.s));
            b.append(g.v2 && g.t < a.g ? 'g' : a.k);
        }
        if (g.pay != null) {
            b.append(g.v2 ? "~Y" : "~P").append(String.format("%02d", g.pay.s));
            if (g.v2) b.append(g.t < g.pay.g ? 'g' : 'y');
        }
        return b.toString();
    }

    private static void hud(Game g, ServerPlayer p, boolean force) {
        String n = tok(g);
        if (!force && n.equals(g.hud)) return;
        g.hud = n;
        g.hudT = g.t;
        Net.popup(p, n);
    }

    // ---------------------------------------------------------------- clic del cliente
    /** Net.PopupHit: pay = clic en el de pagar; si no, slot del rojo. */
    public static void hit(ServerPlayer p, boolean pay, int s) {
        Game g = G;
        if (g == null || p == null || !p.getUUID().equals(g.pid)) return;
        if (!pay) {
            for (int i = 0; i < g.reds.size(); i++) {
                Pop a = g.reds.get(i);
                if (a.s != s) continue;
                g.reds.remove(i);
                Net.popupGlitch(p, g.v2, a.s, a.k);
                EvUtil.play(p, GL, 1f, g.v2 ? 0.9f + RND.nextFloat() * 0.3f : 1f);
                hud(g, p, false);
                return;
            }
            return;
        }
        if (g.pay == null || g.t - g.lastPay < 10) return;
        g.lastPay = g.t;
        Item it = g.v2 ? Items.DIAMOND : Items.IRON_INGOT;
        int need = g.v2 ? 1 : 16;
        if (count(p, it) >= need) {
            take(p, it, need);
            fin(true);
            return;
        }
        EvUtil.bar(p, g.v2 ? "\u00a7cNecesitas 1 diamante para pagar" : "\u00a7cNecesitas 16 de hierro para pagar",
                g.v2 ? "\u00a7cYou need 1 diamond to pay" : "\u00a7cYou need 16 iron to pay");
        p.playNotifySound(SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.MASTER, 1f, 0.5f);
    }

    private static int count(ServerPlayer p, Item it) {
        int n = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.is(it)) n += st.getCount();
        }
        return n;
    }

    private static void take(ServerPlayer p, Item it, int n) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            ItemStack st = inv.getItem(i);
            if (!st.is(it)) continue;
            int a = Math.min(n, st.getCount());
            st.shrink(a);
            n -= a;
        }
        inv.setChanged();
    }

    // ---------------------------------------------------------------- fin
    private static void title(ServerPlayer p, String es, String en) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(0, 60, 10));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(Lang.es() ? es : en)));
    }

    /** paid: true = pago, false = no pago a tiempo, null = el jugador murio o se fue. */
    private static void fin(Boolean paid) {
        Game g = G;
        G = null;
        if (g == null) return;
        MinecraftServer s = ServerLifecycleHooks.getCurrentServer();
        if (s != null) for (ServerPlayer q : s.getPlayerList().getPlayers()) EvUtil.stop(q, g.v2 ? MUS2 : MUS1);
        ServerPlayer p = player(g);
        if (p == null) return;
        Net.popup(p, "");
        if (paid != null) for (Pop a : g.reds) Net.popupGlitch(p, g.v2, a.s, a.k);
        EvUtil.play(p, GL, 1f, Boolean.FALSE.equals(paid) ? 0.7f : 1f);
        if (Boolean.TRUE.equals(paid)) {
            EvUtil.bar(p, "\u00a7aPagaste... por ahora.", "\u00a7aYou paid... for now.");
        } else if (Boolean.FALSE.equals(paid)) {
            if (g.v2) {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0, false, false));
                title(p, "\u00a74DEBISTE PAGAR", "\u00a74YOU SHOULD HAVE PAID");
                KILL.put(p.getUUID(), 4);
            } else {
                title(p, "DEBISTE PAGAR", "YOU SHOULD HAVE PAID");
                p.hurt(p.damageSources().generic(), 10f);
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0, false, false));
            }
        }
    }

    private static final java.util.Map<UUID, Integer> KILL = new java.util.HashMap<>();

    // ---------------------------------------------------------------- tick
    private static void tick() {
        if (!KILL.isEmpty()) {
            MinecraftServer s = ServerLifecycleHooks.getCurrentServer();
            for (var it = KILL.entrySet().iterator(); it.hasNext(); ) {
                var en = it.next();
                en.setValue(en.getValue() - 1);
                if (en.getValue() > 0) continue;
                it.remove();
                ServerPlayer p = s == null ? null : s.getPlayerList().getPlayer(en.getKey());
                if (p != null && p.isAlive()) {
                    if (!SuenoEvent.wakeInstead(p)) p.kill();          // Mn() del addon: muerte directa
                }
            }
        }
        Game g = G;
        if (g == null) return;
        g.t++;
        g.rt++;
        ServerPlayer p = player(g);
        if (p == null || !p.isAlive() || p.hasDisconnected()) {
            fin(null);
            return;
        }
        if (!g.v2 && g.t == MUSLEN1)
            for (ServerPlayer q : p.serverLevel().players()) EvUtil.play(q, MUS1, 1f, 1f);
        if (g.t >= (g.v2 ? DUR2 : DUR1)) {
            fin(false);
            return;
        }
        if (g.reds.isEmpty()) ronda(g);
        else if (g.rt >= RONDA) {
            p.hurt(p.damageSources().generic(), 5f);
            EvUtil.bar(p, "\u00a7c-5 de vida", "\u00a7c-5 health");
            if (G != g) return;                                  // murio del golpe
            ronda(g);
        } else if (g.v2 && g.rt % CAMBIO == 0) cambia(g, p);
        if (g.v2 && g.t % 20 == 0 && RND.nextDouble() < 0.3) {     // glitch de 2 s en un popup al azar
            List<Pop> L = new ArrayList<>();
            for (Pop a : g.reds) if (g.t >= a.g) L.add(a);
            if (g.t >= g.pay.g) L.add(g.pay);
            if (!L.isEmpty()) L.get(RND.nextInt(L.size())).g = g.t + 40;
        }
        hud(g, p, g.t - g.hudT >= 40);
        if (g.t % 10 == 5) {
            int left = g.v2 ? Math.min(RONDA - g.rt, DUR2 - g.t) : RONDA - g.rt;
            String sec = Math.max(0, (int) Math.ceil(left / 20.0)) + "s";
            EvUtil.bar(p, "\u00a7cRonda " + g.ronda + " \u00b7 " + sec, "\u00a7cRound " + g.ronda + " \u00b7 " + sec);
        }
    }

    /** Huevo: el minijuego con el jugador mas cercano (en la misma dimension). */
    private static void egg(ServerLevel sl, Vec3 at, boolean v2) {
        ServerPlayer best = null;
        double bd = 1e18;
        for (ServerPlayer q : sl.players()) {
            double d = Math.hypot(q.getX() - at.x, q.getZ() - at.z);
            if (d < bd) {
                bd = d;
                best = q;
            }
        }
        if (best == null) return;
        if (G != null) EvUtil.bar(best, "\u00a74Ya est\u00e1 activo", "\u00a74Already active");
        else start(best, v2, false);
    }

    public static final class PagaOMuereEvents {
        @SubscribeEvent
        public void onTick(TickEvent.ServerTickEvent ev) {
            if (ev.phase == TickEvent.Phase.END) tick();
        }

        /** Huevos paga_o_muere(2); las entidades twx_popup* no se usan (el HUD las dibuja): se quitan. */
        @SubscribeEvent
        public void onJoin(EntityJoinLevelEvent ev) {
            if (ev.getLevel().isClientSide || !(ev.getEntity() instanceof StalkerEntity se) || se.isScripted()) return;
            String id = se.getDefId();
            boolean egg = id.equals("paga_o_muere") || id.equals("paga_o_muere2");
            if (!egg && !TIPOS.contains(id)) return;
            ev.setCanceled(true);
            if (ev.loadedFromDisk() || !egg || !(ev.getLevel() instanceof ServerLevel sl)) return;
            Vec3 at = se.position();
            sl.getServer().execute(() -> egg(sl, at, id.equals("paga_o_muere2")));
        }

        @SubscribeEvent
        public void onStopped(ServerStoppedEvent ev) {
            G = null;
            KILL.clear();
        }
    }
}
