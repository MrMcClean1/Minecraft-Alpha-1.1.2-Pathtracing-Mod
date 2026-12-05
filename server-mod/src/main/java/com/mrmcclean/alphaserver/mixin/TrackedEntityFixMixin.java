package com.mrmcclean.alphaserver.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.PrimedTntEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.SnowballEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.network.packet.AddEntityPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.server.TrackedEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Emits AddEntityPacket for Boats (type 1, supported natively by vanilla a1.1.2_01 client),
 * plus Arrows (60), Snowballs (61), Primed TNT (50), and Falling Blocks (70/71).
 */
@Mixin(TrackedEntity.class)
public abstract class TrackedEntityFixMixin {
    @Shadow public Entity entity;

    @Inject(method = "createAddEntityPacket", at = @At("HEAD"), cancellable = true)
    private void alphapt$createMissingEntitySpawnPacket(CallbackInfoReturnable<Packet> cir) {
        if (this.entity instanceof BoatEntity) {
            cir.setReturnValue(new AddEntityPacket(this.entity, 1));
        } else if (this.entity instanceof ArrowEntity) {
            cir.setReturnValue(new AddEntityPacket(this.entity, 60));
        } else if (this.entity instanceof SnowballEntity) {
            cir.setReturnValue(new AddEntityPacket(this.entity, 61));
        } else if (this.entity instanceof PrimedTntEntity) {
            cir.setReturnValue(new AddEntityPacket(this.entity, 50));
        } else if (this.entity instanceof FallingBlockEntity) {
            FallingBlockEntity fb = (FallingBlockEntity) this.entity;
            cir.setReturnValue(new AddEntityPacket(this.entity, fb.block == 13 ? 71 : 70));
        }
    }
}
