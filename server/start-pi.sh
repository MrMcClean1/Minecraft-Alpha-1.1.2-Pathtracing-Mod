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

# Tuned for Raspberry Pi 4 (ARM64, 4 GB RAM). Typical Alpha a0.2.1 RSS is ~120-250 MB.
exec java \
  -Xms512M -Xmx1024M \
  -XX:+UseG1GC \
  -XX:MaxGCPauseMillis=25 \
  -XX:+ParallelRefProcEnabled \
  -XX:+UnlockExperimentalVMOptions \
  -XX:G1NewSizePercent=20 \
  -XX:G1MaxNewSizePercent=40 \
  -Dfabric.gameVersion=a0.2.1 \
  -cp "$CP" \
  net.fabricmc.loader.impl.launch.knot.KnotServer nogui
