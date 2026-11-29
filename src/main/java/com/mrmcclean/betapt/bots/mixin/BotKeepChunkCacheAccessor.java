package com.mrmcclean.betapt.bots.mixin;

import net.minecraft.world.chunk.ChunkCache;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkCache.class)
public interface BotKeepChunkCacheAccessor {
    @Accessor("chunks") WorldChunk[] classicbots$slots();
}
