package com.mrmcclean.alphaserver.mixin;

import com.mrmcclean.alphaserver.AlphaProtocol;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.network.packet.BlockEntityUpdatePacket;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.network.packet.PlayerUsePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.server.network.handler.ServerPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts AlphaPT control messages, custom slash commands, air-item usage for vanilla clients,
 * and fixes BlockEntityUpdatePacket distance validation + multi-player container broadcast.
 */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetMixin {
    @Shadow private MinecraftServer server;
    @Shadow private ServerPlayerEntity player;

    @Inject(method = "handleChatMessage", at = @At("HEAD"), cancellable = true)
    private void alphapt$interceptControlFrames(ChatMessagePacket packet, CallbackInfo ci) {
        if (packet != null && packet.message != null && packet.message.startsWith(AlphaProtocol.CTRL_PREFIX)) {
            AlphaProtocol.handleControlMessage(this.player, packet.message);
            ci.cancel();
        }
    }

    @Inject(method = "runCommand", at = @At("HEAD"), cancellable = true)
    private void alphapt$handleCustomCommands(String command, CallbackInfo ci) {
        if (AlphaProtocol.handleCommand(this.player, command)) {
            ci.cancel();
        }
    }

    @Inject(method = "handlePlayerUse", at = @At("HEAD"), cancellable = true)
    private void alphapt$handleAirItemUse(PlayerUsePacket packet, CallbackInfo ci) {
        if (packet == null || this.player == null) return;
        // Vanilla a1.1.2_01 sends face == 255 (or -1) for air right-clicks, or clicks with food/bucket/bow/boat/snowball
        if (packet.face == 255 || packet.face == -1) {
            if (AlphaProtocol.handleAirItemUse(this.player, packet.item, this.player.inventory.selectedSlot)) {
                ci.cancel();
            }
        }
    }

    @Inject(method = "handleBlockEntityUpdate", at = @At("HEAD"), cancellable = true)
    private void alphapt$validateAndBroadcastBlockEntity(BlockEntityUpdatePacket packet, CallbackInfo ci) {
        if (packet == null || this.player == null || this.server == null || this.server.world == null) {
            ci.cancel();
            return;
        }
        // Prevent remote block entity griefing (> 10 blocks away)
        double dx = this.player.x - (packet.x + 0.5);
        double dy = this.player.y - (packet.y + 0.5);
        double dz = this.player.z - (packet.z + 0.5);
        if (dx * dx + dy * dy + dz * dz > 100.0) {
            ci.cancel();
            return;
        }
        BlockEntity be = this.server.world.getBlockEntity(packet.x, packet.y, packet.z);
        if (be != null && packet.nbt != null) {
            be.readNbt(packet.nbt);
            be.markDirty();
            // Broadcast container update to all nearby players (fixes multi-player chest/furnace desync!)
            AlphaProtocol.broadcastBlockEntity(this.server, packet.x, packet.y, packet.z, be);
        }
        ci.cancel();
    }

    @Inject(method = "onDisconnect", at = @At("HEAD"))
    private void alphapt$cleanupOnDisconnect(String reason, CallbackInfo ci) {
        AlphaProtocol.onPlayerDisconnect(this.player);
    }
}
