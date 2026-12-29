package com.leafmace;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/** 0 = gear, 1 = spear, 2 = HUD screen. */
public final class Icons {
    private static final Map<String, Identifier> CACHE = new HashMap<>();

    public static void draw(GuiGraphics g, int type, int x, int y, int size, int color) {
        if ((color >>> 24) == 0 || size <= 0) return;
        Identifier id = CACHE.computeIfAbsent(type + "_" + size, name -> create(name, type, size));
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, size, size, size, size, color);
    }

    private static Identifier create(String name, int type, int size) {
        NativeImage img = new NativeImage(size, size, false);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float u = (x + 0.5f) / size - 0.5f;
                float v = (y + 0.5f) / size - 0.5f;
                float a = type == 0 ? gear(u, v, size) : type == 1 ? spear(u, v, size) : screen(u, v, size);
                img.setPixel(x, y, ((int) (clamp(a) * 255) << 24) | 0xFFFFFF);
            }
        }
        Identifier id = Identifier.fromNamespaceAndPath("leafmace", "icon/" + name);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img));
        return id;
    }

    private static float gear(float u, float v, int size) {
        float d = (float) Math.hypot(u, v);
        float teeth = clamp(0.5f + 2.5f * (float) Math.cos(8 * Math.atan2(v, u)));
        return Math.min((0.36f + 0.12f * teeth - d) * size + 0.5f, (d - 0.17f) * size + 0.5f);
    }

    private static float spear(float u, float v, int size) {
        float along = (u - v) * 0.7071f;
        float across = (u + v) * 0.7071f;
        float shaft = Math.min((0.055f - Math.abs(across)) * size,
                (0.5f - Math.abs(along + 0.1f)) * size) + 0.5f;
        float tip = (0.2f - (Math.abs(across) * 1.6f + Math.abs(along - 0.36f))) * size + 0.5f;
        return Math.max(clamp(shaft), clamp(tip));
    }

    private static float screen(float u, float v, int size) {
        float outer = Math.min(0.46f - Math.abs(u), 0.34f - Math.abs(v)) * size + 0.5f;
        float inner = Math.min(0.36f - Math.abs(u), 0.24f - Math.abs(v)) * size + 0.5f;
        float bar = Math.min(0.24f - Math.abs(u + 0.02f), 0.05f - Math.abs(v + 0.11f)) * size + 0.5f;
        return Math.max(clamp(outer) - clamp(inner), clamp(bar));
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }
}
