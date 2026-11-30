#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
if ! command -v jlink >/dev/null 2>&1 && [[ ! -x "${JAVA_HOME:-}/bin/jlink" ]] && command -v nix-shell >/dev/null 2>&1; then
  printf -v package_command '%q ' python3 "$ROOT_DIR/scripts/package-windows-bundle.py" "$@"
  exec nix-shell "$ROOT_DIR/shell.nix" --run "$package_command"
fi
exec python3 "$ROOT_DIR/scripts/package-windows-bundle.py" "$@"
