# CLAUDE.md (Alpha 1.1.2_01 Path Tracer + Golden Age)

## Irreducible Rules
- Never `git push` without explicit owner approval; give push commands instead.
- Ask before downloading external files (name, source, size).
- Game tests run muted in background; kill only own test PIDs, never all `javaw`.
- Keep play-changing Golden Age comforts OFF by default in plain Alpha and ON in Pack 3 (`tools/build-golden-age.py`).
- Keep `bots/` Java-8 compatible so `../classicpt/bots/sync.ps1` syncs cleanly.
- Keep NVIDIA OpenGL ray calls in `pt_light.glsl` inside existing loops and recompile Vulkan SPIR-V after shader edits.

## Build & Checks
- Build: `JAVA_HOME` = JDK 25 (`C:\Program Files\Eclipse Adoptium\jdk-25.0.4.101-hotspot`), `.\gradlew.bat build --no-daemon`.
- Deploy `build/libs/alphapt-*.jar` to `AlphaPT`.
- Lint & shader parity: `python ..\modpack-repo\tools\repo_lint.py`
