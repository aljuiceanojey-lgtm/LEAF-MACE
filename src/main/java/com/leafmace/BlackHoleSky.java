package com.leafmace;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

public final class BlackHoleSky {
    private static VertexConsumer out;
    private static PoseStack.Pose pose;

    public static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (!Setting.BLACK_HOLE.on || mc.level == null) return;
        out = context.consumers().getBuffer(RenderTypes.debugQuads());
        pose = context.matrices().last();
        double radius = mc.options.getEffectiveRenderDistance() * 16 * 1.8;
        double t = (System.nanoTime() / 1_000_000L % 3_600_000L) / 1000.0;

        // Black sky
        for (int i = 0; i < 32; i++) {
            for (int j = 0; j < 16; j++) {
                double a = i * Math.PI / 16, b = (i + 1) * Math.PI / 16;
                double c = -Math.PI / 2 + j * Math.PI / 16, d = c + Math.PI / 16;
                quad(dir(a, c).scale(radius), dir(b, c).scale(radius),
                        dir(b, d).scale(radius), dir(a, d).scale(radius), 0xFF000000, 0xFF000000);
            }
        }

        // Stars
        Random r = new Random(11);
        for (int i = 0; i < 500; i++) {
            Vec3 d = dir(r.nextDouble() * Math.PI * 2, Math.asin(r.nextDouble() * 2 - 1));
            double twinkle = 0.6 + 0.4 * Math.sin(t * 2 + i);
            dot(d.scale(radius * 0.92), d, radius * (0.001 + r.nextDouble() * 0.0015),
                    color(twinkle, 255));
        }

        // Shooting stars
        for (int i = 0; i < 8; i++) {
            double time = t * (0.3 + i * 0.04) + i * 0.41;
            double p = time % 1;
            Random path = new Random((long) time * 31 + i);
            double yaw = path.nextDouble() * Math.PI * 2 + p * 0.5;
            double pitch = 0.3 + path.nextDouble() * 0.9 - p * 0.25;
            Vec3 head = dir(yaw, pitch).scale(radius * 0.88);
            Vec3 tail = dir(yaw - 0.14, pitch + 0.07).scale(radius * 0.88);
            Vec3 side = head.subtract(tail).cross(head).normalize().scale(radius * 0.0018);
            int bright = color(1, (int) (255 * Math.sin(p * Math.PI)));
            quad(tail, tail, head.add(side), head.subtract(side), 0x00FFFFFF, bright);
        }

        // Black hole, drifting around the sky
        Vec3 center = dir(t * 0.03, 0.75 + 0.15 * Math.sin(t * 0.1));
        Vec3 right = center.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(center).normalize();
        disk(center, right, up, radius, t, 0, Math.PI, 0.86);
        for (int i = 0; i < 40; i++) {
            double a = i * Math.PI / 20, b = (i + 1) * Math.PI / 20;
            Vec3 mid = center.scale(radius * 0.83);
            quad(mid, mid, ring(center, right, up, radius * 0.83, a, 0.085, 1),
                    ring(center, right, up, radius * 0.83, b, 0.085, 1), 0xFF000000, 0xFF000000);
            quad(ring(center, right, up, radius * 0.82, a, 0.085, 1),
                    ring(center, right, up, radius * 0.82, b, 0.085, 1),
                    ring(center, right, up, radius * 0.82, b, 0.095, 1),
                    ring(center, right, up, radius * 0.82, a, 0.095, 1), 0xFFFFFFFF, 0xFFFFFFFF);
        }
        disk(center, right, up, radius, t, Math.PI, Math.PI * 2, 0.78);
    }

    /** Spinning flat disk. The back half draws behind the hole, the front half over it. */
    private static void disk(Vec3 c, Vec3 right, Vec3 up, double radius, double t,
                             double from, double to, double depth) {
        for (int band = 0; band < 6; band++) {
            double inner = 0.11 + band * 0.022, outer = inner + 0.02;
            for (int i = 0; i < 24; i++) {
                double a = from + (to - from) * i / 24, b = from + (to - from) * (i + 1) / 24;
                double glow = 0.55 + 0.45 * Math.sin(a * 3 - t * (3 - band * 0.3) + band);
                int col = color(glow, 230 - band * 30);
                double d = radius * depth;
                quad(ring(c, right, up, d, a, inner, 0.28), ring(c, right, up, d, b, inner, 0.28),
                        ring(c, right, up, d, b, outer, 0.28), ring(c, right, up, d, a, outer, 0.28),
                        col, col);
            }
        }
    }

    private static Vec3 ring(Vec3 c, Vec3 right, Vec3 up, double dist, double angle,
                             double size, double squash) {
        return c.add(right.scale(Math.cos(angle) * size))
                .add(up.scale(Math.sin(angle) * size * squash)).scale(dist);
    }

    private static Vec3 dir(double yaw, double pitch) {
        return new Vec3(Math.cos(pitch) * Math.cos(yaw), Math.sin(pitch),
                Math.cos(pitch) * Math.sin(yaw));
    }

    private static int color(double shade, int alpha) {
        int s = (int) (255 * Math.max(0, Math.min(1, shade)));
        return (alpha << 24) | s * 0x010101;
    }

    private static void dot(Vec3 p, Vec3 normal, double size, int col) {
        Vec3 a = normal.cross(new Vec3(0.3, 1, 0.2)).normalize().scale(size);
        Vec3 b = normal.cross(a).normalize().scale(size);
        quad(p.add(a), p.add(b), p.subtract(a), p.subtract(b), col, col);
    }

    private static void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int first, int second) {
        vertex(a, first);
        vertex(b, first);
        vertex(c, second);
        vertex(d, second);
    }

    private static void vertex(Vec3 v, int col) {
        out.addVertex(pose, (float) v.x, (float) v.y, (float) v.z).setColor(col);
    }
}
