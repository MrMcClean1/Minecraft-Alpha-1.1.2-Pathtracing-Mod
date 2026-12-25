package com.mrmcclean.alphaserver.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.item.Item;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Clean-room vanilla server fix (A112-03): Sturdy boats & full boat item drop on Alpha SMP server.
 */
@Mixin(BoatEntity.class)
public abstract class AlphaBoatFixMixin extends Entity {
    @Shadow public int damage;

    protected AlphaBoatFixMixin(World world) {
        super(world);
    }

    @Inject(method = "takeDamage", at = @At("HEAD"), cancellable = true)
    private void alphaserver$sturdyBoatDamage(Entity attacker, int amount, CallbackInfoReturnable<Boolean> cir) {
        if (this.world == null || this.removed) return;
        if (attacker == null && amount <= 2) {
            cir.setReturnValue(false);
            return;
        }
        if (attacker != null && (this.damage + amount * 10) > 40) {
            this.dropItem(Item.BOAT.id, 1, 0.0F);
            this.remove();
            cir.setReturnValue(true);
        }
    }
}
