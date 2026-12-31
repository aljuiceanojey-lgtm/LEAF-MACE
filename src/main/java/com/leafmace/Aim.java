package com.leafmace;

import com.leafmace.mixin.MinecraftInvoker;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.tags.ItemTags;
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
    private static boolean lunged;
    private static boolean paused;
    private static int oldSlot = -1;
    private static int spearTicks;
    private static double lastY = Double.NaN;
    private static long lastTick = -1;
    private static long lastSeen;

    public static LivingEntity target() {
        return target;
    }

    public static void tick(Minecraft mc, boolean pause) {
        paused = pause;
        frame(mc);
    }

    public static void reset() {
        target = null;
        history.clear();
        lastTick = -1;
    }

    public static void frame(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            reset();
            launched = false;
            lunged = false;
            paused = false;
            oldSlot = -1;
            lastY = Double.NaN;
            return;
        }

        double y = mc.player.getY();
        double vy = mc.player.getDeltaMovement().y;
        if (vy > 0.55 || (!Double.isNaN(lastY) && y - lastY > 3)) {
            launched = true;
        } else if (mc.player.onGround() || mc.player.isInWater() || mc.player.isFallFlying()) {
            launched = false;
            lunged = false;
            spearTicks = 0;
            restoreSlot(mc);
        }
        lastY = y;

        boolean active = Feature.AIMBOT.enabled || Feature.SPEAR_DIVE.enabled;
        if (!active || !launched || paused || mc.screen != null) {
            reset();
            return;
        }

        long tick = mc.level.getGameTime();
        if (target != null && valid(mc, target) && mc.player.hasLineOfSight(target)) {
            lastSeen = tick;
        }
        // Keep the target for 1 second if something briefly blocks the view
        if (target == null || !valid(mc, target) || tick - lastSeen > 20) {
            reset();
            target = find(mc, RANGE);
            if (target == null) return;
            lastSeen = tick;
        }

        boolean newTick = false;
        if (tick != lastTick) {
            lastTick = tick;
            newTick = true;
            history.addLast(target.position());
            if (history.size() > 8) history.removeFirst();
        }

        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 eye = mc.player.getEyePosition(partial);
        Vec3 base = target.getPosition(partial);
        double dist = eye.distanceTo(base);

        Vec3 lead = predict(mc, dist);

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

        if (newTick) lunge(mc, dist);
    }

    private static Vec3 predict(Minecraft mc, double dist) {
        if (!Feature.PREDICTION.enabled || history.size() < 4 || dist <= 5) return Vec3.ZERO;

        Vec3[] p = history.toArray(new Vec3[0]);
        int last = p.length - 1;
        Vec3 average = p[last].subtract(p[0]).scale(1.0 / last).multiply(1, 0, 1);
        Vec3 recent = p[last].subtract(p[last - 2]).scale(0.5).multiply(1, 0, 1);
        if (recent.length() < 0.05) return Vec3.ZERO;

        boolean straight = average.length() > 0.05
                && average.normalize().dot(recent.normalize()) > 0.85;

        double speed = Math.max(mc.player.getDeltaMovement().length(), 1.2);
        double ticks = Math.min(dist / speed, straight ? 12 : 5);
        double strength = Mth.clamp((dist - 5) / 7, 0, 1);

        Vec3 velocity = straight ? average.add(recent).scale(0.5) : recent;
        Vec3 lead = velocity.scale(ticks * strength);
        double max = straight ? 4 : 1.5;
        return lead.length() > max ? lead.normalize().scale(max) : lead;
    }

    private static void lunge(Minecraft mc, double dist) {
        if (!Feature.SPEAR_DIVE.enabled || lunged || dist < 8 || dist > 40) return;
        if (mc.player.isUsingItem() || mc.options.keyUse.isDown()) return;

        if (!mc.player.getMainHandItem().is(ItemTags.SPEARS)) {
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).is(ItemTags.SPEARS)) {
                    oldSlot = mc.player.getInventory().getSelectedSlot();
                    select(mc, i);
                    spearTicks = 0;
                    break;
                }
            }
            return;
        }

        // You pulled out the spear yourself, so the lunge is yours
        if (oldSlot < 0) return;

        if (++spearTicks >= 2 && dist <= 30 && mc.player.getAttackStrengthScale(0) >= 1f) {
            ((MinecraftInvoker) mc).leafmace$startAttack();
            lunged = true;
        }
    }

    private static void restoreSlot(Minecraft mc) {
        if (oldSlot >= 0 && !mc.options.keyUse.isDown()
                && mc.player.getMainHandItem().is(ItemTags.SPEARS)) {
            select(mc, oldSlot);
        }
        oldSlot = -1;
    }

    private static void select(Minecraft mc, int slot) {
        mc.player.getInventory().setSelectedSlot(slot);
        mc.player.connection.send(new ServerboundSetCarriedItemPacket(slot));
    }

    public static LivingEntity find(Minecraft mc, double range) {
        LivingEntity best = null;
        double bestDist = range * range;
        for (var entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || !valid(mc, living)) continue;
            double d = mc.player.distanceToSqr(living);
            if (d < bestDist && mc.player.hasLineOfSight(living)) {
                bestDist = d;
                best = living;
            }
        }
        return best;
    }

    private static boolean valid(Minecraft mc, LivingEntity e) {
        if (e == mc.player || !e.isAlive() || e.isRemoved() || e.level() != mc.level) return false;
        if (LeafMaceClient.mobsOnly ? !(e instanceof Mob) : !(e instanceof Player)) return false;
        if (e.isSpectator()) return false;
        return mc.player.distanceToSqr(e) <= RANGE * RANGE;
    }
}
