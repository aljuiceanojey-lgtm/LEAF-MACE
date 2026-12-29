package com.leafmace;

import com.leafmace.mixin.MinecraftInvoker;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

public final class Combat {
    private static final double MACE_REACH = 3.0, SPEAR_REACH = 4.5;
    private static final int PEARL_DELAY = 2;

    private enum Step { IDLE, SPEAR_LEAVE, PEARL_TURN, PEARL_WAIT, STUN_MACE, RESTORE }

    private static Step step = Step.IDLE;
    private static int previous, wait, cooldown;
    private static boolean spearPressed, pearlPressed, jabbed;
    private static LivingEntity victim;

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

    public static double smashDamage(double fall) {
        double bonus;
        if (fall <= 1.5) bonus = 0;
        else if (fall <= 3) bonus = 4 * fall;
        else if (fall <= 8) bonus = 12 + 2 * (fall - 3);
        else bonus = 22 + (fall - 8);
        return (6 + bonus) * 1.5;
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.screen != null) {
            step = Step.IDLE;
            spearPressed = pearlPressed = jabbed = false;
            Aim.reset();
            return;
        }
        Inventory inv = mc.player.getInventory();
        if (cooldown > 0) cooldown--;

        Aim.tick(mc, step == Step.PEARL_TURN || step == Step.PEARL_WAIT);

        if (step != Step.IDLE) {
            continueStep(mc, inv);
            spearPressed = pearlPressed = false;
            return;
        }

        boolean falling = falling(mc.player);
        if (jabbed && !falling) {
            select(mc, previous);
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
                select(mc, slot < 0 ? previous : slot);
                step = Step.IDLE;
            }
            case PEARL_TURN -> {
                // Makikita mong tumitingala ang screen
                if (mc.player.getXRot() > -90) {
                    mc.player.setXRot(Math.max(-90, mc.player.getXRot() - 45));
                    return;
                }
                int pearl = find(inv, s -> s.is(Items.ENDER_PEARL));
                if (pearl < 0) {
                    step = Step.RESTORE;
                    return;
                }
                use(mc, pearl);
                wait = PEARL_DELAY;
                step = Step.PEARL_WAIT;
            }
            case PEARL_WAIT -> {
                mc.player.setXRot(-90);
                if (--wait > 0) return;
                int wind = find(inv, s -> s.is(Items.WIND_CHARGE));
                if (wind >= 0) use(mc, wind);
                step = Step.RESTORE;
            }
            case STUN_MACE -> {
                int mace = find(inv, s -> s.is(Items.MACE));
                if (mace >= 0 && victim.isAlive() && inReach(mc, victim, MACE_REACH)) {
                    select(mc, mace);
                    hit(mc, victim);
                    cooldown = 15;
                }
                step = Step.RESTORE;
            }
            default -> {
                select(mc, previous);
                step = Step.IDLE;
            }
        }
    }

    private static void startSpear(Minecraft mc, Inventory inv) {
        int spear = find(inv, Combat::isSpear);
        if (spear < 0) {
            message(mc, "Walang spear sa hotbar");
            return;
        }
        previous = inv.getSelectedSlot();
        select(mc, spear);
        ((MinecraftInvoker) mc).leafmace$startAttack();
        step = Step.SPEAR_LEAVE;
    }

    private static void startPearl(Minecraft mc, Inventory inv) {
        int pearl = find(inv, s -> s.is(Items.ENDER_PEARL));
        int wind = find(inv, s -> s.is(Items.WIND_CHARGE));
        if (pearl < 0 || wind < 0) {
            message(mc, "Kailangan ng pearl at windcharge sa hotbar");
            return;
        }
        if (mc.player.getCooldowns().isOnCooldown(inv.getItem(pearl))
                || mc.player.getCooldowns().isOnCooldown(inv.getItem(wind))) {
            message(mc, "Naka-cooldown pa");
            return;
        }
        previous = inv.getSelectedSlot();
        step = Step.PEARL_TURN;
    }

    private static void autoAttack(Minecraft mc, Inventory inv) {
        boolean auto = Feature.AUTO_MACE.enabled;
        boolean stun = Feature.STUN_SLAM.enabled;
        if (!auto && !stun) return;

        LivingEntity target = Aim.find(mc, SPEAR_REACH);
        int mace = find(inv, s -> s.is(Items.MACE));
        if (target == null || mace < 0) return;

        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getViewVector(1);
        Vec3 toTarget = target.getBoundingBox().getCenter().subtract(eye).normalize();

        if (inReach(mc, target, MACE_REACH)) {
            if (look.dot(toTarget) < 0.5) return; // dapat nakaharap ka sa kanya
            if (target.isBlocking()) {
                int axe = find(inv, s -> path(s).endsWith("_axe"));
                if (!stun || axe < 0) return;
                if (!jabbed) previous = inv.getSelectedSlot();
                select(mc, axe);
                hit(mc, target);
                victim = target;
                step = Step.STUN_MACE;
            } else {
                if (!auto) return;
                if (!jabbed) previous = inv.getSelectedSlot();
                select(mc, mace);
                hit(mc, target);
                cooldown = 15;
                step = Step.RESTORE;
            }
            jabbed = false;
        } else if (auto && Feature.SPEAR_OPENER.enabled && !jabbed && !target.isBlocking()) {
            int spear = find(inv, Combat::isSpear);
            boolean onCrosshair = target.getBoundingBox()
                    .clip(eye, eye.add(look.scale(SPEAR_REACH))).isPresent();
            if (spear < 0 || !onCrosshair || mc.player.getAttackStrengthScale(0) < 1) return;
            previous = inv.getSelectedSlot();
            select(mc, spear);
            ((MinecraftInvoker) mc).leafmace$startAttack();
            jabbed = true;
        }
    }

    private static boolean inReach(Minecraft mc, LivingEntity target, double reach) {
        return target.getBoundingBox().distanceToSqr(mc.player.getEyePosition()) <= reach * reach;
    }

    /** Palit ng slot at sabihin agad sa server. */
    private static void select(Minecraft mc, int slot) {
        mc.player.getInventory().setSelectedSlot(slot);
        mc.player.connection.send(new ServerboundSetCarriedItemPacket(slot));
    }

    private static void use(Minecraft mc, int slot) {
        select(mc, slot);
        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
    }

    private static void hit(Minecraft mc, LivingEntity target) {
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
