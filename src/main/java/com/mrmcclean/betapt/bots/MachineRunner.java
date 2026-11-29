package com.mrmcclean.betapt.bots;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.util.*;

/**
 * Real-world furnace smelting and multi-step GOAP prerequisite checks for Alpha, Indev, and Classic bots.
 */
public final class MachineRunner {
    private MachineRunner() {}

    private static boolean isSmeltable(int id) {
        return id == 15 || id == 14 || id == 12 || id == 319 || id == 349;
    }

    private static boolean isFuel(int id) { return id == 263 || id == 5 || id == 17; }

    private static boolean isProcessorBlock(int id) { return id == 61 || id == 62; }

    static boolean hasWork(Brain br) {
        if (!br.b.hasHome || Bots.block(61) == null) return false;
        boolean hasInput = false, hasFuel = false;
        for (ItemStack s : br.b.inv) {
            if (s == null) continue;
            if (isSmeltable(s.id)) hasInput = true;
            if (isFuel(s.id)) hasFuel = true;
        }
        int[] mach = findBaseMachine(br.b);
        if (mach != null && hasInput && hasFuel) return true;
        return hasOutputWaiting(br.b);
    }

    static int[] findBaseMachine(BotEntity b) {
        if (!b.hasHome || Bots.block(61) == null) return null;
        World w = Names.world(b);
        int[] best = null;
        double bestD = Double.MAX_VALUE;
        for (int dy = -3; dy <= 4; dy++) for (int dx = -10; dx <= 10; dx++) for (int dz = -10; dz <= 10; dz++) {
            int x = b.homeX + dx, y = b.homeY + dy, z = b.homeZ + dz;
            if (y < 1 || y > 125) continue;
            if (!isProcessorBlock(w.getBlock(x, y, z))) continue;
            BlockEntity be = w.getBlockEntity(x, y, z);
            if (!(be instanceof Inventory)) continue;
            double d = dx * dx + dy * dy * 2 + dz * dz;
            if (d < bestD) { bestD = d; best = new int[]{x, y, z}; }
        }
        return best;
    }

    private static boolean hasOutputWaiting(BotEntity b) {
        if (!b.hasHome || Bots.block(61) == null) return false;
        World w = Names.world(b);
        for (int dy = -3; dy <= 4; dy++) for (int dx = -10; dx <= 10; dx++) for (int dz = -10; dz <= 10; dz++) {
            int x = b.homeX + dx, y = b.homeY + dy, z = b.homeZ + dz;
            if (y < 1 || y > 125 || !isProcessorBlock(w.getBlock(x, y, z))) continue;
            BlockEntity be = w.getBlockEntity(x, y, z);
            if (!(be instanceof Inventory)) continue;
            Inventory inv = (Inventory) be;
            if (inv.getSize() >= 3 && inv.getItem(2) != null) return true;
        }
        return false;
    }

    static String serviceAtHome(Brain br) {
        BotEntity b = br.b;
        if (!b.hasHome || Bots.block(61) == null || b.distanceTo(b.homeX + 0.5, b.homeY, b.homeZ + 0.5) > 12) return null;
        World w = Names.world(b);
        int collected = 0, loaded = 0, fueled = 0;
        for (int dy = -3; dy <= 4; dy++) for (int dx = -10; dx <= 10; dx++) for (int dz = -10; dz <= 10; dz++) {
            int x = b.homeX + dx, y = b.homeY + dy, z = b.homeZ + dz;
            if (y < 1 || y > 125 || !isProcessorBlock(w.getBlock(x, y, z))) continue;
            BlockEntity be = w.getBlockEntity(x, y, z);
            if (!(be instanceof Inventory)) continue;
            Inventory inv = (Inventory) be;
            if (inv.getSize() < 3) continue;
            ItemStack out = inv.getItem(2);
            if (out != null && out.size > 0) {
                collected += out.size;
                b.add(out.copy());
                inv.setItem(2, null);
            }
            ItemStack in0 = inv.getItem(0);
            for (int i = 0; i < b.inv.length; i++) {
                ItemStack s = b.inv[i];
                if (s == null || !isSmeltable(s.id)) continue;
                if (in0 == null) {
                    int move = Math.min(s.size, 16);
                    inv.setItem(0, new ItemStack(s.id, move, s.metadata));
                    s.size -= move; if (s.size <= 0) b.inv[i] = null;
                    loaded += move; in0 = inv.getItem(0);
                    break;
                } else if (in0.id == s.id && in0.size < 32) {
                    int move = Math.min(s.size, 32 - in0.size);
                    in0.size += move; s.size -= move; if (s.size <= 0) b.inv[i] = null;
                    loaded += move;
                    break;
                }
            }
            if (inv.getItem(0) != null) {
                ItemStack fuel = inv.getItem(1);
                if (fuel == null || fuel.size < 4) {
                    int fid = b.count(263) > 0 ? 263 : b.count(5) >= 4 ? 5 : 0;
                    if (fid != 0) {
                        int wantFuel = Math.min(b.count(fid), 8);
                        if (fuel == null) { inv.setItem(1, new ItemStack(fid, wantFuel, 0)); b.take(fid, wantFuel); fueled += wantFuel; }
                        else if (fuel.id == fid) { int m = Math.min(wantFuel, 16 - fuel.size); fuel.size += m; b.take(fid, m); fueled += m; }
                    }
                }
            }
            inv.markDirty();
        }
        if (collected == 0 && loaded == 0 && fueled == 0) return null;
        List<String> parts = new ArrayList<>();
        if (collected > 0) parts.add("collected " + collected + " smelted items");
        if (loaded > 0) parts.add("loaded " + loaded + " raw materials");
        if (fueled > 0) parts.add("added " + fueled + " fuel");
        return "Serviced base furnace: " + String.join(", ", parts) + ".";
    }

    static Want prerequisiteFor(Brain br, Want target) {
        if (target == null) return null;
        String lbl = target.label.toLowerCase(Locale.ROOT);
        int tier = br.bestPickTier();
        if ((lbl.contains("diamond") || lbl.contains("gold") || lbl.contains("redstone")) && tier < 4 && Guide.exists(265)) {
            if (br.b.count(265) < 3) return Want.of("iron");
        }
        if (lbl.contains("obsidian") && tier < 5 && Guide.exists(264)) {
            if (br.b.count(264) < 3) return tier < 4 && Guide.exists(265) ? Want.of("iron") : Want.of("diamond");
        }
        if (lbl.contains("iron") && tier < 3 && Guide.exists(274)) {
            if (br.b.count(4) < 3) return Want.of("cobblestone");
        }
        return null;
    }
}
