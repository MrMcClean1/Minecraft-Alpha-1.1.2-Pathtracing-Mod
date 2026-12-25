package com.mrmcclean.betapt.mixin;

import net.minecraft.client.resource.ResourceDownloader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;

/**
 * Audio Fix (Alpha a1.0.16 / a1.1.2_01):
 * Vanilla ResourceDownloader connects to dead http://www.minecraft.net/resources/ or s3.amazonaws.com first;
 * when minecraft.net responds with modern HTML instead of throwing IOException, local sounds in .minecraft/resources/
 * are NEVER loaded and the game runs completely silent. Load all local resources immediately on boot instead.
 */
@Mixin(ResourceDownloader.class)
public abstract class LocalSoundLoaderMixin {
    @Shadow public File resourcesDir;
    @Shadow private void loadResources(File dir, String prefix) {}

    @Inject(method = "run", at = @At("HEAD"), cancellable = true)
    private void alphapt$loadLocalResources(CallbackInfo ci) {
        File dir = resolveResourcesDir(this.resourcesDir);
        if (dir != null && dir.isDirectory()) {
            this.loadResources(dir, "");
        }
        ci.cancel();
    }

    private static File resolveResourcesDir(File fallback) {
        String override = System.getProperty("pt.resourcesDir");
        if (override == null || override.trim().isEmpty()) override = System.getenv("MINECRAFT_RESOURCES_DIR");
        if (override != null && !override.trim().isEmpty()) {
            File custom = new File(override.trim());
            if (custom.isDirectory()) return custom;
        }
        return fallback;
    }
}
