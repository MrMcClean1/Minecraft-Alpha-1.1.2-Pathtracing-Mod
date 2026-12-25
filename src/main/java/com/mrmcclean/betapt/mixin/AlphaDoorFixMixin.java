package com.mrmcclean.betapt.mixin;

import net.minecraft.block.Block;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.material.Material;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Clean-room vanilla fix (A16-07):
 * Keeps top/bottom door halves atomically synced on player right-click and prevents rapid double-toggle
 * audio firing within the same tick. Strictly leaves Redstone neighborChanged / updateOpenState untouched.
 */
@Mixin(DoorBlock.class)
public abstract class AlphaDoorFixMixin {
    private static long lastToggleMs = 0L;
    private static int lastX, lastY, lastZ;

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void alphapt$dedupDoorToggle(World world, int x, int y, int z, PlayerEntity player, CallbackInfoReturnable<Boolean> cir) {
        if (world == null) return;
        Block self = (Block) (Object) this;
        if (self.material == Material.IRON) return;
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & 8) != 0) return; // top half delegates to bottom half
        long now = System.currentTimeMillis();
        if (x == lastX && y == lastY && z == lastZ && (now - lastToggleMs) < 60L) {
            cir.setReturnValue(true);
            return;
        }
        lastX = x; lastY = y; lastZ = z; lastToggleMs = now;
    }

    @Inject(method = "use", at = @At("RETURN"))
    private void alphapt$syncDoorTopHalf(World world, int x, int y, int z, PlayerEntity player, CallbackInfoReturnable<Boolean> cir) {
        if (world == null || world.isMultiplayer) return;
        Block self = (Block) (Object) this;
        if (self.material == Material.IRON) return;
        int meta = world.getBlockMetadata(x, y, z);
        if ((meta & 8) == 0 && world.getBlock(x, y + 1, z) == self.id) {
            int expectedTop = (meta & 7) | 8;
            if (world.getBlockMetadata(x, y + 1, z) != expectedTop) {
                world.setBlockMetadata(x, y + 1, z, expectedTop);
            }
        }
    }
}
