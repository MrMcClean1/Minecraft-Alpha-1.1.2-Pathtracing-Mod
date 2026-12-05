package com.mrmcclean.betapt.mixin;

import com.mrmcclean.betapt.smp.AlphaSmpClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.game.DeathScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Routes DeathScreen Respawn button clicks to the AlphaPT server in multiplayer instead of reloading SP world.
 */
@Mixin(DeathScreen.class)
public abstract class SmpDeathScreenMixin extends Screen {
    @Inject(method = "buttonClicked", at = @At("HEAD"), cancellable = true)
    private void alphapt$respawnOnServer(ButtonWidget button, CallbackInfo ci) {
        if (button != null && button.id == 1 && this.minecraft != null
                && this.minecraft.world != null && this.minecraft.world.isMultiplayer
                && AlphaSmpClient.isProtocolActive()) {
            AlphaSmpClient.sendControl("RSP");
            ci.cancel();
        }
    }
}
