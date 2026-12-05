package com.mrmcclean.betapt.mixin;

import com.mrmcclean.betapt.smp.AlphaSmpClient;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.PrimedTntEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.SnowballEntity;
import net.minecraft.network.packet.AddEntityPacket;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.network.packet.LoginPacket;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks Alpha client networking to advertise AlphaPT capability in LoginPacket.password,
 * handle hidden health/hurt/knockback/death/respawn/mount frames, and spawn arrows/snowballs/TNT/falling blocks.
 */
@Mixin(ClientNetworkHandler.class)
public abstract class SmpClientNetMixin {
    @Shadow private Minecraft minecraft;
    @Shadow private MultiplayerWorld world;

    @Inject(method = "sendPacket", at = @At("HEAD"))
    private void alphapt$advertiseCapability(Packet packet, CallbackInfo ci) {
        if (packet instanceof LoginPacket) {
            ((LoginPacket) packet).password = AlphaSmpClient.CAP_TOKEN;
        }
    }

    @Inject(method = "handleLogin", at = @At("TAIL"))
    private void alphapt$onLogin(LoginPacket packet, CallbackInfo ci) {
        AlphaSmpClient.onSessionStart((ClientNetworkHandler) (Object) this);
    }

    @Inject(method = "disconnect", at = @At("HEAD"))
    private void alphapt$onDisconnect(CallbackInfo ci) {
        AlphaSmpClient.onSessionEnd();
    }

    @Inject(method = "onDisconnect", at = @At("HEAD"))
    private void alphapt$onRemoteDisconnect(String reason, CallbackInfo ci) {
        AlphaSmpClient.onSessionEnd();
    }

    @Inject(method = "handleChatMessage", at = @At("HEAD"), cancellable = true)
    private void alphapt$interceptServerControl(ChatMessagePacket packet, CallbackInfo ci) {
        if (packet != null && AlphaSmpClient.handleControlMessage(this.minecraft, this.world, packet.message)) {
            ci.cancel();
        }
    }

    @Inject(method = "handleAddEntity", at = @At("TAIL"))
    private void alphapt$spawnExtraEntities(AddEntityPacket packet, CallbackInfo ci) {
        if (packet == null || this.world == null) return;
        // Vanilla handles 1 (Boat) and 10-12 (Minecarts); we add projectiles, TNT, and falling sand/gravel
        double x = packet.x / 32.0;
        double y = packet.y / 32.0;
        double z = packet.z / 32.0;
        Entity spawned = null;
        if (packet.type == 60) {
            spawned = new ArrowEntity(this.world);
            spawned.setPosition(x, y, z);
        } else if (packet.type == 61) {
            spawned = new SnowballEntity(this.world);
            spawned.setPosition(x, y, z);
        } else if (packet.type == 50) {
            spawned = new PrimedTntEntity(this.world, (float) x, (float) y, (float) z);
        } else if (packet.type == 70) {
            spawned = new FallingBlockEntity(this.world, (float) x, (float) y, (float) z, Block.SAND.id);
        } else if (packet.type == 71) {
            spawned = new FallingBlockEntity(this.world, (float) x, (float) y, (float) z, Block.GRAVEL.id);
        }
        if (spawned != null) {
            spawned.lastKnownX = packet.x;
            spawned.lastKnownY = packet.y;
            spawned.lastKnownZ = packet.z;
            spawned.networkId = packet.id;
            this.world.forceEntity(packet.id, spawned);
        }
    }
}
