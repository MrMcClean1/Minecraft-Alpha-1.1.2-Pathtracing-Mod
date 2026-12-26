package com.mrmcclean.betapt.mixin;

import com.mrmcclean.betapt.gui.PathTracerOptionsScreen;
import com.mrmcclean.betapt.gui.PtButton;
import com.mrmcclean.betapt.gui.UiLayout;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.options.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Dynamically adds Path Tracer..., Bots..., and Golden Age... buttons to Alpha's OptionsScreen
 * using responsive 2-column rows computed from existing vanilla buttons (zero hardcoded coords,
 * zero overlap or text clipping at any window size or GUI scale).
 */
@Mixin(OptionsScreen.class)
public abstract class VideoOptionsScreenMixin extends Screen {
    private static final int BUTTON_ID = 301, BOTS_ID = 302, GOLDEN_ID = 303;

    @Inject(method = "init", at = @At("TAIL"))
    @SuppressWarnings("unchecked")
    private void betapt$addButton(CallbackInfo ci) {
        int controlsIdx = -1;
        int doneIdx = -1;
        int maxOptBottom = 0;

        for (int i = 0; i < this.buttons.size(); i++) {
            ButtonWidget b = (ButtonWidget) this.buttons.get(i);
            if (b.id == 100 || (b.message != null && b.message.startsWith("Controls"))) {
                controlsIdx = i;
            } else if (b.id == 200 || "Done".equals(b.message)) {
                doneIdx = i;
            } else {
                int bh = ((ButtonWidgetAccessor) b).betapt$height();
                if (b.y + bh > maxOptBottom) maxOptBottom = b.y + bh;
            }
        }

        UiLayout lay = new UiLayout(this.width, this.height, 8, true, false);
        int c0x = lay.colX(0, 2), c0w = lay.colW(0, 2);
        int c1x = lay.colX(1, 2), c1w = lay.colW(1, 2);

        int doneY = doneIdx >= 0 ? ((ButtonWidget) this.buttons.get(doneIdx)).y : (this.height - 24);
        int bandTop = maxOptBottom > 0 ? (maxOptBottom + 4) : lay.rowY(5);
        int availBand = Math.max(28, doneY - bandTop - 4);
        int btnH = Math.max(14, Math.min(20, (availBand - 4) / 2));
        int gapY = Math.max(2, Math.min(4, availBand - 2 * btnH));
        int row1Y = bandTop;
        int row2Y = row1Y + btnH + gapY;

        // If the screen is very short and row2 would touch Done, push Done cleanly within screen bounds
        if (doneIdx >= 0 && row2Y + btnH + 2 > doneY) {
            int neededBottom = row2Y + btnH + 4;
            int doneH = Math.max(14, Math.min(20, this.height - neededBottom - 2));
            ButtonWidget oldDone = (ButtonWidget) this.buttons.get(doneIdx);
            int dw = lay.centerW(200);
            this.buttons.set(doneIdx, new PtButton(oldDone.id, lay.centerX(dw), Math.min(this.height - doneH - 2, neededBottom), dw, doneH, oldDone.message));
        }

        if (controlsIdx >= 0) {
            ButtonWidget ctrl = (ButtonWidget) this.buttons.get(controlsIdx);
            this.buttons.set(controlsIdx, new PtButton(ctrl.id, c0x, row1Y, c0w, btnH, ctrl.message));
        }
        this.buttons.add(new PtButton(BUTTON_ID, c1x, row1Y, c1w, btnH, "Path Tracer..."));
        this.buttons.add(new PtButton(BOTS_ID, c0x, row2Y, c0w, btnH, "Bots..."));
        this.buttons.add(new PtButton(GOLDEN_ID, c1x, row2Y, c1w, btnH, "Golden Age..."));
    }

    @Inject(method = "buttonClicked", at = @At("HEAD"), cancellable = true)
    private void betapt$click(ButtonWidget button, CallbackInfo ci) {
        if (button.active && button.id == BUTTON_ID) {
            this.minecraft.openScreen(new PathTracerOptionsScreen(this));
            ci.cancel();
        } else if (button.active && button.id == BOTS_ID) {
            this.minecraft.openScreen(new com.mrmcclean.betapt.gui.BotsScreen(this));
            ci.cancel();
        } else if (button.active && button.id == GOLDEN_ID) {
            this.minecraft.openScreen(new com.mrmcclean.betapt.golden.GoldenAgeScreen(this));
            ci.cancel();
        }
    }
}
