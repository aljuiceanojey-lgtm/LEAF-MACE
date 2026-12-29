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
    private static LivingEntity target;
    private static Vec3 velocity = Vec3.ZERO, lead = Vec3.ZERO;
    private static long lastFrame;

    public static void reset() {
        launched = false;
        lastY = Double.NaN;
        target = null;
    }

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
        boolean blasted = mc.player.getDeltaMovement().y > 0.65;
        boolean teleported = !Double.isNaN(lastY) && mc.player.getY() - lastY > 3;
        lastY = mc.player.getY();
        if (blasted || teleported) launched = true;
        else if (mc.player.onGround() || mc.player.isInWater() || mc.player.isFallFlying()) {
            launched = false;
        }

        if (busy || !launched || !Feature.AIMBOT.enabled) {
            target = null;
            return;
        }
        LivingEntity found = find(mc, RANGE);
        if (found != target) velocity = Vec3.ZERO;
        target = found;
        if (target == null) return;

        // Smoothed target speed, so jittery movement does not shake the aim
        Vec3 moved = new Vec3(target.getX() - target.xo, target.getY() - target.yo,
                target.getZ() - target.zo);
        velocity = velocity.scale(0.6).add(moved.scale(0.4));
        lead = Feature.PREDICTION.enabled ? predict(mc) : Vec3.ZERO;
    }

    /** Simulate your fall until you are close enough, then lead the target by that time. */
    private static Vec3 predict(Minecraft mc) {
        Vec3 me = mc.player.getEyePosition();
        Vec3 mine = mc.player.getDeltaMovement();
        Vec3 center = target.getBoundingBox().getCenter();
        double vy = mine.y;
        int ticks = 0;
        while (ticks < 20 && me.distanceTo(center.add(velocity.x * ticks, 0, velocity.z * ticks)) > 3) {
            me = me.add(mine.x, vy, mine.z);
            vy = (vy - 0.08) * 0.98;
            ticks++;
        }
        double up = target.onGround() ? 0 : Mth.clamp(velocity.y * Math.min(ticks, 5), -2, 2);
        Vec3 result = new Vec3(velocity.x * ticks, up, velocity.z * ticks);
        return result.length() > 6 ? result.normalize().scale(6) : result;
    }

    /** Runs every frame so the camera moves smoothly. */
    public static void frame(Minecraft mc) {
        long now = System.nanoTime();
        double dt = Math.min((now - lastFrame) / 1e9, 0.05);
        lastFrame = now;
        if (mc.player == null || mc.screen != null || target == null || !target.isAlive()) return;

        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 point = target.getPosition(partial).add(0, target.getBbHeight() * 0.55, 0).add(lead);
        Vec3 d = point.subtract(mc.player.getEyePosition(partial));
        float yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90;
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));

        float smooth = (float) (1 - Math.exp(-dt * 18));
        mc.player.setYRot(mc.player.getYRot()
                + Mth.wrapDegrees(yaw - mc.player.getYRot()) * smooth);
        mc.player.setXRot(Mth.clamp(mc.player.getXRot()
                + (pitch - mc.player.getXRot()) * smooth, -90, 90));
    }
}
