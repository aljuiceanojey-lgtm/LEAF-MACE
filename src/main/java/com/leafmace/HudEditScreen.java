package com.leafmace;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class HudEditScreen extends Screen {
    private int dragging = -1;
    private double offsetX, offsetY;

    public HudEditScreen() {
        super(Component.literal("Edit HUD"));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0x88000000);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        if (minecraft.player == null) return;
        float inv = 1f / (float) minecraft.getWindow().getGuiScale();
        g.pose().pushMatrix();
        g.pose().scale(inv, inv);
        for (int i = 0; i < Hud.POS.length; i++) {
            Hud.box(g, i);
            Smooth.outline(g, Hud.POS[i][0], Hud.POS[i][1], Hud.width(i), 36, 12, 0xFFFFFFFF);
        }
        int[] b = back();
        Smooth.rect(g, b[0], b[1], b[2], b[3], 16, 0xEEFFFFFF);
        Smooth.text(g, "Back", b[0] + (b[2] - Smooth.textWidth("Back", 26)) / 2,
                b[1] + b[3] / 2, 26, 0xFF000000);
        g.pose().popMatrix();
    }

    private int[] back() {
        int w = minecraft.getWindow().getWidth(), h = minecraft.getWindow().getHeight();
        return new int[]{w / 2 - 90, h - 110, 180, 56};
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double scale = minecraft.getWindow().getGuiScale();
        double mx = event.x() * scale, my = event.y() * scale;
        int[] b = back();
        if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) {
            onClose();
            return true;
        }
        for (int i = 0; i < Hud.POS.length; i++) {
            if (mx >= Hud.POS[i][0] && mx < Hud.POS[i][0] + Hud.width(i)
                    && my >= Hud.POS[i][1] && my < Hud.POS[i][1] + 36) {
                dragging = i;
                offsetX = mx - Hud.POS[i][0];
                offsetY = my - Hud.POS[i][1];
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging < 0) return false;
        double scale = minecraft.getWindow().getGuiScale();
        int maxX = minecraft.getWindow().getWidth() - Hud.width(dragging);
        int maxY = minecraft.getWindow().getHeight() - 36;
        Hud.POS[dragging][0] = (int) Math.max(0, Math.min(maxX, event.x() * scale - offsetX));
        Hud.POS[dragging][1] = (int) Math.max(0, Math.min(maxY, event.y() * scale - offsetY));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = -1;
        return true;
    }

    @Override
    public void onClose() {
        LeafMaceClient.save();
        minecraft.setScreen(new LeafMenuScreen());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
