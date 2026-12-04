#!/usr/bin/env bash
# Act 2 apps in dev mode (run from anywhere; Ctrl-C stops all three):
#   http://localhost:5170/  completed-company-page (static)
#   http://localhost:5171/  project-hrms (vite)
#   http://localhost:5172/  projectcms   (vite)
P="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)/projects"
lsof -ti tcp:5170,5171,5172 | xargs kill 2>/dev/null; sleep 0.5    # close anything already running
for app in project-hrms projectcms; do
  [ -d "$P/$app/node_modules" ] || (cd "$P/$app" && npm install --silent)
done
stop() { trap - INT TERM EXIT; lsof -ti tcp:5170,5171,5172 | xargs kill 2>/dev/null; kill $(jobs -p) 2>/dev/null; exit 0; }
trap stop INT TERM EXIT
python3 -m http.server 5170 --bind 127.0.0.1 --directory "$P/completed-company-page" &
(cd "$P/project-hrms" && exec npm run dev --silent) &
(cd "$P/projectcms"   && exec npm run dev --silent) &
echo "5170 company page · 5171 hrms · 5172 cms   (Ctrl-C to stop)"
wait
