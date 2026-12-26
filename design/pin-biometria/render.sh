#!/usr/bin/env bash
# SVG → .figcraft + PNG a FigCraft CLI-vel (artCraft). Futtatás: bash render.sh
set -euo pipefail
cd "$(dirname "$0")"
FIG="/s/Program Files/artCraftApps/FigCraft/figcraft-cli.exe"
python gen_mockups.py
for svg in light/*.svg dark/*.svg osszes-*.svg; do
  base="${svg%.svg}"
  "$FIG" --no-system-fonts convert "$svg" "$base.figcraft"
  "$FIG" --no-system-fonts export "$base.figcraft" --out "$base.png"
done
