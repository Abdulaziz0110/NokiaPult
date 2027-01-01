#!/usr/bin/env bash
# Repoga *-project.zip yuklangan bo'lsa va u manbalardan yangi bo'lsa, manbalar o'sha ZIP'dan olinadi.
set -euo pipefail
zip_file=""
best=0
for f in *-project.zip; do
  [ -f "$f" ] || continue
  t=$(git log -1 --format=%ct -- "$f" 2>/dev/null || true)
  t=${t:-0}
  if [ -z "$zip_file" ] || [ "$t" -gt "$best" ]; then zip_file="$f"; best="$t"; fi
done
if [ -z "$zip_file" ]; then echo "ZIP yo'q: manbalar repodan olinadi"; exit 0; fi
code=$(git log -1 --format=%ct -- android nokia/src server 2>/dev/null || true)
if [ -n "$code" ] && [ "$code" -ge "$best" ]; then echo "$zip_file manbalardan eski: repodagi manbalar olinadi"; exit 0; fi
echo "Using $zip_file"
tmp=$(mktemp -d)
python3 -m zipfile -e "$zip_file" "$tmp"
src="$tmp"
if [ ! -f "$src/nokia/build.sh" ]; then src=$(dirname "$(dirname "$(find "$tmp" -maxdepth 3 -path '*/nokia/build.sh' | head -n 1)")"); fi
[ -f "$src/nokia/build.sh" ] || { echo "nokia/build.sh was not found in the ZIP"; exit 1; }
rm -rf "$src/.git" "$src/.github" "$src/signing"
find . -mindepth 1 -maxdepth 1 ! -name .git ! -name .github ! -name signing ! -name '*.zip' -exec rm -rf {} +
cp -a "$src"/. .
