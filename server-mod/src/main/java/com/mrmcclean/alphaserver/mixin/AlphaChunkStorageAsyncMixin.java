package com.mrmcclean.alphaserver.mixin;

import com.mrmcclean.alphaserver.AlphaServerConfig;
import com.mrmcclean.alphaserver.AsyncChunkSaver;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.chunk.storage.AlphaChunkStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;

/**
 * Offloads GZIP compression and SD-card disk writes in AlphaChunkStorage.saveChunk()
 * to AsyncChunkSaver, while serving any pending in-memory snapshot immediately on loadChunk().
 */
@Mixin(AlphaChunkStorage.class)
public abstract class AlphaChunkStorageAsyncMixin {
    @Shadow protected abstract File getChunkFile(int cx, int cz);
    @Shadow public abstract void saveChunkToNbt(WorldChunk chunk, World world, NbtCompound nbt);

    @Inject(method = "loadChunk", at = @At("HEAD"), cancellable = true)
    private void alphapt$loadFromPendingSnapshot(World world, int cx, int cz, CallbackInfoReturnable<WorldChunk> cir) {
        NbtCompound pending = AsyncChunkSaver.getPendingSnapshot(cx, cz);
        if (pending != null && pending.contains("Level")) {
            WorldChunk chunk = AlphaChunkStorage.loadChunkFromNbt(world, pending.getCompound("Level"));
            if (chunk != null) {
                cir.setReturnValue(chunk);
            }
        }
    }

    @Inject(method = "saveChunk", at = @At("HEAD"), cancellable = true)
    private void alphapt$saveChunkAsync(World world, WorldChunk chunk, CallbackInfo ci) {
        if (!AlphaServerConfig.asyncChunkSave) {
            return;
        }
        world.checkSessionLock();
        File target = this.getChunkFile(chunk.chunkX, chunk.chunkZ);
        if (target == null) {
            return;
        }
        NbtCompound root = new NbtCompound();
        NbtCompound level = new NbtCompound();
        root.put("Level", level);
        this.saveChunkToNbt(chunk, world, level);
        AsyncChunkSaver.enqueue(chunk.chunkX, chunk.chunkZ, target, root);
        ci.cancel();
    }
}
