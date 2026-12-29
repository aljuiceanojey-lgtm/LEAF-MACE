package com.leafmace;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class Aim {
    private static final double RANGE = 60;
    private static boolean launched;
    private static double lastY = Double.NaN;

    public static void reset() {
        launched = false;
        lastY = Double.NaN;
    }

    /** Pinakamalapit na target na nakikita mo. */
    public static LivingEntity find(Minecraft mc, double range) {
        Vec3 eye = mc.player.getEyePosition();
        LivingEntity best = null;
        double bestDistance = range * range;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == mc.player || !(e instanceof LivingEntity living)
                    || !living.isAlive() || e.isSpectator()) continue;
            if (LeafMaceClient.mobsOnly ? !(e instanceof Mob) : !(e instanceof Player)) continue;
            double d = e.getBoundingBox().distanceToSqr(eye);
            if (d < bestDistance && mc.player.hasLineOfSight(e)) {
                best = living;
                bestDistance = d;
            }
        }
        return best;
    }

    public static void tick(Minecraft mc, boolean busy) {
        // Wind charge = malakas na tulak pataas. Pearl = biglang TP pataas.
        boolean blasted = mc.player.getDeltaMovement().y > 0.65;
        boolean teleported = !Double.isNaN(lastY) && mc.player.getY() - lastY > 3;
        lastY = mc.player.getY();

        if (blasted || teleported) {
            launched = true;
        } else if (mc.player.onGround() || mc.player.isInWater() || mc.player.isFallFlying()) {
            launched = false;
        }

        if (busy || !launched || !Feature.AIMBOT.enabled) return;
        LivingEntity target = find(mc, RANGE);
        if (target == null) return;

        Vec3 point = target.getBoundingBox().getCenter();
        Vec3 eye = mc.player.getEyePosition();
        if (eye.distanceTo(point) > 5) point = predict(mc, target, point);

        Vec3 d = point.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90;
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));

        float turn = Mth.clamp(Mth.wrapDegrees(yaw - mc.player.getYRot()) * 0.7f, -45, 45);
        float tilt = Mth.clamp((pitch - mc.player.getXRot()) * 0.7f, -45, 45);
        mc.player.setYRot(mc.player.getYRot() + turn);
        mc.player.setXRot(Mth.clamp(mc.player.getXRot() + tilt, -90, 90));
    }

    /** Tantiya kung ilang tick bago ka bumagsak, tapos kung saan pupunta ang target. */
    private static Vec3 predict(Minecraft mc, LivingEntity target, Vec3 point) {
        double y = mc.player.getY();
        double vy = mc.player.getDeltaMovement().y;
        int ticks = 0;
        while (ticks < 20 && (vy > 0 || y > target.getY() + 2)) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            ticks++;
        }
        return point.add((target.getX() - target.xo) * ticks, 0, (target.getZ() - target.zo) * ticks);
    }
}
