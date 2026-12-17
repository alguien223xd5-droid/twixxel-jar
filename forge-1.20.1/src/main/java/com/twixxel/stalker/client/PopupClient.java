package com.twixxel.stalker.client;

import com.twixxel.stalker.event.Net;
import com.twixxel.stalker.event.PagaOMuere;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Tanda 78: HUD de PAGA O MUERE (RP/ui/hud_screen.json, paneles twx_pm y twx_pm2 del addon).
 * El servidor manda el mismo codigo que el titulo del addon (twxp~R05a~P03 / twxq~S05n~Y03y). Cada popup va en un panel
 * cuadrado del alto de la pantalla, centrado: sitio = (sx, sy) * alto, tamaños y capas iguales a la UI. En la version 2 cada
 * popup lleva 3 copias de color (cian, magenta, amarillo) que tiemblan y el estado "g" es la imagen glitch.
 * Para cerrarlos se abre una pantalla con cursor (PopupScreen): clic en un popup lo cierra (o paga). ESC la cierra para
 * moverte y mirar; un clic de ataque la vuelve a abrir. Dentro de la pantalla se puede caminar (WASD, salto, agacharse).
 */
@Mod.EventBusSubscriber(modid = "twixxel", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PopupClient {
    private PopupClient() {
    }

    private static final String TX = "textures/gui/popup/";
    private static final ResourceLocation RED = rl("twx_popup_red"), RED2 = rl("twx_popup_red2"), PAY = rl("twx_popup_pay"), PM2_RED = rl("twx_pm2_red"),
            PM2_PAY = rl("twx_pm2_pay"), GLITCH = rl("twx_glitch");
    private static final ResourceLocation[] GL2 = {rl("twx_pm2_glitch0"), rl("twx_pm2_glitch1"), rl("twx_pm2_glitch2")};

    private static ResourceLocation rl(String n) {
        return new ResourceLocation("twixxel", TX + n + ".png");
    }

    /** Un popup a dibujar: sitio en fracciones del alto, tamaño (fraccion del alto), textura y su tamaño en px, capa de la UI. */
    private record Item(boolean pay, int s, char k, double x, double y, double w, double h, ResourceLocation tex, int tw, int th, int layer) {
    }

    private static String tok = "";
    private static boolean v2;
    private static final List<Item> ITEMS = new ArrayList<>();

    private record Flash(double x, double y, double w, double h, long until) {
    }

    private static final List<Flash> FLASH = new ArrayList<>();

    public static boolean active() {
        return !tok.isEmpty();
    }

    // ---------------------------------------------------------------- codigo -> popups
    private static Item item(boolean v2, boolean pay, int s, char k) {
        double[][] S = pay ? (v2 ? PagaOMuere.SP2 : PagaOMuere.SP1) : (v2 ? PagaOMuere.SR2 : PagaOMuere.SR1);
        if (s < 0 || s >= S.length) return null;
        double x = S[s][0], y = S[s][1];
        if (!v2) {
            if (pay) return new Item(true, s, 'p', x, y, .301, .249, PAY, 512, 420, 30 + s);
            return k == 'a' ? new Item(false, s, k, x, y, .320, .264, RED, 512, 420, 2 + 2 * s)
                    : new Item(false, s, k, x, y, .377, .211, RED2, 512, 286, 3 + 2 * s);
        }
        if (pay) return k == 'g' ? new Item(true, s, k, x, y, .270, .279, GL2[0], 256, 192, 1132 + 6 * s)
                : new Item(true, s, k, x, y, .270, .279, PM2_PAY, 495, 512, 1130 + 6 * s);
        return switch (k) {
            case 'n' -> new Item(false, s, k, x, y, .360, .254, PM2_RED, 512, 361, 2 + 24 * s);
            case 'a' -> new Item(false, s, k, x, y, .320, .264, RED, 512, 420, 8 + 24 * s);
            case 'b' -> new Item(false, s, k, x, y, .377, .211, RED2, 512, 286, 14 + 24 * s);
            default -> new Item(false, s, k, x, y, .330, .248, GL2[0], 256, 192, 20 + 24 * s);
        };
    }

    /** Net.Popup: codigo nuevo ("" = se acabo). */
    public static void set(String t) {
        boolean was = active();
        tok = t == null ? "" : t;
        ITEMS.clear();
        if (tok.length() >= 4) {
            v2 = tok.startsWith("twxq");
            for (String seg : tok.substring(4).split("~")) {
                if (seg.length() < 3) continue;
                char c = seg.charAt(0);
                int s;
                try {
                    s = Integer.parseInt(seg.substring(1, 3));
                } catch (NumberFormatException e) {
                    continue;
                }
                boolean pay = c == 'P' || c == 'Y';
                char k = seg.length() > 3 ? seg.charAt(3) : 'p';
                Item it = item(v2, pay, s, k);
                if (it != null) ITEMS.add(it);
            }
            ITEMS.sort((a, b) -> Integer.compare(a.layer, b.layer));
        }
        Minecraft mc = Minecraft.getInstance();
        if (active() && !was && mc.screen == null) mc.setScreen(new PopupScreen());
        if (!active() && mc.screen instanceof PopupScreen) mc.setScreen(null);
    }

    /** Net.PopupGlitch: destello en el sitio del popup que se cerro (particula twx_glitch del addon). */
    public static void glitch(boolean v2, int s, char k) {
        Item it = item(v2, false, s, k);
        if (it != null) FLASH.add(new Flash(it.x, it.y, it.w, it.h, System.currentTimeMillis() + 400));
    }

    // ---------------------------------------------------------------- dibujo
    private static int jit(long f, int salt, int amp) {
        long h = (f * 31 + salt) * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        return (int) Math.floorMod(h, 2L * amp + 1) - amp;
    }

    private static void draw(GuiGraphics g, ResourceLocation tex, int tw, int th, double x, double y, double w, double h) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale((float) (w / tw), (float) (h / th), 1f);
        g.blit(tex, 0, 0, 0f, 0f, tw, th, tw, th);
        g.pose().popPose();
    }

    private static void render(GuiGraphics g, int sw, int sh) {
        long now = System.currentTimeMillis();
        FLASH.removeIf(f -> f.until < now);
        if (ITEMS.isEmpty() && FLASH.isEmpty()) return;
        double H = sh, cx = sw / 2.0, cy = sh / 2.0;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        long f = now / 70;
        for (Item it : ITEMS) {
            double w = it.w * H, h = it.h * H, x = cx + it.x * H - w / 2, y = cy + it.y * H - h / 2;
            int salt = it.layer * 7;
            if (!v2) {
                draw(g, it.tex, it.tw, it.th, x, y, w, h);
                continue;
            }
            if (it.k == 'g') {                                       // glitch: 3 capas que saltan mucho
                float[] al = {1f, .85f, .7f};
                for (int i = 0; i < 3; i++) {
                    g.setColor(1f, 1f, 1f, al[i]);
                    draw(g, GL2[i], 256, 192, x + jit(f, salt + i, 12), y + jit(f, salt + 10 + i, 6), w, h);
                }
                g.setColor(1f, 1f, 1f, 1f);
                continue;
            }
            float[][] col = {{0f, 1f, 1f, .55f}, {1f, 0f, .3f, .55f}, {1f, 1f, 0f, .35f}};
            for (int i = 0; i < 3; i++) {                            // separacion de color (cian, magenta, amarillo)
                g.setColor(col[i][0], col[i][1], col[i][2], col[i][3]);
                draw(g, it.tex, it.tw, it.th, x + jit(f, salt + i, 5), y + jit(f, salt + 20 + i, 4), w, h);
            }
            g.setColor(1f, 1f, 1f, 1f);
            draw(g, it.tex, it.tw, it.th, x + jit(f, salt + 3, 3), y + jit(f, salt + 23, 2), w, h);
        }
        for (Flash fl : FLASH) {                                     // destellos de los que se cerraron
            double w = fl.w * H, h = fl.h * H, x = cx + fl.x * H - w / 2, y = cy + fl.y * H - h / 2;
            float a = Math.max(0f, Math.min(1f, (fl.until - now) / 400f));
            g.setColor(1f, 1f, 1f, a * ((f & 1) == 0 ? 1f : .6f));
            draw(g, GLITCH, 256, 210, x + jit(f, (int) fl.until, 8), y + jit(f, (int) fl.until + 1, 5), w, h);
        }
        g.setColor(1f, 1f, 1f, 1f);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }

    /** Popup de mas arriba bajo el cursor (coordenadas de GUI). */
    private static Item at(double mx, double my, int sw, int sh) {
        double H = sh, cx = sw / 2.0, cy = sh / 2.0;
        for (int i = ITEMS.size() - 1; i >= 0; i--) {
            Item it = ITEMS.get(i);
            double w = it.w * H, h = it.h * H, x = cx + it.x * H - w / 2, y = cy + it.y * H - h / 2;
            if (mx >= x && mx <= x + w && my >= y && my <= y + h) return it;
        }
        return null;
    }

    // ---------------------------------------------------------------- pantalla con cursor
    static final class PopupScreen extends Screen {
        PopupScreen() {
            super(Component.empty());
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float pt) {
            String s = ClientLang.es() ? "Haz clic en las ventanas para cerrarlas \u00b7 ESC: moverte" : "Click the windows to close them \u00b7 ESC: move around";
            g.drawCenteredString(font, s, width / 2, height - 52, 0xFFFF5555);
            super.render(g, mx, my, pt);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            Item it = at(mx, my, width, height);
            if (it != null) Net.CH.sendToServer(new Net.PopupHit(it.pay, it.s));
            return true;
        }

        private static void pass(int key, int scan, boolean down) {
            var o = Minecraft.getInstance().options;
            for (KeyMapping k : new KeyMapping[]{o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift, o.keySprint}) {
                if (k.matches(key, scan)) k.setDown(down);
            }
        }

        @Override
        public boolean keyPressed(int key, int scan, int mods) {
            if (super.keyPressed(key, scan, mods)) return true;
            pass(key, scan, true);
            return true;
        }

        @Override
        public boolean keyReleased(int key, int scan, int mods) {
            pass(key, scan, false);
            return true;
        }
    }

    // ---------------------------------------------------------------- eventos
    @SubscribeEvent
    public static void gui(RenderGuiEvent.Post ev) {
        render(ev.getGuiGraphics(), ev.getWindow().getGuiScaledWidth(), ev.getWindow().getGuiScaledHeight());
    }

    /** Con el minijuego activo, un clic de ataque vuelve a abrir la pantalla con cursor. */
    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered ev) {
        if (!active() || !ev.isAttack()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) return;
        ev.setCanceled(true);
        ev.setSwingHand(false);
        mc.setScreen(new PopupScreen());
    }

    @SubscribeEvent
    public static void out(ClientPlayerNetworkEvent.LoggingOut ev) {
        tok = "";
        ITEMS.clear();
        FLASH.clear();
    }
}
