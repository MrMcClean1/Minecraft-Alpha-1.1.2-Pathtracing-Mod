package com.mrmcclean.betapt.golden;

import com.mrmcclean.betapt.gui.PtButton;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

/**
 * Options > Golden Age... : toggle Alpha 1.1.2 Golden Age comforts and browse live crafting recipes.
 */
public class GoldenAgeScreen extends Screen {
    private final Screen parent;

    public GoldenAgeScreen(Screen parent) {
        this.parent = parent;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        GoldenAge.load();
        this.buttons.clear();
        int cx = this.width / 2 - 100;
        int top = this.height / 6;
        this.buttons.add(new PtButton(1, cx, top, 200, 20, "Coords & Waypoints: " + onOff(GoldenAge.coordsOverlay)));
        this.buttons.add(new PtButton(2, cx, top + 24, 200, 20, "Death Chest (100%): " + onOff(GoldenAge.deathChest)));
        this.buttons.add(new PtButton(3, cx, top + 48, 200, 20, "Recipe Hints (/recipe): " + onOff(GoldenAge.recipeHints)));
        this.buttons.add(new PtButton(4, cx, top + 72, 200, 20, "Golden Age Goals (/goals): " + onOff(GoldenAge.goals)));
        this.buttons.add(new PtButton(5, cx, top + 102, 200, 20, "Browse Alpha Recipes..."));
        this.buttons.add(new PtButton(200, cx, top + 132, 200, 20, "Done"));
    }

    private static String onOff(boolean b) { return b ? "ON" : "OFF"; }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (!button.active) return;
        switch (button.id) {
            case 1 -> { GoldenAge.coordsOverlay = !GoldenAge.coordsOverlay; GoldenAge.save(); init(); }
            case 2 -> { GoldenAge.deathChest = !GoldenAge.deathChest; GoldenAge.save(); init(); }
            case 3 -> { GoldenAge.recipeHints = !GoldenAge.recipeHints; GoldenAge.save(); init(); }
            case 4 -> { GoldenAge.goals = !GoldenAge.goals; GoldenAge.save(); init(); }
            case 5 -> this.minecraft.openScreen(new GoldenRecipesScreen(this, ""));
            case 200 -> this.minecraft.openScreen(this.parent);
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        this.drawCenteredString(this.textRenderer, "Golden Age Comforts (Alpha 1.1.2)", this.width / 2, 16, 0xFFFFFF);
        this.drawCenteredString(this.textRenderer, "Commands: /wp add <name>, /coords, /recipe <item>, /goals", this.width / 2, this.height - 20, 0xA0A0A0);
        super.render(mouseX, mouseY, tickDelta);
    }
}
