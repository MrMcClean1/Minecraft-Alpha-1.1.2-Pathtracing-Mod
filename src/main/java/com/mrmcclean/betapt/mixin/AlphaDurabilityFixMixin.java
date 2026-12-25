package com.mrmcclean.betapt.mixin;

import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Clean-room vanilla fix (A16-04 / A112-04):
 * Prevents Alpha's black / negative durability bar glitch by clamping stack damage cleanly into [0, maxDamage].
 */
@Mixin(ItemRenderer.class)
public abstract class AlphaDurabilityFixMixin {
    @Inject(method = "renderGuiItemDecoration", at = @At("HEAD"))
    private void alphapt$clampDurabilityBar(TextRenderer font, TextureManager tm, ItemStack stack, int x, int y, CallbackInfo ci) {
        if (stack == null) return;
        int max = stack.getMaxDamage();
        if (max > 0) {
            if (stack.metadata < 0) stack.metadata = 0;
            else if (stack.metadata > max) stack.metadata = max;
        }
    }
}
