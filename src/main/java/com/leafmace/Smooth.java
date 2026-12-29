package com.leafmace;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/** Anti-aliased shapes and text, drawn 1:1 with real screen pixels. */
public final class Smooth {
    private record Tex(Identifier id, int w, int h) {}

    private interface Alpha {
        float at(float x, float y);
    }

    private static int counter;
    private static final Font BASE = loadFont();

    private static final Map<String, Tex> CACHE = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Tex> eldest) {
            if (size() <= 256) return false;
            Minecraft.getInstance().getTextureManager().release(eldest.getValue().id());
            return true;
        }
    };

    private static Font loadFont() {
        try (InputStream in = Smooth.class.getResourceAsStream("/assets/leafmace/font/ui.ttf")) {
            if (in != null) return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return new Font(Font.SANS_SERIF, Font.BOLD, 12);
    }

    public static void rect(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        Tex t = shape("r:" + w + ":" + h + ":" + r, w, h,
                (px, py) -> 0.5f - distance(px, py, w, h, r));
        draw(g, t, x, y, color);
    }

    public static void outline(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        Tex t = shape("o:" + w + ":" + h + ":" + r, w, h,
                (px, py) -> 1.3f - Math.abs(distance(px, py, w, h, r) + 0.9f));
        draw(g, t, x, y, color);
    }

    public static void glow(GuiGraphics g, int cx, int cy, int size, int color) {
        float half = size / 2f;
        Tex t = shape("g:" + size, size, size, (px, py) -> {
            float d = (float) Math.hypot(px - half, py - half) / half;
            float a = Math.max(0, 1 - d);
            return a * a;
        });
        draw(g, t, cx - size / 2, cy - size / 2, color);
    }

    /** Shooting star: bright head bottom-left, fading tail up-right. (x, y) is the head. */
    public static void streak(GuiGraphics g, int x, int y, int len, int color) {
        int w = len + 8, h = len / 2 + 8;
        Tex t = shape("s:" + len, w, h, (px, py) -> {
            float ax = 4, ay = h - 4, dx = len, dy = -len / 2f;
            float k = Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)));
            float d = (float) Math.hypot(px - ax - dx * k, py - ay - dy * k);
            float line = Math.max(0, Math.min(1, 0.5f + 2.2f * (1 - k) - d)) * (1 - k);
            float head = Math.max(0, 1 - (float) Math.hypot(px - ax, py - ay) / 4f);
            return Math.max(line, head);
        });
        draw(g, t, x - 4, y - h + 4, color);
    }

    public static int textWidth(String text, int size) {
        return textTexture(text, size).w();
    }

    /** x is the left edge, centerY is the vertical middle. */
    public static void text(GuiGraphics g, String text, int x, int centerY, int size, int color) {
        Tex t = textTexture(text, size);
        draw(g, t, x, centerY - t.h() / 2, color);
    }

    private static Tex textTexture(String text, int size) {
        String key = "t:" + size + ":" + text;
        Tex cached = CACHE.get(key);
        if (cached != null) return cached;

        Font font = BASE.deriveFont((float) Math.max(6, size));
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pg = probe.createGraphics();
        hints(pg);
        FontMetrics fm = pg.getFontMetrics(font);
        int w = Math.max(1, fm.stringWidth(text) + 4);
        int h = Math.max(1, fm.getAscent() + fm.getDescent() + 2);
        pg.dispose();

        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D ig = img.createGraphics();
        hints(ig);
        ig.setFont(font);
        ig.setColor(Color.WHITE);
        ig.drawString(text, 2, fm.getAscent() + 1);
        ig.dispose();

        NativeImage out = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out.setPixel(x, y, (img.getRGB(x, y) & 0xFF000000) | 0xFFFFFF);
            }
        }
        return register(key, out, w, h);
    }

    private static void hints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    private static float distance(float px, float py, int w, int h, int r) {
        float qx = Math.abs(px - w / 2f) - (w / 2f - r);
        float qy = Math.abs(py - h / 2f) - (h / 2f - r);
        return (float) Math.hypot(Math.max(qx, 0), Math.max(qy, 0))
                + Math.min(Math.max(qx, qy), 0) - r;
    }

    private static Tex shape(String key, int w, int h, Alpha alpha) {
        Tex cached = CACHE.get(key);
        if (cached != null) return cached;
        NativeImage img = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float a = Math.max(0, Math.min(1, alpha.at(x + 0.5f, y + 0.5f)));
                img.setPixel(x, y, ((int) (a * 255) << 24) | 0xFFFFFF);
            }
        }
        return register(key, img, w, h);
    }

    private static Tex register(String key, NativeImage img, int w, int h) {
        Identifier id = Identifier.fromNamespaceAndPath("leafmace", "gen/" + counter++);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img));
        Tex t = new Tex(id, w, h);
        CACHE.put(key, t);
        return t;
    }

    private static void draw(GuiGraphics g, Tex t, int x, int y, int color) {
        if ((color >>> 24) == 0) return;
        g.blit(RenderPipelines.GUI_TEXTURED, t.id(), x, y, 0, 0, t.w(), t.h(), t.w(), t.h(), color);
    }
}
