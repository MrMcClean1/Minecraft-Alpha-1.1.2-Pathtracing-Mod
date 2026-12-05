package com.mrmcclean.alphaserver.mixin;

import com.mrmcclean.alphaserver.ChunkPerfBridge;
import net.minecraft.block.BlockWithBlockEntity;
import net.minecraft.block.FurnaceBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fixes the infamous Alpha 0.2.1 bug where breaking a furnace permanently deletes all items inside it,
 * while guarding updateLitState() so lighting/extinguishing a furnace does not drop or duplicate items.
 */
@Mixin(FurnaceBlock.class)
public abstract class FurnaceBlockFixMixin extends BlockWithBlockEntity {

    protected FurnaceBlockFixMixin(int id, Material material) {
        super(id, material);
    }

    @Inject(method = "updateLitState", at = @At("HEAD"))
    private static void alphapt$beginLitSwap(boolean lit, World world, int x, int y, int z, CallbackInfo ci) {
        ChunkPerfBridge.SWAPPING_FURNACE_LIT.set(Boolean.TRUE);
    }

    @Inject(method = "updateLitState", at = @At("RETURN"))
    private static void alphapt$endLitSwap(boolean lit, World world, int x, int y, int z, CallbackInfo ci) {
        ChunkPerfBridge.SWAPPING_FURNACE_LIT.set(Boolean.FALSE);
    }

    @Override
    public void onRemoved(World world, int x, int y, int z) {
        if (!Boolean.TRUE.equals(ChunkPerfBridge.SWAPPING_FURNACE_LIT.get())) {
            BlockEntity be = world.getBlockEntity(x, y, z);
            if (be instanceof FurnaceBlockEntity) {
                FurnaceBlockEntity furnace = (FurnaceBlockEntity) be;
                for (int slot = 0; slot < furnace.getSize(); slot++) {
                    ItemStack stack = furnace.getItem(slot);
                    if (stack != null && stack.size > 0) {
                        double ox = world.random.nextFloat() * 0.6 + 0.2;
                        double oy = world.random.nextFloat() * 0.6 + 0.2;
                        double oz = world.random.nextFloat() * 0.6 + 0.2;
                        ItemEntity drop = new ItemEntity(world, x + ox, y + oy, z + oz, stack.copy());
                        drop.velocityX = world.random.nextGaussian() * 0.05;
                        drop.velocityY = world.random.nextGaussian() * 0.05 + 0.2;
                        drop.velocityZ = world.random.nextGaussian() * 0.05;
                        world.addEntity(drop);
                    }
                }
            }
        }
        super.onRemoved(world, x, y, z);
    }
}
