#!/usr/bin/env bash
set -euo pipefail
core=$(realpath "${1:?Укажите путь к MOT-Performance.jar}")
cd "$(dirname "$0")"
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
mkdir -p build
javac -proc:none -source 21 -target 21 -encoding UTF-8 -cp "$core:../../dist/WorldGuard-MOT-1.0.0-beta.1.jar" -d "$classes" RegionCheck.java
jar --create --file build/RegionCheck.jar -C "$classes" . plugin.yml
