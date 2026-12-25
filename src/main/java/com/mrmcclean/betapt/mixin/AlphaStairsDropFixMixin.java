package com.mrmcclean.betapt.mixin;

import net.minecraft.block.Block;
import net.minecraft.block.StairsBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

/**
 * Clean-room vanilla fix (A16-06 / A112-05):
 * Makes wooden and cobblestone stairs drop themselves instead of base planks/cobblestone.
 */
@Mixin(StairsBlock.class)
public abstract class AlphaStairsDropFixMixin {
    @Inject(method = "getDropItem", at = @At("HEAD"), cancellable = true)
    private void alphapt$dropSelf(int metadata, Random random, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(((Block) (Object) this).id);
    }
}
