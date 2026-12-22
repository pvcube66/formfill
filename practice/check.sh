#!/bin/sh
# Runs the page-script checks in headless Chrome and prints the result.
cd "$(dirname "$0")/.." || exit 1
port=8766
python3 -m http.server $port >/dev/null 2>&1 & server=$!
trap 'kill $server' EXIT
sleep 0.5
out=$(timeout 30 google-chrome --headless --disable-gpu --user-data-dir="$(mktemp -d)" --virtual-time-budget=6000 \
  --dump-dom "http://127.0.0.1:$port/practice/test.html" 2>/dev/null | sed -n '/<pre/,/<\/pre>/p' | sed 's/<[^>]*>//g')
echo "$out"
echo "$out" | grep -q 'ALL PASSED'
