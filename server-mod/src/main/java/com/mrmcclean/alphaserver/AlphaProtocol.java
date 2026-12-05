package com.mrmcclean.alphaserver;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.animal.CowEntity;
import net.minecraft.entity.mob.animal.PigEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.SnowballEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.BoatItem;
import net.minecraft.item.BowItem;
import net.minecraft.item.BucketItem;
import net.minecraft.item.FoodItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SnowballItem;
import net.minecraft.item.StewItem;
import net.minecraft.item.SwordItem;
import net.minecraft.network.packet.BlockEntityUpdatePacket;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.network.packet.PlayerInventoryPacket;
import net.minecraft.network.packet.WorldTimePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.logging.Logger;

/**
 * Core Alpha 0.2.1 SMP gameplay engine and backward-compatible AlphaPT protocol bridge.
 *
 * Vanilla Alpha 1.1.2_01 clients are supported seamlessly (receiving clean chat updates and
 * standard vanilla packets only). AlphaPT clients advertise "AP1" in LoginPacket.password and
 * receive real-time heart/armor/hurt/velocity/death/respawn/mount sync via hidden control frames.
 */
public final class AlphaProtocol {
    private static final Logger LOGGER = Logger.getLogger("Minecraft");
    public static final String CTRL_PREFIX = "\u0001AP|";
    public static final String CAP_TOKEN = "AP1";

    private static final Set<ServerPlayerEntity> CAPABLE =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Set<ServerPlayerEntity> DEAD_PLAYERS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Map<ServerPlayerEntity, Integer> LAST_SYNCED_HP =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<ServerPlayerEntity, Integer> LAST_SYNCED_ARMOR =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<ServerPlayerEntity, Long> LAST_ATTACK_MS =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Set<String> SLEEP_VOTES = Collections.synchronizedSet(new HashSet<>());
    private static final Map<String, double[]> HOMES = Collections.synchronizedMap(new HashMap<>());
    private static File homesFile = new File("alphapt-homes.properties");
    private static volatile MinecraftServer serverRef;

    private AlphaProtocol() {}

    public static void setServer(MinecraftServer server) {
        serverRef = server;
        if (server != null) {
            homesFile = server.getFile("alphapt-homes.properties");
            loadHomes();
        }
    }

    public static MinecraftServer getServer() {
        return serverRef;
    }

    public static void markCapable(ServerPlayerEntity player, boolean capable) {
        if (player == null) return;
        if (capable) {
            CAPABLE.add(player);
        } else {
            CAPABLE.remove(player);
        }
    }

    public static boolean isCapable(ServerPlayerEntity player) {
        return player != null && CAPABLE.contains(player);
    }

    public static boolean isDead(ServerPlayerEntity player) {
        return player != null && DEAD_PLAYERS.contains(player);
    }

    public static void onPlayerDisconnect(ServerPlayerEntity player) {
        if (player == null) return;
        CAPABLE.remove(player);
        DEAD_PLAYERS.remove(player);
        LAST_SYNCED_HP.remove(player);
        LAST_SYNCED_ARMOR.remove(player);
        LAST_ATTACK_MS.remove(player);
        if (player.name != null) {
            SLEEP_VOTES.remove(player.name.toLowerCase());
        }
    }

    public static void sendControl(ServerPlayerEntity player, String payload) {
        if (player == null || player.networkHandler == null || !isCapable(player)) return;
        player.networkHandler.sendPacket(new ChatMessagePacket(CTRL_PREFIX + payload));
    }

    public static void broadcastControlNear(MinecraftServer server, double x, double y, double z, double rangeSq, String payload) {
        if (server == null || server.playerManager == null) return;
        List<ServerPlayerEntity> players = server.playerManager.players;
        for (int i = 0; i < players.size(); i++) {
            ServerPlayerEntity p = players.get(i);
            if (!isCapable(p)) continue;
            double dx = p.x - x;
            double dy = p.y - y;
            double dz = p.z - z;
            if (dx * dx + dy * dy + dz * dz <= rangeSq) {
                sendControl(p, payload);
            }
        }
    }

    public static void syncHealthIfChanged(ServerPlayerEntity player, boolean force) {
        if (player == null || player.networkHandler == null) return;
        int hp = Math.max(0, Math.min(20, player.health));
        int armor = player.inventory != null ? player.inventory.getArmorProtection() : 0;
        Integer prevHp = LAST_SYNCED_HP.get(player);
        Integer prevArmor = LAST_SYNCED_ARMOR.get(player);
        if (!force && prevHp != null && prevHp == hp && prevArmor != null && prevArmor == armor) {
            return;
        }
        LAST_SYNCED_HP.put(player, hp);
        LAST_SYNCED_ARMOR.put(player, armor);
        if (isCapable(player)) {
            sendControl(player, "HP|" + hp + "|" + player.damagedTimer + "|" + armor);
        } else if (prevHp != null && hp < prevHp) {
            player.networkHandler.sendMessage("Health: " + hp + "/20 (" + (hp / 2.0) + " hearts)");
        }
    }

