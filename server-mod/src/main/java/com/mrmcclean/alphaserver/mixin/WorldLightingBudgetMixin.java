package com.mrmcclean.alphaserver.mixin;

import com.mrmcclean.alphaserver.Watchdog;
import net.minecraft.world.LightUpdate;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Enforces the per-tick lighting millisecond budget during top-level tick drains so lighting cascades
 * never stall ticks on Raspberry Pi, while preserving termination of World.updateLight()'s >50000 drain loop.
 */
@Mixin(World.class)
public abstract class WorldLightingBudgetMixin {
    @Shadow private List<LightUpdate> lightUpdates;

    @Unique private int alphapt$lightDepth = 0;

    @Inject(method = "doLightUpdates", at = @At("HEAD"), cancellable = true)
    private void alphapt$budgetedLightUpdates(CallbackInfoReturnable<Boolean> cir) {
        this.alphapt$lightDepth++;
        try {
            int maxOps = 1000;
            while (!this.lightUpdates.isEmpty()) {
                // Only apply millisecond budget cap at top-level tick calls when queue is below emergency drain threshold
                if (this.alphapt$lightDepth == 1
                        && this.lightUpdates.size() <= 50000
                        && Watchdog.lightBudgetExceeded()) {
                    cir.setReturnValue(false);
                    return;
                }
                if (--maxOps <= 0) {
                    cir.setReturnValue(true);
                    return;
                }
                LightUpdate update = this.lightUpdates.remove(this.lightUpdates.size() - 1);
                update.run((World) (Object) this);
            }
            cir.setReturnValue(false);
        } finally {
            this.alphapt$lightDepth--;
        }
    }
}
