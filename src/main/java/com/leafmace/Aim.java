package com.leafmace;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;

public final class Aim {
    private static final double RANGE = 60;
    private static boolean launched;
    private static double lastY = Double.NaN;
    private static LivingEntity target;
    private static Vec3 lead = Vec3.ZERO;
    private static final ArrayDeque<Vec3> HISTORY = new ArrayDeque<>();

    public static void reset() {
        launched = false;
        lastY = Double.NaN;
        target = null;
        HISTORY.clear();
    }

    public static LivingEntity target() {
        return target;
    }

    public static LivingEntity find(Minecraft mc, double range) {
        LivingEntity best = null;
        double bestDistance = range * range;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || !valid(mc, living)) continue;
            double d = e.getBoundingBox().distanceToSqr(mc.player.getEyePosition());
            if (d < bestDistance) {
                best = living;
                bestDistance = d;
            }
        }
        return best;
    }

    private static boolean valid(Minecraft mc, LivingEntity e) {
        if (e == mc.player || !e.isAlive() || e.isRemoved() || e.isSpectator()) return false;
        if (LeafMaceClient.mobsOnly ? !(e instanceof Mob) : !(e instanceof Player)) return false;
        return mc.player.hasLineOfSight(e);
    }

    public static void tick(Minecraft mc, boolean busy) {
        boolean blasted = mc.player.getDeltaMovement().y > 0.65;
        boolean teleported = !Double.isNaN(lastY) && mc.player.getY() - lastY > 3;
        lastY = mc.player.getY();
        if (blasted || teleported) launched = true;
        else if (mc.player.onGround() || mc.player.isInWater() || mc.player.isFallFlying()) {
            launched = false;
        }

        boolean wanted = Feature.AIMBOT.enabled || Feature.SPEAR_DIVE.enabled;
        if (busy || !launched || !wanted) {
            target = null;
            HISTORY.clear();
            return;
        }

        // Stay locked on the same target instead of jumping between players
        if (target == null || !valid(mc, target) || mc.player.distanceTo(target) > RANGE) {
            target = find(mc, RANGE);
            HISTORY.clear();
        }
        if (target == null) return;

        HISTORY.addLast(target.position());
        if (HISTORY.size() > 6) HISTORY.removeFirst();
        lead = Feature.PREDICTION.enabled ? predict(mc) : Vec3.ZERO;
    }

    private static Vec3 predict(Minecraft mc) {
        if (HISTORY.size() < 2) return Vec3.ZERO;
        Vec3 velocity = HISTORY.getLast().subtract(HISTORY.getFirst())
                .scale(1.0 / (HISTORY.size() - 1));

        double y = mc.player.getEyeY();
        double vy = mc.player.getDeltaMovement().y;
        double goal = target.getBoundingBox().maxY + 3;
        int ticks = 0;
        while (ticks < 20 && (vy > 0 || y > goal)) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            ticks++;
        }

        Vec3 result = new Vec3(velocity.x * ticks, 0, velocity.z * ticks);
        return result.length() > 4 ? result.normalize().scale(4) : result;
    }

    public static void frame(Minecraft mc) {
        if (mc.player == null || mc.screen != null || target == null || !target.isAlive()) return;

        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 eye = mc.player.getEyePosition(partial);
        Vec3 pos = target.getPosition(partial);
        AABB box = target.getBoundingBox().move(pos.subtract(target.position()));
        Vec3 point = new Vec3(pos.x, Mth.clamp(eye.y, box.minY + 0.3, box.maxY - 0.2), pos.z);

        // No lead when close, full lead when 12 or more blocks away
        double strength = Mth.clamp((eye.distanceTo(point) - 4) / 8, 0, 1);
        Vec3 d = point.add(lead.scale(strength)).subtract(eye);

        float yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90;
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        mc.player.setYRot(mc.player.getYRot() + Mth.wrapDegrees(yaw - mc.player.getYRot()));
        mc.player.setXRot(Mth.clamp(pitch, -90, 90));
    }
}
