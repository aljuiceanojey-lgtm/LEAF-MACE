package com.leafmace;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public final class Hud {
    // FPS, coordinates, smash damage (screen pixels)
    public static final int[][] POS = {{12, 12}, {12, 56}, {12, 100}};

    public static String text(int i) {
        Minecraft mc = Minecraft.getInstance();
        if (i == 0) return mc.getFps() + " FPS";
        if (i == 1) {
            return "XYZ " + mc.player.getBlockX() + "  " + mc.player.getBlockY()
                    + "  " + mc.player.getBlockZ();
        }
        return "Smash ~" + Math.round(Combat.smashDamage(mc.player.fallDistance) / 2) + " hearts";
    }

    public static int width(int i) {
        return Smooth.textWidth(text(i), 22) + 28;
    }

    public static void box(GuiGraphics g, int i) {
        Smooth.rect(g, POS[i][0], POS[i][1], width(i), 36, 12, 0xA0000000);
        Smooth.text(g, text(i), POS[i][0] + 14, POS[i][1] + 18, 22, 0xFFFFFFFF);
    }

    public static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null) return;

        float inv = 1f / (float) mc.getWindow().getGuiScale();
        g.pose().pushMatrix();
        g.pose().scale(inv, inv);
        if (Setting.FPS.on) box(g, 0);
        if (Setting.COORDS.on) box(g, 1);
        if ((Feature.AUTO_MACE.enabled || Feature.STUN_SLAM.enabled) && Combat.falling(mc.player)) {
            box(g, 2);
        }
        g.pose().popMatrix();
    }
}
