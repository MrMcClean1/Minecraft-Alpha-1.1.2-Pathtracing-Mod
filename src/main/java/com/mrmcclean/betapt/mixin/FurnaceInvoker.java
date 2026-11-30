package com.mrmcclean.betapt.mixin;

import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** What a furnace makes of an item and how long it burns (InvControls: shift-click into the right furnace slot). */
@Mixin(FurnaceBlockEntity.class)
public interface FurnaceInvoker {
    @Invoker("getResult") int betapt$getResult(int id);
    @Invoker("getFuelTime") int betapt$getFuelTime(ItemStack s);
}
