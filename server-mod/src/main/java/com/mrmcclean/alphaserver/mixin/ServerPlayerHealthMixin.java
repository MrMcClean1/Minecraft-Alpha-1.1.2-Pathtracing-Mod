package com.mrmcclean.alphaserver.mixin;

import com.mrmcclean.alphaserver.AlphaProtocol;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Restores real player health, armor reduction, invulnerability frames, fall/fire/lava/drowning/void damage,
 * death drops/chest, and respawn in Alpha 0.2.1's ServerPlayerEntity (where vanilla left takeDamage/heal/die stubbed).
 */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerHealthMixin extends PlayerEntity {
    @Shadow public MinecraftServer server;

    @Unique private int alphapt$spawnProtectionTicks = 60;
    @Unique private double alphapt$lastY = Double.NaN;
    @Unique private double alphapt$fallAccum = 0.0;

    protected ServerPlayerHealthMixin(World world) {
        super(world);
    }

    @Inject(method = "takeDamage", at = @At("HEAD"), cancellable = true)
    private void alphapt$realTakeDamage(Entity attacker, int amount, CallbackInfoReturnable<Boolean> cir) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        if (amount <= 0 || AlphaProtocol.isDead(self) || this.alphapt$spawnProtectionTicks > 0) {
            cir.setReturnValue(false);
            return;
        }
        // Invulnerability window: 20 ticks (1.0s), matching MobEntity.takeDamage
        if (this.invulnerableTimer > 10) {
            if (amount <= (int) this.lastDamageTaken) {
                cir.setReturnValue(false);
                return;
            }
            amount -= (int) this.lastDamageTaken;
            this.lastDamageTaken += amount;
        } else {
            this.lastDamageTaken = amount;
            this.invulnerableTimer = 20;
        }

        // Apply armor protection and durability wear
        int effective = amount;
        if (this.inventory != null && attacker != null) {
            int armorPts = this.inventory.getArmorProtection();
            if (armorPts > 0) {
                effective = AlphaProtocol.computeArmorReducedDamage(amount, armorPts);
                this.inventory.damageArmor(amount);
                AlphaProtocol.syncInventory(self);
            }
        }

        this.health = Math.max(0, this.health - effective);
        this.damagedTimer = 10;
        this.damagedTime = 10;

        if (attacker != null) {
            double dx = this.x - attacker.x;
            double dz = this.z - attacker.z;
            double len = Math.sqrt(dx * dx + dz * dz);
            if (len > 1.0e-4) {
                this.velocityX = this.velocityX * 0.5 + (dx / len) * 0.4;
                this.velocityY = Math.min(0.4, this.velocityY * 0.5 + 0.35);
                this.velocityZ = this.velocityZ * 0.5 + (dz / len) * 0.4;
                AlphaProtocol.broadcastVelocity(this.server, self);
            }
        }

        AlphaProtocol.syncHealthIfChanged(self, true);
        if (this.health <= 0) {
            this.die(attacker);
        }
        cir.setReturnValue(true);
    }

    @Inject(method = "heal", at = @At("HEAD"), cancellable = true)
    private void alphapt$realHeal(int amount, CallbackInfo ci) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        if (amount > 0 && !AlphaProtocol.isDead(self) && this.health > 0) {
            this.health = Math.min(20, this.health + amount);
            AlphaProtocol.syncHealthIfChanged(self, true);
        }
        ci.cancel();
    }

    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void alphapt$realDie(Entity killer, CallbackInfo ci) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        AlphaProtocol.handlePlayerDeath(self, killer);
        ci.cancel();
    }

    @Inject(method = "tickPlayer", at = @At("TAIL"))
    private void alphapt$tickVitalsAndHazards(CallbackInfo ci) {
        ServerPlayerEntity self = (ServerPlayerEntity) (Object) this;
        if (this.alphapt$spawnProtectionTicks > 0) {
            this.alphapt$spawnProtectionTicks--;
        }
        if (this.invulnerableTimer > 0) {
            this.invulnerableTimer--;
        }
        if (this.damagedTimer > 0) {
            this.damagedTimer--;
        }
        if (AlphaProtocol.isDead(self)) {
            this.alphapt$fallAccum = 0.0;
            this.alphapt$lastY = this.y;
            return;
        }

        // 1. Fall damage tracking from server-observed player movement
        if (!Double.isNaN(this.alphapt$lastY)) {
            double dy = this.y - this.alphapt$lastY;
            if (this.isSubmergedIn(Material.WATER) || this.inWater || this.vehicle != null) {
                this.alphapt$fallAccum = 0.0;
            } else if (dy < -0.01 && !this.onGround) {
                this.alphapt$fallAccum += -dy;
            } else if (this.onGround) {
                int fallDmg = (int) Math.ceil(this.alphapt$fallAccum - 3.0);
                if (fallDmg > 0) {
                    this.takeDamage(null, fallDmg);
                }
                this.alphapt$fallAccum = 0.0;
            }
        }
        this.alphapt$lastY = this.y;

        // 2. Void damage
        if (this.y < -8.0) {
            this.takeDamage(null, 4);
        }

        // 3. Lava and fire damage
        if (this.isInLava()) {
            this.onFireTimer = 300;
            this.takeDamage(null, 4);
        } else if (this.onFireTimer > 0) {
            if (this.inWater) {
                this.onFireTimer = 0;
            } else {
                this.onFireTimer--;
                if (this.onFireTimer % 20 == 0) {
                    this.takeDamage(null, 1);
                }
            }
        }

        // 4. Drowning
        if (this.isSubmergedIn(Material.WATER)) {
            this.breath--;
            if (this.breath <= -20) {
                this.breath = 0;
                this.takeDamage(null, 2);
            }
        } else {
            this.breath = 300;
        }

        // 5. Suffocation inside opaque blocks
        if (this.isInWall()) {
            this.takeDamage(null, 1);
        }

        // 6. Sync health/armor if changed
        AlphaProtocol.syncHealthIfChanged(self, false);
    }
}
