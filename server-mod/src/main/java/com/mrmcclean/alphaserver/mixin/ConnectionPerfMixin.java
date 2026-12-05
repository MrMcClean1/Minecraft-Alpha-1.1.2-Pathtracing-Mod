package com.mrmcclean.alphaserver.mixin;

import net.minecraft.network.Connection;
import net.minecraft.network.PacketHandler;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;

/**
 * Eliminates Nagle delay, unbuffered per-field socket syscalls, and the 10 ms writer-sleep tax
 * in Alpha 0.2.1's Connection class.
 */
@Mixin(Connection.class)
public abstract class ConnectionPerfMixin {
    @Shadow private DataOutputStream output;
    @Shadow private Thread writer;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void alphapt$optimizeSocket(Socket socket, String name, PacketHandler listener, CallbackInfo ci) {
        if (socket == null) return;
        try {
            socket.setTcpNoDelay(true);
        } catch (Throwable ignored) {}
        try {
            socket.setSendBufferSize(65536);
            socket.setReceiveBufferSize(65536);
        } catch (Throwable ignored) {}
        try {
            this.output = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream(), 8192));
        } catch (IOException ignored) {}
    }

    @Inject(method = "send", at = @At("TAIL"))
    private void alphapt$wakeWriterOnImmediatePacket(Packet packet, CallbackInfo ci) {
        if (packet != null && !packet.shouldDelay) {
            Thread w = this.writer;
            if (w != null && w.getState() == Thread.State.TIMED_WAITING) {
                w.interrupt();
            }
        }
    }

    @Inject(
            method = "write",
            at = @At(value = "INVOKE", target = "Ljava/lang/Thread;sleep(J)V")
    )
    private void alphapt$flushBeforeSleep(CallbackInfo ci) {
        DataOutputStream out = this.output;
        if (out != null) {
            try {
                out.flush();
            } catch (IOException ignored) {}
        }
    }
}
