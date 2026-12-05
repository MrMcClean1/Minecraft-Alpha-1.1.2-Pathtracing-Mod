package com.mrmcclean.alphaserver;

import net.minecraft.world.chunk.WorldChunk;

import java.util.Arrays;

/**
 * Zero-allocation open-addressed primitive long -> WorldChunk hash table with 1-slot MRU cache.
 * Replaces Alpha 0.2.1's boxed HashMap<ChunkPos, WorldChunk> on hot lookups and avoids Notch's
 * buggy Long2ObjectHashMap.put() duplicate-node insertion bug.
 */
public final class PrimitiveChunkMap {
    private static final long EMPTY_KEY = Long.MIN_VALUE;

    private long[] keys;
    private WorldChunk[] values;
    private int mask;
    private int size;
    private int resizeThreshold;
    private long lastKey = EMPTY_KEY;
    private WorldChunk lastVal = null;

    public PrimitiveChunkMap(int initialCapacity) {
        int cap = 16;
        while (cap < initialCapacity) cap <<= 1;
        this.keys = new long[cap];
        this.values = new WorldChunk[cap];
        Arrays.fill(this.keys, EMPTY_KEY);
        this.mask = cap - 1;
        this.resizeThreshold = (int) (cap * 0.65f);
    }

    public static long packKey(int cx, int cz) {
        long k = (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
        return k == EMPTY_KEY ? Long.MIN_VALUE + 1L : k;
    }

    private static int mix(long k) {
        k ^= (k >>> 33);
        k *= 0xff51afd7ed558ccdL;
        k ^= (k >>> 33);
        return (int) k;
    }

    public WorldChunk get(int cx, int cz) {
        long k = packKey(cx, cz);
        if (k == this.lastKey) {
            return this.lastVal;
        }
        int idx = mix(k) & this.mask;
        long[] ks = this.keys;
        while (true) {
            long cur = ks[idx];
            if (cur == EMPTY_KEY) {
                return null;
            }
            if (cur == k) {
                WorldChunk v = this.values[idx];
                this.lastKey = k;
                this.lastVal = v;
                return v;
            }
            idx = (idx + 1) & this.mask;
        }
    }

    public void put(int cx, int cz, WorldChunk value) {
        if (value == null) return;
        long k = packKey(cx, cz);
        if (this.size >= this.resizeThreshold) {
            rehash(this.keys.length << 1);
        }
        int idx = mix(k) & this.mask;
        while (true) {
            long cur = this.keys[idx];
            if (cur == EMPTY_KEY) {
                this.keys[idx] = k;
                this.values[idx] = value;
                this.size++;
                this.lastKey = k;
                this.lastVal = value;
                return;
            }
            if (cur == k) {
                this.values[idx] = value;
                this.lastKey = k;
                this.lastVal = value;
                return;
            }
            idx = (idx + 1) & this.mask;
        }
    }

    public int size() {
        return this.size;
    }

    public void clear() {
        Arrays.fill(this.keys, EMPTY_KEY);
        Arrays.fill(this.values, null);
        this.size = 0;
        this.lastKey = EMPTY_KEY;
        this.lastVal = null;
    }

    private void rehash(int newCap) {
        long[] oldKeys = this.keys;
        WorldChunk[] oldVals = this.values;
        this.keys = new long[newCap];
        this.values = new WorldChunk[newCap];
        Arrays.fill(this.keys, EMPTY_KEY);
        this.mask = newCap - 1;
        this.resizeThreshold = (int) (newCap * 0.65f);
        this.size = 0;
        for (int i = 0; i < oldKeys.length; i++) {
            long k = oldKeys[i];
            if (k != EMPTY_KEY) {
                int idx = mix(k) & this.mask;
                while (this.keys[idx] != EMPTY_KEY) {
                    idx = (idx + 1) & this.mask;
                }
                this.keys[idx] = k;
                this.values[idx] = oldVals[i];
                this.size++;
            }
        }
    }
}
