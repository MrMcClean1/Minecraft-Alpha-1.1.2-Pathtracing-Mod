#!/usr/bin/env python3
"""
Pack 3 builder: packages Alpha 1.1.2_01 "Golden Age" as an importable MultiMC instance zip
from an existing Ornithe AlphaPT MultiMC instance plus the built alphapt jar.

Usage:
  python tools/build-golden-age.py --instance "<path-to-AlphaPT-instance>" --out "<output-dir>"
"""
import argparse
import os
import shutil
import tempfile
import zipfile
from pathlib import Path

SKIP_DIRS = {
    "saves", "logs", "screenshots", "crash-reports", "inventorycontrols-test",
    "alphapt-test", "alphapt-shots", "classicbots-test", ".fabric",
    "classicbots-voice", "betapt-far", "betapt-nvidia", "betapt", "worldshots", "timelapse",
}
SKIP_SUFFIXES = (".disabled", ".bak", ".before-inv", ".before-keep", ".before-sounds", ".before-worldshots", ".log", ".lck")


KEEP_OPTIONAL_PREFIXES = ("alternate-current-", "WindowsPriorityBoost-", "legacyfix-")


def copy_clean(src: Path, dst: Path):
    for root, dirs, files in os.walk(src):
        rel = Path(root).relative_to(src)
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        target_dir = dst / rel
        target_dir.mkdir(parents=True, exist_ok=True)
        for f in files:
            keep_opt = any(f.startswith(p) for p in KEEP_OPTIONAL_PREFIXES) and f.endswith(".jar.disabled")
            if not keep_opt and (any(f.endswith(s) for s in SKIP_SUFFIXES) or ".before-" in f):
                continue
            shutil.copy2(Path(root) / f, target_dir / f)


def main():
    ap = argparse.ArgumentParser(description="Build Pack 3: Alpha 1.1.2 Golden Age MultiMC instance zip")
    ap.add_argument("--instance", required=True, help="Source Ornithe AlphaPT MultiMC instance folder")
    ap.add_argument("--jar", default="", help="Optional built alphapt jar to copy into mods/")
    ap.add_argument("--out", required=True, help="Output directory")
    args = ap.parse_args()

    src = Path(args.instance).resolve()
    if not (src / "mmc-pack.json").is_file():
        raise SystemExit(f"Source MultiMC instance missing mmc-pack.json: {src}")

    out_dir = Path(args.out).resolve() / "alphapt-golden-age"
    out_dir.mkdir(parents=True, exist_ok=True)
    zip_path = out_dir / "alphapt-golden-age-client-multimc.zip"

    with tempfile.TemporaryDirectory() as tmp:
        stage = Path(tmp) / "AlphaPT-GoldenAge"
        copy_clean(src, stage)

        # Update instance display name
        cfg = stage / "instance.cfg"
        if cfg.is_file():
            lines = cfg.read_text(encoding="utf-8", errors="ignore").splitlines()
            out_lines = [l for l in lines if not l.startswith("name=")]
            out_lines.append("name=Alpha 1.1.2 Golden Age (Path Traced)")
            cfg.write_text("\n".join(out_lines) + "\n", encoding="utf-8")

        mc_dir = stage / ".minecraft"
        mods_dir = mc_dir / "mods"
        cfg_dir = mc_dir / "config"
        cfg_dir.mkdir(parents=True, exist_ok=True)

        if args.jar:
            jar_src = Path(args.jar).resolve()
            for old in mods_dir.glob("alphapt*.jar"):
                old.unlink()
            shutil.copy2(jar_src, mods_dir / jar_src.name)

        # Golden Age comforts ON by default in this pack
        (cfg_dir / "alphapt-goldenage.properties").write_text(
            "# Pack 3: Alpha 1.1.2 Golden Age comforts (toggle anytime in Options > Golden Age...)\n"
            "coordsOverlay=true\n"
            "compassStrip=true\n"
            "deathChest=true\n"
            "recipeHints=true\n"
            "goals=true\n"
            "restAtNight=false\n",
            encoding="utf-8",
        )

        # Faithful tracer look by default (user can still swap presets anytime)
        (cfg_dir / "betapt-settings.properties").write_text(
            "# Alpha 1.1.2 Golden Age tracer defaults (Faithful look; press F4 or Options > Path Tracer to change)\n"
            "look.realism=0.25\n"
            "nights.dark=false\n"
            "fx.godRays=true\n",
            encoding="utf-8",
        )

        # Bots available on demand, not auto-spawned (pure Alpha feel by default)
        (cfg_dir / "classicbots.properties").write_text(
            "# Classic Bots (optional in Golden Age; use /bot spawn or /bot import when ready)\n"
            "enabled=true\n"
            "autoSpawn=0\n",
            encoding="utf-8",
        )

        with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_DEFLATED) as zf:
            for root, _, files in os.walk(stage):
                for f in files:
                    fp = Path(root) / f
                    zf.write(fp, fp.relative_to(stage.parent))

    print(f"[build-golden-age] Built AlphaPT-GoldenAge:\n  Client zip: {zip_path} ({zip_path.stat().st_size:,} bytes)")


if __name__ == "__main__":
    main()
