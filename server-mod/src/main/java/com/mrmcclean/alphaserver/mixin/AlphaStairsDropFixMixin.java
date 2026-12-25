package com.mrmcclean.alphaserver.mixin;

import net.minecraft.block.Block;
import net.minecraft.block.StairsBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

/**
 * Clean-room vanilla server fix (A112-05): Stairs drop themselves on Alpha SMP server.
 */
@Mixin(StairsBlock.class)
public abstract class AlphaStairsDropFixMixin {
    @Inject(method = "getDropItem", at = @At("HEAD"), cancellable = true)
    private void alphaserver$dropSelf(int metadata, Random random, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(((Block) (Object) this).id);
    }
}
