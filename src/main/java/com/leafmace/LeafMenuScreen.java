package com.leafmace;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class LeafMenuScreen extends Screen {
    private static final String[] TABS = {"Settings", "Combo", "HUD"};
    private static final Setting[] HUD = {Setting.FPS, Setting.COORDS, Setting.HIT_FLOW,
            Setting.MACE_BURST, Setting.NIGHT_VISION, Setting.BLACK_HOLE};
    private static final int LIST_TOP = 142, LIST_BOTTOM = 480, STEP = 54;
    private static int tab = 0;

    private final float[] hover = new float[64];
    private final boolean[] wasHovered = new boolean[64];
    private final float[] settingKnob = new float[Setting.values().length];
    private final float[] featureKnob = new float[Feature.values().length];
    private final long start = System.nanoTime();
    private long last = start;
    private float slide, blur;
    private boolean closing, openSoundPlayed;
    private Feature listening;

    private String query = "";
    private boolean typing;
    private float scroll, scrollTarget;
    private boolean pressed, dragged;
    private double pressX, pressY;
    private float pressScroll;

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

        List<Integer> rows = visibleRows();
        scrollTarget = Math.max(0, Math.min(scrollTarget, maxScroll(rows.size())));
        scroll += (scrollTarget - scroll) * Math.min(1, dt * 16);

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

        for (int i = 0; i < TABS.length; i++) drawTab(g, i, y, mx, my, dt, ease);
        drawSearch(g, y, ease, (now - start) / 1e9f);

        g.enableScissor(px + (int) (222 * s), y + (int) (LIST_TOP * s),
                px + pw - (int) (10 * s), y + (int) (LIST_BOTTOM * s));
        boolean overList = inside(listArea(y), mx, my);
        for (int n = 0; n < rows.size(); n++) {
            drawRow(g, rows.get(n), rowRect(n, y), overList, mx, my, dt, ease);
        }
        g.disableScissor();

        float max = maxScroll(rows.size());
        if (max > 0) {
            float view = LIST_BOTTOM - LIST_TOP;
            int barHeight = (int) (view * view / (view + max) * s);
            int barY = y + (int) (LIST_TOP * s)
                    + (int) (((int) (view * s) - barHeight) * clamp(scroll / max));
            Smooth.rect(g, px + (int) (704 * s), barY, Math.max(2, (int) (5 * s)), barHeight,
                    (int) (2 * s), fade(0x99FFFFFF, ease));
        }

        if (rows.isEmpty()) {
            Smooth.text(g, "No results", px + (int) (232 * s), y + (int) (170 * s),
                    (int) (18 * s), fade(0xAAFFFFFF, ease));
        }
        if (tab == 1) {
            String hint = listening != null ? "Press a key or mouse button (Esc = none)"
                    : "Click a key box to set the keybind";
            Smooth.text(g, hint, px + (int) (232 * s), y + (int) (498 * s), (int) (15 * s),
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

    private void drawSearch(GuiGraphics g, int y, float ease, float t) {
        int[] b = searchRect(y);
        int radius = (int) (12 * s);
        Smooth.rect(g, b[0], b[1], b[2], b[3], radius, fade(typing ? 0x44FFFFFF : 0x99000000, ease));
        Smooth.outline(g, b[0], b[1], b[2], b[3], radius, fade(typing ? 0xCCFFFFFF : 0x55FFFFFF, ease));

        int size = (int) (17 * s);
        int tx = b[0] + (int) (16 * s), middle = b[1] + b[3] / 2;
        if (query.isEmpty() && !typing) {
            Smooth.text(g, "Search...", tx, middle, size, fade(0x88FFFFFF, ease));
            return;
        }
        int width = 0;
        if (!query.isEmpty()) {
            Smooth.text(g, query, tx, middle, size, fade(0xFFFFFFFF, ease));
            width = Smooth.textWidth(query, size);
        }
        if (typing && (int) (t * 2) % 2 == 0) {
            g.fill(tx + width + 2, middle - size / 2, tx + width + 4, middle + size / 2,
                    fade(0xFFFFFFFF, ease));
        }
    }

    private boolean updateHover(int id, int[] b, boolean allowed, double mx, double my, float dt) {
        boolean over = allowed && !closing && inside(b, mx, my);
        if (over && !wasHovered[id]) play(SoundEvents.NOTE_BLOCK_HAT.value(), 1.8f, 0.25f);
        wasHovered[id] = over;
        hover[id] += ((over ? 1 : 0) - hover[id]) * Math.min(1, dt * 14);
        return over;
    }

    private void drawBox(GuiGraphics g, int[] b, int id, boolean selected, float ease) {
        int grow = (int) (4 * s * hover[id]);
        int radius = (int) (14 * s);
        int alpha = selected ? 0xEE : 0x22 + (int) (0x2E * hover[id]);
        Smooth.rect(g, b[0] - grow, b[1], b[2] + grow * 2, b[3], radius, fade((alpha << 24) | 0xFFFFFF, ease));
        Smooth.outline(g, b[0] - grow, b[1], b[2] + grow * 2, b[3], radius, fade(0x44FFFFFF, ease));
    }

    private void drawTab(GuiGraphics g, int i, int y, double mx, double my, float dt, float ease) {
        int[] b = tabRect(i, y);
        updateHover(i, b, true, mx, my, dt);
        boolean selected = tab == i;
        drawBox(g, b, i, selected, ease);

        int color = fade(selected ? 0xFF000000 : 0xFFFFFFFF, ease);
        int middle = b[1] + b[3] / 2;
        int icon = (int) (26 * s);
        Icons.draw(g, i, b[0] + (int) (16 * s), middle - icon / 2, icon, color);
        Smooth.text(g, TABS[i], b[0] + (int) (54 * s), middle, (int) (19 * s), color);
    }

    private void drawRow(GuiGraphics g, int row, int[] b, boolean overList,
                         double mx, double my, float dt, float ease) {
        int id = TABS.length + row;
        updateHover(id, b, overList, mx, my, dt);
        drawBox(g, b, id, false, ease);

        int color = fade(0xFFFFFFFF, ease);
        int size = (int) (19 * s);
        int middle = b[1] + b[3] / 2;

        if ((tab == 0 && row > 0) || (tab == 2 && row == HUD.length)) {
            center(g, label(row), b, size, color);
            return;
        }

        Smooth.text(g, label(row), b[0] + (int) (20 * s), middle, size, color);
        if (tab == 1) {
            Feature f = Feature.values()[row];
            drawSwitch(g, featureKnob, row, f.enabled, b, dt, ease);

            String name = listening == f ? "..." : f.key == InputConstants.UNKNOWN
                    ? "NONE" : f.key.getDisplayName().getString();
            int[] k = keyBox(b);
            Smooth.rect(g, k[0], k[1], k[2], k[3], (int) (10 * s),
                    fade(listening == f ? 0x88FFFFFF : 0x99000000, ease));
            Smooth.outline(g, k[0], k[1], k[2], k[3], (int) (10 * s), fade(0x88FFFFFF, ease));
            center(g, name, k, (int) (16 * s), color);
        } else {
            Setting x = tab == 0 ? Setting.SOUNDS : HUD[row];
            drawSwitch(g, settingKnob, x.ordinal(), x.on, b, dt, ease);
        }
    }

    private String label(int row) {
        if (tab == 1) return Feature.values()[row].label;
        if (tab == 2) return row == HUD.length ? "Edit HUD" : HUD[row].label;
        if (row == 0) return Setting.SOUNDS.label;
        if (row == 2) return "Close";
        return "Target: " + (LeafMaceClient.mobsOnly ? "Mob Only" : "Player Only");
    }

    private List<Integer> visibleRows() {
        List<Integer> list = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT).trim();
        for (int i = 0; i < rows(); i++) {
            if (label(i).toLowerCase(Locale.ROOT).contains(q)) list.add(i);
        }
        return list;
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

        typing = inside(searchRect(y), mx, my);
        if (typing) return true;

        for (int i = 0; i < TABS.length; i++) {
            if (!inside(tabRect(i, y), mx, my)) continue;
            play(SoundEvents.UI_BUTTON_CLICK.value(), 1.1f, 0.8f);
            tab = i;
            query = "";
            scroll = scrollTarget = 0;
            return true;
        }

        if (inside(listArea(y), mx, my)) {
            pressed = true;
            dragged = false;
            pressX = mx;
            pressY = my;
            pressScroll = scrollTarget;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (!pressed) return false;
        double my = event.y() * minecraft.getWindow().getGuiScale();
        if (Math.abs(my - pressY) > 8 * s) dragged = true;
        if (dragged) {
            scrollTarget = pressScroll + (float) ((pressY - my) / s);
            scrollTarget = Math.max(0, Math.min(scrollTarget, maxScroll(visibleRows().size())));
            scroll = scrollTarget;
        }
        return true;
    }

    // A button activates on release, so dragging the list does not toggle it
    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!pressed || event.button() != 0) return false;
        pressed = false;
        if (dragged || closing) return true;

        int y = panelY();
        List<Integer> rows = visibleRows();
        for (int n = 0; n < rows.size(); n++) {
            int[] b = rowRect(n, y);
            if (!inside(b, pressX, pressY)) continue;
            click(rows.get(n), b);
            return true;
        }
        return true;
    }

    private void click(int row, int[] b) {
        play(SoundEvents.UI_BUTTON_CLICK.value(), 1.1f, 0.8f);
        if (tab == 0) {
            if (row == 0) Setting.SOUNDS.on = !Setting.SOUNDS.on;
            if (row == 1) LeafMaceClient.mobsOnly = !LeafMaceClient.mobsOnly;
            if (row == 2) onClose();
        } else if (tab == 1) {
            Feature f = Feature.values()[row];
            if (inside(keyBox(b), pressX, pressY)) listening = f;
            else f.enabled = !f.enabled;
        } else if (row == HUD.length) {
            minecraft.setScreen(new HudEditScreen());
        } else {
            HUD[row].on = !HUD[row].on;
        }
        LeafMaceClient.save();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scrollTarget -= (float) scrollY * STEP;
        scrollTarget = Math.max(0, Math.min(scrollTarget, maxScroll(visibleRows().size())));
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!typing || listening != null || query.length() >= 24) return false;
        query += new String(Character.toChars(event.codepoint()));
        scroll = scrollTarget = 0;
        return true;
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
        if (typing) {
            if (event.key() == InputConstants.KEY_BACKSPACE && !query.isEmpty()) {
                query = query.substring(0, query.length() - 1);
                scroll = scrollTarget = 0;
            }
            if (event.isEscape()) {
                typing = false;
                query = "";
            }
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
        typing = false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int[] tabRect(int i, int y) {
        return new int[]{px + (int) (22 * s), y + (int) ((108 + i * 68) * s),
                (int) (164 * s), (int) (54 * s)};
    }

    private int[] searchRect(int y) {
        return new int[]{px + (int) (232 * s), y + (int) (97 * s), (int) (462 * s), (int) (36 * s)};
    }

    private int[] listArea(int y) {
        return new int[]{px + (int) (222 * s), y + (int) (LIST_TOP * s),
                (int) (488 * s), (int) ((LIST_BOTTOM - LIST_TOP) * s)};
    }

    private int[] rowRect(int n, int y) {
        return new int[]{px + (int) (232 * s), y + (int) ((LIST_TOP + 2 + n * STEP - scroll) * s),
                (int) (462 * s), (int) (46 * s)};
    }

    private float maxScroll(int count) {
        return Math.max(0, count * STEP - 4 - (LIST_BOTTOM - LIST_TOP));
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
