package com.leafmace;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public final class PearlCatchV2 {
    private static Vec3 lastPos;
    private static Vec3 movement = Vec3.ZERO;
    private static Vec3 pearlPos;
    private static Vec3 pearlVel;
    private static int age = -1;

    public static void register() {
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            if (mc.player == null) {
                lastPos = null;
                age = -1;
                return;
            }
            Vec3 now = mc.player.position();
            movement = lastPos == null ? Vec3.ZERO : now.subtract(lastPos);
            lastPos = now;
        });

        UseItemCallback.EVENT.register((player, level, hand) -> {
            var stack = player.getItemInHand(hand);
            if (level.isClientSide() && Feature.PEARL_V2.enabled
                    && stack.is(Items.ENDER_PEARL)
                    && !player.getCooldowns().isOnCooldown(stack)) {
                pearlPos = player.getEyePosition().add(0, -0.1, 0);
                pearlVel = player.getLookAngle().scale(1.5).add(carried(player.onGround()));
                age = 0;
            }
            return InteractionResult.PASS;
        });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (age < 0 || mc.player == null || mc.gameMode == null) return;
            if (++age < 2) return;
            age = -1;
            throwCharge(mc);
        });
    }

    // Walking and jumping add speed to anything you throw
    private static Vec3 carried(boolean onGround) {
        return new Vec3(movement.x, onGround ? 0 : movement.y, movement.z);
    }

    private static void throwCharge(Minecraft mc) {
        int slot = -1;
        for (int i = 0; i < 9; i++) {
            if (mc.player.getInventory().getItem(i).is(Items.WIND_CHARGE)) {
                slot = i;
                break;
            }
        }
        if (slot < 0) return;

        Vec3 aim = intercept(mc.player.getEyePosition(), carried(mc.player.onGround()));
        if (aim == null) return;

        float oldYaw = mc.player.getYRot();
        float oldPitch = mc.player.getXRot();
        int oldSlot = mc.player.getInventory().getSelectedSlot();

        float yaw = (float) (Mth.atan2(aim.z, aim.x) * 180 / Math.PI) - 90f;
        float pitch = (float) -(Mth.atan2(aim.y, Math.sqrt(aim.x * aim.x + aim.z * aim.z)) * 180 / Math.PI);

        select(mc, slot);
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        mc.player.setYRot(oldYaw);
        mc.player.setXRot(oldPitch);
        select(mc, oldSlot);
    }

    // Find the first point where the wind charge can meet the pearl
    private static Vec3 intercept(Vec3 eye, Vec3 carry) {
        Vec3 pos = pearlPos;
        Vec3 vel = pearlVel;
        for (int t = 1; t <= 80; t++) {
            vel = vel.add(0, -0.03, 0).scale(0.99);
            pos = pos.add(vel);
            int k = t - 1; // charge is thrown one tick after the pearl
            if (k < 1) continue;
            Vec3 need = pos.subtract(eye).subtract(carry.scale(k));
            if (need.length() >= 3 && need.length() <= 1.5 * k + 0.3) return need.normalize();
        }
        return null;
    }

    private static void select(Minecraft mc, int slot) {
        mc.player.getInventory().setSelectedSlot(slot);
        mc.player.connection.send(new ServerboundSetCarriedItemPacket(slot));
    }
}
