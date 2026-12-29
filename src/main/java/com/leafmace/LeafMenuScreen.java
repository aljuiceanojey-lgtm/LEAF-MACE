package com.leafmace;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.Random;

public class LeafMenuScreen extends Screen {
    private static final String[] NAMES = {"FPS Display", "Coordinates", "Menu Sounds", "Close"};

    private final float[] hover = new float[NAMES.length];
    private final float[] knob = new float[3];
    private final boolean[] wasHovered = new boolean[NAMES.length];
    private final long start = System.nanoTime();
    private long last = start;
    private float slide, blur;
    private boolean closing, openSoundPlayed;

    // Panel position and size in real screen pixels
    private float s;
    private int px, py, pw, ph;

    public LeafMenuScreen() {
        super(Component.literal("LEAF MACE"));
        for (int i = 0; i < 3; i++) knob[i] = isOn(i) ? 1 : 0;
    }

    public float blurAmount() {
        return blur;
    }

    @Override
    protected void init() {
        int fw = minecraft.getWindow().getWidth();
        int fh = minecraft.getWindow().getHeight();
        s = Math.min(fw / 960f, fh / 600f);
        pw = (int) (480 * s);
        ph = (int) (360 * s);
        px = (fw - pw) / 2;
        py = (fh - ph) / 2;
        if (!openSoundPlayed) {
            play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 0.8f);
            openSoundPlayed = true;
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.blurBeforeThisStratum();
        g.fill(0, 0, width, height, (int) (blur * 90) << 24);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = Math.min((now - last) / 1e9f, 0.05f);
        last = now;

        slide = clamp(slide + (closing ? -dt / 0.25f : dt / 0.45f));
        blur = clamp(blur + (closing ? -dt / 0.25f : dt / 0.9f));
        if (closing && slide <= 0) {
            minecraft.setScreen(null);
            return;
        }

        float ease = 1 - (float) Math.pow(1 - slide, 3);
        float guiScale = (float) minecraft.getWindow().getGuiScale();
        double mx = mouseX * guiScale;
        double my = mouseY * guiScale;
        int y = py + (int) ((1 - ease) * 180 * s);
        int radius = (int) (22 * s);

        g.pose().pushMatrix();
        g.pose().scale(1 / guiScale, 1 / guiScale);

        Smooth.rect(g, px, y, pw, ph, radius, fade(0xF2050505, ease));
        drawSky(g, y, ease, (now - start) / 1e9f);
        Smooth.outline(g, px, y, pw, ph, radius, fade(0x55FFFFFF, ease));

        String title = "LEAF MACE";
        int titleSize = (int) (36 * s);
        Smooth.text(g, title, px + (pw - Smooth.textWidth(title, titleSize)) / 2,
                y + (int) (44 * s), titleSize, fade(0xFFFFFFFF, ease));
        g.fill(px + pw / 2 - (int) (50 * s), y + (int) (74 * s),
                px + pw / 2 + (int) (50 * s), y + (int) (74 * s) + 2, fade(0x88FFFFFF, ease));

        for (int i = 0; i < NAMES.length; i++) drawButton(g, i, y, mx, my, dt, ease);

        g.pose().popMatrix();
    }

    private void drawSky(GuiGraphics g, int y, float ease, float t) {
        int inset = (int) (8 * s);
        g.enableScissor(px + inset, y + inset, px + pw - inset, y + ph - inset);

        // Slow moving white mist
        int glow = (int) (320 * s);
        Smooth.glow(g, px + (int) (pw * (0.3 + 0.3 * Math.sin(t * 0.35))),
                y + (int) (ph * (0.3 + 0.2 * Math.cos(t * 0.5))), glow, fade(0x30FFFFFF, ease));
        Smooth.glow(g, px + (int) (pw * (0.7 + 0.3 * Math.cos(t * 0.28))),
                y + (int) (ph * (0.7 + 0.2 * Math.sin(t * 0.42))), glow, fade(0x22FFFFFF, ease));

        // Twinkling stars
        Random r = new Random(7);
        for (int i = 0; i < 45; i++) {
            int x = px + r.nextInt(Math.max(1, pw));
            int sy = y + r.nextInt(Math.max(1, ph));
            float twinkle = 0.5f + 0.5f * (float) Math.sin(t * 2 + r.nextFloat() * 6.28f);
            int size = Math.max(2, (int) ((2 + r.nextInt(2)) * s));
            Smooth.rect(g, x, sy, size, size, size / 2, fade(0xFFFFFFFF, ease * twinkle * 0.6f));
        }

        // Shooting stars
        int len = (int) (110 * s);
        for (int i = 0; i < 7; i++) {
            float time = t * (0.28f + i * 0.035f) + i * 0.37f;
            float p = time % 1f;
            Random path = new Random((int) time * 31L + i);
            int startX = px + (int) (path.nextFloat() * pw * 1.4f);
            int startY = y - len / 2 + (int) (path.nextFloat() * ph * 0.5f);
            int x = startX - (int) (p * pw * 0.9f);
            int sy = startY + (int) (p * pw * 0.45f);
            float alpha = (float) Math.sin(p * Math.PI);
            Smooth.streak(g, x, sy, len, fade(0xFFFFFFFF, ease * alpha));
        }
        g.disableScissor();
    }

