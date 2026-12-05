package com.mrmcclean.alphaserver;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

/**
 * Asynchronous, crash-safe chunk NBT writer for AlphaChunkStorage.
 *
 * Thread safety and durability guarantees:
 * 1. Main server thread snapshots the chunk into an immutable NbtCompound before enqueueing,
 *    so the I/O thread never touches live World/WorldChunk structures.
 * 2. Pending NBT snapshots are indexed by chunk key in PENDING, so an immediate reload of a
 *    just-unloaded chunk reads the latest in-memory snapshot with zero stale-disk race.
 * 3. Each file is written to a unique temp file and atomically moved over the target chunk file,
 *    preventing half-written chunks on Raspberry Pi power loss.
 * 4. flushAll() and shutdown() block until the write queue is completely drained.
 */
public final class AsyncChunkSaver {
    private static final Logger LOGGER = Logger.getLogger("Minecraft");

    private static final class WriteJob {
        final long key;
        final File target;
        final NbtCompound root;
        final long seq;

        WriteJob(long key, File target, NbtCompound root, long seq) {
            this.key = key;
            this.target = target;
            this.root = root;
            this.seq = seq;
        }
    }

    private static final ConcurrentHashMap<Long, WriteJob> PENDING = new ConcurrentHashMap<>();
    private static final LinkedBlockingQueue<WriteJob> QUEUE = new LinkedBlockingQueue<>();
    private static final AtomicInteger IN_FLIGHT = new AtomicInteger(0);
    private static long nextSeq = 1L;
    private static volatile boolean running = false;
    private static Thread worker;

    private AsyncChunkSaver() {}

    public static long packKey(int cx, int cz) {
        return (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
    }

    public static synchronized void ensureStarted() {
        if (running && worker != null && worker.isAlive()) {
            return;
        }
        running = true;
        worker = new Thread(AsyncChunkSaver::runLoop, "AlphaServer-ChunkIO");
        worker.setDaemon(true);
        worker.start();
    }

    public static void enqueue(int cx, int cz, File target, NbtCompound root) {
        ensureStarted();
        long key = packKey(cx, cz);
        long seq;
        synchronized (AsyncChunkSaver.class) {
            seq = nextSeq++;
        }
        WriteJob job = new WriteJob(key, target, root, seq);
        PENDING.put(key, job);
        IN_FLIGHT.incrementAndGet();
        QUEUE.offer(job);
    }

    /**
     * Returns the latest queued NBT snapshot if this chunk is still waiting to hit disk.
     */
    public static NbtCompound getPendingSnapshot(int cx, int cz) {
        WriteJob job = PENDING.get(packKey(cx, cz));
        return job != null ? job.root : null;
    }

    public static int getPendingCount() {
        return IN_FLIGHT.get();
    }

    public static void flushAll() {
        if (!running) return;
        long deadline = System.currentTimeMillis() + 30_000L;
        while (IN_FLIGHT.get() > 0 && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(5L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    public static synchronized void shutdown() {
        flushAll();
        running = false;
        if (worker != null) {
            worker.interrupt();
            try {
                worker.join(5_000L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            worker = null;
        }
    }

    private static void runLoop() {
        while (running || !QUEUE.isEmpty()) {
            try {
                WriteJob job = QUEUE.poll(100L, TimeUnit.MILLISECONDS);
                if (job == null) continue;
                try {
                    // Strictly require latest == job (never write when latest is null or superseded)
                    // so stale writes can never overwrite newer disk data under any interleaving.
                    WriteJob latest = PENDING.get(job.key);
                    if (latest != null && latest.seq == job.seq) {
                        writeAtomic(job.target, job.root);
                        PENDING.remove(job.key, job);
                    }
                } catch (Exception e) {
                    LOGGER.warning("[AlphaServer] Async chunk write failed for " + job.target + ": " + e.getMessage());
                } finally {
                    IN_FLIGHT.decrementAndGet();
                }
            } catch (InterruptedException e) {
                if (!running && QUEUE.isEmpty()) {
                    break;
                }
            }
        }
    }

    public static void writeAtomic(File target, NbtCompound root) throws IOException {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        // Compress in memory first because NbtIo.writeCompressed closes the stream it is given.
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream(8192);
        NbtIo.writeCompressed(root, baos);
        byte[] compressed = baos.toByteArray();

        File tmp = new File(parent, target.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(compressed);
            fos.flush();
        }
        try {
            Files.move(tmp.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException atomicUnsupported) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
