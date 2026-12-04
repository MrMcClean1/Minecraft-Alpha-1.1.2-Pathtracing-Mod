package com.mrmcclean.betapt.mixin;

import com.mrmcclean.betapt.golden.GoldenAge;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Golden Age comfort (off by default in plain Alpha): when deathChest is enabled,
 * moves the player's carried items into a chest where they died before vanilla drops them.
 */
@Mixin(PlayerEntity.class)
public class PlayerDeathChestMixin {
    @Inject(method = "die", at = @At("HEAD"))
    private void betapt$deathChest(Entity killer, CallbackInfo ci) {
        GoldenAge.placeDeathChest((PlayerEntity) (Object) this);
    }
}
