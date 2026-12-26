package com.mrmcclean.betapt.golden;

import com.mrmcclean.betapt.gui.PtButton;
import com.mrmcclean.betapt.gui.UiLayout;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

/**
 * Options > Golden Age... : toggle Alpha 1.1.2 Golden Age comforts and browse live crafting recipes.
 */
public class GoldenAgeScreen extends Screen {
    private final Screen parent;
    private boolean restartNeeded;
    private UiLayout layout;

    public GoldenAgeScreen(Screen parent) {
        this.parent = parent;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        GoldenAge.load();
        this.buttons.clear();
        int modRows = GoldenAge.OPTIONAL_MODS.length;
        UiLayout l = this.layout = new UiLayout(this.width, this.height, 4 + modRows, true, true);
        int c0x = l.colX(0, 2), c0w = l.colW(0, 2);
        int c1x = l.colX(1, 2), c1w = l.colW(1, 2);
        int bh = l.btnH;
        this.buttons.add(new PtButton(1, c0x, l.rowY(0), c0w, bh, "Coords/WP: " + onOff(GoldenAge.coordsOverlay)));
        this.buttons.add(new PtButton(2, c1x, l.rowY(0), c1w, bh, "Compass Strip: " + onOff(GoldenAge.compassStrip)));
        this.buttons.add(new PtButton(3, c0x, l.rowY(1), c0w, bh, "Death Chest: " + onOff(GoldenAge.deathChest)));
        this.buttons.add(new PtButton(4, c1x, l.rowY(1), c1w, bh, "Recipe Hints: " + onOff(GoldenAge.recipeHints)));
        this.buttons.add(new PtButton(6, c0x, l.rowY(2), c0w, bh, "Goals (/goals): " + onOff(GoldenAge.goals)));
        this.buttons.add(new PtButton(7, c1x, l.rowY(2), c1w, bh, "Rest (/rest): " + onOff(GoldenAge.restAtNight)));

        int mw = l.centerW(250);
        int mx = l.centerX(mw);
        for (int i = 0; i < modRows; i++) {
            String prefix = GoldenAge.OPTIONAL_MODS[i][0];
            String label = GoldenAge.OPTIONAL_MODS[i][1];
            boolean present = GoldenAge.findOptionalMod(prefix) != null;
            String state = !present ? "Not installed" : (GoldenAge.isOptionalModEnabled(prefix) ? "ON" : "OFF");
            PtButton btn = new PtButton(10 + i, mx, l.rowY(3 + i), mw, bh, label + ": " + state);
            btn.active = present;
            this.buttons.add(btn);
        }

        int bottomRow = 3 + modRows;
        this.buttons.add(new PtButton(5, c0x, l.rowY(bottomRow), c0w, bh, "Browse Alpha Recipes..."));
        this.buttons.add(new PtButton(200, c1x, l.rowY(bottomRow), c1w, bh, "Done"));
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
            case 2 -> { GoldenAge.compassStrip = !GoldenAge.compassStrip; GoldenAge.save(); init(); }
            case 3 -> { GoldenAge.deathChest = !GoldenAge.deathChest; GoldenAge.save(); init(); }
            case 4 -> { GoldenAge.recipeHints = !GoldenAge.recipeHints; GoldenAge.save(); init(); }
            case 6 -> { GoldenAge.goals = !GoldenAge.goals; GoldenAge.save(); init(); }
            case 7 -> { GoldenAge.restAtNight = !GoldenAge.restAtNight; GoldenAge.save(); init(); }
            case 5 -> this.minecraft.openScreen(new GoldenRecipesScreen(this, ""));
            case 200 -> this.minecraft.openScreen(this.parent);
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        UiLayout l = this.layout != null ? this.layout : new UiLayout(this.width, this.height, 4 + GoldenAge.OPTIONAL_MODS.length, true, true);
        this.drawCenteredString(this.textRenderer, "Golden Age Comforts & Optional Mods", this.width / 2, l.titleY, 0xFFFFFF);
        String foot = restartNeeded
                ? "Restart Alpha to apply optional mod toggles."
                : "Commands: /wp add <name>, /coords, /recipe <item>, /goals";
        this.drawCenteredString(this.textRenderer, foot, this.width / 2, l.footerY, restartNeeded ? 0xFFFF55 : 0xA0A0A0);
        super.render(mouseX, mouseY, tickDelta);
    }
}
