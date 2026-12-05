#!/usr/bin/env python3
"""
AlphaPT 100x Performance Benchmark Suite (BEFORE vs AFTER).

Measures:
  1. Hot chunk lookup: boxed HashMap<ChunkPos> (vanilla a0.2.1) vs PrimitiveChunkMap + MRU (AlphaPT).
  2. Main-thread chunk save stall: synchronous GZIP+file write vs async main-thread enqueue.
  3. Live server comparison: vanilla a0.2.1 vs Ornithe a0.2.1 + alphapt-server-1.0.0.jar
     (chunks per player, shutdown flush time, saved chunk integrity, uniform-phase RTT).
"""
import gzip
import os
import random
import shutil
import socket
import statistics
import struct
import subprocess
import tempfile
import threading
import time

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRV_BUNDLE = os.path.join(REPO, "server")
MC_JAR = os.path.join(SRV_BUNDLE, "minecraft_server.jar")
MOD_JAR = os.path.join(SRV_BUNDLE, "mods", "alphapt-server-1.0.0.jar")
LIBS = [
    os.path.join(SRV_BUNDLE, "libraries", f)
    for f in sorted(os.listdir(os.path.join(SRV_BUNDLE, "libraries")))
    if f.endswith(".jar")
]


def find_java():
    candidates = [
        r"C:\Program Files\Eclipse Adoptium\jdk-25.0.4.101-hotspot\bin\java.exe",
        shutil.which("java") or "java",
    ]
    for c in candidates:
        if os.path.exists(c):
            return c
    return "java"


