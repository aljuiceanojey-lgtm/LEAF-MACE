package com.leafmace;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

public final class Flick {
    private static final float ANGLE = 90f; // change this for a bigger or smaller flick
    private static boolean queued;
    private static boolean out;

    public static void register() {
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide() && Feature.FLICK_HIT.enabled && !out
                    && (entity instanceof Mob || entity instanceof Player)) {
                queued = true;
            }
            return InteractionResult.PASS;
        });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null) {
                queued = false;
                out = false;
                return;
            }
            if (out) {
                // return right
                mc.player.setYRot(mc.player.getYRot() + ANGLE);
                out = false;
            } else if (queued) {
                // flick left
                mc.player.setYRot(mc.player.getYRot() - ANGLE);
                queued = false;
                out = true;
            }
        });
    }
}
