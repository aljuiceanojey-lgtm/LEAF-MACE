package com.leafmace;

import com.leafmace.mixin.MinecraftInvoker;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Predicate;

public final class EasySpear {
    public static boolean enabled = true;
    public static InputConstants.Key key = InputConstants.UNKNOWN;

    private static boolean pressed, swapAway;
    private static int previous;

    public static void onKey(InputConstants.Key input) {
        if (enabled && key != InputConstants.UNKNOWN && input.equals(key)
                && Minecraft.getInstance().screen == null) {
            pressed = true;
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.screen != null) {
            pressed = swapAway = false;
            return;
        }
        Inventory inv = mc.player.getInventory();

        // Tick 2: leave the spear
        if (swapAway) {
            int slot = find(inv, stack -> stack.is(Items.WIND_CHARGE));
            if (slot < 0) slot = find(inv, ItemStack::isEmpty);
            if (slot < 0) slot = previous;
            inv.setSelectedSlot(slot);
            swapAway = pressed = false;
            return;
        }

        if (!pressed) return;
        pressed = false;

        // Tick 1: select the spear and left click
        int spear = find(inv, stack ->
                BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_spear"));
        if (spear < 0) {
            mc.player.displayClientMessage(Component.literal("No spear in hotbar"), true);
            return;
        }
        previous = inv.getSelectedSlot();
        inv.setSelectedSlot(spear);
        ((MinecraftInvoker) mc).leafmace$startAttack();
        swapAway = true;
    }

    private static int find(Inventory inv, Predicate<ItemStack> test) {
        for (int i = 0; i < 9; i++) {
            if (test.test(inv.getItem(i))) return i;
        }
        return -1;
    }
}
