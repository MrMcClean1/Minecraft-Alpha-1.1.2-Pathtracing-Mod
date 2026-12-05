package com.mrmcclean.alphaserver;

/**
 * Lightweight bridge holding live chunk cache telemetry without coupling Watchdog to mixin classes.
 */
public final class ChunkPerfBridge {
    private static volatile int loadedChunkCount = 0;
    public static final ThreadLocal<Boolean> SWAPPING_FURNACE_LIT = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private ChunkPerfBridge() {}

    public static void setLoadedChunkCount(int count) {
        loadedChunkCount = count;
    }

    public static int getLoadedChunkCount() {
        return loadedChunkCount;
    }
}