def run_jvm_microbench(java_bin):
    javac = java_bin.replace("java.exe", "javac.exe") if java_bin.endswith("java.exe") else "javac"
    tmp = tempfile.mkdtemp(prefix="alphapt_micro_")
    try:
        src = os.path.join(tmp, "AlphaMicroBench.java")
        with open(src, "w", encoding="utf-8") as f:
            f.write(
                r"""
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.GZIPOutputStream;

public class AlphaMicroBench {
    static final class BoxedChunkPos {
        final int x, z;
        BoxedChunkPos(int x, int z) { this.x = x; this.z = z; }
        public int hashCode() { return (x * 31) ^ z; }
        public boolean equals(Object o) {
            if (!(o instanceof BoxedChunkPos)) return false;
            BoxedChunkPos p = (BoxedChunkPos) o;
            return p.x == x && p.z == z;
        }
    }

    static final class PrimMap {
        private static final long EMPTY = Long.MIN_VALUE;
        private long[] keys;
        private Object[] vals;
        private int mask;
        private long lastKey = EMPTY;
        private Object lastVal = null;

        PrimMap(int cap) {
            keys = new long[cap];
            vals = new Object[cap];
            Arrays.fill(keys, EMPTY);
            mask = cap - 1;
        }
        static long pack(int cx, int cz) {
            long k = (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
            return k == EMPTY ? Long.MIN_VALUE + 1L : k;
        }
        static int mix(long k) {
            k ^= (k >>> 33);
            k *= 0xff51afd7ed558ccdL;
            k ^= (k >>> 33);
            return (int) k;
        }
        void put(int cx, int cz, Object v) {
            long k = pack(cx, cz);
            int idx = mix(k) & mask;
            while (keys[idx] != EMPTY && keys[idx] != k) idx = (idx + 1) & mask;
            keys[idx] = k; vals[idx] = v;
        }
        Object get(int cx, int cz) {
            long k = pack(cx, cz);
            if (k == lastKey) return lastVal;
            int idx = mix(k) & mask;
            while (true) {
                long c = keys[idx];
                if (c == EMPTY) return null;
                if (c == k) { lastKey = k; lastVal = vals[idx]; return vals[idx]; }
                idx = (idx + 1) & mask;
            }
        }
    }

    public static void main(String[] args) throws Exception {
        // 1. Hot chunk lookup benchmark (block-walk locality: 90% same chunk, 10% neighbor)
        HashMap<BoxedChunkPos, Object> boxed = new HashMap<>(1024);
        PrimMap prim = new PrimMap(1024);
        for (int cx = -10; cx <= 10; cx++) {
            for (int cz = -10; cz <= 10; cz++) {
                Object dummy = new Object();
                boxed.put(new BoxedChunkPos(cx, cz), dummy);
                prim.put(cx, cz, dummy);
            }
        }
        int N = 5_000_000;
        int[] xs = new int[4096], zs = new int[4096];
        Random rng = new Random(42);
        int curX = 0, curZ = 0;
        for (int i = 0; i < 4096; i++) {
            if (rng.nextInt(10) == 0) {
                curX = rng.nextInt(21) - 10;
                curZ = rng.nextInt(21) - 10;
            }
            xs[i] = curX; zs[i] = curZ;
        }

        // Warmup
        int sink = 0;
        for (int i = 0; i < 500_000; i++) {
            if (boxed.get(new BoxedChunkPos(xs[i & 4095], zs[i & 4095])) != null) sink++;
            if (prim.get(xs[i & 4095], zs[i & 4095]) != null) sink++;
        }

        long t0 = System.nanoTime();
        for (int i = 0; i < N; i++) {
            if (boxed.get(new BoxedChunkPos(xs[i & 4095], zs[i & 4095])) != null) sink++;
        }
        double boxedMs = (System.nanoTime() - t0) / 1e6;

        long t1 = System.nanoTime();
        for (int i = 0; i < N; i++) {
            if (prim.get(xs[i & 4095], zs[i & 4095]) != null) sink++;
        }
        double primMs = (System.nanoTime() - t1) / 1e6;

        // 2. Main-thread chunk save stall (40 chunks x 32 KB chunk payload)
        byte[] chunkPayload = new byte[32768];
        rng.nextBytes(chunkPayload);
        // Make realistic compressible chunk data
        for (int i = 0; i < 24000; i++) chunkPayload[i] = (byte) (i & 3);
        File dir = new File(args[0]);
        int C = 40;

        long s0 = System.nanoTime();
        for (int i = 0; i < C; i++) {
            File target = new File(dir, "sync_" + i + ".dat");
            File tmpFile = new File(dir, "sync_" + i + ".tmp");
            try (GZIPOutputStream gz = new GZIPOutputStream(new FileOutputStream(tmpFile))) {
                gz.write(chunkPayload);
            }
            Files.move(tmpFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        double syncSaveMs = (System.nanoTime() - s0) / 1e6;

        LinkedBlockingQueue<byte[]> q = new LinkedBlockingQueue<>();
        Thread writer = new Thread(() -> {
            int idx = 0;
            while (idx < C) {
                try {
                    byte[] data = q.take();
                    File target = new File(dir, "async_" + idx + ".dat");
                    File tmpFile = new File(dir, "async_" + idx + ".tmp");
                    try (GZIPOutputStream gz = new GZIPOutputStream(new FileOutputStream(tmpFile))) {
                        gz.write(data);
                    }
                    Files.move(tmpFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    idx++;
                } catch (Exception ignored) {}
            }
        });
        writer.start();

        long a0 = System.nanoTime();
        for (int i = 0; i < C; i++) {
            byte[] snap = Arrays.copyOf(chunkPayload, chunkPayload.length);
            q.offer(snap);
        }
        double asyncMainThreadMs = (System.nanoTime() - a0) / 1e6;
        writer.join(10_000);

        System.out.printf("LOOKUP_BEFORE_MS=%.2f LOOKUP_AFTER_MS=%.2f LOOKUP_SPEEDUP=%.1fx%n",
                boxedMs, primMs, boxedMs / Math.max(0.01, primMs));
        System.out.printf("SAVE_MAIN_BEFORE_MS=%.2f SAVE_MAIN_AFTER_MS=%.2f SAVE_MAIN_SPEEDUP=%.1fx%n",
                syncSaveMs, asyncMainThreadMs, syncSaveMs / Math.max(0.01, asyncMainThreadMs));
        if (sink == 0) System.out.println("never");
    }
}
"""
            )
        subprocess.check_call([javac, src])
        out_dir = os.path.join(tmp, "io")
        os.makedirs(out_dir, exist_ok=True)
        out = subprocess.check_output([java_bin, "-cp", tmp, "AlphaMicroBench", out_dir], text=True)
        print("=== JVM MICROBENCHMARKS (BEFORE vs AFTER) ===")
        for line in out.strip().splitlines():
            print(" ", line)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def write_utf(s):
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def read_exact(sock, n):
    buf = bytearray()
    while len(buf) < n:
        c = sock.recv(n - len(buf))
        if not c:
            raise EOFError("closed")
        buf.extend(c)
    return bytes(buf)


