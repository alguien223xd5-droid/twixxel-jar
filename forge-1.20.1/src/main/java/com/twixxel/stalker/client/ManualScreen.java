package com.twixxel.stalker.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Manuales de las armas (Tanda 79): los formularios del addon (indice con una entrada por pagina; cada pagina con su texto,
 * su imagen y la de la receta, "Siguiente" e "Indice"). Textos e imagenes sacados del addon (data/twixxel/manuales.json).
 */
public final class ManualScreen extends Screen {
    private static JsonObject DATA;
    private final String which;
    private final int page;          // -1 = indice
    private final boolean es;
    private JsonArray pages;
    private String pre = "";
    private List<String> imgs = new ArrayList<>();

    private ManualScreen(String which, int page) {
        super(Component.literal(""));
        this.which = which;
        this.page = page;
        this.es = ClientLang.es();
    }

    public static void open(String which) {
        open(which, -1);
    }

    private static void open(String which, int page) {
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f));
        if (page < -1) {
            mc.setScreen(null);
            return;
        }
        mc.setScreen(new ManualScreen(which, page));
    }

    private static JsonObject data() {
        if (DATA == null) {
            try (var in = ManualScreen.class.getResourceAsStream("/data/twixxel/manuales.json")) {
                DATA = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception ex) {
                DATA = new JsonObject();
            }
        }
        return DATA;
    }

    private ResourceLocation tex(String img) {
        return new ResourceLocation("twixxel", "textures/gui/manual/" + pre + img + ".png");
    }

    @Override
    protected void init() {
        JsonObject m = data().getAsJsonObject(which);
        if (m == null) return;
        pre = m.has("pre") ? m.get("pre").getAsString() : "";
        pages = m.getAsJsonArray(es ? "es" : "en");
        int cx = width / 2;
        if (page < 0) {
            int y = 54;
            for (int i = 0; i < pages.size(); i++) {
                final int k = i;
                String t = pages.get(i).getAsJsonObject().get("t").getAsString();
                addRenderableWidget(Button.builder(Component.literal(t), b -> open(which, k)).bounds(cx - 90, y, 180, 20).build());
                y += 23;
            }
            addRenderableWidget(Button.builder(Component.literal(es ? "Cerrar" : "Close"), b -> open(which, -2)).bounds(cx - 90, y + 4, 180, 20).build());
            return;
        }
        JsonObject pg = pages.get(page).getAsJsonObject();
        imgs = new ArrayList<>();
        imgs.add(pg.get("img").getAsString());
        if (pg.has("img2")) imgs.add(pg.get("img2").getAsString());
        if (pg.has("extra")) imgs.add(pg.get("extra").getAsString());
        int y = height - 30;
        if (page + 1 < pages.size()) {
            addRenderableWidget(Button.builder(Component.literal(es ? "Siguiente »" : "Next »"), b -> open(which, page + 1)).bounds(cx + 5, y, 110, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal(es ? "« Índice" : "« Index"), b -> open(which, -1)).bounds(cx - 115, y, 110, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        JsonObject m = data().getAsJsonObject(which);
        if (m == null || pages == null) {
            super.render(g, mx, my, pt);
            return;
        }
        int cx = width / 2;
        if (page < 0) {
            String t = m.getAsJsonObject("titulo").get(es ? "es" : "en").getAsString();
            g.pose().pushPose();
            g.pose().translate(cx, 16, 0);
            g.pose().scale(1.5f, 1.5f, 1);
            g.drawCenteredString(font, t, 0, 0, 0xFFFFFF);
            g.pose().popPose();
            g.drawCenteredString(font, es ? "Toca una página para leerla." : "Tap a page to read it.", cx, 38, 0xCCCCCC);
            for (int i = 0; i < pages.size(); i++) {              // icono de cada pagina a la izquierda del boton
                String img = pages.get(i).getAsJsonObject().get("img").getAsString();
                g.blit(tex(img), cx - 112, 54 + i * 23, 0, 0, 20, 20, 20, 20);
            }
            super.render(g, mx, my, pt);
            return;
        }
        JsonObject pg = pages.get(page).getAsJsonObject();
        g.drawCenteredString(font, "§l" + pg.get("t").getAsString(), cx, 10, 0xFFFFFF);
        // imagenes a la izquierda (la principal grande, la receta debajo), texto a la derecha
        int left = Math.max(8, cx - 200), top = 26, big = Math.min(110, height - 120);
        g.blit(tex(imgs.get(0)), left, top, 0, 0, big, big, big, big);
        int sx = left, sy = top + big + 6, small = Math.min(64, Math.max(32, height - top - big - 46));
        for (int i = 1; i < imgs.size(); i++) {
            g.blit(tex(imgs.get(i)), sx, sy, 0, 0, small, small, small, small);
            sx += small + 6;
        }
        int tx = left + big + 14, tw = Math.min(260, width - tx - 10), ty = top;
        for (String para : pg.get("b").getAsString().split("\n", -1)) {
            if (para.isEmpty()) {
                ty += 5;
                continue;
            }
            for (FormattedCharSequence line : font.split(Component.literal(para), tw)) {
                g.drawString(font, line, tx, ty, 0xE0E0E0, false);
                ty += 10;
            }
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