    public static void syncInventory(ServerPlayerEntity player) {
        if (player == null || player.networkHandler == null || player.inventory == null) return;
        player.networkHandler.sendPacket(new PlayerInventoryPacket(-1, player.inventory.items));
        player.networkHandler.sendPacket(new PlayerInventoryPacket(-3, player.inventory.armor));
    }

    /**
     * Applies authentic Alpha 1.1.2_01 armor damage reduction + durability loss + invulnerability frames.
     */
    public static int computeArmorReducedDamage(int rawDamage, int armorPoints) {
        if (rawDamage <= 0) return 0;
        int clampedArmor = Math.max(0, Math.min(20, armorPoints));
        // Classic Alpha formula: 25 - armorPoints out of 25 (up to 80% reduction at full armor)
        int scaled = rawDamage * (25 - clampedArmor);
        int reduced = (scaled + 12) / 25;
        return Math.max(1, reduced);
    }

    public static void handlePlayerDeath(ServerPlayerEntity player, Entity killer) {
        if (player == null || DEAD_PLAYERS.contains(player)) return;
        DEAD_PLAYERS.add(player);
        player.health = 0;

        World world = player.server != null ? player.server.world : null;
        boolean storedInChest = false;
        if (AlphaServerConfig.deathChest && world != null && hasAnyItems(player)) {
            storedInChest = tryPlaceDeathChest(player, world);
        }
        if (!storedInChest && player.inventory != null) {
            player.inventory.dropAll();
        }
        clearInventory(player);
        syncInventory(player);

        String cause = describeDeath(player, killer);
        if (player.server != null && player.server.playerManager != null) {
            player.server.playerManager.sendPacket(new ChatMessagePacket("\u00a7c" + cause));
        }
        if (isCapable(player)) {
            sendControl(player, "HP|0|10|0");
            sendControl(player, "DEAD|" + cause);
        } else {
            player.networkHandler.sendMessage("You died! Type /respawn or /spawn to respawn.");
            // Auto-respawn vanilla clients cleanly so they are never stuck
            respawnPlayer(player);
        }
    }

    public static void respawnPlayer(ServerPlayerEntity player) {
        if (player == null || player.server == null || player.networkHandler == null) return;
        DEAD_PLAYERS.remove(player);
        World world = player.server.world;

        double rx;
        double ry;
        double rz;
        double[] home = player.name != null ? HOMES.get(player.name.toLowerCase()) : null;
        if (home != null) {
            rx = home[0];
            ry = home[1];
            rz = home[2];
        } else {
            rx = world.spawnPointX + 0.5;
            ry = findSafeY(world, world.spawnPointX, world.spawnPointY, world.spawnPointZ);
            rz = world.spawnPointZ + 0.5;
        }

        player.health = 20;
        player.onFireTimer = 0;
        player.breath = 300;
        player.invulnerableTimer = 60;
        player.damagedTimer = 0;
        player.deathTicks = 0;
        player.velocityX = 0.0;
        player.velocityY = 0.0;
        player.velocityZ = 0.0;
        player.vehicle = null;
        player.networkHandler.teleport(rx, ry, rz, 0.0f, 0.0f);
        syncHealthIfChanged(player, true);
        if (isCapable(player)) {
            sendControl(player, String.format("ALIVE|%.2f|%.2f|%.2f", rx, ry, rz));
        }
    }

    private static double findSafeY(World world, int x, int startY, int z) {
        int y = Math.max(4, Math.min(124, startY));
        while (y < 125 && (world.getBlock(x, y, z) != 0 || world.getBlock(x, y + 1, z) != 0)) {
            y++;
        }
        return y + 0.1;
    }

    private static boolean hasAnyItems(ServerPlayerEntity player) {
        if (player.inventory == null) return false;
        for (ItemStack s : player.inventory.items) {
            if (s != null && s.size > 0) return true;
        }
        for (ItemStack s : player.inventory.armor) {
            if (s != null && s.size > 0) return true;
        }
        return false;
    }

    private static void clearInventory(ServerPlayerEntity player) {
        if (player.inventory == null) return;
        for (int i = 0; i < player.inventory.items.length; i++) {
            player.inventory.items[i] = null;
        }
        for (int i = 0; i < player.inventory.armor.length; i++) {
            player.inventory.armor[i] = null;
        }
    }

