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
    private static final String[] TABS = {"Settings", "Combo"};
    private static int tab = 0;

    // Buttons 0-1 are tabs, 2-5 are rows
    private final float[] hover = new float[6];
    private final boolean[] wasHovered = new boolean[6];
    private final float[] knob = new float[4];
    private final long start = System.nanoTime();
    private long last = start;
    private float slide, blur;
    private boolean closing, openSoundPlayed, listening;

    private float s;
    private int px, py, pw, ph;

    public LeafMenuScreen() {
        super(Component.literal("LEAF MACE"));
        for (int i = 0; i < knob.length; i++) knob[i] = isOn(i) ? 1 : 0;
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
        ph = (int) (480 * s);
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
        double mx = mouseX * guiScale;
        double my = mouseY * guiScale;
        int y = panelY();
        int radius = (int) (26 * s);

        g.pose().pushMatrix();
        g.pose().scale(1 / guiScale, 1 / guiScale);

        Smooth.rect(g, px, y, pw, ph, radius, fade(0xF2050505, ease));
        drawSky(g, y, ease, (now - start) / 1e9f);
        Smooth.outline(g, px, y, pw, ph, radius, fade(0x55FFFFFF, ease));

        String title = "LEAF MACE";
        int titleSize = (int) (40 * s);
        Smooth.text(g, title, px + (pw - Smooth.textWidth(title, titleSize)) / 2,
                y + (int) (48 * s), titleSize, fade(0xFFFFFFFF, ease));
        g.fill(px + (int) (24 * s), y + (int) (86 * s),
                px + pw - (int) (24 * s), y + (int) (86 * s) + 1, fade(0x55FFFFFF, ease));
        g.fill(px + (int) (206 * s), y + (int) (104 * s),
                px + (int) (206 * s) + 1, y + ph - (int) (24 * s), fade(0x44FFFFFF, ease));

        for (int i = 0; i < 2 + rows(); i++) drawButton(g, i, y, mx, my, dt, ease);

        if (tab == 1) {
            int size = (int) (15 * s);
            String hint = listening ? "Press a key or mouse button (Esc = none)"
                    : "Spear > left click > wind charge or empty slot";
            Smooth.text(g, hint, rect(2, y)[0], y + (int) (270 * s), size, fade(0xAAFFFFFF, ease));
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
            int startX = px + (int) (path.nextFloat() * pw * 1.4f);
            int startY = y - len / 2 + (int) (path.nextFloat() * ph * 0.5f);
            int x = startX - (int) (p * pw * 0.9f);
            int sy = startY + (int) (p * pw * 0.45f);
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

        boolean selected = i < 2 && tab == i;
        int grow = (int) (4 * s * hover[i]);
        int radius = (int) (14 * s);
        int alpha = selected ? 0xEE : 0x22 + (int) (0x2E * hover[i]);
        int textColor = fade(selected ? 0xFF000000 : 0xFFFFFFFF, ease);
        Smooth.rect(g, bx - grow, by, bw + grow * 2, bh, radius, fade((alpha << 24) | 0xFFFFFF, ease));
        Smooth.outline(g, bx - grow, by, bw + grow * 2, bh, radius, fade(0x44FFFFFF, ease));

        int size = (int) (20 * s);
        int middle = by + bh / 2;
        if (i < 2) {
            int icon = (int) (26 * s);
            Icons.draw(g, i, bx + (int) (16 * s), middle - icon / 2, icon, textColor);
            Smooth.text(g, TABS[i], bx + (int) (54 * s), middle, size, textColor);
            return;
        }

        int row = i - 2;
        String label;
        int toggle = -1;
        if (tab == 0) {
            label = new String[]{"FPS Display", "Coordinates", "Menu Sounds", "Close"}[row];
            if (row < 3) toggle = row;
        } else if (row == 0) {
            label = "EasySpear";
            toggle = 3;
        } else {
            String name = EasySpear.key == InputConstants.UNKNOWN
                    ? "none" : EasySpear.key.getDisplayName().getString();
            label = "[ keybind: " + (listening ? "..." : name) + " ]";
        }

        if (toggle < 0) {
            Smooth.text(g, label, bx + (bw - Smooth.textWidth(label, size)) / 2, middle, size, textColor);
            return;
        }
        Smooth.text(g, label, bx + (int) (20 * s), middle, size, textColor);

        knob[toggle] += ((isOn(toggle) ? 1 : 0) - knob[toggle]) * Math.min(1, dt * 14);
        int tw = (int) (50 * s), th = (int) (26 * s);
        int tx = bx + bw - tw - (int) (18 * s), ty = by + (bh - th) / 2;
        int shade = 0x44 + (int) ((0xFF - 0x44) * clamp(knob[toggle]));
        Smooth.rect(g, tx, ty, tw, th, th / 2, fade(0xFF000000 | shade * 0x010101, ease));
        int k = th - (int) (6 * s);
        int kx = tx + (int) (3 * s) + (int) ((tw - th) * knob[toggle]);
        Smooth.rect(g, kx, ty + (th - k) / 2, k, k, k / 2,
                fade(knob[toggle] > 0.5f ? 0xFF000000 : 0xFFFFFFFF, ease));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (closing) return false;
        if (listening) {
            bind(InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }
        if (event.button() != 0) return false;

        double scale = minecraft.getWindow().getGuiScale();
        double mx = event.x() * scale, my = event.y() * scale;
        int y = panelY();

        for (int i = 0; i < 2 + rows(); i++) {
            if (!inside(rect(i, y), mx, my)) continue;
            int row = i - 2;
            if (i < 2) {
                tab = i;
            } else if (tab == 0) {
                if (row == 0) LeafMaceClient.showFps = !LeafMaceClient.showFps;
                if (row == 1) LeafMaceClient.showCoords = !LeafMaceClient.showCoords;
                if (row == 2) LeafMaceClient.sounds = !LeafMaceClient.sounds;
                if (row == 3) onClose();
            } else {
                if (row == 0) EasySpear.enabled = !EasySpear.enabled;
                if (row == 1) listening = true;
            }
            play(SoundEvents.UI_BUTTON_CLICK.value(), 1.1f, 0.8f);
            LeafMaceClient.save();
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (listening) {
            if (event.isEscape()) bind(InputConstants.UNKNOWN);
            else if (LeafMaceClient.menuKey.matches(event)) listening = false;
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
        EasySpear.key = key;
        listening = false;
        play(SoundEvents.UI_BUTTON_CLICK.value(), 1.4f, 0.8f);
        LeafMaceClient.save();
    }

    @Override
    public void onClose() {
        if (!closing) play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 0.6f);
        closing = true;
        listening = false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** x, y, width, height of a button. */
    private int[] rect(int i, int y) {
        if (i < 2) {
            return new int[]{px + (int) (22 * s), y + (int) ((108 + i * 68) * s),
                    (int) (164 * s), (int) (54 * s)};
        }
        return new int[]{px + (int) (232 * s), y + (int) ((108 + (i - 2) * 72) * s),
                (int) (462 * s), (int) (58 * s)};
    }

    private static boolean inside(int[] b, double mx, double my) {
        return mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
    }

    private int rows() { return tab == 0 ? 4 : 2; }

    private float ease() { return 1 - (float) Math.pow(1 - slide, 3); }

    private int panelY() { return py + (int) ((1 - ease()) * 220 * s); }

    private static boolean isOn(int i) {
        return switch (i) {
            case 0 -> LeafMaceClient.showFps;
            case 1 -> LeafMaceClient.showCoords;
            case 2 -> LeafMaceClient.sounds;
            default -> EasySpear.enabled;
        };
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
