package com.mrmcclean.betapt.mixin;

import com.mrmcclean.betapt.smp.AlphaSmpClient;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.BoatItem;
import net.minecraft.item.BowItem;
import net.minecraft.item.BucketItem;
import net.minecraft.item.FoodItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SnowballItem;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Routes air-use items (Food, Bucket, Bow, Boat, Snowball) authoritatively to the AlphaPT server
 * in multiplayer, preventing client/server ghost items and non-healing food.
 */
@Mixin(ItemStack.class)
public abstract class SmpItemUseMixin {
    @Shadow public int id;
    @Shadow public abstract Item getItem();

    @Inject(method = "startUsing", at = @At("HEAD"), cancellable = true)
    private void alphapt$sendAirItemUse(World world, PlayerEntity player, CallbackInfoReturnable<ItemStack> cir) {
        if (world != null && world.isMultiplayer && AlphaSmpClient.isProtocolActive()) {
            Item item = this.getItem();
            if (item instanceof FoodItem || item instanceof BucketItem || item instanceof BowItem
                    || item instanceof BoatItem || item instanceof SnowballItem) {
                int slot = player != null && player.inventory != null ? player.inventory.selectedSlot : 0;
                AlphaSmpClient.sendControl("USE|" + this.id + "|" + slot);
                cir.setReturnValue((ItemStack) (Object) this);
            }
        }
    }
}
