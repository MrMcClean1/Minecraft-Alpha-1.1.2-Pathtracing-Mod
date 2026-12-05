package com.mrmcclean.alphaserver.mixin;

import com.mrmcclean.alphaserver.AlphaProtocol;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.server.ServerPlayerInteractionManager;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hooks block breaking for optional natural-tree-only Timber felling (with player-built structure protection).
 */
@Mixin(ServerPlayerInteractionManager.class)
public abstract class TimberMixin {
    @Shadow private World world;
    @Shadow public PlayerEntity player;

    @Unique private int alphapt$breakingBlockId = 0;

    @Inject(method = "tryMineBlock", at = @At("HEAD"))
    private void alphapt$captureBlockId(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        this.alphapt$breakingBlockId = this.world != null ? this.world.getBlock(x, y, z) : 0;
    }

    @Inject(method = "tryMineBlock", at = @At("RETURN"))
    private void alphapt$afterBlockMined(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue())
                && this.alphapt$breakingBlockId == Block.LOG.id
                && this.player instanceof ServerPlayerEntity) {
            AlphaProtocol.tryTimberFell((ServerPlayerEntity) this.player, this.world, x, y, z);
        }
        this.alphapt$breakingBlockId = 0;
    }
}
