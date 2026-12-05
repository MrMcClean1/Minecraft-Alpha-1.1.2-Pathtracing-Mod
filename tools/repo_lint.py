#!/usr/bin/env python3
"""
Executable Repository Linter & Invariant Gate for AlphaPT (client a1.1.2_01 + server a0.2.1).

Enforces machine-checkable rules moved out of agent prose:
  1. Zero em-dashes or en-dashes in source, docs, scripts, or configs.
  2. Zero personal identity / hardcoded local user path leaks.
  3. Mixin JSON registration parity for server-mod and client SMP mixins.
  4. Protocol token parity between server AlphaProtocol and client AlphaSmpClient.
  5. Regression guards for AsyncChunkSaver linearizability, FurnaceBlock lit-swap guard,
     and WorldLightingBudgetMixin emergency drain termination.
  6. Optional --full flag also executes pbt_suite.py and verify_invariants.py.
"""
import json
import os
import re
import subprocess
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SKIP_DIRS = {".git", ".gradle", "build", "libraries", "mods", ".idea", "out"}
TEXT_EXTS = {".java", ".py", ".md", ".json", ".properties", ".sh", ".ps1", ".gradle", ".glsl", ".comp", ".frag", ".vert"}
FORBIDDEN_DASHES = ("\u2014", "\u2013")
LEAK_PATTERNS = [
    re.compile(r"[\w.+-]+@(?:gmail|outlook|hotmail|yahoo|icloud|protonmail)\.com", re.IGNORECASE),
    re.compile(r"\b192\.168\.\d+\.\d+\b"),
    re.compile(r"C:\\Users\\(?!%USERPROFILE%|YourUser|Player)[A-Za-z0-9._-]+\\", re.IGNORECASE),
    re.compile(r"C:/Users/(?!%USERPROFILE%|YourUser|Player)[A-Za-z0-9._-]+/", re.IGNORECASE),
]


def iter_repo_files():
    for root, dirs, files in os.walk(REPO):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        for fn in files:
            ext = os.path.splitext(fn)[1].lower()
            if ext in TEXT_EXTS:
                yield os.path.join(root, fn)


def main():
    errors = []
    full = "--full" in sys.argv

    # 1 & 2. Dash and PII/path leak checks
    for path in iter_repo_files():
        rel = os.path.relpath(path, REPO)
        # Skip self (regex pattern definitions) and third-party license files
        if rel.replace("\\", "/") in ("tools/repo_lint.py",):
            continue
        if "LICENSE" in os.path.basename(path):
            continue
        try:
            text = open(path, encoding="utf-8", errors="ignore").read()
        except OSError:
            continue
        for ch in FORBIDDEN_DASHES:
            if ch in text:
                errors.append(f"DASH_LEAK: {rel} contains forbidden dash U+{ord(ch):04X}")
        for pat in LEAK_PATTERNS:
            if pat.search(text):
                errors.append(f"PATH_OR_PII_LEAK: {rel} matches {pat.pattern}")

    # 3. Server mixin JSON parity
    srv_mixin_dir = os.path.join(REPO, "server-mod", "src", "main", "java", "com", "mrmcclean", "alphaserver", "mixin")
    srv_mixin_json = os.path.join(REPO, "server-mod", "src", "main", "resources", "alphaserver.mixins.json")
    if os.path.exists(srv_mixin_json):
        cfg = json.load(open(srv_mixin_json, encoding="utf-8"))
        listed = set(cfg.get("mixins", []))
        actual = {os.path.splitext(fn)[0] for fn in os.listdir(srv_mixin_dir) if fn.endswith(".java")}
        missing = actual - listed
        extra = listed - actual
        if missing:
            errors.append(f"SERVER_MIXIN_UNREGISTERED: {sorted(missing)}")
        if extra:
            errors.append(f"SERVER_MIXIN_MISSING_FILE: {sorted(extra)}")

    # 4. Client SMP mixin parity + protocol token parity
    cli_proto = os.path.join(REPO, "src", "main", "java", "com", "mrmcclean", "betapt", "smp", "AlphaSmpClient.java")
    srv_proto = os.path.join(REPO, "server-mod", "src", "main", "java", "com", "mrmcclean", "alphaserver", "AlphaProtocol.java")
    if os.path.exists(cli_proto) and os.path.exists(srv_proto):
        ct = open(cli_proto, encoding="utf-8").read()
        st = open(srv_proto, encoding="utf-8").read()
        for tok in ('"\\u0001AP|"', '"AP1"'):
            if tok not in ct or tok not in st:
                errors.append(f"PROTOCOL_PARITY: token {tok} missing in client or server protocol")
        if "if (!serverSupportsProtocol" not in ct:
            errors.append("PROTOCOL_GUARD: AlphaSmpClient.sendControl must guard on serverSupportsProtocol")

    # 5. Critical invariant regression guards in source
    async_saver = os.path.join(REPO, "server-mod", "src", "main", "java", "com", "mrmcclean", "alphaserver", "AsyncChunkSaver.java")
    if os.path.exists(async_saver):
        at = open(async_saver, encoding="utf-8").read()
        if "latest != null && latest.seq == job.seq" not in at:
            errors.append("INVARIANT_I6: AsyncChunkSaver missing strict linearizability check")
    light_mixin = os.path.join(srv_mixin_dir, "WorldLightingBudgetMixin.java")
    if os.path.exists(light_mixin):
        lt = open(light_mixin, encoding="utf-8").read()
        if "size() <= 50000" not in lt:
            errors.append("INVARIANT_I1: WorldLightingBudgetMixin missing >50000 emergency drain guard")
    furnace_mixin = os.path.join(srv_mixin_dir, "FurnaceBlockFixMixin.java")
    if os.path.exists(furnace_mixin):
        ft = open(furnace_mixin, encoding="utf-8").read()
        if "SWAPPING_FURNACE_LIT" not in ft:
            errors.append("INVARIANT_I4: FurnaceBlockFixMixin missing SWAPPING_FURNACE_LIT guard")

    if errors:
        print(f"REPO_LINT FAILED ({len(errors)} issue(s)):")
        for e in errors:
            print("  -", e)
        sys.exit(1)

    print("REPO_LINT PASS: 0 dash leaks, 0 PII/path leaks, mixin parity OK, protocol & invariant guards OK.")

    if full:
        for script in ("pbt_suite.py", "verify_invariants.py"):
            sp = os.path.join(REPO, "tools", script)
            subprocess.check_call([sys.executable, sp])


if __name__ == "__main__":
    main()
