package com.leafmace;

import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class Aim {
    private static final double RANGE = 60;
    private static final ArrayDeque<Vec3> history = new ArrayDeque<>();
    private static LivingEntity target;
    private static boolean launched;
    private static double lastY = Double.NaN;
    private static long lastTick = -1;

    public static LivingEntity target() {
        return target;
    }

    public static void frame(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            reset();
            launched = false;
            lastY = Double.NaN;
            return;
        }

        double y = mc.player.getY();
        if (mc.player.getDeltaMovement().y > 0.65 || (!Double.isNaN(lastY) && y - lastY > 3)) {
            launched = true;
        } else if (mc.player.onGround() || mc.player.isInWater() || mc.player.isFallFlying()) {
            launched = false;
        }
        lastY = y;

        boolean active = Feature.AIMBOT.enabled || Feature.SPEAR_DIVE.enabled;
        if (!active || !launched || mc.screen != null) {
            reset();
            return;
        }

        if (target == null || !valid(mc, target, RANGE)) {
            reset();
            target = find(mc, RANGE);
            if (target == null) return;
        }

        long tick = mc.level.getGameTime();
        if (tick != lastTick) {
            lastTick = tick;
            history.addLast(target.position());
            if (history.size() > 5) history.removeFirst();
        }

        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 eye = mc.player.getEyePosition(partial);
        Vec3 base = target.getPosition(partial);
        double dist = eye.distanceTo(base);

        Vec3 lead = Vec3.ZERO;
        if (Feature.PREDICTION.enabled && history.size() >= 3 && dist > 5) {
            Vec3 velocity = history.peekLast().subtract(history.peekFirst())
                    .scale(1.0 / (history.size() - 1));
            double speed = Math.max(mc.player.getDeltaMovement().length(), 0.8);
            double ticks = Math.min(dist / speed, 10);
            double strength = Mth.clamp((dist - 5) / 8, 0, 1);
            lead = new Vec3(velocity.x, 0, velocity.z).scale(ticks * strength);
            if (lead.length() > 3) lead = lead.normalize().scale(3);
        }

        double height = target.getBbHeight();
        double aimY = Mth.clamp(eye.y, base.y + height * 0.3, base.y + height * 0.85);
        double dx = base.x + lead.x - eye.x;
        double dy = aimY - eye.y;
        double dz = base.z + lead.z - eye.z;

        float yaw = (float) (Mth.atan2(dz, dx) * 180 / Math.PI) - 90f;
        float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180 / Math.PI);

        float current = mc.player.getYRot();
        mc.player.setYRot(current + Mth.wrapDegrees(yaw - current));
        mc.player.setXRot(Mth.clamp(pitch, -90f, 90f));
    }

    public static LivingEntity find(Minecraft mc, double range) {
        LivingEntity best = null;
        double bestDist = range * range;
        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || !valid(mc, living, range)) continue;
            double d = mc.player.distanceToSqr(living);
            if (d < bestDist) {
                bestDist = d;
                best = living;
            }
        }
        return best;
    }

    private static boolean valid(Minecraft mc, LivingEntity e, double range) {
        if (e == mc.player || !e.isAlive() || e.isRemoved() || e.level() != mc.level) return false;
        if (LeafMaceClient.mobsOnly ? !(e instanceof Mob) : !(e instanceof Player)) return false;
        if (e.isSpectator()) return false;
        return mc.player.distanceToSqr(e) <= range * range && mc.player.hasLineOfSight(e);
    }

    private static void reset() {
        target = null;
        history.clear();
        lastTick = -1;
    }
}
