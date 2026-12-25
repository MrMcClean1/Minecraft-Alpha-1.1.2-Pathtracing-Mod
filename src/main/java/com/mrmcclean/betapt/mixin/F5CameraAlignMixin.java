package com.mrmcclean.betapt.mixin;

import com.mrmcclean.betapt.render.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Config-driven, pixel-aligned F5 third-person camera for Alpha a1.1.2_01.
 * Drives BOTH OpenGL and Path Tracing from the exact same GL_MODELVIEW_MATRIX across:
 *   0 = Centered (collinear with crosshair)
 *   1 = Shoulder Right (aim-converged onto live crosshair target)
 *   2 = Shoulder Left  (aim-converged onto live crosshair target)
 * All distances, offsets, lift, smoothing, and cycle key are configurable in config/camera.properties.
 */
@Mixin(GameRenderer.class)
public abstract class F5CameraAlignMixin {
    @Shadow private Minecraft minecraft;
    @Unique private static boolean betapt$cycleKeyHeld = false;
    @Unique private static double betapt$smoothReach = -1.0;

    @Inject(method = "transformCamera", at = @At("HEAD"), cancellable = true)
    private void alphapt$alignedF5Camera(float tickDelta, CallbackInfo ci) {
        if (this.minecraft == null || this.minecraft.player == null || this.minecraft.options == null) return;
        Camera.ensureConfigLoaded();
        if (betapt$smoothReach < 0.0) betapt$smoothReach = Camera.defaultAimDistance;

        int keyCode = Camera.cycleKeyCode();
        boolean keyDown = keyCode != 0 && this.minecraft.screen == null && Keyboard.isKeyDown(keyCode);
        if (keyDown && !betapt$cycleKeyHeld) {
            Camera.cycleThirdPersonStyle();
            String label = Camera.thirdPersonStyle == 0 ? "Centered (Aligned)"
                    : (Camera.thirdPersonStyle == 1 ? "Shoulder Right (Aligned)" : "Shoulder Left (Aligned)");
            if (this.minecraft.gui != null) this.minecraft.gui.addChatMessage("[F5 Camera] " + label);
        }
        betapt$cycleKeyHeld = keyDown;

        if (!this.minecraft.options.perspective) return;

        PlayerEntity p = this.minecraft.player;
        double px = p.lastX + (p.x - p.lastX) * tickDelta;
        double py = p.lastY + (p.y - p.lastY) * tickDelta;
        double pz = p.lastZ + (p.z - p.lastZ) * tickDelta;
        float yaw = p.lastYaw + (p.yaw - p.lastYaw) * tickDelta;
        float pitch = p.lastPitch + (p.pitch - p.lastPitch) * tickDelta;

        float rad = (float) Math.PI / 180.0F;
        double sinY = MathHelper.sin(yaw * rad);
        double cosY = MathHelper.cos(yaw * rad);
        double sinP = MathHelper.sin(pitch * rad);
        double cosP = MathHelper.cos(pitch * rad);

        double backX = sinY * cosP;
        double backY = sinP;
        double backZ = -cosY * cosP;
        double rightX = -cosY;
        double rightZ = -sinY;
        double upX = -sinY * sinP;
        double upY = cosP;
        double upZ = cosY * sinP;

        int style = Camera.thirdPersonStyle;
        double wantDist = (style == 0) ? Camera.centeredDistance : Camera.shoulderDistance;
        double sideSign = (style == 1) ? 1.0 : ((style == 2) ? -1.0 : 0.0);
        double wantSide = sideSign * Camera.shoulderOffset;
        double wantLift = (style == 0) ? 0.0 : Camera.shoulderLiftY;
        double pad = Camera.wallClipPadding;

        double camDist = wantDist;
        for (int i = 0; i < 8; i++) {
            float ox = ((i & 1) * 2 - 1) * 0.1F;
            float oy = (((i >> 1) & 1) * 2 - 1) * 0.1F;
            float oz = (((i >> 2) & 1) * 2 - 1) * 0.1F;
            HitResult hit = this.minecraft.world.rayTrace(
                    Vec3d.fromPool(px + ox, py + oy, pz + oz),
                    Vec3d.fromPool(px + backX * camDist + ox, py + backY * camDist + oy, pz + backZ * camDist + oz));
            if (hit != null && hit.facePos != null) {
                double d = hit.facePos.distanceTo(Vec3d.fromPool(px, py, pz));
                if (d < camDist) camDist = Math.max(0.2, d - pad);
            }
        }

        double bx = px + backX * camDist;
        double by = py + backY * camDist;
        double bz = pz + backZ * camDist;
        double actualSide = wantSide;
        double actualLift = wantLift;
        if (Math.abs(wantSide) > 0.001 || Math.abs(wantLift) > 0.001) {
            double tx = bx + rightX * wantSide + upX * wantLift;
            double ty = by + upY * wantLift;
            double tz = bz + rightZ * wantSide + upZ * wantLift;
            HitResult sideHit = this.minecraft.world.rayTrace(
                    Vec3d.fromPool(bx, by, bz),
                    Vec3d.fromPool(tx, ty, tz));
            if (sideHit != null && sideHit.facePos != null) {
                double fullLen = Math.sqrt(wantSide * wantSide + wantLift * wantLift);
                double sd = sideHit.facePos.distanceTo(Vec3d.fromPool(bx, by, bz));
                double frac = fullLen > 1e-4 ? Math.max(0.0, (sd - pad) / fullLen) : 0.0;
                actualSide = wantSide * frac;
                actualLift = wantLift * frac;
            }
        }

        float convergeYaw = 0.0F;
        float convergePitch = 0.0F;
        if (Camera.aimConvergenceEnabled && (Math.abs(actualSide) > 0.001 || Math.abs(actualLift) > 0.001)) {
            double targetDist = Camera.defaultAimDistance;
            HitResult aim = this.minecraft.crosshairTarget;
            if (aim != null && aim.facePos != null) {
                double d = aim.facePos.distanceTo(Vec3d.fromPool(px, py, pz));
                targetDist = Math.max(Camera.minAimDistance, Math.min(Camera.maxAimDistance, d));
            }
            betapt$smoothReach += (targetDist - betapt$smoothReach) * Camera.aimConvergeSmoothing;
            double depth = camDist + betapt$smoothReach;
            convergeYaw = (float) Math.toDegrees(Math.atan2(actualSide, depth));
            convergePitch = (float) Math.toDegrees(Math.atan2(actualLift, Math.hypot(actualSide, depth)));
        }

        if (Math.abs(convergePitch) > 0.001F) GL11.glRotatef(convergePitch, 1.0F, 0.0F, 0.0F);
        if (Math.abs(convergeYaw) > 0.001F) GL11.glRotatef(-convergeYaw, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef((float) (-actualSide), (float) (-actualLift), (float) (-camDist));
        GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(yaw + 180.0F, 0.0F, 1.0F, 0.0F);
        ci.cancel();
    }
}
