package com.leafmace;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class Effects {
    private static final double FLOW_SECONDS = 0.8;

    private static final class Burst {
        final Entity target;
        int age;

        Burst(Entity target) {
            this.target = target;
        }
    }

    /** offset = where you hit, relative to the target's feet. */
    private record Flow(LivingEntity target, Vec3 offset, long start) {}

    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final List<Flow> FLOWS = new ArrayList<>();
    private static boolean addedVision;

    public static void onHit(Player player, Entity target) {
        if (player != Minecraft.getInstance().player
                || !(target instanceof LivingEntity living)) return;

        if (Setting.MACE_BURST.on && player.getMainHandItem().is(Items.MACE)) {
            BURSTS.add(new Burst(target));
        }
        if (Setting.HIT_FLOW.on) {
            Vec3 eye = player.getEyePosition();
            Vec3 end = eye.add(player.getViewVector(1).scale(6));
            Vec3 point = target.getBoundingBox().clip(eye, end)
                    .orElse(target.getBoundingBox().getCenter());
            FLOWS.add(new Flow(living, point.subtract(target.position()), System.nanoTime()));
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            BURSTS.clear();
            FLOWS.clear();
            addedVision = false;
            return;
        }
        nightVision(mc);
        BURSTS.removeIf(b -> {
            mace(mc, b);
            return ++b.age > 14;
        });
    }

    /** Draws the hit flow every frame. */
    public static void render(WorldRenderContext context) {
        long now = System.nanoTime();
        FLOWS.removeIf(f -> (now - f.start()) / 1e9 > FLOW_SECONDS || f.target().isRemoved());
        if (FLOWS.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        VertexConsumer out = context.consumers().getBuffer(RenderTypes.debugQuads());
        PoseStack.Pose pose = context.matrices().last();
        Vec3 camera = context.worldState().cameraRenderState.pos;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);

        for (Flow f : FLOWS) {
            double progress = (now - f.start()) / 1e9 / FLOW_SECONDS;
            Vec3 feet = f.target().getPosition(partial).subtract(camera);
            ripples(out, pose, feet.add(f.offset()), progress);
            ribbons(out, pose, feet, f, progress);
        }
    }

    /** Rings spreading out from the exact spot you hit. */
    private static void ripples(VertexConsumer out, PoseStack.Pose pose, Vec3 hit, double progress) {
        Vec3 toCamera = hit.scale(-1).normalize();
        Vec3 center = hit.add(toCamera.scale(0.15));
        Vec3 right = toCamera.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1.0e-4 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = right.cross(toCamera).normalize();

        for (int ring = 0; ring < 4; ring++) {
            double p = progress * 1.6 - ring * 0.18;
            if (p <= 0 || p >= 1) continue;
            double radius = p * 0.9;
            int color = color(ring % 2 == 0, 1 - p);
            for (int i = 0; i < 32; i++) {
                double a = i * Math.PI / 16, b = (i + 1) * Math.PI / 16;
                Vec3 da = right.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                Vec3 db = right.scale(Math.cos(b)).add(up.scale(Math.sin(b)));
                quad(out, pose, color,
                        center.add(da.scale(radius)), center.add(db.scale(radius)),
                        center.add(db.scale(radius + 0.07)), center.add(da.scale(radius + 0.07)));
            }
        }
    }

    /** Black and white streams swirling up and down the body. */
    private static void ribbons(VertexConsumer out, PoseStack.Pose pose, Vec3 feet,
                                Flow f, double progress) {
        double radius = f.target().getBbWidth() * 0.8;
        double height = f.target().getBbHeight();

        for (int strand = 0; strand < 4; strand++) {
            int way = strand < 2 ? 1 : -1;
            for (int i = 0; i < 20; i++) {
                double alpha = (1 - progress) * (1 - i / 20.0);
                Vec3 a = point(feet, f.offset(), radius, height, strand, way, progress, i);
                Vec3 b = point(feet, f.offset(), radius, height, strand, way, progress, i + 1);
                Vec3 thick = new Vec3(0, 0.09 * (1 - i / 22.0), 0);
                quad(out, pose, color(strand % 2 == 0, alpha), a, b, b.add(thick), a.add(thick));
            }
        }
    }

    private static Vec3 point(Vec3 feet, Vec3 offset, double radius, double height,
                              int strand, int way, double progress, int i) {
        double angle = Math.atan2(offset.z, offset.x)
                + way * (progress * 9 - i * 0.2) + strand * Math.PI;
        double y = offset.y + way * (progress * 1.3 - i * 0.04);
        y = Math.max(0, Math.min(height, y));
        return feet.add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
    }

    private static int color(boolean white, double alpha) {
        int a = (int) (255 * Math.max(0, Math.min(1, alpha)));
        return (a << 24) | (white ? 0xFFFFFF : 0x000000);
    }

    private static void quad(VertexConsumer out, PoseStack.Pose pose, int color, Vec3... points) {
        for (Vec3 v : points) {
            out.addVertex(pose, (float) v.x, (float) v.y, (float) v.z).setColor(color);
        }
    }

    /** Big moving white and black shockwave for mace hits. */
    private static void mace(Minecraft mc, Burst b) {
        double r = 0.4 + b.age * 0.3;
        for (int i = 0; i < 40; i++) {
            double angle = i * Math.PI * 2 / 40;
            dust(mc, b.target.getX() + Math.cos(angle) * r, b.target.getY() + 0.15,
                    b.target.getZ() + Math.sin(angle) * r, angle * 3 + b.age, 1.4f);
        }
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6 + b.age * 0.6;
            dust(mc, b.target.getX() + Math.cos(angle) * 0.8,
                    b.target.getY() + b.age * 0.2 + (i % 3) * 0.25,
                    b.target.getZ() + Math.sin(angle) * 0.8, angle * 2, 1.2f);
        }
    }

    private static void dust(Minecraft mc, double x, double y, double z, double phase, float size) {
        int shade = (int) (127.5 + 127.5 * Math.sin(phase));
        mc.level.addParticle(new DustParticleOptions(shade * 0x010101, size), x, y, z, 0, 0, 0);
    }

    private static void nightVision(Minecraft mc) {
        if (Setting.NIGHT_VISION.on) {
            if (!mc.player.hasEffect(MobEffects.NIGHT_VISION)) {
                mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,
                        MobEffectInstance.INFINITE_DURATION, 0, false, false, false));
                addedVision = true;
            }
        } else if (addedVision) {
            mc.player.removeEffect(MobEffects.NIGHT_VISION);
            addedVision = false;
        }
    }
}
