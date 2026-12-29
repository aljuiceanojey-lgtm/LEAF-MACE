package com.leafmace;

import com.leafmace.mixin.MinecraftInvoker;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

public final class Combat {
    private static final double MACE_REACH = 3.0, SPEAR_REACH = 4.5;
    private static final int PEARL_DELAY = 2; // ticks between pearl and wind charge

    private enum Step { IDLE, SPEAR_LEAVE, PEARL_WAIT, STUN_MACE, RESTORE }

    private static Step step = Step.IDLE;
    private static int previous, wait, cooldown;
    private static boolean spearPressed, pearlPressed, jabbed;
    private static Player victim;

    public static void onKey(InputConstants.Key input) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return;
        for (Feature f : Feature.values()) {
            if (f.key == InputConstants.UNKNOWN || !f.key.equals(input)) continue;
            if (f == Feature.EASY_SPEAR) {
                spearPressed |= f.enabled;
            } else if (f == Feature.PEARL_CATCH) {
                pearlPressed |= f.enabled;
            } else {
                f.enabled = !f.enabled;
                message(mc, f.label + (f.enabled ? ": ON" : ": OFF"));
                LeafMaceClient.save();
            }
        }
    }

    public static boolean falling(Player p) {
        return !p.onGround() && p.fallDistance > 1.5 && !p.isFallFlying();
    }

    /** Critical mace smash before armor and enchantments, in health points. */
    public static double smashDamage(double fall) {
        double bonus;
        if (fall <= 1.5) bonus = 0;
        else if (fall <= 3) bonus = 4 * fall;
        else if (fall <= 8) bonus = 12 + 2 * (fall - 3);
        else bonus = 22 + (fall - 8);
        return (6 + bonus) * 1.5;
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.gameMode == null || mc.screen != null) {
            step = Step.IDLE;
            spearPressed = pearlPressed = jabbed = false;
            return;
        }
        Inventory inv = mc.player.getInventory();
        if (cooldown > 0) cooldown--;

        if (step != Step.IDLE) {
            continueStep(mc, inv);
            spearPressed = pearlPressed = false;
            return;
        }

        boolean falling = falling(mc.player);
        if (jabbed && !falling) { // jumped in but never reached the target
            inv.setSelectedSlot(previous);
            jabbed = false;
        }

        if (pearlPressed) {
            pearlPressed = false;
            startPearl(mc, inv);
        } else if (spearPressed) {
            spearPressed = false;
            startSpear(mc, inv);
        } else if (falling && cooldown == 0) {
            autoAttack(mc, inv);
        }
    }

    private static void continueStep(Minecraft mc, Inventory inv) {
        switch (step) {
            case SPEAR_LEAVE -> {
                int slot = find(inv, s -> s.is(Items.WIND_CHARGE));
                if (slot < 0) slot = find(inv, ItemStack::isEmpty);
                inv.setSelectedSlot(slot < 0 ? previous : slot);
                step = Step.IDLE;
            }
            case PEARL_WAIT -> {
                if (--wait > 0) return;
                int wind = find(inv, s -> s.is(Items.WIND_CHARGE));
                if (wind >= 0) throwUp(mc, inv, wind);
                step = Step.RESTORE;
            }
            case STUN_MACE -> {
                int mace = find(inv, s -> s.is(Items.MACE));
                if (mace >= 0 && victim.isAlive()
                        && victim.getBoundingBox().distanceToSqr(mc.player.getEyePosition())
                        <= MACE_REACH * MACE_REACH) {
                    inv.setSelectedSlot(mace);
                    hit(mc, victim);
                    cooldown = 15;
                }
                step = Step.RESTORE;
            }
            default -> {
                inv.setSelectedSlot(previous);
                step = Step.IDLE;
            }
        }
    }

    private static void startSpear(Minecraft mc, Inventory inv) {
        int spear = find(inv, Combat::isSpear);
        if (spear < 0) {
            message(mc, "No spear in hotbar");
            return;
        }
        previous = inv.getSelectedSlot();
        inv.setSelectedSlot(spear);
        ((MinecraftInvoker) mc).leafmace$startAttack();
        step = Step.SPEAR_LEAVE;
    }

    private static void startPearl(Minecraft mc, Inventory inv) {
        int pearl = find(inv, s -> s.is(Items.ENDER_PEARL));
        int wind = find(inv, s -> s.is(Items.WIND_CHARGE));
        if (pearl < 0 || wind < 0) {
            message(mc, "Need a pearl and a wind charge in hotbar");
            return;
        }
        if (mc.player.getCooldowns().isOnCooldown(inv.getItem(pearl))
                || mc.player.getCooldowns().isOnCooldown(inv.getItem(wind))) {
            message(mc, "Item on cooldown");
            return;
        }
        previous = inv.getSelectedSlot();
        throwUp(mc, inv, pearl);
        wait = PEARL_DELAY;
        step = Step.PEARL_WAIT;
    }

    private static void throwUp(Minecraft mc, Inventory inv, int slot) {
        float pitch = mc.player.getXRot();
        inv.setSelectedSlot(slot);
        mc.player.setXRot(-90);
        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        mc.player.setXRot(pitch);
    }

    private static void autoAttack(Minecraft mc, Inventory inv) {
        boolean auto = Feature.AUTO_MACE.enabled;
        boolean stun = Feature.STUN_SLAM.enabled;
        if (!auto && !stun) return;

        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getViewVector(1);
        AABB area = mc.player.getBoundingBox().expandTowards(look.scale(SPEAR_REACH)).inflate(1);
        EntityHitResult result = ProjectileUtil.getEntityHitResult(
                mc.player, eye, eye.add(look.scale(SPEAR_REACH)), area,
                e -> e instanceof Player p && p.isAlive() && !p.isSpectator(),
                SPEAR_REACH * SPEAR_REACH);
        if (result == null || !(result.getEntity() instanceof Player target)
                || !mc.player.hasLineOfSight(target)) return;

        int mace = find(inv, s -> s.is(Items.MACE));
        if (mace < 0) return;

        if (eye.distanceTo(result.getLocation()) <= MACE_REACH) {
            if (target.isBlocking()) {
                int axe = find(inv, s -> path(s).endsWith("_axe"));
                if (!stun || axe < 0) return;
                if (!jabbed) previous = inv.getSelectedSlot();
                inv.setSelectedSlot(axe);
                hit(mc, target); // breaks the shield, mace follows next tick
                victim = target;
                step = Step.STUN_MACE;
            } else {
                if (!auto) return;
                if (!jabbed) previous = inv.getSelectedSlot();
                inv.setSelectedSlot(mace);
                hit(mc, target);
                cooldown = 15;
                step = Step.RESTORE;
            }
            jabbed = false;
        } else if (auto && Feature.SPEAR_OPENER.enabled && !jabbed && !target.isBlocking()) {
            int spear = find(inv, Combat::isSpear);
            if (spear < 0) return;
            previous = inv.getSelectedSlot();
            inv.setSelectedSlot(spear);
            ((MinecraftInvoker) mc).leafmace$startAttack();
            jabbed = true; // stay ready so the mace swap happens without delay
        }
    }

    private static void hit(Minecraft mc, Player target) {
        mc.gameMode.attack(mc.player, target);
        mc.player.swing(InteractionHand.MAIN_HAND);
    }

    private static String path(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    private static boolean isSpear(ItemStack stack) {
        return path(stack).endsWith("_spear");
    }

    private static int find(Inventory inv, Predicate<ItemStack> test) {
        for (int i = 0; i < 9; i++) {
            if (test.test(inv.getItem(i))) return i;
        }
        return -1;
    }

    private static void message(Minecraft mc, String text) {
        mc.player.displayClientMessage(Component.literal(text), true);
    }
}