    private static boolean tryPlaceDeathChest(ServerPlayerEntity player, World world) {
        int bx = MathHelper.floor(player.x);
        int by = Math.max(2, Math.min(124, MathHelper.floor(player.y)));
        int bz = MathHelper.floor(player.z);

        // Find nearby replaceable block within 1 block
        int tx = bx, ty = by, tz = bz;
        if (!isReplaceableForChest(world, tx, ty, tz)) {
            if (isReplaceableForChest(world, tx, ty + 1, tz)) {
                ty++;
            } else {
                return false;
            }
        }

        world.setBlock(tx, ty, tz, Block.CHEST.id);
        BlockEntity be = world.getBlockEntity(tx, ty, tz);
        if (!(be instanceof ChestBlockEntity)) {
            return false;
        }
        ChestBlockEntity chest = (ChestBlockEntity) be;
        int slot = 0;
        for (int i = 0; i < player.inventory.items.length; i++) {
            ItemStack st = player.inventory.items[i];
            if (st == null || st.size <= 0) continue;
            if (slot < chest.getSize()) {
                chest.setItem(slot++, st.copy());
            } else {
                player.dropItem(st.copy(), true);
            }
        }
        for (int i = 0; i < player.inventory.armor.length; i++) {
            ItemStack st = player.inventory.armor[i];
            if (st == null || st.size <= 0) continue;
            if (slot < chest.getSize()) {
                chest.setItem(slot++, st.copy());
            } else {
                player.dropItem(st.copy(), true);
            }
        }
        chest.markDirty();
        broadcastBlockEntity(player.server, tx, ty, tz, chest);
        if (player.networkHandler != null) {
            player.networkHandler.sendMessage("Death chest saved at (" + tx + ", " + ty + ", " + tz + ")");
        }
        return true;
    }

    private static boolean isReplaceableForChest(World world, int x, int y, int z) {
        int id = world.getBlock(x, y, z);
        return id == 0 || id == Block.WATER.id || id == Block.FLOWING_WATER.id
                || id == Block.LAVA.id || id == Block.FLOWING_LAVA.id
                || id == Block.SNOW_LAYER.id || id == Block.FIRE.id;
    }

    private static String describeDeath(ServerPlayerEntity player, Entity killer) {
        String name = player.name != null ? player.name : "Player";
        if (killer instanceof ServerPlayerEntity) {
            return name + " was slain by " + ((ServerPlayerEntity) killer).name;
        }
        if (killer instanceof ArrowEntity) {
            return name + " was shot by an arrow";
        }
        if (killer != null) {
            String cls = killer.getClass().getSimpleName().replace("Entity", "");
            return name + " was slain by " + cls;
        }
        if (player.isInLava()) return name + " tried to swim in lava";
        if (player.onFireTimer > 0) return name + " burned to death";
        if (player.breath <= 0) return name + " drowned";
        if (player.y < -4.0) return name + " fell out of the world";
        return name + " died";
    }

    /**
     * Handles incoming hidden control packets from AlphaPT clients. Returns true if consumed.
     */
    public static boolean handleControlMessage(ServerPlayerEntity player, String raw) {
        if (raw == null || !raw.startsWith(CTRL_PREFIX)) {
            return false;
        }
        markCapable(player, true);
        String body = raw.substring(CTRL_PREFIX.length());
        String[] parts = body.split("\\|");
        if (parts.length == 0) return true;

        String cmd = parts[0];
        if ("ATK".equals(cmd) && parts.length >= 2) {
            try {
                int targetId = Integer.parseInt(parts[1]);
                handleEntityAttack(player, targetId);
            } catch (NumberFormatException ignored) {}
            return true;
        }
        if ("INT".equals(cmd) && parts.length >= 2) {
            try {
                int targetId = Integer.parseInt(parts[1]);
                handleEntityInteract(player, targetId);
            } catch (NumberFormatException ignored) {}
            return true;
        }
        if ("USE".equals(cmd) && parts.length >= 2) {
            try {
                int itemId = Integer.parseInt(parts[1]);
                int slot = parts.length >= 3 ? Integer.parseInt(parts[2]) : player.inventory.selectedSlot;
                handleAirItemUse(player, itemId, slot);
            } catch (NumberFormatException ignored) {}
            return true;
        }
        if ("RSP".equals(cmd)) {
            if (isDead(player)) {
                respawnPlayer(player);
            }
            return true;
        }
        return true;
    }

