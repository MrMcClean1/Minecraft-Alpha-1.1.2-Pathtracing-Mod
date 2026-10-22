# Third-Party Licenses & Sources (`alphapt`)

All original code in this repository (client mod and `server-mod` for Alpha `a0.2.1` SMP), including the Alpha `a1.1.2_01` vanilla bugfix mixins (`A112-01`..`A112-06`), is clean-room original work released under the **MIT License** (see [LICENSE](LICENSE)). All original Alpha Redstone mechanics and classic minecart boosters are intentionally preserved untouched.

## Third-Party Libraries, Loaders, & Tools

| Component | License | Upstream Source |
| :--- | :--- | :--- |
| Fabric Loader & Fabric Loom | Apache-2.0 | https://github.com/FabricMC/fabric-loader |
| OrnitheMC Ploceus, Calamus, & Feather Mappings | Apache-2.0 / CC0-1.0 | https://github.com/OrnitheMC/ploceus |
| SpongePowered Mixin | MIT | https://github.com/SpongePowered/Mixin |
| LWJGL 3 (Vulkan / OpenGL / OpenAL bindings) | BSD-3-Clause | https://github.com/LWJGL/lwjgl3 |
| Khronos Vulkan Headers & glslang / SPIR-V Tools | Apache-2.0 | https://github.com/KhronosGroup/Vulkan-Headers |
| SVGF / ReSTIR Research Algorithms (Schied et al. 2017; Bitterli et al. 2020; Ouyang et al. 2021) | Published academic algorithms (clean-room implementation) | https://research.nvidia.com/publication/2020-07_spatiotemporal-reservoir-resampling |

## Vanilla Bug References & Notice

- Minecraft Alpha `a1.1.2_01` and Alpha Server `0.2.1` are copyright Mojang AB / Microsoft Corporation. No Mojang game assets or JARs are redistributed in this repository.
- Alpha `a1.1.2_01` leaf-decay fix (`A112-01`) is a clean-room bounded 4-block BFS log-connectivity implementation inspired by the historical community bug description at https://minecraft.wiki/w/Java_Edition_Alpha_v1.1.2_01