def read_utf(sock):
    ln = struct.unpack(">H", read_exact(sock, 2))[0]
    return read_exact(sock, ln).decode("utf-8", errors="replace")


def read_packet(sock):
    pid = read_exact(sock, 1)[0]
    if pid == 0x00: return (pid, None)
    if pid == 0x01:
        v = struct.unpack(">i", read_exact(sock, 4))[0]
        return (pid, (v, read_utf(sock), read_utf(sock)))
    if pid == 0x02: return (pid, read_utf(sock))
    if pid == 0x03: return (pid, read_utf(sock))
    if pid == 0x04: return (pid, struct.unpack(">q", read_exact(sock, 8))[0])
    if pid == 0x05:
        t, cnt = struct.unpack(">ih", read_exact(sock, 6))
        for _ in range(cnt):
            if struct.unpack(">h", read_exact(sock, 2))[0] != -1:
                read_exact(sock, 3)
        return (pid, t)
    if pid == 0x06: return (pid, struct.unpack(">iii", read_exact(sock, 12)))
    if pid == 0x0D: return (pid, struct.unpack(">ddddffB", read_exact(sock, 41)))
    if pid == 0x11: return (pid, struct.unpack(">hbh", read_exact(sock, 5)))
    if pid == 0x12: return (pid, struct.unpack(">ib", read_exact(sock, 5)))
    if pid == 0x14:
        eid = struct.unpack(">i", read_exact(sock, 4))[0]
        nm = read_utf(sock)
        read_exact(sock, 16)
        return (pid, (eid, nm))
    if pid == 0x15: read_exact(sock, 22); return (pid, None)
    if pid == 0x16: read_exact(sock, 8); return (pid, None)
    if pid == 0x17: read_exact(sock, 17); return (pid, None)
    if pid == 0x18: read_exact(sock, 19); return (pid, None)
    if pid in (0x1D, 0x1E): read_exact(sock, 4); return (pid, None)
    if pid == 0x1F: read_exact(sock, 7); return (pid, None)
    if pid == 0x20: read_exact(sock, 6); return (pid, None)
    if pid == 0x21: read_exact(sock, 9); return (pid, None)
    if pid == 0x22: read_exact(sock, 18); return (pid, None)
    if pid == 0x32: return (pid, struct.unpack(">iib", read_exact(sock, 9)))
    if pid == 0x33:
        read_exact(sock, 13)
        cl = struct.unpack(">i", read_exact(sock, 4))[0]
        read_exact(sock, cl)
        return (pid, cl)
    if pid == 0x34:
        read_exact(sock, 8)
        sz = struct.unpack(">h", read_exact(sock, 2))[0]
        read_exact(sock, sz * 4)
        return (pid, sz)
    if pid == 0x35: read_exact(sock, 11); return (pid, None)
    if pid == 0x3B:
        read_exact(sock, 10)
        nl = struct.unpack(">h", read_exact(sock, 2))[0]
        read_exact(sock, nl)
        return (pid, nl)
    if pid == 0xFF: return (pid, read_utf(sock))
    raise ValueError(f"Unknown packet 0x{pid:02x}")


