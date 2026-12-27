#!/usr/bin/env bash
set -euo pipefail
core=$(realpath "${1:?bash build.sh MOT-Performance.jar PlaceholderAPI-2.0.0.jar}")
papi=$(realpath "${2:?Pass PlaceholderAPI-2.0.0.jar}")
cd "$(dirname "$0")"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
[[ $(javac -version 2>&1) == "javac 21."* ]] || { echo "Use JDK 21"; exit 1; }
mkdir -p dist "$work/main" "$work/test"
javac -proc:none -source 21 -target 21 -encoding UTF-8 -cp "$core:$papi" -d "$work/main" src/ru/mot/wg/*.java
jar --create --date=2026-12-27T00:00:00Z --file dist/WorldGuard-MOT-1.0.0-beta.1.jar -C "$work/main" . -C resources .
if [[ -f tests/EngineTest.java ]]; then
  javac -proc:none -encoding UTF-8 -cp "$work/main:$core" -d "$work/test" tests/EngineTest.java
  java -ea -cp "$work/main:$work/test:$core" ru.mot.wg.EngineTest "$work/temp"
fi
(cd dist && sha256sum WorldGuard-MOT-1.0.0-beta.1.jar > SHA256SUMS)
