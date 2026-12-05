package com.mrmcclean.alphaserver;

import java.util.Arrays;
import java.util.logging.Logger;

/**
 * Lightweight tick profiler and per-tick lighting budget guard.
 * Keeps Raspberry Pi 4 ticks smooth at 20 TPS even during chunk generation or cave lighting cascades.
 */
public final class Watchdog {
    private static final Logger LOGGER = Logger.getLogger("Minecraft");
    private static final int WINDOW = 100;

    private static final long[] TICK_NANOS = new long[WINDOW];
    private static int ringIdx = 0;
    private static int sampleCount = 0;
    private static long tickStartNanos = 0L;
    private static long lightBudgetDeadlineNanos = Long.MAX_VALUE;
    private static boolean inTick = false;
    private static long lightDeferCount = 0L;
    private static long lastSlowLogMs = 0L;

    private Watchdog() {}

    public static void beginTick() {
        long now = System.nanoTime();
        tickStartNanos = now;
        lightBudgetDeadlineNanos = now + (long) AlphaServerConfig.lightingBudgetMs * 1_000_000L;
        inTick = true;
    }

    public static boolean lightBudgetExceeded() {
        if (!inTick) {
            return false;
        }
        if (System.nanoTime() - lightBudgetDeadlineNanos > 0L) {
            lightDeferCount++;
            return true;
        }
        return false;
    }

    public static void endTick() {
        inTick = false;
        long elapsed = System.nanoTime() - tickStartNanos;
        TICK_NANOS[ringIdx] = elapsed;
        ringIdx = (ringIdx + 1) % WINDOW;
        if (sampleCount < WINDOW) {
            sampleCount++;
        }
        if (elapsed > 50_000_000L) {
            long nowMs = System.currentTimeMillis();
            if (nowMs - lastSlowLogMs >= 10_000L) {
                lastSlowLogMs = nowMs;
                LOGGER.info("[AlphaServer] Slow tick " + String.format("%.1f", elapsed / 1_000_000.0)
                        + " ms (avg " + String.format("%.1f", getAvgMs())
                        + " ms, p95 " + String.format("%.1f", getP95Ms())
                        + " ms, lightDefers=" + lightDeferCount + ")");
            }
        }
    }

    public static double getAvgMs() {
        int n = sampleCount;
        if (n == 0) return 0.0;
        long sum = 0L;
        for (int i = 0; i < n; i++) {
            sum += TICK_NANOS[i];
        }
        return (sum / (double) n) / 1_000_000.0;
    }

    public static double getP95Ms() {
        int n = sampleCount;
        if (n == 0) return 0.0;
        long[] copy = Arrays.copyOf(TICK_NANOS, n);
        Arrays.sort(copy);
        int idx = Math.min(n - 1, (int) Math.ceil(n * 0.95) - 1);
        return copy[idx] / 1_000_000.0;
    }

    public static double getMaxMs() {
        int n = sampleCount;
        if (n == 0) return 0.0;
        long max = 0L;
        for (int i = 0; i < n; i++) {
            if (TICK_NANOS[i] > max) max = TICK_NANOS[i];
        }
        return max / 1_000_000.0;
    }

    public static double getTps() {
        double avgMs = getAvgMs();
        if (avgMs <= 50.0) return 20.0;
        return Math.max(0.1, 1000.0 / avgMs);
    }

    public static String formatTpsLine(int loadedChunks, int entities, int pendingSaves) {
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
        long maxMb = rt.maxMemory() / (1024L * 1024L);
        return String.format(
                "TPS: %.1f | Tick avg/p95/max: %.2f/%.2f/%.2f ms | Chunks: %d | Entities: %d | SaveQ: %d | RAM: %d/%d MB | LightDefers: %d",
                getTps(), getAvgMs(), getP95Ms(), getMaxMs(),
                loadedChunks, entities, pendingSaves, usedMb, maxMb, lightDeferCount);
    }
}
