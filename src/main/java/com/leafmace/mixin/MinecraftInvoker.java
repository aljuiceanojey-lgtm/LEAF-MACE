package com.leafmace.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftInvoker {
    // Same method the game runs when you left click
    @Invoker("startAttack")
    boolean leafmace$startAttack();
}
