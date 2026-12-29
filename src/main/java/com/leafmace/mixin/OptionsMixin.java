package com.leafmace.mixin;

import com.leafmace.LeafMenuScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Options.class)
public class OptionsMixin {
    // Makes the blur strength rise slowly while our menu opens
    @Inject(method = "getMenuBackgroundBlurriness", at = @At("RETURN"), cancellable = true)
    private void leafmace$blur(CallbackInfoReturnable<Integer> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.screen instanceof LeafMenuScreen menu) {
            cir.setReturnValue(Math.round(menu.blurAmount() * 10));
        }
    }
}
