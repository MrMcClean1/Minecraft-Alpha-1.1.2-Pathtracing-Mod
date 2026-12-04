package com.mrmcclean.betapt.golden;

import com.mrmcclean.betapt.BetaPT;
import com.mrmcclean.betapt.bots.BotRoster;
import com.mrmcclean.betapt.bots.Names;
import com.mrmcclean.betapt.mixin.CraftingManagerAccessor;
import com.mrmcclean.betapt.mixin.RecipeAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.Recipe;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Pack 3 ("Golden Age", Alpha 1.1.2_01) optional comforts built into Alpha PT.
 * Every play-changing comfort defaults to off in plain Alpha and is enabled by the Golden Age preset:
 *   - coordsOverlay: compact coordinates, compass facing, day counter, and nearest waypoint HUD
 *   - deathChest: 100% item death chest at death (ported from EE Balance's Extras)
 *   - recipeHints: live Alpha 1.1.2 recipe lookup (/recipe, /recipes, and GoldenRecipesScreen)
 *   - goals: 10 Alpha Frontier goals saved per world and mirrored to Through the Ages chapters.properties
 */
public final class GoldenAge {
    private GoldenAge() {}

    public static boolean coordsOverlay = false;
    public static boolean compassStrip = false;
    public static boolean deathChest = false;
    public static boolean recipeHints = true;
    public static boolean goals = false;
    public static boolean restAtNight = false;
    private static boolean loaded = false;

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("alphapt-goldenage.properties");
    }

    public static void load() {
        if (loaded) return;
        loaded = true;
        Path p = configPath();
        if (!Files.isRegularFile(p)) return;
        Properties props = new Properties();
        try (var r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            props.load(r);
            coordsOverlay = parseBool(props.getProperty("coordsOverlay"), coordsOverlay);
            compassStrip = parseBool(props.getProperty("compassStrip"), compassStrip);
            deathChest = parseBool(props.getProperty("deathChest"), deathChest);
            recipeHints = parseBool(props.getProperty("recipeHints"), recipeHints);
            goals = parseBool(props.getProperty("goals"), goals);
            restAtNight = parseBool(props.getProperty("restAtNight"), restAtNight);
        } catch (Throwable t) {
            BetaPT.LOGGER.warn("GoldenAge: couldn't read {}: {}", p, t.toString());
        }
    }

    public static void save() {
        loaded = true;
        Path p = configPath();
        try {
            if (p.getParent() != null) Files.createDirectories(p.getParent());
            String content = "# Alpha PT Golden Age comforts (each toggleable in Options > Golden Age...)\n"
                    + "coordsOverlay=" + coordsOverlay + "\n"
                    + "compassStrip=" + compassStrip + "\n"
                    + "deathChest=" + deathChest + "\n"
                    + "recipeHints=" + recipeHints + "\n"
                    + "goals=" + goals + "\n"
                    + "restAtNight=" + restAtNight + "\n";
            Files.writeString(p, content, StandardCharsets.UTF_8);
        } catch (Throwable t) {
            BetaPT.LOGGER.warn("GoldenAge: couldn't save {}: {}", p, t.toString());
        }
    }

    private static boolean parseBool(String v, boolean def) {
        return v == null ? def : v.trim().equalsIgnoreCase("true");
    }

    // ------------------------------------------------------------------ waypoints & coords HUD

    private static final WeakHashMap<World, Map<String, int[]>> wpCache = new WeakHashMap<>();

    public static Map<String, int[]> waypoints(World w) {
        Map<String, int[]> map = wpCache.get(w);
        if (map != null) return map;
        map = new LinkedHashMap<>();
        wpCache.put(w, map);
        File f = worldFile(w, "alphapt-waypoints.properties");
        if (f != null && f.isFile()) {
            Properties p = new Properties();
            try (var r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
                p.load(r);
                for (String k : p.stringPropertyNames()) {
                    String[] parts = p.getProperty(k, "").split(",");
                    if (parts.length == 3) {
                        try {
                            map.put(k, new int[]{
                                    Integer.parseInt(parts[0].trim()),
                                    Integer.parseInt(parts[1].trim()),
                                    Integer.parseInt(parts[2].trim())
                            });
                        } catch (NumberFormatException ignored) {}
                    }
                }
            } catch (Throwable ignored) {}
        }
        return map;
    }

    public static void saveWaypoints(World w) {
        File f = worldFile(w, "alphapt-waypoints.properties");
        if (f == null) return;
        Map<String, int[]> map = waypoints(w);
        Properties p = new Properties();
        for (var e : map.entrySet()) {
            int[] v = e.getValue();
            p.setProperty(e.getKey(), v[0] + "," + v[1] + "," + v[2]);
        }
        try (var out = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
            p.store(out, "Alpha PT waypoints");
        } catch (Throwable ignored) {}
    }

    public static void drawHud(Minecraft mc, GuiElement hud, boolean f3Open) {
        load();
        if (f3Open || mc.world == null || mc.player == null || mc.screen != null) return;
        PlayerEntity p = mc.player;
        TextRenderer tr = mc.textRenderer;
        if (coordsOverlay) {
            int x = (int) Math.floor(p.x);
            int y = (int) Math.floor(p.shape.minY + 0.01);
            int z = (int) Math.floor(p.z);
            String facing = facingLabel(p.yaw);
            long day = Math.max(1L, (mc.world.ticks / 24000L) + 1L);
            String line1 = "XYZ: " + x + " " + y + " " + z + "  " + facing + "  Day " + day;

            String line2 = null;
            Map<String, int[]> wps = waypoints(mc.world);
            if (!wps.isEmpty()) {
                String bestName = null;
                int[] bestPos = null;
                double bestD2 = Double.MAX_VALUE;
                for (var e : wps.entrySet()) {
                    int[] pos = e.getValue();
                    double dx = pos[0] - p.x, dz = pos[2] - p.z;
                    double d2 = dx * dx + dz * dz;
                    if (d2 < bestD2) { bestD2 = d2; bestName = e.getKey(); bestPos = pos; }
                }
                if (bestName != null && bestPos != null) {
                    int dist = (int) Math.round(Math.sqrt(bestD2));
                    line2 = "WP " + bestName + ": " + dist + "m (" + bearing(p.x, p.z, bestPos[0], bestPos[2]) + ")";
                }
            }
            hud.drawString(tr, line1, 4, 4, 0xF0F0F0);
            if (line2 != null) hud.drawString(tr, line2, 4, 14, 0xFFE888);
        }
        if (compassStrip) drawCompassStrip(mc, hud, tr, p);
    }

    private static void drawCompassStrip(Minecraft mc, GuiElement hud, TextRenderer tr, PlayerEntity p) {
        int sw = new net.minecraft.client.render.Window(mc.width, mc.height).getWidth();
        int halfW = Math.min(90, sw / 4);
        int cx = sw / 2;
        int y = 4;
        // Center indicator tick
        hud.drawCenteredString(tr, "|", cx, y, 0x666666);
        float playerDeg = ((p.yaw % 360f) + 360f) % 360f;
        String[] labels = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        for (int i = 0; i < 8; i++) {
            float diff = wrapDeg(i * 45f - playerDeg);
            if (Math.abs(diff) <= 75f) {
                int px = cx + Math.round((diff / 75f) * halfW);
                boolean card = (i % 2 == 0);
                hud.drawCenteredString(tr, labels[i], px, y, card ? 0xFFFFFF : 0x909090);
            }
        }
        for (var e : waypoints(mc.world).entrySet()) {
            int[] pos = e.getValue();
            double dx = pos[0] - p.x, dz = pos[2] - p.z;
            if (dx * dx + dz * dz < 4.0) continue;
            float wpDeg = (float) Math.toDegrees(Math.atan2(-dx, dz));
            if (wpDeg < 0) wpDeg += 360f;
            float diff = wrapDeg(wpDeg - playerDeg);
            if (Math.abs(diff) <= 75f) {
                int px = cx + Math.round((diff / 75f) * halfW);
                String tag = "*" + (e.getKey().length() > 6 ? e.getKey().substring(0, 6) : e.getKey());
                hud.drawCenteredString(tr, tag, px, y + 9, 0xFFE855);
            }
        }
    }

    private static float wrapDeg(float d) {
        while (d > 180f) d -= 360f;
        while (d < -180f) d += 360f;
        return d;
    }

    /** Optional comfort (off by default): skip night when indoors via /rest. */
    public static String tryRest(World w, PlayerEntity p) {
        load();
        if (!restAtNight) return "Rest till Dawn is off (enable in Options > Golden Age...).";
        if (w == null || p == null || w.isMultiplayer) return "Rest only works in single player.";
        long tod = w.ticks % 24000L;
        if (tod < 12500L && tod > 500L) return "You can only rest at night (dusk to dawn).";
        int px = (int) Math.floor(p.x), py = (int) Math.floor(p.shape.minY + 0.01), pz = (int) Math.floor(p.z);
        boolean roof = false;
        for (int dy = 2; dy <= 10 && py + dy < 127; dy++) {
            if (w.getBlock(px, py + dy, pz) != 0) { roof = true; break; }
        }
        if (!roof) return "Build a roof overhead before resting for the night.";
        long nextMorning = ((w.ticks / 24000L) + 1L) * 24000L + 1000L;
        w.setTime(nextMorning);
        p.health = Math.min(20, p.health + 4);
        return "You rested until dawn (Day " + ((nextMorning / 24000L) + 1L) + ").";
    }

    public static String facingLabel(float yaw) {
        float y = ((yaw % 360f) + 360f) % 360f;
        // Alpha 1.1.2 yaw: 0=South(+Z), 90=West(-X), 180=North(-Z), 270=East(+X)
        String[] dirs = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        return dirs[Math.round(y / 45f) & 7];
    }

    public static String bearing(double px, double pz, double tx, double tz) {
        double dx = tx - px, dz = tz - pz;
        if (dx * dx + dz * dz < 4.0) return "here";
        double ang = Math.toDegrees(Math.atan2(-dx, dz));
        if (ang < 0) ang += 360.0;
        String[] dirs = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        return dirs[(int) Math.round(ang / 45.0) & 7];
    }

    // ------------------------------------------------------------------ death chest (100% keep)

    /** Places a single or double chest at the player's feet holding 100% of carried items. */
    public static boolean placeDeathChest(PlayerEntity p) {
        load();
        if (!deathChest || p == null) return false;
        World w = Names.world(p);
        if (w == null || w.isMultiplayer) return false;
        List<ItemStack> all = new ArrayList<>();
        for (ItemStack s : p.inventory.items) if (s != null && s.size > 0) all.add(s);
        for (ItemStack s : p.inventory.armor) if (s != null && s.size > 0) all.add(s);
        if (all.isEmpty()) return false;

        int x = (int) Math.floor(p.x), z = (int) Math.floor(p.z);
        int y0 = Math.max(2, Math.min(120, (int) Math.floor(p.shape.minY + 0.01)));
        int[][] around = {
                {0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1},
                {1, 1}, {1, -1}, {-1, 1}, {-1, -1},
                {2, 0}, {-2, 0}, {0, 2}, {0, -2}
        };
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int pass = 0; pass < 2; pass++) {
            boolean needSupport = (pass == 0);
            for (int dy = 0; dy <= 3; dy++) {
                for (int[] a : around) {
                    int cx = x + a[0], cz = z + a[1], cy = y0 + dy;
                    if (!canPlaceChest(w, cx, cy, cz, needSupport)) continue;
                    int[] second = null;
                    if (all.size() > 27) {
                        for (int[] b : dirs) {
                            if (canPlaceChest(w, cx + b[0], cy, cz + b[1], needSupport)) { second = b; break; }
                        }
                        if (second == null && pass == 0) continue;
                        if (second == null) {
                            for (int[] b : around) {
                                int sx = x + b[0], sz = z + b[1];
                                if (sx == cx && sz == cz) continue;
                                if (canPlaceChest(w, sx, cy, sz, false)) { second = new int[]{sx - cx, sz - cz}; break; }
                            }
                            if (second == null) continue;
                        }
                    }
                    ensureSafeBase(w, cx, cy, cz);
                    w.setBlock(cx, cy, cz, 54);
                    if (second != null) {
                        ensureSafeBase(w, cx + second[0], cy, cz + second[1]);
                        w.setBlock(cx + second[0], cy, cz + second[1], 54);
                    }
                    if (!(w.getBlockEntity(cx, cy, cz) instanceof ChestBlockEntity c1)) continue;
                    ChestBlockEntity c2 = second == null ? null
                            : (w.getBlockEntity(cx + second[0], cy, cz + second[1]) instanceof ChestBlockEntity c ? c : null);
                    int n1 = 0, n2 = 0;
                    for (ItemStack s : all) {
                        if (n1 < c1.getSize()) c1.setItem(n1++, s);
                        else if (c2 != null && n2 < c2.getSize()) c2.setItem(n2++, s);
                    }
                    Arrays.fill(p.inventory.items, null);
                    Arrays.fill(p.inventory.armor, null);
                    BetaPT.LOGGER.info("GoldenAge death chest at {} {} {} ({} stacks)", cx, cy, cz, all.size());
                    Names.tell(p, "Death chest placed at " + cx + ", " + cy + ", " + cz + " (" + all.size() + " stacks)");
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean replaceable(int id, boolean allowLava) {
        return id == 0 || id == 8 || id == 9 || id == 37 || id == 38 || id == 39 || id == 40 || id == 78
                || (allowLava && (id == 10 || id == 11));
    }

    private static boolean canPlaceChest(World w, int x, int y, int z, boolean needSupport) {
        if (y < 1 || y > 120) return false;
        if (!replaceable(w.getBlock(x, y, z), !needSupport)) return false;
        if (w.getBlockEntity(x, y, z) != null) return false;
        if (w.getBlock(x - 1, y, z) == 54 || w.getBlock(x + 1, y, z) == 54
                || w.getBlock(x, y, z - 1) == 54 || w.getBlock(x, y, z + 1) == 54) return false;
        if (!needSupport) return true;
        int below = w.getBlock(x, y - 1, z);
        return below != 0 && below != 8 && below != 9 && below != 10 && below != 11;
    }

    private static void ensureSafeBase(World w, int x, int y, int z) {
        if (y <= 1) return;
        int below = w.getBlock(x, y - 1, z);
        if (below == 10 || below == 11) w.setBlock(x, y - 1, z, 4);
    }

    // ------------------------------------------------------------------ live recipe hints

    public static final class RecipeHint {
        public final int resultId, resultCount, width, height;
        public final int[] grid;
        public final String resultName;
        public RecipeHint(int resultId, int resultCount, int width, int height, int[] grid, String resultName) {
            this.resultId = resultId; this.resultCount = resultCount;
            this.width = width; this.height = height; this.grid = grid; this.resultName = resultName;
        }
        public String summary() {
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (int id : grid) if (id > 0) counts.merge(Names.name(id), 1, Integer::sum);
            StringBuilder sb = new StringBuilder();
            sb.append(resultCount).append("x ").append(resultName).append(" = ");
            int i = 0;
            for (var e : counts.entrySet()) {
                if (i++ > 0) sb.append(" + ");
                sb.append(e.getValue()).append(" ").append(e.getKey());
            }
            return sb.toString();
        }
    }

    public static List<RecipeHint> allRecipes() {
        List<RecipeHint> out = new ArrayList<>();
        try {
            List<Recipe> list = ((CraftingManagerAccessor) CraftingManager.getInstance()).betapt$recipes();
            if (list == null) return out;
            for (Recipe r : list) {
                RecipeAccessor ra = (RecipeAccessor) r;
                ItemStack res = ra.betapt$result();
                int[] ing = ra.betapt$ingredients();
                if (res == null || ing == null) continue;
                out.add(new RecipeHint(res.id, res.size, ra.betapt$width(), ra.betapt$height(), ing, Names.name(res.id)));
            }
        } catch (Throwable t) {
            BetaPT.LOGGER.warn("GoldenAge recipes: {}", t.toString());
        }
        return out;
    }

    public static List<RecipeHint> findRecipes(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<RecipeHint> all = allRecipes();
        if (q.isEmpty()) return all;
        List<RecipeHint> out = new ArrayList<>();
        for (RecipeHint h : all) {
            if (h.resultName.toLowerCase(Locale.ROOT).contains(q)
                    || String.valueOf(h.resultId).equals(q)) {
                out.add(h);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ Golden Age Frontier goals (Chapter 3)

    public static final class Goal {
        public final String id, title;
        public final int itemId; // >0 for item goal, <=0 for height goal (y <= -itemId)
        public final int count;
        public Goal(String id, String title, int itemId, int count) {
            this.id = id; this.title = title; this.itemId = itemId; this.count = count;
        }
    }

    public static final List<Goal> GOALS = List.of(
            new Goal("table", "First shelter: Crafting Table", 58, 1),
            new Goal("furnace", "Heat & ore: Furnace", 61, 1),
            new Goal("stonepick", "Stone tools: Stone Pickaxe", 274, 1),
            new Goal("torches", "Light the night: 8 Torches", 50, 8),
            new Goal("iron", "Smelt iron: Iron Ingot", 265, 1),
            new Goal("ironpick", "Stronger tools: Iron Pickaxe", 257, 1),
            new Goal("bread", "Frontier farm: Bake Bread", 297, 1),
            new Goal("deep", "Deep mine: Reach Y <= 16", -16, 1),
            new Goal("diamond", "Deep treasure: Find a Diamond", 264, 1),
            new Goal("compass", "Wayfinder: Craft a Compass", 345, 1)
    );

    private static final WeakHashMap<World, Set<String>> goalCache = new WeakHashMap<>();
    private static int goalTicks = 0;

    public static Set<String> reachedGoals(World w) {
        Set<String> set = goalCache.get(w);
        if (set != null) return set;
        set = new LinkedHashSet<>();
        goalCache.put(w, set);
        File f = worldFile(w, "alphapt-goals.properties");
        if (f != null && f.isFile()) {
            Properties p = new Properties();
            try (var r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
                p.load(r);
                for (String k : p.stringPropertyNames()) if ("true".equalsIgnoreCase(p.getProperty(k))) set.add(k);
            } catch (Throwable ignored) {}
        }
        return set;
    }

    private static void saveGoals(World w, Set<String> done) {
        File f = worldFile(w, "alphapt-goals.properties");
        if (f == null) return;
        Properties p = new Properties();
        for (String id : done) p.setProperty(id, "true");
        try (var out = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
            p.store(out, "Alpha PT Golden Age goals");
        } catch (Throwable ignored) {}
    }

    public static void tick(Minecraft mc) {
        load();
        if (!goals || mc.world == null || mc.player == null || mc.world.isMultiplayer) return;
        if (++goalTicks % 40 != 0) return;
        checkGoals(mc.world, mc.player);
    }

    public static int checkGoals(World w, PlayerEntity p) {
        Set<String> done = reachedGoals(w);
        int newlyDone = 0;
        int py = (int) Math.floor(p.shape.minY + 0.01);
        for (Goal g : GOALS) {
            if (done.contains(g.id)) continue;
            boolean ok;
            if (g.itemId <= 0) {
                ok = py <= -g.itemId;
            } else {
                int have = 0;
                for (ItemStack s : p.inventory.items) if (s != null && s.id == g.itemId) have += s.size;
                ok = have >= g.count;
            }
            if (ok) {
                done.add(g.id);
                newlyDone++;
                Names.tell(p, "Golden Age goal reached (" + done.size() + "/" + GOALS.size() + "): " + g.title);
            }
        }
        if (newlyDone > 0) {
            saveGoals(w, done);
            BotRoster.recordChapter(Names.CHAPTER_KEY, p.name, done.size(), GOALS.size());
        }
        return newlyDone;
    }

    // ------------------------------------------------------------------ chat commands

    /** Handles /wp, /coords, /recipe, /recipes, /goals, /golden. Returns true if consumed. */
    public static boolean handleCommand(PlayerEntity p, String raw) {
        load();
        if (raw == null) return false;
        String m = raw.trim();
        String lower = m.toLowerCase(Locale.ROOT);
        World w = p == null ? null : Names.world(p);

        if (lower.equals("/coords")) {
            coordsOverlay = !coordsOverlay;
            save();
            Names.tell(p, "Coordinates overlay: " + (coordsOverlay ? "ON" : "OFF"));
            return true;
        }
        if (lower.equals("/wp") || lower.startsWith("/wp ")) {
            String arg = m.length() > 3 ? m.substring(3).trim() : "list";
            if (w == null) return true;
            Map<String, int[]> wps = waypoints(w);
            if (arg.equalsIgnoreCase("list") || arg.isEmpty()) {
                if (wps.isEmpty()) Names.tell(p, "No waypoints yet. Use /wp add <name>.");
                else {
                    Names.tell(p, "Waypoints (" + wps.size() + "):");
                    for (var e : wps.entrySet()) {
                        int[] pos = e.getValue();
                        int dist = (int) Math.round(Math.hypot(pos[0] - p.x, pos[2] - p.z));
                        Names.tell(p, "  " + e.getKey() + ": " + pos[0] + ", " + pos[1] + ", " + pos[2]
                                + " (" + dist + "m " + bearing(p.x, p.z, pos[0], pos[2]) + ")");
                    }
                }
                return true;
            }
            String[] parts = arg.split("\\s+", 2);
            String sub = parts[0].toLowerCase(Locale.ROOT);
            if ((sub.equals("add") || sub.equals("set")) && parts.length > 1) {
                String name = parts[1].trim().replaceAll("[^a-zA-Z0-9_-]", "_");
                int wx = (int) Math.floor(p.x), wy = (int) Math.floor(p.shape.minY + 0.01), wz = (int) Math.floor(p.z);
                wps.put(name, new int[]{wx, wy, wz});
                saveWaypoints(w);
                Names.tell(p, "Waypoint '" + name + "' saved at " + wx + ", " + wy + ", " + wz + ".");
                return true;
            }
            if ((sub.equals("del") || sub.equals("rm") || sub.equals("remove")) && parts.length > 1) {
                String name = parts[1].trim();
                if (wps.remove(name) != null) {
                    saveWaypoints(w);
                    Names.tell(p, "Waypoint '" + name + "' removed.");
                } else Names.tell(p, "No waypoint named '" + name + "'.");
                return true;
            }
            int[] pos = wps.get(arg);
            if (pos != null) {
                int dist = (int) Math.round(Math.hypot(pos[0] - p.x, pos[2] - p.z));
                Names.tell(p, arg + ": " + pos[0] + ", " + pos[1] + ", " + pos[2] + " (" + dist + "m " + bearing(p.x, p.z, pos[0], pos[2]) + ")");
            } else Names.tell(p, "Usage: /wp add <name> | /wp del <name> | /wp list | /wp <name>");
            return true;
        }
        if (lower.equals("/recipes")) {
            if (!recipeHints) { Names.tell(p, "Recipe hints are off (enable in Options > Golden Age...)."); return true; }
            Minecraft mc = (Minecraft) FabricLoader.getInstance().getGameInstance();
            if (mc != null) mc.openScreen(new GoldenRecipesScreen(null, ""));
            return true;
        }
        if (lower.equals("/recipe") || lower.startsWith("/recipe ")) {
            if (!recipeHints) { Names.tell(p, "Recipe hints are off (enable in Options > Golden Age...)."); return true; }
            String q = m.length() > 7 ? m.substring(7).trim() : "";
            List<RecipeHint> hits = findRecipes(q);
            if (hits.isEmpty()) Names.tell(p, "No Alpha recipe matching '" + q + "'. Try /recipes to browse all.");
            else {
                int show = Math.min(6, hits.size());
                Names.tell(p, "Recipes" + (q.isEmpty() ? "" : " for '" + q + "'") + " (" + hits.size() + " found):");
                for (int i = 0; i < show; i++) Names.tell(p, "  " + hits.get(i).summary());
                if (hits.size() > show) Names.tell(p, "  ...and " + (hits.size() - show) + " more (use /recipes to browse).");
            }
            return true;
        }
        if (lower.equals("/goals")) {
            if (w == null) return true;
            Set<String> done = reachedGoals(w);
            Names.tell(p, "Golden Age goals (" + done.size() + "/" + GOALS.size() + "):");
            for (Goal g : GOALS) {
                Names.tell(p, (done.contains(g.id) ? "  [x] " : "  [ ] ") + g.title);
            }
            return true;
        }
        if (lower.equals("/rest")) {
            Names.tell(p, tryRest(w, p));
            return true;
        }
        if (lower.equals("/golden")) {
            Minecraft mc = (Minecraft) FabricLoader.getInstance().getGameInstance();
            if (mc != null) mc.openScreen(new GoldenAgeScreen(null));
            return true;
        }
        return false;
    }

    private static File worldFile(World w, String name) {
        if (w == null || w.saveDir == null) return null;
        return new File(w.saveDir, name);
    }

    // ------------------------------------------------------------------ optional mod toggles (.jar <-> .jar.disabled)

    public static final String[][] OPTIONAL_MODS = {
            {"alternate-current-", "Alternate Current (Redstone)"},
            {"WindowsPriorityBoost-", "Windows Priority Boost"},
            {"legacyfix-", "LegacyFix (Legacy Patches)"}
    };

    private static File modsDir() {
        return FabricLoader.getInstance().getGameDir().resolve("mods").toFile();
    }

    public static File findOptionalMod(String prefix) {
        File dir = modsDir();
        if (!dir.isDirectory()) return null;
        File[] files = dir.listFiles();
        if (files == null) return null;
        for (File f : files) {
            if (!f.isFile()) continue;
            String n = f.getName();
            if (n.startsWith(prefix) && (n.endsWith(".jar") || n.endsWith(".jar.disabled"))) return f;
        }
        return null;
    }

    public static boolean isOptionalModEnabled(String prefix) {
        File f = findOptionalMod(prefix);
        return f != null && f.getName().endsWith(".jar");
    }

    public static boolean toggleOptionalMod(String prefix) {
        File f = findOptionalMod(prefix);
        if (f == null) return false;
        String n = f.getName();
        File target = n.endsWith(".jar.disabled")
                ? new File(f.getParentFile(), n.substring(0, n.length() - ".disabled".length()))
                : new File(f.getParentFile(), n + ".disabled");
        return f.renameTo(target);
    }
}
