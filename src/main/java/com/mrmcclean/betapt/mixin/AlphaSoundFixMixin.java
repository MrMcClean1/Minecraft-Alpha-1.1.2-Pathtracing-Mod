package com.mrmcclean.betapt.mixin;

import net.minecraft.client.sound.SoundEngine;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import paulscode.sound.SoundSystem;

/**
 * Clean-room vanilla fix (A112-06):
 * Guards Alpha's OpenAL SoundEngine against lockups/NPEs when Windows switches audio devices
 * or OpenAL fails to initialize, allowing silent recovery without crashing the client.
 */
@Mixin(SoundEngine.class)
public abstract class AlphaSoundFixMixin {
    @Shadow private static SoundSystem system;
    @Shadow private static boolean started;

    @Inject(method = "play(Ljava/lang/String;FFFFF)V", at = @At("HEAD"), cancellable = true)
    private void alphapt$guardPlay3d(String id, float x, float y, float z, float vol, float pitch, CallbackInfo ci) {
        if (!started || system == null || id == null) ci.cancel();
    }

    @Inject(method = "play(Ljava/lang/String;FF)V", at = @At("HEAD"), cancellable = true)
    private void alphapt$guardPlayUi(String id, float vol, float pitch, CallbackInfo ci) {
        if (!started || system == null || id == null) ci.cancel();
    }

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void alphapt$guardListenerUpdate(MobEntity listener, float tickDelta, CallbackInfo ci) {
        if (!started || system == null) ci.cancel();
    }
}
