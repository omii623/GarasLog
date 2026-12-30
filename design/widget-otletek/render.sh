#!/usr/bin/env bash
# SVG → .figcraft + PNG a FigCraft CLI-vel (artCraft). Futtatás: bash render.sh
set -euo pipefail
cd "$(dirname "$0")"
export FIG="/s/Program Files/artCraftApps/FigCraft/figcraft-cli.exe"
python gen_mockups.py
python gen_animacio.py
render() {
  base="${1%.svg}"
  "$FIG" --no-system-fonts convert "$1" "$base.figcraft" >/dev/null
  "$FIG" --no-system-fonts export "$base.figcraft" --out "$base.png" >/dev/null
}
export -f render
printf '%s\n' light/*.svg dark/*.svg osszes-*.svg | xargs -P 4 -I{} bash -c 'render "$1"' _ {}
