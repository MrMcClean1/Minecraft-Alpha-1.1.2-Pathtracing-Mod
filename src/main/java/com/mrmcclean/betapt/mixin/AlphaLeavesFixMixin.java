package com.mrmcclean.betapt.mixin;

import net.minecraft.block.LeavesBlock;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Random;

/**
 * Clean-room vanilla fix (A112-01 / Alpha Leaves Fix):
 * Replaces Alpha 1.1.x's broken recursive leaf-proximity check (which spontaneously decayed intact trees
 * or left floating leaf clumps) with a deterministic, bounded 4-block BFS log-connectivity check.
 * 100% SMP safe (skips local decay mutations when world.isMultiplayer is true).
 */
@Mixin(LeavesBlock.class)
public abstract class AlphaLeavesFixMixin {
    @Shadow private void breakLeaves(World world, int x, int y, int z) {}

    @Inject(method = "updateLogProximity", at = @At("HEAD"), cancellable = true)
    private void alphapt$stableUpdateLogProximity(World world, int x, int y, int z, CallbackInfo ci) {
        if (world == null || world.isMultiplayer) {
            ci.cancel();
            return;
        }
        if (!hasNearbyConnectedLog(world, x, y, z)) {
            this.breakLeaves(world, x, y, z);
        }
        ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void alphapt$stableLeafTick(World world, int x, int y, int z, Random random, CallbackInfo ci) {
        if (world == null || world.isMultiplayer) {
            ci.cancel();
            return;
        }
        if (!hasNearbyConnectedLog(world, x, y, z)) {
            this.breakLeaves(world, x, y, z);
        }
        ci.cancel();
    }

    private static boolean hasNearbyConnectedLog(World world, int sx, int sy, int sz) {
        // Bounded 9x9x9 (radius 4) BFS through leaves (18) to any log (17)
        final int R = 4;
        final int S = R * 2 + 1;
        boolean[] visited = new boolean[S * S * S];
        int[] qx = new int[S * S * S];
        int[] qy = new int[S * S * S];
        int[] qz = new int[S * S * S];
        int[] qd = new int[S * S * S];
        int head = 0, tail = 0;
        qx[tail] = 0; qy[tail] = 0; qz[tail] = 0; qd[tail] = 0; tail++;
        visited[(R * S + R) * S + R] = true;
        final int[] DX = {1, -1, 0, 0, 0, 0};
        final int[] DY = {0, 0, 1, -1, 0, 0};
        final int[] DZ = {0, 0, 0, 0, 1, -1};
        while (head < tail) {
            int ox = qx[head], oy = qy[head], oz = qz[head], dist = qd[head];
            head++;
            if (dist >= R) continue;
            for (int d = 0; d < 6; d++) {
                int nx = ox + DX[d], ny = oy + DY[d], nz = oz + DZ[d];
                if (nx < -R || nx > R || ny < -R || ny > R || nz < -R || nz > R) continue;
                int idx = ((ny + R) * S + (nz + R)) * S + (nx + R);
                if (visited[idx]) continue;
                visited[idx] = true;
                int id = world.getBlock(sx + nx, sy + ny, sz + nz);
                if (id == 17) return true; // connected to a tree log
                if (id == 18) {
                    qx[tail] = nx; qy[tail] = ny; qz[tail] = nz; qd[tail] = dist + 1; tail++;
                }
            }
        }
        return false;
    }
}