    private void drawButton(GuiGraphics g, int i, int y, double mx, double my, float dt, float ease) {
        int bx = buttonX(), bw = buttonW(), bh = buttonH();
        int by = buttonY(i, y);
        boolean over = !closing && mx >= bx && mx < bx + bw && my >= by && my < by + bh;

        if (over && !wasHovered[i]) play(SoundEvents.NOTE_BLOCK_HAT.value(), 1.8f, 0.25f);
        wasHovered[i] = over;
        hover[i] += ((over ? 1 : 0) - hover[i]) * Math.min(1, dt * 14);

        int grow = (int) (5 * s * hover[i]);
        int radius = (int) (14 * s);
        int alpha = 0x22 + (int) (0x2E * hover[i]);
        Smooth.rect(g, bx - grow, by, bw + grow * 2, bh, radius, fade((alpha << 24) | 0xFFFFFF, ease));
        Smooth.outline(g, bx - grow, by, bw + grow * 2, bh, radius, fade(0x44FFFFFF, ease));

        int size = (int) (19 * s);
        if (i < 3) {
            Smooth.text(g, NAMES[i], bx + (int) (18 * s), by + bh / 2, size, fade(0xFFFFFFFF, ease));

            knob[i] += ((isOn(i) ? 1 : 0) - knob[i]) * Math.min(1, dt * 14);
            int tw = (int) (44 * s), th = (int) (22 * s);
            int tx = bx + bw - tw - (int) (16 * s), ty = by + (bh - th) / 2;
            int shade = 0x44 + (int) ((0xFF - 0x44) * clamp(knob[i]));
            Smooth.rect(g, tx, ty, tw, th, th / 2, fade(0xFF000000 | shade * 0x010101, ease));
            int k = th - (int) (6 * s);
            int kx = tx + (int) (3 * s) + (int) ((tw - th) * knob[i]);
            Smooth.rect(g, kx, ty + (th - k) / 2, k, k, k / 2,
                    fade(knob[i] > 0.5f ? 0xFF000000 : 0xFFFFFFFF, ease));
        } else {
            Smooth.text(g, NAMES[i], bx + (bw - Smooth.textWidth(NAMES[i], size)) / 2,
                    by + bh / 2, size, fade(0xFFFFFFFF, ease));
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0 || closing) return false;
        double scale = minecraft.getWindow().getGuiScale();
        double mx = event.x() * scale, my = event.y() * scale;
        float ease = 1 - (float) Math.pow(1 - slide, 3);
        int y = py + (int) ((1 - ease) * 180 * s);

        for (int i = 0; i < NAMES.length; i++) {
            int by = buttonY(i, y);
            if (mx >= buttonX() && mx < buttonX() + buttonW() && my >= by && my < by + buttonH()) {
                if (i == 0) LeafMaceClient.showFps = !LeafMaceClient.showFps;
                if (i == 1) LeafMaceClient.showCoords = !LeafMaceClient.showCoords;
                if (i == 2) LeafMaceClient.sounds = !LeafMaceClient.sounds;
                play(SoundEvents.UI_BUTTON_CLICK.value(), 1.1f, 0.8f);
                if (i == 3) onClose();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (LeafMaceClient.menuKey.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        if (!closing) play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 0.6f);
        closing = true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int buttonX() { return px + (int) (60 * s); }
    private int buttonW() { return pw - (int) (120 * s); }
    private int buttonH() { return (int) (46 * s); }
    private int buttonY(int i, int y) { return y + (int) ((96 + i * 60) * s); }

    private static boolean isOn(int i) {
        return i == 0 ? LeafMaceClient.showFps : i == 1 ? LeafMaceClient.showCoords : LeafMaceClient.sounds;
    }

    private void play(SoundEvent sound, float pitch, float volume) {
        if (LeafMaceClient.sounds) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
        }
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }

    private static int fade(int argb, float amount) {
        int a = (int) ((argb >>> 24) * clamp(amount));
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
