package com.mrmcclean.betapt.mixin;

import com.mrmcclean.betapt.gui.PathTracerOptionsScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.options.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds a "Path Tracer..." button to Beta's Video Settings, just above Done. */
@Mixin(OptionsScreen.class)
public abstract class VideoOptionsScreenMixin extends Screen {
    private static final int BUTTON_ID = 301, BOTS_ID = 302, GOLDEN_ID = 303;

    @Inject(method = "init", at = @At("TAIL"))
    @SuppressWarnings("unchecked")
    private void betapt$addButton(CallbackInfo ci) {
        // Alpha's Controls... button is full width with no room under it: split the row into 4 cleanly spaced buttons
        for (int i = 0; i < this.buttons.size(); i++) {
            ButtonWidget b = (ButtonWidget) this.buttons.get(i);
            if (b.message != null && b.message.startsWith("Controls")) {
                int x = this.width / 2 - 155;
                this.buttons.set(i, new com.mrmcclean.betapt.gui.PtButton(b.id, x, b.y, 64, 20, "Controls"));
                this.buttons.add(new com.mrmcclean.betapt.gui.PtButton(BUTTON_ID, x + 68, b.y, 88, 20, "Path Tracer..."));
                this.buttons.add(new com.mrmcclean.betapt.gui.PtButton(BOTS_ID, x + 160, b.y, 58, 20, "Bots..."));
                this.buttons.add(new com.mrmcclean.betapt.gui.PtButton(GOLDEN_ID, x + 222, b.y, 88, 20, "Golden Age..."));
                return;
            }
        }
        this.buttons.add(new com.mrmcclean.betapt.gui.PtButton(BUTTON_ID, this.width / 2 - 155, this.height / 6 + 144, 100, 20, "Path Tracer..."));
        this.buttons.add(new com.mrmcclean.betapt.gui.PtButton(BOTS_ID, this.width / 2 - 50, this.height / 6 + 144, 100, 20, "Bots..."));
        this.buttons.add(new com.mrmcclean.betapt.gui.PtButton(GOLDEN_ID, this.width / 2 + 55, this.height / 6 + 144, 100, 20, "Golden Age..."));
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
