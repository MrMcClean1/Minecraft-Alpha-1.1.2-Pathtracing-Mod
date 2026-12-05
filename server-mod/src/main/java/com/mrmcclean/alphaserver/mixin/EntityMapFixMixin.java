package com.mrmcclean.alphaserver.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.PrimedTntEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.SnowballEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.server.EntityMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds missing entity tracking in Alpha 0.2.1's EntityMap for Boats, Arrows, Snowballs,
 * Primed TNT, and Falling Sand/Gravel.
 */
@Mixin(EntityMap.class)
public abstract class EntityMapFixMixin {
    @Shadow public abstract void startTracking(Entity entity, int trackingRange, int updateInterval);

    @Inject(method = "onEntityAdded", at = @At("TAIL"))
    private void alphapt$trackMissingEntities(Entity entity, CallbackInfo ci) {
        if (entity instanceof BoatEntity) {
            this.startTracking(entity, 160, 3);
        } else if (entity instanceof ArrowEntity) {
            this.startTracking(entity, 64, 5);
        } else if (entity instanceof SnowballEntity) {
            this.startTracking(entity, 64, 5);
        } else if (entity instanceof PrimedTntEntity) {
            this.startTracking(entity, 160, 5);
        } else if (entity instanceof FallingBlockEntity) {
            this.startTracking(entity, 160, 10);
        }
    }
}
