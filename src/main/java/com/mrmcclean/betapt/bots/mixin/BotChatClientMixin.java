package com.mrmcclean.betapt.bots.mixin;

import com.mrmcclean.betapt.bots.Bots;
import com.mrmcclean.betapt.render.PathTracer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Single player: Alpha drops chat on the floor; show it and let the bots hear it (and /bot, /preset commands). */
@Mixin(ClientPlayerEntity.class)
public class BotChatClientMixin {
    @Inject(method = "sendChat", at = @At("HEAD"))
    private void classicbots$chat(String message, CallbackInfo ci) {
        if (PathTracer.INSTANCE.handlePresetCommand((Minecraft) FabricLoader.getInstance().getGameInstance(), message)) return;
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        Bots.init();
        if (!message.trim().toLowerCase().startsWith("/bot")) Bots.broadcast(com.mrmcclean.betapt.bots.Names.world(self), "<" + self.name + "> " + message);
        Bots.chat(self, message);
    }
}
