package com.leafmace;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public class LeafMaceClient implements ClientModInitializer {
    public static KeyMapping menuKey;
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
            Effects.tick(client);
            while (menuKey.consumeClick()) {
                if (client.screen == null) client.setScreen(new LeafMenuScreen());
            }
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClientSide()) Effects.onHit(player, entity);
            return InteractionResult.PASS;
        });

        WorldRenderEvents.AFTER_ENTITIES.register(BlackHoleSky::render);
        WorldRenderEvents.AFTER_ENTITIES.register(Effects::render);

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("leafmace", "hud"),
                (graphics, delta) -> Hud.render(graphics));
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("leafmace.properties");
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("mobsOnly", String.valueOf(mobsOnly));
        for (Setting s : Setting.values()) p.setProperty(s.name(), String.valueOf(s.on));
        for (Feature f : Feature.values()) {
            p.setProperty(f.name() + ".on", String.valueOf(f.enabled));
            p.setProperty(f.name() + ".key", f.key.getName());
        }
        for (int i = 0; i < Hud.POS.length; i++) {
            p.setProperty("hud" + i, Hud.POS[i][0] + "," + Hud.POS[i][1]);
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
            mobsOnly = Boolean.parseBoolean(p.getProperty("mobsOnly", "false"));
            for (Setting s : Setting.values()) {
                s.on = Boolean.parseBoolean(p.getProperty(s.name(), String.valueOf(s.on)));
            }
            for (Feature f : Feature.values()) {
                f.enabled = Boolean.parseBoolean(
                        p.getProperty(f.name() + ".on", String.valueOf(f.enabled)));
                f.key = InputConstants.getKey(
                        p.getProperty(f.name() + ".key", InputConstants.UNKNOWN.getName()));
            }
            for (int i = 0; i < Hud.POS.length; i++) {
                String[] xy = p.getProperty("hud" + i, Hud.POS[i][0] + "," + Hud.POS[i][1]).split(",");
                Hud.POS[i][0] = Integer.parseInt(xy[0]);
                Hud.POS[i][1] = Integer.parseInt(xy[1]);
            }
        } catch (IOException | IllegalArgumentException e) {
            e.printStackTrace();
        }
    }
}
