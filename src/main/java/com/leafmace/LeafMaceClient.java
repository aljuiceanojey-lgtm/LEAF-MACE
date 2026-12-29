package com.leafmace;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class LeafMaceClient implements ClientModInitializer {
    public static KeyMapping menuKey;
    public static boolean showFps, showCoords, sounds = true;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("leafmace", "main"));

        menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.leafmace.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.consumeClick()) {
                if (client.screen == null) client.setScreen(new LeafMenuScreen());
            }
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("leafmace", "hud"),
                (graphics, delta) -> renderHud(graphics));
    }

    private static void renderHud(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null) return;

        float inv = 1f / (float) mc.getWindow().getGuiScale();
        g.pose().pushMatrix();
        g.pose().scale(inv, inv);
        int y = 12;
        if (showFps) {
            hudLine(g, mc.getFps() + " FPS", y);
            y += 44;
        }
        if (showCoords) {
            hudLine(g, "XYZ " + mc.player.getBlockX() + "  " + mc.player.getBlockY()
                    + "  " + mc.player.getBlockZ(), y);
        }
        g.pose().popMatrix();
    }

    private static void hudLine(GuiGraphics g, String text, int y) {
        Smooth.rect(g, 12, y, Smooth.textWidth(text, 22) + 28, 36, 12, 0xA0000000);
        Smooth.text(g, text, 26, y + 18, 22, 0xFFFFFFFF);
    }
}
