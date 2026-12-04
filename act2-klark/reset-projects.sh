#!/usr/bin/env bash
# Reset act2-klark/projects to the pristine template in ~/data/sangamam/klarkorigin
set -euo pipefail
ORIGIN="$HOME/data/sangamam/klarkorigin"
TARGET="/Users/muthuishere/muthu/gitworkspace/sessions/dec2026/chennaisangamam/act2-klark/projects"
[ -d "$ORIGIN/completed-company-page" ] || { echo "template missing: $ORIGIN" >&2; exit 1; }
mkdir -p "$TARGET"
find "$TARGET" -mindepth 1 -maxdepth 1 -exec rm -rf {} +
cp -R "$ORIGIN"/. "$TARGET"/
echo "reset done: $TARGET"
ls "$TARGET"
