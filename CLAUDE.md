# CLAUDE.md (Alpha 1.1.2_01 Path Tracer + Ornithe a0.2.1 Server)

## Irreducible Rules
- Never `git push` without explicit owner approval; give push commands instead.
- Ask before downloading external files (name, source, size).
- Game/server tests run muted in background on non-conflicting ports; kill only own test PIDs, never all `javaw`.
- Keep play-changing Golden Age comforts OFF by default in plain Alpha and ON in Pack 3 (`tools/build-golden-age.py`).
- Keep `bots/` Java-8 compatible so `../classicpt/bots/sync.ps1` syncs cleanly.
- Keep NVIDIA OpenGL ray calls in `pt_light.glsl` inside existing loops and recompile Vulkan SPIR-V after shader edits.
- Keep `server-mod` (`a0.2.1`) 100% vanilla-client compatible: never emit `\u0001AP|` frames unless `LoginPacket.password` starts with `AP1`.

## Build & Checks
- Client build: `JAVA_HOME` = JDK 25, `.\gradlew.bat build --no-daemon` -> deploy `build/libs/alphapt-*.jar` to `AlphaPT`.
- Server build: `JAVA_HOME` = JDK 25, `.\gradlew.bat -p server-mod build --no-daemon` -> stage `server-mod/build/libs/alphapt-server-*.jar` into `server/mods/`.
- Full verification gate: `python tools/repo_lint.py --full` (lints + `pbt_suite.py` + `verify_invariants.py`).
