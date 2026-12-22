#!/bin/sh
# Runs the page-script checks in headless Chrome and prints the result.
cd "$(dirname "$0")/.." || exit 1
port=8766
python3 -m http.server $port >/dev/null 2>&1 & server=$!
trap 'kill $server' EXIT
sleep 0.5
result=0
for page in test test-custom; do
  out=$(timeout 30 google-chrome --headless --disable-gpu --user-data-dir="$(mktemp -d)" --virtual-time-budget=15000 \
    --dump-dom "http://127.0.0.1:$port/practice/$page.html" 2>/dev/null | sed -n '/<pre/,/<\/pre>/p' | sed 's/<[^>]*>//g')
  echo "== $page"; echo "$out"
  echo "$out" | grep -q 'ALL PASSED' || result=1
done
exit $result
