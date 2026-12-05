package com.mrmcclean.alphaserver.mixin;

import com.mrmcclean.alphaserver.AlphaProtocol;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Broadcasts FurnaceBlockEntity state to nearby players as it burns and finishes smelting,
 * fixing the classic Alpha 0.2.1 SMP bug where smelted items never appear until chunk reload.
 */
@Mixin(FurnaceBlockEntity.class)
public abstract class FurnaceSyncMixin extends BlockEntity {
    @Shadow private int fuelTime;
    @Shadow private int cookTime;

    @Unique private int alphapt$syncCooldown = 0;
    @Unique private int alphapt$lastFuel = -1;
    @Unique private int alphapt$lastCook = -1;

    @Inject(method = "tick", at = @At("RETURN"))
    private void alphapt$syncFurnaceProgress(CallbackInfo ci) {
        if (this.world == null || this.world.isMultiplayer) return;
        boolean stateChanged = (this.fuelTime != this.alphapt$lastFuel) || (this.cookTime != this.alphapt$lastCook);
        boolean finishedCook = (this.alphapt$lastCook > 0 && this.cookTime == 0);
        boolean fuelTransition = ((this.alphapt$lastFuel > 0) != (this.fuelTime > 0));

        this.alphapt$lastFuel = this.fuelTime;
        this.alphapt$lastCook = this.cookTime;

        if (!stateChanged) return;
        if (this.alphapt$syncCooldown > 0) {
            this.alphapt$syncCooldown--;
        }
        if (finishedCook || fuelTransition || this.alphapt$syncCooldown <= 0) {
            this.alphapt$syncCooldown = 5;
            MinecraftServer server = AlphaProtocol.getServer();
            if (server != null) {
                AlphaProtocol.broadcastBlockEntity(server, this.x, this.y, this.z, this);
            }
        }
    }
}
