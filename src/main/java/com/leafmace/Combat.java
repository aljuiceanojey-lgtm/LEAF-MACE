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
    private static final double REACH = 3.0;
    private static final int PEARL_DELAY = 2;

    private enum Step { IDLE, SPEAR_LEAVE, PEARL_TURN, PEARL_WAIT, STUN_MACE,
        DIVE, DIVE_MACE, RESTORE }

    private static Step step = Step.IDLE;
    private static int previous, wait, cooldown;
    private static boolean spearPressed, pearlPressed;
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
            if (step == Step.DIVE) mc.options.keyUse.setDown(false);
            step = Step.IDLE;
            spearPressed = pearlPressed = false;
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

        if (pearlPressed) {
            pearlPressed = false;
            startPearl(mc, inv);
        } else if (spearPressed) {
            spearPressed = false;
            startSpear(mc, inv);
        } else if (falling(mc.player)) {
            if (cooldown == 0 && !startDive(mc, inv)) autoMace(mc, inv);
        } else {
            autoSword(mc, inv);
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
                if (mace >= 0 && victim.isAlive() && inReach(mc, victim)) {
                    select(mc, mace);
                    hit(mc, victim);
                    cooldown = 15;
                }
                step = Step.RESTORE;
            }
            case DIVE -> {
                double distance = victim.getBoundingBox()
                        .distanceToSqr(mc.player.getEyePosition());
                boolean cancel = !victim.isAlive() || Aim.target() != victim
                        || mc.player.onGround() || --wait <= 0;
                boolean spearHit = victim.hurtTime > 0 && distance <= 36;
                // Too close for a spear (under about 2 blocks): go to the mace
                if (cancel || spearHit || distance <= 4.8) {
                    mc.options.keyUse.setDown(false);
                    int mace = find(inv, s -> s.is(Items.MACE));
                    select(mc, mace < 0 ? previous : mace);
                    wait = 20;
                    step = cancel || mace < 0 ? Step.IDLE : Step.DIVE_MACE;
                } else {
                    mc.options.keyUse.setDown(true);
                }
            }
            case DIVE_MACE -> {
                if (!victim.isAlive() || mc.player.onGround() || victim.isBlocking() || --wait <= 0) {
                    step = Step.IDLE; // a shield is handled by Auto Stun Slam
                } else if (inReach(mc, victim) && facing(mc, victim)) {
                    hit(mc, victim);
                    cooldown = 15;
                    step = Step.IDLE;
                }
            }
            default -> {
                select(mc, previous);
                step = Step.IDLE;
            }
        }
    }

    /** Starts holding the spear early enough that it is ready when you arrive. */
    private static boolean startDive(Minecraft mc, Inventory inv) {
        LivingEntity target = Aim.target();
        if (!Feature.SPEAR_DIVE.enabled || target == null || target.isBlocking()
                || target.hurtTime > 0 || mc.player.getDeltaMovement().y >= 0) return false;

        int spear = find(inv, s -> path(s).endsWith("_spear"));
        if (spear < 0 || find(inv, s -> s.is(Items.MACE)) < 0) return false;

        double dx = target.getX() - mc.player.getX(), dz = target.getZ() - mc.player.getZ();
        if (Math.hypot(dx, dz) > 8) return false;

        double y = mc.player.getEyeY();
        double vy = mc.player.getDeltaMovement().y;
        int ticks = 0;
        while (ticks < 60 && y > target.getBoundingBox().maxY + 4) {
            y += vy;
            vy = (vy - 0.08) * 0.98;
            ticks++;
        }
        int charge = chargeTicks(path(inv.getItem(spear)));
        if (ticks < charge - 3 || ticks > charge + 3) return false;

        previous = inv.getSelectedSlot();
        select(mc, spear);
        mc.options.keyUse.setDown(true);
        victim = target;
        wait = 40;
        step = Step.DIVE;
        return true;
    }

    private static int chargeTicks(String spear) {
        if (spear.startsWith("netherite")) return 8;
        if (spear.startsWith("diamond")) return 10;
        if (spear.startsWith("iron")) return 12;
        if (spear.startsWith("copper")) return 13;
        return 15;
    }

    private static void startSpear(Minecraft mc, Inventory inv) {
        int spear = find(inv, s -> path(s).endsWith("_spear"));
        if (spear < 0) {
            message(mc, "No spear in hotbar");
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
            message(mc, "Need a pearl and a wind charge in hotbar");
            return;
        }
        if (mc.player.getCooldowns().isOnCooldown(inv.getItem(pearl))
                || mc.player.getCooldowns().isOnCooldown(inv.getItem(wind))) {
            message(mc, "Item on cooldown");
            return;
        }
        previous = inv.getSelectedSlot();
        step = Step.PEARL_TURN;
    }

    private static void autoMace(Minecraft mc, Inventory inv) {
        boolean auto = Feature.AUTO_MACE.enabled;
        boolean stun = Feature.STUN_SLAM.enabled;
        if (!auto && !stun) return;

        LivingEntity target = Aim.find(mc, REACH);
        int mace = find(inv, s -> s.is(Items.MACE));
        if (target == null || mace < 0 || !facing(mc, target)) return;

        previous = inv.getSelectedSlot();
        if (target.isBlocking()) {
            int axe = find(inv, s -> path(s).endsWith("_axe"));
            if (!stun || axe < 0) return;
            select(mc, axe);
            hit(mc, target);
            victim = target;
            step = Step.STUN_MACE;
        } else if (auto) {
            select(mc, mace);
            hit(mc, target);
            cooldown = 15;
            step = Step.RESTORE;
        }
    }

    private static void autoSword(Minecraft mc, Inventory inv) {
        if (!Feature.AUTO_SWORD.enabled || mc.player.isUsingItem()) return;
        int sword = find(inv, s -> path(s).endsWith("_sword"));
        LivingEntity target = Aim.find(mc, REACH);
        if (sword < 0 || target == null || target.isBlocking()) return;

        Vec3 eye = mc.player.getEyePosition();
        Vec3 end = eye.add(mc.player.getViewVector(1).scale(REACH));
        if (target.getBoundingBox().clip(eye, end).isEmpty()) return;

        if (inv.getSelectedSlot() != sword) select(mc, sword);
        else if (mc.player.getAttackStrengthScale(0) >= 1) hit(mc, target);
    }

    private static boolean facing(Minecraft mc, LivingEntity target) {
        Vec3 toTarget = target.getBoundingBox().getCenter()
                .subtract(mc.player.getEyePosition()).normalize();
        return mc.player.getViewVector(1).dot(toTarget) >= 0.5;
    }

    private static boolean inReach(Minecraft mc, LivingEntity target) {
        return target.getBoundingBox().distanceToSqr(mc.player.getEyePosition()) <= REACH * REACH;
    }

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
