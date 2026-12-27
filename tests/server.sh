#!/usr/bin/env bash
set -euo pipefail
core=$(realpath "${1:?MOT-Performance.jar}")
papi=$(realpath "${2:?PlaceholderAPI-2.0.0.jar}")
cd "$(dirname "$0")/.."
wg=$(realpath dist/WorldGuard-MOT-1.0.0-beta.1.jar)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/probe" "$work/plugins"
javac -proc:none -encoding UTF-8 -cp "$core:$papi:$wg" -d "$work/probe" tests/Probe.java
cp tests/probe.yml "$work/probe/plugin.yml"
cp "$wg" "$papi" "$work/plugins/"
jar cf "$work/plugins/WGProbe.jar" -C "$work/probe" .
cp tests/lab.properties "$work/server.properties"
cp tests/lab.yml "$work/nukkit-mot.yml"
cd "$work"
for restart in false true; do
  timeout 60 java -Xmx1700m -XX:ActiveProcessorCount=3 -Dwg.disposable=true -Dwg.restart="$restart" -jar "$core" > run.log 2>&1 || { cat run.log; exit 1; }
  sed -r 's/\x1B\[[0-9;]*[mK]//g' run.log
  grep -q 'PROBE PASS' run.log
  if grep -Eq 'ERROR|PROBE FAIL' run.log; then exit 1; fi
done
