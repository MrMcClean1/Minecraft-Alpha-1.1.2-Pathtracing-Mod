package com.mrmcclean.betapt.inv;

import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.game.inventory.ChestScreen;
import net.minecraft.client.gui.screen.game.inventory.CraftingTableScreen;
import net.minecraft.client.gui.screen.game.inventory.FurnaceScreen;
import net.minecraft.client.gui.screen.game.inventory.SurvivalInventoryScreen;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.mob.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * The modern inventory controls, tried in Alpha's own screens (InvControls). Armed by the file
 * .minecraft/inventorycontrols-test/run (used up when read); writes inventorycontrols-test/report.txt and quits.
 * Keys and mouse buttons are held the way LWJGL reads them; clicks go through the screen's own click.
 */
public final class InvTest {
    private InvTest() {}

    private static final File DIR = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("inventorycontrols-test").toFile();
    public static final boolean ON = arm();
    private static boolean arm() { File f = new File(DIR, "run"); return f.isFile() && f.delete(); }

    private static int step, wait, passed, failed;
    private static final StringBuilder report = new StringBuilder();
    static final int LOG = 17, PLANKS = 5, COBBLE = 4, IRON_ORE = 15, COAL = 263, HELMET = 306;

    private static void check(boolean ok, String s) {
        if (ok) passed++; else failed++;
        String line = (ok ? "PASS " : "FAIL ") + s;
        report.append(line).append('\n');
        System.out.println("INVTEST " + line);
    }

    static void hold(String field, int index, boolean down) {
        try {
            Class<?> c = field.equals("keyDownBuffer") ? org.lwjgl.input.Keyboard.class : org.lwjgl.input.Mouse.class;
            java.lang.reflect.Field f = c.getDeclaredField(field);
            f.setAccessible(true);
            ((ByteBuffer) f.get(null)).put(index, (byte) (down ? 1 : 0));
        } catch (Throwable t) { check(false, "couldn't hold " + field + " " + index + ": " + t); }
    }
    static void key(int code, boolean down) { hold("keyDownBuffer", code, down); }

    static int count(PlayerInventory inv, int id) {
        int n = 0;
        for (int i = 0; i < 36; i++) { ItemStack s = inv.getItem(i); if (s != null && s.id == id) n += s.size; }
        if (inv.cursorItem != null && inv.cursorItem.id == id) n += inv.cursorItem.size;
        return n;
    }
    static int count(Inventory inv, int id) {
        int n = 0;
        for (int i = 0; i < inv.getSize(); i++) { ItemStack s = inv.getItem(i); if (s != null && s.id == id) n += s.size; }
        return n;
    }

    private static void clear(PlayerInventory inv) {
        for (int i = 0; i < inv.items.length; i++) inv.items[i] = null;
        for (int i = 0; i < inv.armor.length; i++) inv.armor[i] = null;
        inv.cursorItem = null;
    }

    private static InvControls.Menu menu(Minecraft mc) { return mc.screen instanceof InvControls.Menu m ? m : null; }

    private static InventorySlot find(InvControls.Menu m, java.util.function.Predicate<InventorySlot> p) {
        for (Object s : m.slots()) if (p.test((InventorySlot) s)) return (InventorySlot) s;
        return null;
    }

    /** Shift (or ctrl) click on the crafting result with 20 logs in the grid. */
    private static void craftCheck(Minecraft mc, int keyCode, String how, int wantPlanks, int wantLeft) {
        InvControls.Menu m = menu(mc);
        if (m == null) { check(false, how + ": the crafting table's screen isn't open (" + mc.screen + ")"); return; }
        InventorySlot grid = find(m, q -> m.isGrid(q)), result = find(m, q -> m.isResult(q));
        if (grid == null || result == null) { check(false, how + ": no grid or result slot"); return; }
        grid.setItem(new ItemStack(LOG, 20, 0));
        grid.markDirty();
        if (result.getItem() == null) { check(false, how + ": no planks in the result for the logs"); return; }
        if (keyCode > 0) key(keyCode, true);
        try { m.vanillaClick(result, 0); } finally { if (keyCode > 0) key(keyCode, false); }
        PlayerInventory inv = mc.player.inventory;
        int planks = count(inv, PLANKS), left = grid.getItem() == null ? 0 : grid.getItem().size;
        check(planks == wantPlanks && left == wantLeft, how + ": " + planks + " planks made (want " + wantPlanks + "), " + left + " logs left in the grid (want " + wantLeft + ")");
        grid.setItem(null);
        clear(inv);
    }