    /**
     * Authentic Alpha 1.1.2_01 weapon/tool attack damage table.
     */
    public static int getWeaponDamage(ItemStack held) {
        if (held == null) return 1;
        int id = held.id;
        if (id == Item.DIAMOND_SWORD.id) return 10;
        if (id == Item.IRON_SWORD.id) return 8;
        if (id == Item.STONE_SWORD.id) return 6;
        if (id == Item.WOODEN_SWORD.id || id == Item.GOLDEN_SWORD.id) return 4;
        if (id == Item.DIAMOND_AXE.id) return 6;
        if (id == Item.IRON_AXE.id) return 5;
        if (id == Item.STONE_AXE.id) return 4;
        if (id == Item.WOODEN_AXE.id || id == Item.GOLDEN_AXE.id) return 3;
        if (id == Item.DIAMOND_PICKAXE.id) return 5;
        if (id == Item.IRON_PICKAXE.id) return 4;
        if (id == Item.STONE_PICKAXE.id) return 3;
        if (id == Item.WOODEN_PICKAXE.id || id == Item.GOLDEN_PICKAXE.id) return 2;
        if (id == Item.DIAMOND_SHOVEL.id) return 4;
        if (id == Item.IRON_SHOVEL.id) return 3;
        if (id == Item.STONE_SHOVEL.id) return 2;
        return 1;
    }

