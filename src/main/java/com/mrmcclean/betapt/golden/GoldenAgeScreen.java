package com.mrmcclean.betapt.golden;

import com.mrmcclean.betapt.gui.PtButton;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

/**
 * Options > Golden Age... : toggle Alpha 1.1.2 Golden Age comforts and browse live crafting recipes.
 */
public class GoldenAgeScreen extends Screen {
    private final Screen parent;
    private boolean restartNeeded;

    public GoldenAgeScreen(Screen parent) {
        this.parent = parent;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        GoldenAge.load();
        this.buttons.clear();
        int left = this.width / 2 - 155;
        int right = this.width / 2 + 5;
        int top = this.height / 6;
        this.buttons.add(new PtButton(1, left, top, 150, 20, "Coords/WP: " + onOff(GoldenAge.coordsOverlay)));
        this.buttons.add(new PtButton(2, right, top, 150, 20, "Death Chest: " + onOff(GoldenAge.deathChest)));
        this.buttons.add(new PtButton(3, left, top + 24, 150, 20, "Recipe Hints: " + onOff(GoldenAge.recipeHints)));
        this.buttons.add(new PtButton(4, right, top + 24, 150, 20, "Goals (/goals): " + onOff(GoldenAge.goals)));

        // Optional Ornithe mod toggles (renames .jar <-> .jar.disabled)
        int y = top + 54;
        for (int i = 0; i < GoldenAge.OPTIONAL_MODS.length; i++) {
            String prefix = GoldenAge.OPTIONAL_MODS[i][0];
            String label = GoldenAge.OPTIONAL_MODS[i][1];
            boolean present = GoldenAge.findOptionalMod(prefix) != null;
            String state = !present ? "Not installed" : (GoldenAge.isOptionalModEnabled(prefix) ? "ON" : "OFF");
            PtButton btn = new PtButton(10 + i, this.width / 2 - 125, y + i * 22, 250, 20, label + ": " + state);
            btn.active = present;
            this.buttons.add(btn);
        }

        int bottom = y + GoldenAge.OPTIONAL_MODS.length * 22 + 8;
        this.buttons.add(new PtButton(5, left, bottom, 150, 20, "Browse Alpha Recipes..."));
        this.buttons.add(new PtButton(200, right, bottom, 150, 20, "Done"));
    }

    private static String onOff(boolean b) { return b ? "ON" : "OFF"; }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (!button.active) return;
        if (button.id >= 10 && button.id < 10 + GoldenAge.OPTIONAL_MODS.length) {
            if (GoldenAge.toggleOptionalMod(GoldenAge.OPTIONAL_MODS[button.id - 10][0])) {
                restartNeeded = true;
            }
            init();
            return;
        }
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
        this.drawCenteredString(this.textRenderer, "Golden Age Comforts & Optional Mods (Alpha 1.1.2)", this.width / 2, 14, 0xFFFFFF);
        String foot = restartNeeded
                ? "Restart Alpha to apply optional mod toggles."
                : "Commands: /wp add <name>, /coords, /recipe <item>, /goals";
        this.drawCenteredString(this.textRenderer, foot, this.width / 2, this.height - 18, restartNeeded ? 0xFFFF55 : 0xA0A0A0);
        super.render(mouseX, mouseY, tickDelta);
    }
}