    public static void tick(Minecraft mc) {
        wait++;
        if (step == 0) {
            if (!(mc.screen instanceof net.minecraft.client.gui.screen.menu.TitleScreen) || wait < 40) return;
            try { com.mrmcclean.betapt.bots.TestQuiet.mute(mc.options); } catch (Throwable ignored) {}
            mc.interactionManager = new net.minecraft.client.SurvivalInteractionManager(mc);
            mc.startGame("InvTest" + (System.currentTimeMillis() / 1000 % 100000));
            step++; wait = 0;
            return;
        }
        PlayerEntity p = mc.player;
        if (p == null || mc.world == null) return;
        if (mc.screen instanceof net.minecraft.client.gui.screen.menu.GameMenuScreen) mc.openScreen(null);
        PlayerInventory inv = p.inventory;
        try {
            switch (step) {
                case 1 -> { if (wait > 100) { clear(inv); mc.openScreen(new CraftingTableScreen(inv)); next(); } }
                case 2 -> { if (wait > 3) { craftCheck(mc, 42, "shift-click on the crafting result", 80, 0); next(); } }
                case 3 -> { if (wait > 3) { craftCheck(mc, 29, "ctrl-click on the crafting result", 64, 4); next(); } }
                case 4 -> { if (wait > 3) { InvControls.enabled = false; craftCheck(mc, 42, "switched off (enabled=false): shift-click is a plain click", 4, 19); InvControls.enabled = true; mc.openScreen(null); next(); } }
                case 5 -> { if (wait > 3) { clear(inv); inv.items[4] = new ItemStack(LOG, 20, 0); chest = (ChestBlockEntity) placed(mc, p, 54); mc.openScreen(new ChestScreen(inv, chest)); next(); } }
                case 6 -> {
                    if (wait < 4) return;
                    InvControls.Menu m = menu(mc);
                    InventorySlot hot = find(m, s -> s.inventory == inv && s.id == 4);
                    key(42, true); try { m.vanillaClick(hot, 0); } finally { key(42, false); }
                    check(count(chest, LOG) == 20 && count(inv, LOG) == 0, "shift-click puts 20 logs into a chest (" + count(chest, LOG) + " in, " + count(inv, LOG) + " left)");
                    InventorySlot in = find(m, s -> s.inventory == chest && s.getItem() != null);
                    if (in != null) { key(42, true); try { m.vanillaClick(in, 0); } finally { key(42, false); } }
                    check(count(chest, LOG) == 0 && count(inv, LOG) == 20, "and shift-click takes them back out (" + count(inv, LOG) + " with you)");
                    mc.openScreen(null); next();
                }
                case 7 -> { if (wait > 3) { clear(inv); inv.items[3] = new ItemStack(IRON_ORE, 20, 0); inv.items[5] = new ItemStack(COAL, 10, 0); furnace = (FurnaceBlockEntity) placed(mc, p, 61); mc.openScreen(new FurnaceScreen(inv, furnace)); next(); } }
                case 8 -> {
                    if (wait < 4) return;
                    InvControls.Menu m = menu(mc);
                    for (int id : new int[]{3, 5}) {
                        InventorySlot s = find(m, q -> q.inventory == inv && q.id == id);
                        key(42, true); try { m.vanillaClick(s, 0); } finally { key(42, false); }
                    }
                    ItemStack a = furnace.getItem(0), b = furnace.getItem(1);
                    check(a != null && a.id == IRON_ORE && a.size == 20 && b != null && b.id == COAL && b.size == 10,
                            "shift-click into a furnace: iron ore to be smelted (" + (a == null ? "none" : a.id + " x" + a.size) + "), coal as fuel (" + (b == null ? "none" : b.id + " x" + b.size) + ")");
                    mc.openScreen(null); next();
                }
                case 9 -> {
                    if (wait < 4) return;
                    clear(inv);
                    inv.items[2] = new ItemStack(COBBLE, 30, 0); inv.items[20] = new ItemStack(COBBLE, 5, 0); inv.items[6] = new ItemStack(HELMET, 1, 0);
                    mc.openScreen(new SurvivalInventoryScreen(inv, inv.crafting));
                    next();
                }
                case 10 -> {
                    if (wait < 4) return;
                    InvControls.Menu m = menu(mc);
                    // shift-click in your own inventory: the hotbar's stack goes to the rest; armour goes on
                    key(42, true);
                    try { m.vanillaClick(find(m, s -> s.inventory == inv && s.id == 2), 0); m.vanillaClick(find(m, s -> s.inventory == inv && s.id == 6), 0); }
                    finally { key(42, false); }
                    int main = 0; for (int i = 9; i < 36; i++) if (inv.items[i] != null && inv.items[i].id == COBBLE) main += inv.items[i].size;
                    check(inv.items[2] == null && main == 35, "shift-click moves a hotbar stack into the rest of your inventory (" + main + " cobblestone there)");
                    boolean worn = false; for (ItemStack s : inv.armor) if (s != null && s.id == HELMET) worn = true;
                    check(worn && inv.items[6] == null, "shift-click puts a helmet on");
                    // a number key over a slot: that stack and hotbar slot 1 swap
                    InventorySlot five = find(m, s -> s.inventory == inv && s.getItem() != null && s.getItem().id == COBBLE && s.id >= 9);
                    int[] at = m.slotPos(five);
                    InvControls.keyDown(m, 2, at[0], at[1]);
                    check(inv.items[0] != null && inv.items[0].id == COBBLE, "key 1 over a stack moves it to the first hotbar slot");
                    next();
                }
                case 11 -> {
                    if (wait < 3) return;
                    InvControls.Menu m = menu(mc);
                    clear(inv);
                    List<InventorySlot> three = new ArrayList<>();
                    for (Object o : m.slots()) { InventorySlot s = (InventorySlot) o; if (s.inventory == inv && s.id >= 9 && s.id < 12) three.add(s); }
                    inv.cursorItem = new ItemStack(COBBLE, 30, 0);
                    // left-click + drag across three empty slots: 10 each
                    hold("buttons", 0, true);
                    m.vanillaClick(three.get(0), 0);
                    for (InventorySlot s : three) { int[] at = m.slotPos(s); InvControls.mouseAt(m, at[0], at[1]); }
                    hold("buttons", 0, false);
                    int[] end = m.slotPos(three.get(2));
                    InvControls.mouseUp(m, end[0], end[1], 0);
                    String got = three.get(0).getItem() == null ? "-" : three.get(0).getItem().size + "/" + (three.get(1).getItem() == null ? "-" : three.get(1).getItem().size) + "/" + (three.get(2).getItem() == null ? "-" : three.get(2).getItem().size);
                    check(inv.cursorItem == null && got.equals("10/10/10"), "left-click + drag spreads 30 cobblestone over 3 slots (" + got + ")");
                    // double-click one of them: the three gather back into your hand
                    m.vanillaClick(three.get(0), 0);
                    m.vanillaClick(three.get(0), 0);
                    int inHand = inv.cursorItem == null ? 0 : inv.cursorItem.size;
                    check(inHand == 30, "double-click gathers them back into your hand (" + inHand + ")");
                    inv.cursorItem = null;
                    mc.openScreen(null);
                    next();
                }
                case 12 -> {
                    // Pack 3 Golden Age comforts & cross-era BotRoster checks
                    boolean prevDc = com.mrmcclean.betapt.golden.GoldenAge.deathChest;
                    boolean prevGoals = com.mrmcclean.betapt.golden.GoldenAge.goals;
                    String prevRoster = com.mrmcclean.betapt.bots.BotConfig.rosterFile;
                    try {
                        // 1. Waypoints
                        com.mrmcclean.betapt.golden.GoldenAge.handleCommand(mc.player, "/wp add home_test");
                        check(com.mrmcclean.betapt.golden.GoldenAge.waypoints(mc.world).containsKey("home_test"),
                                "Golden Age waypoints: /wp add saves waypoint");
                        com.mrmcclean.betapt.golden.GoldenAge.handleCommand(mc.player, "/wp del home_test");
                        check(!com.mrmcclean.betapt.golden.GoldenAge.waypoints(mc.world).containsKey("home_test"),
                                "Golden Age waypoints: /wp del removes waypoint");

                        // 2. Live Alpha 1.1.2 recipes
                        int totalRecipes = com.mrmcclean.betapt.golden.GoldenAge.allRecipes().size();
                        int torchHits = com.mrmcclean.betapt.golden.GoldenAge.findRecipes("torch").size();
                        check(totalRecipes >= 50 && torchHits >= 1,
                                "Golden Age recipe hints: reads live Alpha recipes (" + totalRecipes + " total, " + torchHits + " torch)");

                        // 3. Death chest (off vs on)
                        clear(mc.player.inventory);
                        mc.player.inventory.items[0] = new ItemStack(278, 1, 0);
                        mc.player.inventory.items[1] = new ItemStack(50, 16, 0);
                        com.mrmcclean.betapt.golden.GoldenAge.deathChest = false;
                        check(!com.mrmcclean.betapt.golden.GoldenAge.placeDeathChest(mc.player)
                                && mc.player.inventory.items[0] != null,
                                "Golden Age death chest: off by default does not place chest");
                        com.mrmcclean.betapt.golden.GoldenAge.deathChest = true;
                        int px = (int) Math.floor(mc.player.x), py = (int) Math.floor(mc.player.shape.minY + 0.01), pz = (int) Math.floor(mc.player.z);
                        boolean placed = com.mrmcclean.betapt.golden.GoldenAge.placeDeathChest(mc.player);
                        int found = 0, cx = 0, cy = 0, cz = 0;
                        for (int dx = -2; dx <= 2; dx++) for (int dy = 0; dy <= 3; dy++) for (int dz = -2; dz <= 2; dz++) {
                            if (mc.world.getBlock(px + dx, py + dy, pz + dz) == 54
                                    && mc.world.getBlockEntity(px + dx, py + dy, pz + dz) instanceof ChestBlockEntity c) {
                                int cnt = 0;
                                for (int i = 0; i < c.getSize(); i++) if (c.getItem(i) != null) cnt++;
                                if (cnt == 2) { found = cnt; cx = px + dx; cy = py + dy; cz = pz + dz; }
                            }
                        }
                        check(placed && found == 2 && mc.player.inventory.items[0] == null,
                                "Golden Age death chest: keeps 100% of carried stacks (2/2)");
                        if (found == 2) {
                            if (mc.world.getBlockEntity(cx, cy, cz) instanceof ChestBlockEntity c)
                                for (int i = 0; i < c.getSize(); i++) c.setItem(i, null);
                            mc.world.setBlock(cx, cy, cz, 0);
                        }

                        // 4. Golden Age goals
                        clear(mc.player.inventory);
                        mc.player.inventory.items[0] = new ItemStack(58, 1, 0); // crafting table
                        com.mrmcclean.betapt.golden.GoldenAge.goals = true;
                        com.mrmcclean.betapt.golden.GoldenAge.checkGoals(mc.world, mc.player);
                        check(com.mrmcclean.betapt.golden.GoldenAge.reachedGoals(mc.world).contains("table"),
                                "Golden Age goals: Crafting Table goal ticks off");
                        clear(mc.player.inventory);

                        // 5. Screens open cleanly & optional Rest till Dawn check
                        mc.openScreen(new com.mrmcclean.betapt.golden.GoldenAgeScreen(null));
                        mc.openScreen(new com.mrmcclean.betapt.golden.GoldenRecipesScreen(null, "pickaxe"));
                        mc.openScreen(null);
                        check(true, "Golden Age options and recipe screens open cleanly");
                        boolean prevRest = com.mrmcclean.betapt.golden.GoldenAge.restAtNight;
                        try {
                            com.mrmcclean.betapt.golden.GoldenAge.restAtNight = false;
                            String offMsg = com.mrmcclean.betapt.golden.GoldenAge.tryRest(mc.world, mc.player);
                            com.mrmcclean.betapt.golden.GoldenAge.restAtNight = true;
                            mc.world.setTime(15000L);
                            int rx = (int) Math.floor(mc.player.x), ry = (int) Math.floor(mc.player.shape.minY + 0.01), rz = (int) Math.floor(mc.player.z);
                            int prevRoof = mc.world.getBlock(rx, ry + 3, rz);
                            mc.world.setBlock(rx, ry + 3, rz, 5);
                            String onMsg = com.mrmcclean.betapt.golden.GoldenAge.tryRest(mc.world, mc.player);
                            mc.world.setBlock(rx, ry + 3, rz, prevRoof);
                            check(offMsg.contains("off") && onMsg.contains("dawn"),
                                    "Golden Age optional /rest skips night indoors when enabled");
                        } finally {
                            com.mrmcclean.betapt.golden.GoldenAge.restAtNight = prevRest;
                        }

                        // 6. Cross-era BotRoster round-trip in Alpha
                        java.nio.file.Path tmpRoster = Files.createTempFile("alpha-tta-roster-", ".properties");
                        Files.deleteIfExists(tmpRoster);
                        com.mrmcclean.betapt.bots.BotConfig.rosterFile = tmpRoster.toString();
                        com.mrmcclean.betapt.bots.BotEntity b = com.mrmcclean.betapt.bots.Bots.factory.apply(mc.world);
                        b.setBotName("AlphaScout");
                        b.owner = mc.player.name;
                        b.setPositionAndAngles(mc.player.x + 2, mc.player.y, mc.player.z, 0, 0);
                        b.inv[0] = new ItemStack(257, 1, 0); // iron pickaxe
                        mc.world.addEntity(b);
                        String exp = com.mrmcclean.betapt.bots.BotRoster.exportBots(mc.world, mc.player, "AlphaScout");
                        b.remove();
                        String imp = com.mrmcclean.betapt.bots.BotRoster.importBots(mc.world, mc.player, "AlphaScout");
                        com.mrmcclean.betapt.bots.BotEntity restored = null;
                        for (com.mrmcclean.betapt.bots.BotEntity x : com.mrmcclean.betapt.bots.Bots.bots(mc.world))
                            if ("AlphaScout".equals(x.botName())) restored = x;
                        check(exp.startsWith("Exported 1 bot") && imp.startsWith("Imported 1 bot")
                                && restored != null && restored.inv[0] != null && restored.inv[0].id == 257,
                                "Alpha BotRoster export/import preserves name and iron pickaxe keepsake");
                        if (restored != null) restored.remove();
                        Files.deleteIfExists(tmpRoster);
                    } finally {
                        com.mrmcclean.betapt.golden.GoldenAge.deathChest = prevDc;
                        com.mrmcclean.betapt.golden.GoldenAge.goals = prevGoals;
                        com.mrmcclean.betapt.bots.BotConfig.rosterFile = prevRoster;
                    }
                    next();
                }
                case 13 -> {
                    String head = "Inventory controls & Golden Age test (Alpha): " + passed + " passed, " + failed + " failed\n";
                    DIR.mkdirs();
                    Files.writeString(new File(DIR, "report.txt").toPath(), head + report);
                    System.out.println("INVTEST Done: " + passed + " passed, " + failed + " failed");
                    next();
                }
                case 14 -> { if (wait > 20) mc.running = false; }
                default -> {}
            }
        } catch (Throwable t) {
            check(false, "step " + step + " threw " + t);
            t.printStackTrace();
            next();
        }
    }

    /** A block with its block entity, placed above you (a block entity needs its world). */
    private static Object placed(Minecraft mc, PlayerEntity p, int id) {
        int x = (int) Math.floor(p.x) + (id == 54 ? 2 : -2), y = 120, z = (int) Math.floor(p.z);
        mc.world.setBlock(x, y, z, id);
        return mc.world.getBlockEntity(x, y, z);
    }

    private static ChestBlockEntity chest;
    private static FurnaceBlockEntity furnace;
    private static void next() { step++; wait = 0; }
}
