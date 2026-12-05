package com.mrmcclean.alphaserver.mixin;

import com.mrmcclean.alphaserver.AlphaServerConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Entity Activation Range (EAR) throttling for distant non-player mobs.
 * Cuts idle mob AI/pathfinding CPU by up to 4x on Raspberry Pi 4 without affecting nearby combat or farming.
 */
@Mixin(MobEntity.class)
public abstract class MobEarMixin extends Entity {
    protected MobEarMixin(World world) {
        super(world);
    }

    @Inject(method = "aiTick", at = @At("HEAD"), cancellable = true)
    private void alphapt$throttleDistantMobAi(CallbackInfo ci) {
        if ((Object) this instanceof PlayerEntity) return;
        World w = this.world;
        if (w == null || w.players == null || w.players.isEmpty()) return;
        int ear = AlphaServerConfig.entityActivationRange;
        double earSq = (double) ear * ear;
        List<PlayerEntity> pls = w.players;
        for (int i = 0; i < pls.size(); i++) {
            PlayerEntity p = pls.get(i);
            double dx = p.x - this.x;
            double dz = p.z - this.z;
            if (dx * dx + dz * dz <= earSq) {
                return;
            }
        }
        if (((w.ticks + this.networkId) & 3L) != 0L) {
            ci.cancel();
        }
    }
}
