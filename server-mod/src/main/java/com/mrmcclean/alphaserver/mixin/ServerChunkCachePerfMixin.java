package com.mrmcclean.alphaserver.mixin;

import com.mrmcclean.alphaserver.AsyncChunkSaver;
import com.mrmcclean.alphaserver.ChunkPerfBridge;
import com.mrmcclean.alphaserver.PrimitiveChunkMap;
import net.minecraft.server.world.chunk.ServerChunkCache;
import net.minecraft.util.ProgressListener;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Eliminates per-lookup ChunkPos object allocations in ServerChunkCache.getChunk() and hasChunk()
 * using an open-addressed PrimitiveChunkMap + 1-slot MRU cache, and flushes AsyncChunkSaver on save.
 */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCachePerfMixin {
    @Shadow private WorldChunk empty;
    @Shadow private List<WorldChunk> chunks;

    @Unique private final PrimitiveChunkMap alphapt$fastMap = new PrimitiveChunkMap(512);

    @Inject(method = "hasChunk", at = @At("HEAD"), cancellable = true)
    private void alphapt$fastHasChunk(int cx, int cz, CallbackInfoReturnable<Boolean> cir) {
        if (this.alphapt$fastMap.get(cx, cz) != null) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getChunk", at = @At("HEAD"), cancellable = true)
    private void alphapt$fastGetChunk(int cx, int cz, CallbackInfoReturnable<WorldChunk> cir) {
        WorldChunk c = this.alphapt$fastMap.get(cx, cz);
        if (c != null) {
            cir.setReturnValue(c);
        }
    }

    @Inject(method = "loadChunk", at = @At("RETURN"))
    private void alphapt$recordLoadedChunk(int cx, int cz, CallbackInfoReturnable<WorldChunk> cir) {
        WorldChunk c = cir.getReturnValue();
        if (c != null && c != this.empty) {
            this.alphapt$fastMap.put(cx, cz, c);
            ChunkPerfBridge.setLoadedChunkCount(this.chunks.size());
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void alphapt$syncEvictions(CallbackInfoReturnable<Boolean> cir) {
        int liveCount = this.chunks.size();
        ChunkPerfBridge.setLoadedChunkCount(liveCount);
        if (liveCount < this.alphapt$fastMap.size()) {
            this.alphapt$fastMap.clear();
            for (int i = 0; i < liveCount; i++) {
                WorldChunk c = this.chunks.get(i);
                this.alphapt$fastMap.put(c.chunkX, c.chunkZ, c);
            }
        }
    }

    @Inject(method = "save", at = @At("RETURN"))
    private void alphapt$flushAsyncOnSave(boolean saveEntities, ProgressListener progress, CallbackInfoReturnable<Boolean> cir) {
        if (saveEntities) {
            AsyncChunkSaver.flushAll();
        }
    }
}
