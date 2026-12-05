package com.mrmcclean.alphaserver.mixin;

import com.mrmcclean.alphaserver.AlphaProtocol;
import com.mrmcclean.alphaserver.AlphaServerConfig;
import com.mrmcclean.alphaserver.AsyncChunkSaver;
import com.mrmcclean.alphaserver.ChunkPerfBridge;
import com.mrmcclean.alphaserver.Watchdog;
import net.minecraft.command.source.CommandSource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PendingCommand;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;
import java.util.List;

/**
 * Loads AlphaServerConfig on boot, profiles ticks via Watchdog, handles console /tps,
 * and drains AsyncChunkSaver cleanly on shutdown.
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Shadow public ServerWorld world;
    @Shadow private List<PendingCommand> pendingCommands;

    @Shadow public abstract File getFile(String path);

    @Inject(method = "init", at = @At("HEAD"))
    private void alphapt$loadConfigOnInit(CallbackInfoReturnable<Boolean> cir) {
        AlphaProtocol.setServer((MinecraftServer) (Object) this);
        AlphaServerConfig.load(this.getFile("server.properties"));
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void alphapt$beginTick(CallbackInfo ci) {
        Watchdog.beginTick();
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void alphapt$endTick(CallbackInfo ci) {
        Watchdog.endTick();
    }

    @Inject(method = "runPendingCommands", at = @At("HEAD"))
    private void alphapt$handleConsoleTps(CallbackInfo ci) {
        if (this.pendingCommands == null || this.pendingCommands.isEmpty()) return;
        for (int i = this.pendingCommands.size() - 1; i >= 0; i--) {
            PendingCommand pc = this.pendingCommands.get(i);
            if (pc != null && pc.command != null && pc.command.trim().equalsIgnoreCase("tps")) {
                this.pendingCommands.remove(i);
                int entities = this.world != null ? this.world.entities.size() : 0;
                String line = Watchdog.formatTpsLine(ChunkPerfBridge.getLoadedChunkCount(), entities, AsyncChunkSaver.getPendingCount());
                CommandSource src = pc.source;
                if (src != null) {
                    src.sendMessage(line);
                }
            }
        }
    }

    @Inject(method = "stop", at = @At("RETURN"))
    private void alphapt$flushOnStop(CallbackInfo ci) {
        AsyncChunkSaver.shutdown();
    }
}
