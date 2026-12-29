package com.leafmace;

import com.mojang.blaze3d.platform.InputConstants;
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
    private static final String[] TABS = {"Settings", "Combo", "HUD"};
    private static final Setting[] HUD = {Setting.FPS, Setting.COORDS, Setting.HIT_FLOW,
            Setting.MACE_BURST, Setting.NIGHT_VISION, Setting.BLACK_HOLE};
    private static int tab = 0;

    private final float[] hover = new float[16];
    private final boolean[] wasHovered = new boolean[16];
    private final float[] settingKnob = new float[Setting.values().length];
    private final float[] featureKnob = new float[Feature.values().length];
    private final long start = System.nanoTime();
    private long last = start;
    private float slide, blur;
    private boolean closing, openSoundPlayed;
    private Feature listening;

    private float s;
    private int px, py, pw, ph;

    public LeafMenuScreen() {
        super(Component.literal("LEAF MACE"));
        for (Setting x : Setting.values()) settingKnob[x.ordinal()] = x.on ? 1 : 0;
        for (Feature f : Feature.values()) featureKnob[f.ordinal()] = f.enabled ? 1 : 0;
    }

    public float blurAmount() {
        return blur;
    }

    @Override
    protected void init() {
        int fw = minecraft.getWindow().getWidth();
        int fh = minecraft.getWindow().getHeight();
        s = Math.min(fw / 960f, fh / 600f);
        pw = (int) (720 * s);
        ph = (int) (520 * s);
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

        float ease = ease();
        float guiScale = (float) minecraft.getWindow().getGuiScale();
        double mx = mouseX * guiScale, my = mouseY * guiScale;
        int y = panelY();
        int radius = (int) (26 * s);

        g.pose().pushMatrix();
        g.pose().scale(1 / guiScale, 1 / guiScale);

        Smooth.rect(g, px, y, pw, ph, radius, fade(0xF2050505, ease));
        drawSky(g, y, ease, (now - start) / 1e9f);
        Smooth.outline(g, px, y, pw, ph, radius, fade(0x55FFFFFF, ease));

        int titleSize = (int) (40 * s);
        Smooth.text(g, "LEAF MACE", px + (pw - Smooth.textWidth("LEAF MACE", titleSize)) / 2,
                y + (int) (48 * s), titleSize, fade(0xFFFFFFFF, ease));
        g.fill(px + (int) (24 * s), y + (int) (86 * s),
                px + pw - (int) (24 * s), y + (int) (86 * s) + 1, fade(0x55FFFFFF, ease));
        g.fill(px + (int) (206 * s), y + (int) (104 * s),
                px + (int) (206 * s) + 1, y + ph - (int) (24 * s), fade(0x44FFFFFF, ease));

        for (int i = 0; i < TABS.length + rows(); i++) drawButton(g, i, y, mx, my, dt, ease);

        if (tab == 1) {
            String hint = listening != null ? "Press a key or mouse button (Esc = none)"
                    : "Click a key box to set the keybind";
            Smooth.text(g, hint, rect(3, y)[0], y + (int) (496 * s), (int) (15 * s),
                    fade(0xAAFFFFFF, ease));
        }
        g.pose().popMatrix();
    }

    private void drawSky(GuiGraphics g, int y, float ease, float t) {
        int inset = (int) (8 * s);
        g.enableScissor(px + inset, y + inset, px + pw - inset, y + ph - inset);

        int glow = (int) (460 * s);
        Smooth.glow(g, px + (int) (pw * (0.3 + 0.3 * Math.sin(t * 0.35))),
                y + (int) (ph * (0.3 + 0.2 * Math.cos(t * 0.5))), glow, fade(0x30FFFFFF, ease));
        Smooth.glow(g, px + (int) (pw * (0.7 + 0.3 * Math.cos(t * 0.28))),
                y + (int) (ph * (0.7 + 0.2 * Math.sin(t * 0.42))), glow, fade(0x22FFFFFF, ease));

        Random r = new Random(7);
        for (int i = 0; i < 80; i++) {
            int x = px + r.nextInt(Math.max(1, pw));
            int sy = y + r.nextInt(Math.max(1, ph));
            float twinkle = 0.5f + 0.5f * (float) Math.sin(t * 2 + r.nextFloat() * 6.28f);
            int size = Math.max(2, (int) ((2 + r.nextInt(2)) * s));
            Smooth.rect(g, x, sy, size, size, size / 2, fade(0xFFFFFFFF, ease * twinkle * 0.6f));
        }

        int len = (int) (130 * s);
        for (int i = 0; i < 9; i++) {
            float time = t * (0.26f + i * 0.03f) + i * 0.37f;
            float p = time % 1f;
            Random path = new Random((int) time * 31L + i);
            int x = px + (int) (path.nextFloat() * pw * 1.4f) - (int) (p * pw * 0.9f);
            int sy = y - len / 2 + (int) (path.nextFloat() * ph * 0.5f) + (int) (p * pw * 0.45f);
            Smooth.streak(g, x, sy, len, fade(0xFFFFFFFF, ease * (float) Math.sin(p * Math.PI)));
        }
        g.disableScissor();
    }

    private void drawButton(GuiGraphics g, int i, int y, double mx, double my, float dt, float ease) {
        int[] b = rect(i, y);
        int bx = b[0], by = b[1], bw = b[2], bh = b[3];
        boolean over = !closing && inside(b, mx, my);

        if (over && !wasHovered[i]) play(SoundEvents.NOTE_BLOCK_HAT.value(), 1.8f, 0.25f);
        wasHovered[i] = over;
        hover[i] += ((over ? 1 : 0) - hover[i]) * Math.min(1, dt * 14);

        boolean selected = i < TABS.length && tab == i;
        int grow = (int) (4 * s * hover[i]);
        int radius = (int) (14 * s);
        int alpha = selected ? 0xEE : 0x22 + (int) (0x2E * hover[i]);
        int textColor = fade(selected ? 0xFF000000 : 0xFFFFFFFF, ease);
        Smooth.rect(g, bx - grow, by, bw + grow * 2, bh, radius, fade((alpha << 24) | 0xFFFFFF, ease));
        Smooth.outline(g, bx - grow, by, bw + grow * 2, bh, radius, fade(0x44FFFFFF, ease));

        int size = (int) (19 * s);
        int middle = by + bh / 2;
        if (i < TABS.length) {
            int icon = (int) (26 * s);
            Icons.draw(g, i, bx + (int) (16 * s), middle - icon / 2, icon, textColor);
            Smooth.text(g, TABS[i], bx + (int) (54 * s), middle, size, textColor);
            return;
        }

        int row = i - TABS.length;
        if (tab == 0 && row > 0) {
            center(g, row == 2 ? "Close"
                    : "Target: " + (LeafMaceClient.mobsOnly ? "Mob Only" : "Player Only"),
                    b, size, textColor);
        } else if (tab == 2 && row == HUD.length) {
            center(g, "Edit HUD", b, size, textColor);
        } else if (tab == 1) {
            Feature f = Feature.values()[row];
            Smooth.text(g, f.label, bx + (int) (20 * s), middle, size, textColor);
            drawSwitch(g, featureKnob, row, f.enabled, b, dt, ease);

            String name = listening == f ? "..." : f.key == InputConstants.UNKNOWN
                    ? "NONE" : f.key.getDisplayName().getString();
            int[] k = keyBox(b);
            Smooth.rect(g, k[0], k[1], k[2], k[3], (int) (10 * s),
                    fade(listening == f ? 0x88FFFFFF : 0x99000000, ease));
            Smooth.outline(g, k[0], k[1], k[2], k[3], (int) (10 * s), fade(0x88FFFFFF, ease));
            center(g, name, k, (int) (16 * s), textColor);
        } else {
            Setting x = tab == 0 ? Setting.SOUNDS : HUD[row];
            Smooth.text(g, x.label, bx + (int) (20 * s), middle, size, textColor);
            drawSwitch(g, settingKnob, x.ordinal(), x.on, b, dt, ease);
        }
    }

    private void center(GuiGraphics g, String text, int[] b, int size, int color) {
        Smooth.text(g, text, b[0] + (b[2] - Smooth.textWidth(text, size)) / 2,
                b[1] + b[3] / 2, size, color);
    }

    private void drawSwitch(GuiGraphics g, float[] knob, int index, boolean on,
                            int[] b, float dt, float ease) {
        knob[index] += ((on ? 1 : 0) - knob[index]) * Math.min(1, dt * 14);
        int tw = (int) (50 * s), th = (int) (24 * s);
        int tx = b[0] + b[2] - tw - (int) (18 * s), ty = b[1] + (b[3] - th) / 2;
        int shade = 0x44 + (int) ((0xFF - 0x44) * clamp(knob[index]));
        Smooth.rect(g, tx, ty, tw, th, th / 2, fade(0xFF000000 | shade * 0x010101, ease));
        int k = th - (int) (6 * s);
        int kx = tx + (int) (3 * s) + (int) ((tw - th) * knob[index]);
        Smooth.rect(g, kx, ty + (th - k) / 2, k, k, k / 2,
                fade(knob[index] > 0.5f ? 0xFF000000 : 0xFFFFFFFF, ease));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (closing) return false;
        if (listening != null) {
            bind(InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }
        if (event.button() != 0) return false;

        double scale = minecraft.getWindow().getGuiScale();
        double mx = event.x() * scale, my = event.y() * scale;
        int y = panelY();

        for (int i = 0; i < TABS.length + rows(); i++) {
            int[] b = rect(i, y);
            if (!inside(b, mx, my)) continue;
            int row = i - TABS.length;
            play(SoundEvents.UI_BUTTON_CLICK.value(), 1.1f, 0.8f);
            if (i < TABS.length) {
                tab = i;
            } else if (tab == 0) {
                if (row == 0) Setting.SOUNDS.on = !Setting.SOUNDS.on;
                if (row == 1) LeafMaceClient.mobsOnly = !LeafMaceClient.mobsOnly;
                if (row == 2) onClose();
            } else if (tab == 1) {
                Feature f = Feature.values()[row];
                if (inside(keyBox(b), mx, my)) listening = f;
                else f.enabled = !f.enabled;
            } else if (row == HUD.length) {
                minecraft.setScreen(new HudEditScreen());
            } else {
                HUD[row].on = !HUD[row].on;
            }
            LeafMaceClient.save();
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (listening != null) {
            if (event.isEscape()) bind(InputConstants.UNKNOWN);
            else if (LeafMaceClient.menuKey.matches(event)) listening = null;
            else if (event.key() >= 0) bind(InputConstants.Type.KEYSYM.getOrCreate(event.key()));
            return true;
        }
        if (LeafMaceClient.menuKey.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    private void bind(InputConstants.Key key) {
        listening.key = key;
        listening = null;
        play(SoundEvents.UI_BUTTON_CLICK.value(), 1.4f, 0.8f);
        LeafMaceClient.save();
    }

    @Override
    public void onClose() {
        if (!closing) play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 0.6f);
        closing = true;
        listening = null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int[] rect(int i, int y) {
        if (i < TABS.length) {
            return new int[]{px + (int) (22 * s), y + (int) ((108 + i * 68) * s),
                    (int) (164 * s), (int) (54 * s)};
        }
        return new int[]{px + (int) (232 * s), y + (int) ((102 + (i - TABS.length) * 54) * s),
                (int) (462 * s), (int) (46 * s)};
    }

    private int[] keyBox(int[] b) {
        int w = (int) (130 * s), h = (int) (34 * s);
        return new int[]{b[0] + b[2] - w - (int) (84 * s), b[1] + (b[3] - h) / 2, w, h};
    }

    private static boolean inside(int[] b, double mx, double my) {
        return mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
    }

    private int rows() {
        return tab == 0 ? 3 : tab == 1 ? Feature.values().length : HUD.length + 1;
    }

    private float ease() { return 1 - (float) Math.pow(1 - slide, 3); }

    private int panelY() { return py + (int) ((1 - ease()) * 220 * s); }

    private void play(SoundEvent sound, float pitch, float volume) {
        if (Setting.SOUNDS.on) {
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