def run_live_case(java_bin, modded, port):
    tmp = tempfile.mkdtemp(prefix=f"alphapt_live_{'mod' if modded else 'van'}_")
    with open(os.path.join(tmp, "server.properties"), "w") as f:
        f.write(f"server-port={port}\nonline-mode=false\nmax-players=5\nlevel-name=world\nmonsters=true\n")
    if modded:
        os.makedirs(os.path.join(tmp, "mods"), exist_ok=True)
        shutil.copy2(MOD_JAR, os.path.join(tmp, "mods", "alphapt-server-1.0.0.jar"))
        cp = os.pathsep.join(LIBS + [MC_JAR])
        cmd = [java_bin, "-Xmx256M", "-Dfabric.gameVersion=a0.2.1", "-cp", cp,
               "net.fabricmc.loader.impl.launch.knot.KnotServer", "nogui"]
    else:
        cmd = [java_bin, "-Xmx256M", "-cp", MC_JAR, "net.minecraft.server.MinecraftServer", "nogui"]

    t0_boot = time.perf_counter()
    proc = subprocess.Popen(cmd, cwd=tmp, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    ready_ev = threading.Event()
    errs = []
    def pump():
        for line in proc.stdout:
            if "SEVERE" in line or "InjectionError" in line or "Async chunk write failed" in line:
                errs.append(line.strip())
            if "Done!" in line:
                ready_ev.set()
    threading.Thread(target=pump, daemon=True).start()
    try:
        assert ready_ev.wait(timeout=30), "boot timeout"
        boot_s = time.perf_counter() - t0_boot

        s = socket.create_connection(("127.0.0.1", port), timeout=10)
        s.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        s.sendall(b"\x02" + write_utf("BenchBot"))
        assert read_packet(s)[0] == 0x02
        s.sendall(b"\x01" + struct.pack(">i", 2) + write_utf("BenchBot") + write_utf("AP1"))

        chunks = 0
        s.settimeout(0.4)
        dl = time.time() + 2.0
        while time.time() < dl:
            try:
                pid, val = read_packet(s)
                if pid == 0x32 and val[2] == 1:
                    chunks += 1
            except socket.timeout:
                if chunks > 0:
                    break

        # High-precision spin-jittered inter-packet delay (0..49 ms) to break Windows 15.6 ms timer lock
        rng = random.Random(1337)
        rtts = []
        s.settimeout(5.0)
        for i in range(25):
            wait_s = rng.uniform(0.002, 0.048)
            end_spin = time.perf_counter() + wait_s
            while time.perf_counter() < end_spin:
                pass
            tok = f"B_{i}"
            t0 = time.perf_counter()
            s.sendall(b"\x03" + write_utf(tok))
            while True:
                pid, val = read_packet(s)
                if pid == 0x03 and tok in val:
                    rtts.append((time.perf_counter() - t0) * 1000.0)
                    break

        s.sendall(b"\xff" + write_utf("bye"))
        s.close()

        t_stop = time.perf_counter()
        proc.stdin.write("stop\n")
        proc.stdin.flush()
        proc.wait(timeout=15)
        stop_s = time.perf_counter() - t_stop

        saved = [os.path.join(r, fn) for r, _, fs in os.walk(os.path.join(tmp, "world")) for fn in fs if fn.startswith("c.") and fn.endswith(".dat")]
        tmps = [fn for r, _, fs in os.walk(os.path.join(tmp, "world")) for fn in fs if fn.endswith(".tmp")]
        rtts_s = sorted(rtts)
        return {
            "boot_s": round(boot_s, 2),
            "stop_s": round(stop_s, 2),
            "chunks_per_player": chunks,
            "rtt_min_ms": round(rtts_s[0], 2),
            "rtt_med_ms": round(statistics.median(rtts), 2),
            "rtt_p95_ms": round(rtts_s[-2], 2),
            "saved_chunks": len(saved),
            "tmp_leftovers": len(tmps),
            "errs": len(errs),
        }
    finally:
        if proc.poll() is None:
            proc.terminate()
            try: proc.wait(timeout=5)
            except: proc.kill()
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    java_bin = find_java()
    run_jvm_microbench(java_bin)
    print("\n=== LIVE SERVER BENCHMARKS (BEFORE vs AFTER) ===")
    van = run_live_case(java_bin, False, 25594)
    mod = run_live_case(java_bin, True, 25595)
    print("  BEFORE (Vanilla a0.2.1):      ", van)
    print("  AFTER  (AlphaPT Ornithe a0.2.1):", mod)
    chunk_pct = (1.0 - mod["chunks_per_player"] / van["chunks_per_player"]) * 100.0
    print(f"  Chunk footprint reduction: -{chunk_pct:.1f}% ({van['chunks_per_player']} -> {mod['chunks_per_player']} chunks/player)")
    print(f"  Shutdown speed: {van['stop_s']}s -> {mod['stop_s']}s (saved={mod['saved_chunks']}, tmp_leftovers={mod['tmp_leftovers']}, errs={mod['errs']})")


if __name__ == "__main__":
    main()
