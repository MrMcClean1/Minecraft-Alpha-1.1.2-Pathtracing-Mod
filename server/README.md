# AlphaPT Ornithe Alpha a0.2.1 Server + Dual-Server Guide

True Minecraft Alpha 1.1.2_01 multiplayer (`server a0.2.1`) powered by Ornithe Fabric Loader `0.20.1` and `alphapt-server-1.0.0.jar`.

## Alpha 0.2.1 SMP Bugs Fixed
- **Health, Armor, Damage, Death & Respawn:** Restored `ServerPlayerEntity.takeDamage`, `heal`, and `die`; added fall, fire, lava, drowning, suffocation, and void damage, armor protection & wear, invulnerability frames, optional Death Chest (`death-chest=true`), and real DeathScreen + Respawn sync.
- **Mob Combat & PvP:** Server-authoritative weapon/tool damage, reach validation, knockback, tool durability wear, mob hurt/death drops, and toggleable `pvp=true/false`.
- **Working Server-Side Items:** `BucketItem` (source-only scoop & fluid placement), `FoodItem`/`StewItem` (healing & bowl return), `BowItem` (arrow consumption & launch), `BoatItem` (placement), `SnowballItem` (launch).
- **Furnaces & Multi-Player Containers:** `FurnaceBlock.onRemoved` now drops all slots when broken (guarded against `updateLitState` swaps so lighting a furnace never dupes items). `FurnaceBlockEntity` and `handleBlockEntityUpdate` broadcast live NBT updates to nearby players with distance validation.
- **Missing Entity Tracking:** Added tracking & spawn packets for `BoatEntity`, `ArrowEntity`, `SnowballEntity`, `PrimedTntEntity`, and `FallingBlockEntity`, plus boat/minecart/pig riding and cow milking.
- **Commands & QoL:** `/tps`, `/spawn`, `/sethome`, `/home`, `/kill`, `/respawn`, `/sleep` (night skip vote), `/pvp` (ops), and natural-tree-only Timber (`timber=true`, protects player-built log structures).
- **100% Vanilla Client Compatible:** Unmodded Alpha `a1.1.2_01` clients join cleanly with zero protocol leaks; `AlphaPT` clients auto-negotiate `AP1` for real-time hearts, hurt flashes, velocity, mounts, and death screen.

## Raspberry Pi 4 Optimizations
- `ConnectionPerfMixin`: `TCP_NODELAY`, 8 KB `BufferedOutputStream`, flush-before-sleep, immediate writer wakeup.
- `ChunkMapViewDistanceMixin`: configurable `view-distance=7` (`225` chunks/player vs vanilla `441`, -49% RAM/CPU).
- `ServerChunkCachePerfMixin` (`PrimitiveChunkMap`): zero-allocation primitive chunk lookups.
- `AlphaChunkStorageAsyncMixin` (`AsyncChunkSaver`): linearizable async chunk GZIP + atomic temp-file rename (>100x faster main-thread saves, zero SD-card freeze spikes).
- `WorldLightingBudgetMixin` + `MobEarMixin`: 15 ms per-tick lighting cap + 4x distant idle mob AI throttling.

## Recommended Dual-Server Setup

| Machine | Specs | Best Role |
|---|---|---|
| **Server 1 (Raspberry Pi 4)** | ARM64, 4 GB RAM | **Alpha `a0.2.1` Ornithe Server** (`./start-pi.sh`, ~120-250 MB RAM, locked 20 TPS) |
| **Server 2 (Desktop Server)** | i7-3820, GTX 1060 6GB, 16 GB DDR3 | **Beta 1.7.3 37-Mod Pack** (`modpack-repo/server/start-i7-linux.sh`, 4-6 GB RAM, locked 20 TPS) + **Ollama GPU Bot Server** (`minecraft-qwen` 4B Q4_K_M uses ~2.8 GB of 6 GB VRAM) |

## Quick Start on Raspberry Pi
```bash
mkdir -p ~/alphapt-server
# Copy server/ contents (or run ./fetch-libs.sh on the Pi)
chmod +x ~/alphapt-server/start-pi.sh ~/alphapt-server/fetch-libs.sh
cd ~/alphapt-server && ./start-pi.sh
```
