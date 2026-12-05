#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p libraries mods

echo "Fetching Minecraft Alpha server a0.2.1 (268 KB)..."
curl -fsSL "https://files.betacraft.uk/server-archive/alpha/a0.2.1.jar" -o minecraft_server.jar

echo "Fetching Ornithe Fabric Loader 0.20.1 libraries for a0.2.1..."
python3 - <<'PY'
import json, os, shutil, urllib.request
url = "https://meta.ornithemc.net/v3/versions/fabric-loader/a0.2.1/0.20.1/profile/json"
req = urllib.request.Request(url, headers={"User-Agent": "AlphaPT-Server/1.0"})
profile = json.loads(urllib.request.urlopen(req, timeout=30).read().decode("utf-8"))
for lib in profile.get("libraries", []):
    g, a, v = lib["name"].split(":")
    base = lib["url"].rstrip("/")
    jar_url = f"{base}/{g.replace('.', '/')}/{a}/{v}/{a}-{v}.jar"
    dest = os.path.join("libraries", f"{a}-{v}.jar")
    if not os.path.exists(dest):
        r = urllib.request.Request(jar_url, headers={"User-Agent": "AlphaPT-Server/1.0"})
        with urllib.request.urlopen(r, timeout=30) as resp, open(dest, "wb") as out:
            shutil.copyfileobj(resp, out)
        print("Downloaded", dest)
PY
echo "Done. Launch with ./start-pi.sh or ./start-desktop.sh"
