package com.mrmcclean.betapt.golden;

import com.mrmcclean.betapt.bots.Names;
import com.mrmcclean.betapt.gui.PtButton;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

import java.util.List;

/**
 * Lightweight in-game recipe viewer for Alpha 1.1.2 (reads CraftingManager live).
 */
public class GoldenRecipesScreen extends Screen {
    private final Screen parent;
    private final List<GoldenAge.RecipeHint> list;
    private int page = 0;
    private static final int PER_PAGE = 8;

    public GoldenRecipesScreen(Screen parent, String query) {
        this.parent = parent;
        this.list = GoldenAge.findRecipes(query);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        this.buttons.clear();
        int y = this.height - 28;
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        ButtonWidget prev = new PtButton(1, this.width / 2 - 150, y, 70, 20, "< Prev");
        prev.active = page > 0;
        ButtonWidget next = new PtButton(2, this.width / 2 + 80, y, 70, 20, "Next >");
        next.active = page + 1 < pages;
        this.buttons.add(prev);
        this.buttons.add(new PtButton(200, this.width / 2 - 70, y, 140, 20, "Done"));
        this.buttons.add(next);
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (!button.active) return;
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        if (button.id == 1 && page > 0) { page--; init(); }
        else if (button.id == 2 && page + 1 < pages) { page++; init(); }
        else if (button.id == 200) this.minecraft.openScreen(this.parent);
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        int pages = Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        this.drawCenteredString(this.textRenderer, "Alpha 1.1.2 Recipes (page " + (page + 1) + "/" + pages + ", " + list.size() + " total)", this.width / 2, 12, 0xFFFFFF);
        int start = page * PER_PAGE;
        int end = Math.min(list.size(), start + PER_PAGE);
        int y = 30;
        for (int i = start; i < end; i++) {
            GoldenAge.RecipeHint h = list.get(i);
            String line = h.summary();
            if (line.length() > 74) line = line.substring(0, 71) + "...";
            this.drawString(this.textRenderer, line, 14, y, 0xE0E0E0);
            StringBuilder shape = new StringBuilder("  [" + h.width + "x" + h.height + "] ");
            for (int r = 0; r < h.height; r++) {
                if (r > 0) shape.append(" / ");
                for (int c = 0; c < h.width; c++) {
                    if (c > 0) shape.append(",");
                    int idx = r * h.width + c;
                    int id = idx < h.grid.length ? h.grid[idx] : -1;
                    shape.append(id > 0 ? shortName(id) : ".");
                }
            }
            String sh = shape.toString();
            if (sh.length() > 74) sh = sh.substring(0, 71) + "...";
            this.drawString(this.textRenderer, sh, 14, y + 9, 0x90C890);
            y += 22;
        }
        super.render(mouseX, mouseY, tickDelta);
    }

    private static String shortName(int id) {
        String n = Names.name(id);
        return n.length() <= 10 ? n : n.substring(0, 10);
    }
}
