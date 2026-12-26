package com.mrmcclean.betapt.golden;

import com.mrmcclean.betapt.bots.Names;
import com.mrmcclean.betapt.gui.PtButton;
import com.mrmcclean.betapt.gui.UiLayout;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;

import java.util.List;

/**
 * Lightweight in-game recipe viewer for Alpha (reads CraftingManager live, dynamically sized per screen).
 */
public class GoldenRecipesScreen extends Screen {
    private final Screen parent;
    private final List<GoldenAge.RecipeHint> list;
    private int page = 0;

    private int perPage() {
        return Math.max(1, (this.height - 62) / 22);
    }

    public GoldenRecipesScreen(Screen parent, String query) {
        this.parent = parent;
        this.list = GoldenAge.findRecipes(query);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void init() {
        this.buttons.clear();
        UiLayout l = new UiLayout(this.width, this.height, 1, true, false);
        int per = perPage();
        int pages = Math.max(1, (list.size() + per - 1) / per);
        if (page >= pages) page = pages - 1;
        int y = Math.max(30, this.height - 26);
        ButtonWidget prev = new PtButton(1, l.colX(0, 3), y, l.colW(0, 3), 20, "< Prev");
        prev.active = page > 0;
        ButtonWidget done = new PtButton(200, l.colX(1, 3), y, l.colW(1, 3), 20, "Done");
        ButtonWidget next = new PtButton(2, l.colX(2, 3), y, l.colW(2, 3), 20, "Next >");
        next.active = page + 1 < pages;
        this.buttons.add(prev);
        this.buttons.add(done);
        this.buttons.add(next);
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (!button.active) return;
        int per = perPage();
        int pages = Math.max(1, (list.size() + per - 1) / per);
        if (button.id == 1 && page > 0) { page--; init(); }
        else if (button.id == 2 && page + 1 < pages) { page++; init(); }
        else if (button.id == 200) this.minecraft.openScreen(this.parent);
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        int per = perPage();
        int pages = Math.max(1, (list.size() + per - 1) / per);
        this.drawCenteredString(this.textRenderer, "Alpha Recipes (page " + (page + 1) + "/" + pages + ", " + list.size() + " total)", this.width / 2, 10, 0xFFFFFF);
        int start = page * per;
        int end = Math.min(list.size(), start + per);
        int y = 26;
        int maxChars = Math.max(24, (this.width - 28) / 6);
        for (int i = start; i < end; i++) {
            GoldenAge.RecipeHint h = list.get(i);
            String line = h.summary();
            if (line.length() > maxChars) line = line.substring(0, maxChars - 3) + "...";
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
            if (sh.length() > maxChars) sh = sh.substring(0, maxChars - 3) + "...";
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
