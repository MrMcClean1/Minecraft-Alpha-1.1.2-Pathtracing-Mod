package com.mrmcclean.alphaserver.mixin;

import com.mrmcclean.alphaserver.AlphaServerConfig;
import net.minecraft.server.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes ChunkMap view-distance configurable via server.properties (default 7 for Pi vs vanilla 10).
 * Reducing view-distance from 10 to 7 cuts per-player loaded chunks from 441 down to 225 (~49% less RAM & CPU).
 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapViewDistanceMixin {

    @ModifyConstant(method = "addPlayer", constant = @Constant(intValue = 10))
    private int alphapt$addPos(int orig) {
        return AlphaServerConfig.viewDistance;
    }

    @ModifyConstant(method = "removePlayer", constant = @Constant(intValue = 10))
    private int alphapt$remPos(int orig) {
        return AlphaServerConfig.viewDistance;
    }

    @ModifyConstant(method = "movePlayer", constant = @Constant(intValue = 10))
    private int alphapt$movePos(int orig) {
        return AlphaServerConfig.viewDistance;
    }

    @ModifyConstant(method = "isChunkWithinView", constant = @Constant(intValue = 10))
    private int alphapt$inViewPos(int orig) {
        return AlphaServerConfig.viewDistance;
    }

    @ModifyConstant(method = "isChunkWithinView", constant = @Constant(intValue = -10))
    private int alphapt$inViewNeg(int orig) {
        return -AlphaServerConfig.viewDistance;
    }

    @Inject(method = "getViewDistance", at = @At("HEAD"), cancellable = true)
    private void alphapt$getViewDistanceBlocks(CallbackInfoReturnable<Integer> cir) {
        int vd = AlphaServerConfig.viewDistance;
        cir.setReturnValue((vd * 16) - 16);
    }
}
