#!/usr/bin/env bash
# Serve the deck at http://127.0.0.1:8090/index.html#1 (run from anywhere; Ctrl-C to stop).
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
lsof -ti tcp:8090 | xargs kill 2>/dev/null
(sleep 1 && open "http://127.0.0.1:8090/index.html#1") &
exec python3 -m http.server 8090 --bind 127.0.0.1 --directory "$DIR"
