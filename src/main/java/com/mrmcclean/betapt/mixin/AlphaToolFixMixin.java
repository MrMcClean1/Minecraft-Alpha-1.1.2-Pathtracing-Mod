package com.mrmcclean.betapt.mixin;

import net.minecraft.block.Block;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PickaxeItem;
import net.minecraft.item.ToolItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Clean-room vanilla fix (A16-06 / A112-05):
 * Expands Alpha Pickaxe and Axe tool effectiveness to crafted blocks that Notch omitted
 * (furnaces, cobblestone stairs, bricks, redstone ore, monster spawners, iron doors, rails;
 * workbenches, wooden stairs, chests, wooden doors, signs, ladders, fences, jukeboxes, bookshelves).
 * Leaves all vanilla Redstone logic 100% untouched.
 */
@Mixin(ToolItem.class)
public abstract class AlphaToolFixMixin {
    @Shadow private float miningSpeed;
    @Shadow protected int tier;

    @Inject(method = "getMiningSpeed", at = @At("HEAD"), cancellable = true)
    private void alphapt$fixToolEffectiveness(ItemStack stack, Block block, CallbackInfoReturnable<Float> cir) {
        if (block == null) return;
        int id = block.id;
        Object self = this;
        if (self instanceof PickaxeItem) {
            if (id == 45 || id == 52 || id == 61 || id == 62 || id == 66 || id == 67 || id == 71 || id == 73 || id == 74) {
                cir.setReturnValue(this.miningSpeed);
            } else if (id == 49 && this.tier >= 3) {
                cir.setReturnValue(this.miningSpeed);
            }
        } else if (self instanceof AxeItem) {
            if (id == 47 || id == 53 || id == 54 || id == 58 || id == 63 || id == 64 || id == 65 || id == 68 || id == 84 || id == 85) {
                cir.setReturnValue(this.miningSpeed);
            }
        }
    }
}
