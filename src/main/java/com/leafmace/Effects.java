package com.leafmace;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

public final class Effects {
    private static final class Burst {
        final Entity target;
        final boolean mace;
        int age;

        Burst(Entity target, boolean mace) {
            this.target = target;
            this.mace = mace;
        }
    }

    private static final List<Burst> ACTIVE = new ArrayList<>();
    private static boolean addedVision;

    public static void onHit(Player player, Entity target) {
        if (player != Minecraft.getInstance().player || !(target instanceof LivingEntity)) return;
        boolean mace = player.getMainHandItem().is(Items.MACE);
        if (mace ? Setting.MACE_BURST.on : Setting.HIT_FLOW.on) {
            ACTIVE.add(new Burst(target, mace));
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            ACTIVE.clear();
            addedVision = false;
            return;
        }
        nightVision(mc);
        ACTIVE.removeIf(b -> {
            if (b.mace) mace(mc, b);
            else flow(mc, b);
            return ++b.age > 14;
        });
    }

    /** Black and white ribbons flowing up around the body. */
    private static void flow(Minecraft mc, Burst b) {
        for (int i = 0; i < 6; i++) {
            double t = (b.age + i / 6.0) / 15.0;
            double angle = t * 12 + (i % 2) * Math.PI;
            double r = b.target.getBbWidth() * 0.7;
            dust(mc, b.target.getX() + Math.cos(angle) * r,
                    b.target.getY() + t * b.target.getBbHeight(),
                    b.target.getZ() + Math.sin(angle) * r, angle + b.age, 0.8f);
        }
    }

    /** Big moving white and black shockwave. */
    private static void mace(Minecraft mc, Burst b) {
        double r = 0.4 + b.age * 0.3;
        for (int i = 0; i < 40; i++) {
            double angle = i * Math.PI * 2 / 40;
            dust(mc, b.target.getX() + Math.cos(angle) * r, b.target.getY() + 0.15,
                    b.target.getZ() + Math.sin(angle) * r, angle * 3 + b.age, 1.4f);
        }
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6 + b.age * 0.6;
            dust(mc, b.target.getX() + Math.cos(angle) * 0.8,
                    b.target.getY() + b.age * 0.2 + (i % 3) * 0.25,
                    b.target.getZ() + Math.sin(angle) * 0.8, angle * 2, 1.2f);
        }
    }

    private static void dust(Minecraft mc, double x, double y, double z, double phase, float size) {
        int shade = (int) (127.5 + 127.5 * Math.sin(phase));
        mc.level.addParticle(new DustParticleOptions(shade * 0x010101, size), x, y, z, 0, 0, 0);
    }

    private static void nightVision(Minecraft mc) {
        if (Setting.NIGHT_VISION.on) {
            if (!mc.player.hasEffect(MobEffects.NIGHT_VISION)) {
                mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,
                        MobEffectInstance.INFINITE_DURATION, 0, false, false, false));
                addedVision = true;
            }
        } else if (addedVision) {
            mc.player.removeEffect(MobEffects.NIGHT_VISION);
            addedVision = false;
        }
    }
}