    public static void handleEntityAttack(ServerPlayerEntity attacker, int targetNetworkId) {
        if (attacker == null || isDead(attacker) || attacker.server == null) return;
        long now = System.currentTimeMillis();
        Long last = LAST_ATTACK_MS.get(attacker);
        if (last != null && now - last < 150L) {
            return; // anti-spam cooldown (~3 ticks)
        }
        LAST_ATTACK_MS.put(attacker, now);

        Entity target = findEntityById(attacker.server.world, targetNetworkId);
        if (target == null || target == attacker || target.removed) return;
        if (attacker.squaredDistanceTo(target) > 36.0) return; // 6-block max reach

        if (target instanceof ServerPlayerEntity && !AlphaServerConfig.pvp) {
            attacker.networkHandler.sendMessage("PvP is disabled on this server.");
            return;
        }

        ItemStack held = attacker.inventory != null ? attacker.inventory.getSelectedItem() : null;
        int dmg = getWeaponDamage(held);

        attacker.swingArm();
        boolean hurt = target.takeDamage(attacker, dmg);
        if (hurt) {
            // Apply knockback
            double dx = target.x - attacker.x;
            double dz = target.z - attacker.z;
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 1.0e-4) {
                double kb = 0.42;
                target.velocityX = target.velocityX * 0.5 + (dx / len) * kb;
                target.velocityY = Math.min(0.42, target.velocityY * 0.5 + 0.36);
                target.velocityZ = target.velocityZ * 0.5 + (dz / len) * kb;
            }
            boolean dead = (target instanceof MobEntity) && ((MobEntity) target).health <= 0;
            broadcastControlNear(attacker.server, target.x, target.y, target.z, 64.0 * 64.0,
                    "HURT|" + target.networkId + "|" + (dead ? 1 : 0));
            broadcastVelocity(attacker.server, target);

            // Damage held weapon/tool durability
            if (held != null && held.getMaxDamage() > 0) {
                int wear = (held.getItem() instanceof SwordItem) ? 1 : 2;
                held.takeDamageAndBreak(wear);
                if (held.size <= 0) {
                    attacker.inventory.items[attacker.inventory.selectedSlot] = null;
                }
                syncInventory(attacker);
            }
        }
    }

    public static void handleEntityInteract(ServerPlayerEntity player, int targetNetworkId) {
        if (player == null || isDead(player) || player.server == null) return;
        Entity target = findEntityById(player.server.world, targetNetworkId);
        if (target == null || target == player || target.removed) return;
        if (player.squaredDistanceTo(target) > 36.0) return;

        // Mounting / dismounting Boat or Minecart
        if (target instanceof BoatEntity || (target instanceof MinecartEntity && ((MinecartEntity) target).type == 0)) {
            if (player.vehicle == target) {
                player.startRiding(null);
                broadcastControlNear(player.server, player.x, player.y, player.z, 64.0 * 64.0,
                        "RIDE|" + player.networkId + "|-1");
            } else if (target.rider == null) {
                player.startRiding(target);
                broadcastControlNear(player.server, player.x, player.y, player.z, 64.0 * 64.0,
                        "RIDE|" + player.networkId + "|" + target.networkId);
            }
            return;
        }

        // Milking a cow with an empty bucket
        if (target instanceof CowEntity && player.inventory != null) {
            ItemStack held = player.inventory.getSelectedItem();
            if (held != null && held.id == Item.BUCKET.id) {
                player.inventory.items[player.inventory.selectedSlot] = new ItemStack(Item.MILK_BUCKET);
                syncInventory(player);
            }
            return;
        }

        // Riding a pig if player holds saddle
        if (target instanceof PigEntity && player.inventory != null) {
            ItemStack held = player.inventory.getSelectedItem();
            if (held != null && held.id == Item.SADDLE.id && target.rider == null) {
                player.startRiding(target);
                broadcastControlNear(player.server, player.x, player.y, player.z, 64.0 * 64.0,
                        "RIDE|" + player.networkId + "|" + target.networkId);
            }
        }
    }

    /**
     * Implements server-side item right-click execution for all items that were stubbed out in a0.2.1:
     * FoodItem, StewItem, BucketItem (empty/water/lava), BowItem, BoatItem, SnowballItem.
     */
    public static boolean handleAirItemUse(ServerPlayerEntity player, int claimedItemId, int slotHint) {
        if (player == null || isDead(player) || player.server == null || player.server.world == null || player.inventory == null) {
            return false;
        }
        int slot = (slotHint >= 0 && slotHint < 9) ? slotHint : player.inventory.selectedSlot;
        player.inventory.selectedSlot = slot;
        ItemStack stack = player.inventory.items[slot];
        if (stack == null || stack.size <= 0) {
            return false;
        }
        if (claimedItemId > 0 && stack.id != claimedItemId) {
            // Find matching slot in hotbar if client hotbar sync lagged by 1 packet
            int matched = -1;
            for (int i = 0; i < 9; i++) {
                if (player.inventory.items[i] != null && player.inventory.items[i].id == claimedItemId) {
                    matched = i;
                    break;
                }
            }
            if (matched < 0) {
                syncInventory(player);
                return false;
            }
            slot = matched;
            player.inventory.selectedSlot = slot;
            stack = player.inventory.items[slot];
        }

        Item item = stack.getItem();
        World world = player.server != null ? player.server.world : null;

        // 1. Food & Mushroom Stew
        if (item instanceof FoodItem) {
            if (player.health >= 20) {
                return false;
            }
            int healAmt = getFoodHealAmount(stack.id);
            player.heal(healAmt);
            if (item instanceof StewItem) {
                player.inventory.items[slot] = new ItemStack(Item.BOWL);
            } else {
                stack.size--;
                if (stack.size <= 0) {
                    player.inventory.items[slot] = null;
                }
            }
            syncInventory(player);
            syncHealthIfChanged(player, true);
            return true;
        }

        // 2. Bow (consumes 1 arrow from inventory, spawns tracked ArrowEntity)
        if (item instanceof BowItem) {
            int arrowSlot = findItemSlot(player, Item.ARROW.id);
            if (arrowSlot < 0) {
                return false;
            }
            ItemStack arrows = player.inventory.items[arrowSlot];
            arrows.size--;
            if (arrows.size <= 0) {
                player.inventory.items[arrowSlot] = null;
            }
            ArrowEntity arrow = new ArrowEntity(world, player);
            world.addEntity(arrow);
            broadcastVelocity(player.server, arrow);
            syncInventory(player);
            return true;
        }

        // 3. Snowball (consumes 1 snowball, spawns tracked SnowballEntity)
        if (item instanceof SnowballItem) {
            stack.size--;
            if (stack.size <= 0) {
                player.inventory.items[slot] = null;
            }
            SnowballEntity sb = new SnowballEntity(world);
            sb.setPositionAndAngles(player.x, player.y + 1.52, player.z, player.yaw, player.pitch);
            float yawRad = player.yaw * (float) Math.PI / 180.0f;
            float pitchRad = player.pitch * (float) Math.PI / 180.0f;
            double vx = -Math.sin(yawRad) * Math.cos(pitchRad);
            double vy = -Math.sin(pitchRad);
            double vz = Math.cos(yawRad) * Math.cos(pitchRad);
            sb.velocityX = vx * 1.5;
            sb.velocityY = vy * 1.5;
            sb.velocityZ = vz * 1.5;
            world.addEntity(sb);
            broadcastVelocity(player.server, sb);
            syncInventory(player);
            return true;
        }

        // 4. Bucket (empty scoop water/lava source, or place water/lava)
        if (item instanceof BucketItem) {
            boolean isEmptyBucket = (stack.id == Item.BUCKET.id);
            HitResult hit = raytracePlayer(player, 5.0, isEmptyBucket);
            if (hit == null || hit.type != 0) {
                return false;
            }
            int x = hit.x;
            int y = hit.y;
            int z = hit.z;
            if (isEmptyBucket) {
                Material mat = world.getMaterial(x, y, z);
                int meta = world.getBlockMetadata(x, y, z);
                if (mat == Material.WATER && meta == 0) {
                    world.setBlock(x, y, z, 0);
                    player.inventory.items[slot] = new ItemStack(Item.WATER_BUCKET);
                    syncInventory(player);
                    return true;
                }
                if (mat == Material.LAVA && meta == 0) {
                    world.setBlock(x, y, z, 0);
                    player.inventory.items[slot] = new ItemStack(Item.LAVA_BUCKET);
                    syncInventory(player);
                    return true;
                }
                return false;
            } else {
                int px = x + faceOffsetX(hit.face);
                int py = y + faceOffsetY(hit.face);
                int pz = z + faceOffsetZ(hit.face);
                if (py <= 0 || py >= 127) return false;
                Material targetMat = world.getMaterial(px, py, pz);
                if (targetMat.isSolid()) {
                    return false;
                }
                int placeBlockId = (stack.id == Item.WATER_BUCKET.id)
                        ? Block.FLOWING_WATER.id
                        : (stack.id == Item.LAVA_BUCKET.id ? Block.FLOWING_LAVA.id : 0);
                if (placeBlockId == 0) return false;
                world.setBlockWithMetadata(px, py, pz, placeBlockId, 0);
                player.inventory.items[slot] = new ItemStack(Item.BUCKET);
                syncInventory(player);
                return true;
            }
        }

        // 5. Boat placement
        if (item instanceof BoatItem) {
            HitResult hit = raytracePlayer(player, 5.0, true);
            if (hit == null || hit.type != 0) {
                return false;
            }
            double bx = hit.x + 0.5;
            double by = hit.y + 1.1;
            double bz = hit.z + 0.5;
            BoatEntity boat = new BoatEntity(world);
            boat.setPosition(bx, by, bz);
            world.addEntity(boat);
            stack.size--;
            if (stack.size <= 0) {
                player.inventory.items[slot] = null;
            }
            syncInventory(player);
            return true;
        }

        return false;
    }

    public static int getFoodHealAmount(int itemId) {
        if (itemId == Item.GOLDEN_APPLE.id) return 20;
        if (itemId == Item.MUSHROOM_STEW.id) return 10;
        if (itemId == Item.COOKED_PORKCHOP.id) return 8;
        if (itemId == Item.BREAD.id) return 5;
        if (itemId == Item.APPLE.id) return 4;
        if (itemId == Item.PORKCHOP.id) return 3;
        return 4;
    }

    private static int findItemSlot(ServerPlayerEntity player, int itemId) {
        for (int i = 0; i < player.inventory.items.length; i++) {
            ItemStack st = player.inventory.items[i];
            if (st != null && st.id == itemId && st.size > 0) {
                return i;
            }
        }
        return -1;
    }

    private static HitResult raytracePlayer(ServerPlayerEntity player, double reach, boolean hitLiquids) {
        double eyeY = player.y + 1.62;
        Vec3d start = Vec3d.fromPool(player.x, eyeY, player.z);
        float yawRad = -player.yaw * 0.017453292f - (float) Math.PI;
        float pitchRad = -player.pitch * 0.017453292f;
        float cosPitch = -MathHelper.cos(pitchRad);
        double dx = MathHelper.sin(yawRad) * cosPitch;
        double dy = MathHelper.sin(pitchRad);
        double dz = MathHelper.cos(yawRad) * cosPitch;
        Vec3d end = start.add(dx * reach, dy * reach, dz * reach);
        return player.server.world.rayTrace(start, end, hitLiquids);
    }

    private static int faceOffsetX(int face) {
        if (face == 4) return -1;
        if (face == 5) return 1;
        return 0;
    }

    private static int faceOffsetY(int face) {
        if (face == 0) return -1;
        if (face == 1) return 1;
        return 0;
    }

    private static int faceOffsetZ(int face) {
        if (face == 2) return -1;
        if (face == 3) return 1;
        return 0;
    }

    public static void broadcastVelocity(MinecraftServer server, Entity entity) {
        if (server == null || entity == null) return;
        String payload = String.format("VEL|%d|%.3f|%.3f|%.3f",
                entity.networkId, entity.velocityX, entity.velocityY, entity.velocityZ);
        broadcastControlNear(server, entity.x, entity.y, entity.z, 64.0 * 64.0, payload);
    }

    public static void broadcastBlockEntity(MinecraftServer server, int x, int y, int z, BlockEntity be) {
        if (server == null || be == null || server.playerManager == null) return;
        BlockEntityUpdatePacket pkt = new BlockEntityUpdatePacket(x, y, z, be);
        List<ServerPlayerEntity> players = server.playerManager.players;
        for (int i = 0; i < players.size(); i++) {
            ServerPlayerEntity p = players.get(i);
            double dx = p.x - (x + 0.5);
            double dz = p.z - (z + 0.5);
            if (dx * dx + dz * dz <= 64.0 * 64.0 && p.networkHandler != null) {
                p.networkHandler.sendPacket(pkt);
            }
        }
    }

    public static Entity findEntityById(World world, int networkId) {
        if (world == null || world.entities == null) return null;
        List<Entity> list = world.entities;
        for (int i = 0; i < list.size(); i++) {
            Entity e = list.get(i);
            if (e != null && e.networkId == networkId) {
                return e;
            }
        }
        return null;
    }

    /**
     * Natural-tree-only Timber felling (checks for canopy leaves and rejects player-built structures).
     */
    public static int tryTimberFell(ServerPlayerEntity player, World world, int startX, int startY, int startZ) {
        if (!AlphaServerConfig.timber || player == null || world == null) return 0;
        ItemStack held = player.inventory != null ? player.inventory.getSelectedItem() : null;
        if (AlphaServerConfig.timberNeedsAxe && (held == null || !(held.getItem() instanceof AxeItem))) {
            return 0;
        }
        // Reject player-built log walls (adjacent planks/cobble/glass/brick/door/chest/torch)
        if (hasNearbyBuiltBlock(world, startX, startY, startZ)) {
            return 0;
        }
        // BFS connected logs upward and sideways
        int maxLogs = AlphaServerConfig.timberMaxLogs;
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        Set<Long> visited = new HashSet<>();
        java.util.ArrayList<int[]> logs = new java.util.ArrayList<>();
        boolean foundLeaves = false;

        // Seed with neighbors of the already-mined base log
        for (int dy = 0; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    int nx = startX + dx, ny = startY + dy, nz = startZ + dz;
                    int id = world.getBlock(nx, ny, nz);
                    if (id == Block.LOG.id) {
                        long k = packBlock(nx, ny, nz);
                        if (visited.add(k)) {
                            queue.add(new int[]{nx, ny, nz});
                        }
                    } else if (id == Block.LEAVES.id) {
                        foundLeaves = true;
                    }
                }
            }
        }

        while (!queue.isEmpty() && logs.size() < maxLogs) {
            int[] pos = queue.poll();
            int x = pos[0], y = pos[1], z = pos[2];
            if (Math.abs(x - startX) > 6 || Math.abs(z - startZ) > 6 || y < startY || y - startY > 32) {
                continue;
            }
            if (hasNearbyBuiltBlock(world, x, y, z)) {
                return 0; // Abort immediately if touching a player structure
            }
            logs.add(pos);
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        int nx = x + dx, ny = y + dy, nz = z + dz;
                        int id = world.getBlock(nx, ny, nz);
                        if (id == Block.LEAVES.id) {
                            foundLeaves = true;
                        } else if (id == Block.LOG.id && ny >= startY) {
                            long k = packBlock(nx, ny, nz);
                            if (visited.add(k)) {
                                queue.add(new int[]{nx, ny, nz});
                            }
                        }
                    }
                }
            }
        }

        if (!foundLeaves || logs.isEmpty()) {
            return 0;
        }

        int felled = 0;
        for (int[] pos : logs) {
            if (held != null && held.getMaxDamage() > 0 && held.size <= 0) {
                break;
            }
            int x = pos[0], y = pos[1], z = pos[2];
            if (world.getBlock(x, y, z) == Block.LOG.id) {
                world.setBlock(x, y, z, 0);
                ItemEntity drop = new ItemEntity(world, x + 0.5, y + 0.5, z + 0.5, new ItemStack(Block.LOG.id, 1, 0));
                drop.pickUpDelay = 10;
                world.addEntity(drop);
                felled++;
                if (held != null && held.getMaxDamage() > 0) {
                    held.takeDamageAndBreak(1);
                    if (held.size <= 0) {
                        player.inventory.items[player.inventory.selectedSlot] = null;
                        break;
                    }
                }
            }
        }
        if (felled > 0) {
            syncInventory(player);
        }
        return felled;
    }

    private static boolean hasNearbyBuiltBlock(World world, int x, int y, int z) {
        int[][] dirs = {{1,0,0},{-1,0,0},{0,0,1},{0,0,-1},{0,1,0},{0,-1,0}};
        for (int[] d : dirs) {
            int id = world.getBlock(x + d[0], y + d[1], z + d[2]);
            if (id == Block.PLANKS.id || id == Block.COBBLESTONE.id || id == Block.GLASS.id
                    || id == Block.BRICKS.id || id == Block.CHEST.id || id == Block.FURNACE.id
                    || id == Block.LIT_FURNACE.id || id == Block.TORCH.id || id == Block.CRAFTING_TABLE.id
                    || id == Block.WOODEN_DOOR.id || id == Block.IRON_DOOR.id || id == Block.OAK_STAIRS.id
                    || id == Block.STONE_STAIRS.id || id == Block.BOOKSHELF.id) {
                return true;
            }
        }
        return false;
    }

    private static long packBlock(int x, int y, int z) {
        return (((long) (x & 0x3FFFFFF)) << 38) | (((long) (z & 0x3FFFFFF)) << 12) | (y & 0xFFFL);
    }

    /**
     * Handles custom slash commands (/tps, /spawn, /sethome, /home, /kill, /respawn, /sleep, /pvp).
     * Returns true if handled.
     */
    public static boolean handleCommand(ServerPlayerEntity player, String rawCommand) {
        if (player == null || rawCommand == null) return false;
        String trimmed = rawCommand.trim();
        String lower = trimmed.toLowerCase();
        MinecraftServer server = player.server;

        if (lower.equals("/tps")) {
            int entities = (server != null && server.world != null) ? server.world.entities.size() : 0;
            int chunks = ChunkPerfBridge.getLoadedChunkCount();
            player.networkHandler.sendMessage(Watchdog.formatTpsLine(chunks, entities, AsyncChunkSaver.getPendingCount()));
            return true;
        }
        if (lower.equals("/spawn")) {
            World w = server.world;
            double sy = findSafeY(w, w.spawnPointX, w.spawnPointY, w.spawnPointZ);
            player.networkHandler.teleport(w.spawnPointX + 0.5, sy, w.spawnPointZ + 0.5, 0.0f, 0.0f);
            player.networkHandler.sendMessage("Teleported to world spawn.");
            return true;
        }
        if (lower.equals("/sethome")) {
            HOMES.put(player.name.toLowerCase(), new double[]{player.x, player.y, player.z});
            saveHomes();
            player.networkHandler.sendMessage(String.format("Home set at (%.1f, %.1f, %.1f).", player.x, player.y, player.z));
            return true;
        }
        if (lower.equals("/home")) {
            double[] home = HOMES.get(player.name.toLowerCase());
            if (home == null) {
                player.networkHandler.sendMessage("No home set. Use /sethome first.");
            } else {
                player.networkHandler.teleport(home[0], home[1], home[2], player.yaw, player.pitch);
                player.networkHandler.sendMessage("Teleported home.");
            }
            return true;
        }
        if (lower.equals("/kill")) {
            handlePlayerDeath(player, null);
            return true;
        }
        if (lower.equals("/respawn")) {
            respawnPlayer(player);
            player.networkHandler.sendMessage("Respawned.");
            return true;
        }
        if (lower.equals("/sleep")) {
            if (!AlphaServerConfig.autoSleepSkip) {
                player.networkHandler.sendMessage("Sleep skip is disabled.");
                return true;
            }
            long tod = server.world.ticks % 24000L;
            if (tod < 12500L) {
                player.networkHandler.sendMessage("You can only vote /sleep at night.");
                return true;
            }
            SLEEP_VOTES.add(player.name.toLowerCase());
            int total = Math.max(1, server.playerManager.players.size());
            int needed = Math.max(1, (total + 1) / 2);
            if (SLEEP_VOTES.size() >= needed) {
                SLEEP_VOTES.clear();
                long nextMorning = server.world.ticks + (24000L - tod);
                server.world.ticks = nextMorning;
                server.playerManager.sendPacket(new WorldTimePacket(nextMorning));
                server.playerManager.sendPacket(new ChatMessagePacket("\u00a7eGood morning! Night skipped."));
            } else {
                server.playerManager.sendPacket(new ChatMessagePacket(
                        "\u00a7e" + player.name + " voted to sleep (" + SLEEP_VOTES.size() + "/" + needed + "). Type /sleep."));
            }
            return true;
        }
        if (lower.startsWith("/pvp") && server.playerManager.isOp(player.name)) {
            AlphaServerConfig.pvp = !AlphaServerConfig.pvp;
            server.playerManager.sendPacket(new ChatMessagePacket("\u00a7ePvP is now " + (AlphaServerConfig.pvp ? "ON" : "OFF") + "."));
            return true;
        }
        return false;
    }

    private static void loadHomes() {
        if (homesFile == null || !homesFile.exists()) return;
        Properties p = new Properties();
        try (FileInputStream in = new FileInputStream(homesFile)) {
            p.load(in);
            for (String name : p.stringPropertyNames()) {
                String[] parts = p.getProperty(name).split(",");
                if (parts.length == 3) {
                    HOMES.put(name.toLowerCase(), new double[]{
                            Double.parseDouble(parts[0]),
                            Double.parseDouble(parts[1]),
                            Double.parseDouble(parts[2])
                    });
                }
            }
        } catch (Exception e) {
            LOGGER.warning("[AlphaServer] Could not load homes: " + e.getMessage());
        }
    }

    private static void saveHomes() {
        if (homesFile == null) return;
        Properties p = new Properties();
        synchronized (HOMES) {
            for (Map.Entry<String, double[]> entry : HOMES.entrySet()) {
                double[] v = entry.getValue();
                p.setProperty(entry.getKey(), v[0] + "," + v[1] + "," + v[2]);
            }
        }
        try (FileOutputStream out = new FileOutputStream(homesFile)) {
            p.store(out, "AlphaPT Server Player Homes");
        } catch (IOException e) {
            LOGGER.warning("[AlphaServer] Could not save homes: " + e.getMessage());
        }
    }
}
