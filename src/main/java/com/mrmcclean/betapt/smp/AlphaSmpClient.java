package com.mrmcclean.betapt.smp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.gui.screen.game.DeathScreen;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.network.packet.ChatMessagePacket;

/**
 * Client-side Alpha 0.2.1 SMP protocol handler for AlphaPT.
 * Stays completely dormant on vanilla Alpha 0.2.1 servers until the server sends an "\u0001AP|" frame.
 */
public final class AlphaSmpClient {
    public static final String CTRL_PREFIX = "\u0001AP|";
    public static final String CAP_TOKEN = "AP1";

    private static volatile boolean serverSupportsProtocol = false;
    private static volatile ClientNetworkHandler activeHandler = null;

    private AlphaSmpClient() {}

    public static void onSessionStart(ClientNetworkHandler handler) {
        serverSupportsProtocol = false;
        activeHandler = handler;
    }

    public static void onSessionEnd() {
        serverSupportsProtocol = false;
        activeHandler = null;
    }

    public static boolean isProtocolActive() {
        return serverSupportsProtocol && activeHandler != null;
    }

    public static void sendControl(String payload) {
        ClientNetworkHandler handler = activeHandler;
        if (!serverSupportsProtocol || handler == null) return;
        handler.sendPacket(new ChatMessagePacket(CTRL_PREFIX + payload));
    }

    public static boolean handleControlMessage(Minecraft mc, MultiplayerWorld world, String raw) {
        if (raw == null || !raw.startsWith(CTRL_PREFIX)) {
            return false;
        }
        serverSupportsProtocol = true;
        if (mc == null || mc.player == null) return true;

        String body = raw.substring(CTRL_PREFIX.length());
        String[] parts = body.split("\\|");
        if (parts.length == 0) return true;

        String cmd = parts[0];
        if ("HP".equals(cmd) && parts.length >= 3) {
            try {
                int newHp = Math.max(0, Math.min(20, Integer.parseInt(parts[1])));
                int hurtTime = Integer.parseInt(parts[2]);
                ClientPlayerEntity p = mc.player;
                boolean tookDamage = newHp < p.health;
                p.prevHealth = p.health;
                p.health = newHp;
                if (tookDamage || hurtTime > 0) {
                    p.damagedTimer = Math.max(hurtTime, 10);
                    p.damagedTime = 10;
                }
            } catch (NumberFormatException ignored) {}
            return true;
        }

        if ("VEL".equals(cmd) && parts.length >= 5) {
            try {
                int id = Integer.parseInt(parts[1]);
                double vx = Double.parseDouble(parts[2]);
                double vy = Double.parseDouble(parts[3]);
                double vz = Double.parseDouble(parts[4]);
                Entity e = (mc.player.networkId == id) ? mc.player : (world != null ? world.getEntity(id) : null);
                if (e != null) {
                    e.velocityX = vx;
                    e.velocityY = vy;
                    e.velocityZ = vz;
                }
            } catch (NumberFormatException ignored) {}
            return true;
        }

        if ("HURT".equals(cmd) && parts.length >= 3 && world != null) {
            try {
                int id = Integer.parseInt(parts[1]);
                Entity e = world.getEntity(id);
                if (e instanceof MobEntity) {
                    MobEntity mob = (MobEntity) e;
                    mob.damagedTimer = 10;
                    mob.damagedTime = 10;
                }
            } catch (NumberFormatException ignored) {}
            return true;
        }

        if ("RIDE".equals(cmd) && parts.length >= 3 && world != null) {
            try {
                int riderId = Integer.parseInt(parts[1]);
                int vehicleId = Integer.parseInt(parts[2]);
                Entity rider = (mc.player.networkId == riderId) ? mc.player : world.getEntity(riderId);
                Entity vehicle = vehicleId >= 0 ? world.getEntity(vehicleId) : null;
                if (rider != null) {
                    rider.startRiding(vehicle);
                }
            } catch (NumberFormatException ignored) {}
            return true;
        }

        if ("DEAD".equals(cmd)) {
            mc.player.health = 0;
            mc.openScreen(new DeathScreen());
            return true;
        }

        if ("ALIVE".equals(cmd) && parts.length >= 4) {
            try {
                double rx = Double.parseDouble(parts[1]);
                double ry = Double.parseDouble(parts[2]);
                double rz = Double.parseDouble(parts[3]);
                mc.player.health = 20;
                mc.player.damagedTimer = 0;
                mc.player.deathTicks = 0;
                mc.player.setPosition(rx, ry, rz);
                if (mc.screen instanceof DeathScreen) {
                    mc.openScreen(null);
                }
            } catch (NumberFormatException ignored) {}
            return true;
        }

        return true;
    }
}
