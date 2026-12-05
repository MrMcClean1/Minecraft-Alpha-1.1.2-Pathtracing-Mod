package com.mrmcclean.alphaserver.mixin;

import com.mrmcclean.alphaserver.AlphaProtocol;
import net.minecraft.network.packet.LoginPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.server.network.handler.ServerLoginNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Detects AlphaPT clients via LoginPacket.password prefix ("AP1") while keeping
 * vanilla Alpha 1.1.2_01 logins 100% compatible.
 */
@Mixin(ServerLoginNetworkHandler.class)
public abstract class ServerLoginCapMixin {
    @Shadow private MinecraftServer server;

    @Inject(method = "acceptLogin", at = @At("TAIL"))
    private void alphapt$detectClientCapability(LoginPacket packet, CallbackInfo ci) {
        if (packet == null || this.server == null || this.server.playerManager == null) return;
        ServerPlayerEntity player = this.server.playerManager.get(packet.username);
        if (player == null) return;
        boolean capable = packet.password != null && packet.password.startsWith(AlphaProtocol.CAP_TOKEN);
        AlphaProtocol.markCapable(player, capable);
        AlphaProtocol.syncHealthIfChanged(player, true);
    }
}
