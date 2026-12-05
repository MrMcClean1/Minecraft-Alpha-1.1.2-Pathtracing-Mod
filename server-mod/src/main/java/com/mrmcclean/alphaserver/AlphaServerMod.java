package com.mrmcclean.alphaserver;

import net.fabricmc.api.DedicatedServerModInitializer;

/** Entrypoint for Alpha 0.2.1 SMP fixes and Raspberry Pi optimizations. */
public final class AlphaServerMod implements DedicatedServerModInitializer {
    @Override
    public void onInitializeServer() {
        System.out.println("[AlphaPT-Server] Initialized Alpha 0.2.1 SMP fixes and Pi optimizer.");
    }
}
