#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -f minecraft_server.jar ] || [ ! -d libraries ]; then
  echo "Missing minecraft_server.jar or libraries/. Run ./fetch-libs.sh first."
  exit 1
fi

CP="minecraft_server.jar"
for jar in libraries/*.jar; do
  CP="$jar:$CP"
done

# Tuned for i7-3820 / desktop server (16 GB RAM). Set view-distance=10 in server.properties if desired.
exec java \
  -Xms1G -Xmx2G \
  -XX:+UseG1GC \
  -XX:MaxGCPauseMillis=20 \
  -XX:+ParallelRefProcEnabled \
  -Dfabric.gameVersion=a0.2.1 \
  -cp "$CP" \
  net.fabricmc.loader.impl.launch.knot.KnotServer nogui
