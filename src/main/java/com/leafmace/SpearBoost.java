package com.leafmace;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.phys.Vec3;

public final class SpearBoost {
    private static final double POWER = 1.2; // higher = longer boost
    private static boolean wasDown;

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            boolean down = mc.options.keyAttack.isDown();
            boolean clicked = down && !wasDown;
            wasDown = down;

            if (!clicked || !Feature.SPEAR_BOOST.enabled || mc.player == null || mc.screen != null) return;
            if (!mc.hasSingleplayerServer()) return;
            if (!mc.player.getMainHandItem().is(ItemTags.SPEARS)) return;

            Vec3 look = mc.player.getLookAngle();
            Vec3 move = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(look.x * POWER, Math.max(move.y, 0.1), look.z * POWER);
        });
    }
}
