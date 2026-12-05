package com.mrmcclean.betapt.mixin;

import com.mrmcclean.betapt.smp.AlphaSmpClient;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sends entity attack and entity interact events to AlphaPT servers in multiplayer.
 */
@Mixin(ClientPlayerEntity.class)
public abstract class SmpClientPlayerMixin extends PlayerEntity {
    protected SmpClientPlayerMixin(World world) {
        super(world);
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void alphapt$sendEntityAttack(Entity target, CallbackInfo ci) {
        if (target != null && this.world != null && this.world.isMultiplayer && AlphaSmpClient.isProtocolActive()) {
            AlphaSmpClient.sendControl("ATK|" + target.networkId);
            ci.cancel();
        }
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    private void alphapt$sendEntityInteract(Entity target, CallbackInfo ci) {
        if (target != null && this.world != null && this.world.isMultiplayer && AlphaSmpClient.isProtocolActive()) {
            AlphaSmpClient.sendControl("INT|" + target.networkId);
            ci.cancel();
        }
    }
}
