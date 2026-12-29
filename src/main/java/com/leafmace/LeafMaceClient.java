package com.leafmace;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public class LeafMaceClient implements ClientModInitializer {
    public static KeyMapping menuKey;
    public static boolean showFps, showCoords, sounds = true;
    public static boolean mobsOnly;

    @Override
    public void onInitializeClient() {
        load();
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("leafmace", "main"));

        menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.leafmace.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));

        ClientTickEvents.START_CLIENT_TICK.register(Combat::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.consumeClick()) {
                if (client.screen == null) client.setScreen(new LeafMenuScreen());
            }
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("leafmace", "hud"),
                (graphics, delta) -> renderHud(graphics));
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("leafmace.properties");
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("fps", String.valueOf(showFps));
        p.setProperty("coords", String.valueOf(showCoords));
        p.setProperty("sounds", String.valueOf(sounds));
        p.setProperty("mobsOnly", String.valueOf(mobsOnly));
        for (Feature f : Feature.values()) {
            p.setProperty(f.name() + ".on", String.valueOf(f.enabled));
            p.setProperty(f.name() + ".key", f.key.getName());
        }
        try (Writer out = Files.newBufferedWriter(file())) {
            p.store(out, "LEAF MACE");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static void load() {
        if (!Files.exists(file())) return;
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(file())) {
            p.load(in);
            showFps = Boolean.parseBoolean(p.getProperty("fps", "false"));
            showCoords = Boolean.parseBoolean(p.getProperty("coords", "false"));
            sounds = Boolean.parseBoolean(p.getProperty("sounds", "true"));
            mobsOnly = Boolean.parseBoolean(p.getProperty("mobsOnly", "false"));
            for (Feature f : Feature.values()) {
                f.enabled = Boolean.parseBoolean(
                        p.getProperty(f.name() + ".on", String.valueOf(f.enabled)));
                f.key = InputConstants.getKey(
                        p.getProperty(f.name() + ".key", InputConstants.UNKNOWN.getName()));
            }
        } catch (IOException | IllegalArgumentException e) {
            e.printStackTrace();
        }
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
            y += 44;
        }
        if ((Feature.AUTO_MACE.enabled || Feature.STUN_SLAM.enabled) && Combat.falling(mc.player)) {
            long hearts = Math.round(Combat.smashDamage(mc.player.fallDistance) / 2);
            hudLine(g, "Smash ~" + hearts + " hearts", y);
        }
        g.pose().popMatrix();
    }

    private static void hudLine(GuiGraphics g, String text, int y) {
        Smooth.rect(g, 12, y, Smooth.textWidth(text, 22) + 28, 36, 12, 0xA0000000);
        Smooth.text(g, text, 26, y + 18, 22, 0xFFFFFFFF);
    }
}
