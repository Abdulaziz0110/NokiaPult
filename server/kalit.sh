#!/data/data/com.termux/files/usr/bin/sh
# AI (Gemini) kalitini saqlash:  sh ~/pult/kalit.sh AIzaSy...
# Bepul kalit: https://aistudio.google.com  ->  Get API key
cd "$(dirname "$0")"
if [ -z "$1" ]; then
  echo "Ishlatish: sh kalit.sh KALIT"
  exit 1
fi
for F in pult-termux.json pult.json; do
  [ -f "$F" ] || continue
  python - "$F" "$1" <<'PY'
import json, sys
p, key = sys.argv[1], sys.argv[2].strip()
d = json.load(open(p, encoding="utf-8"))
ai = d.get("ai") or {}
ai["api_key"] = key
d["ai"] = ai
json.dump(d, open(p, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
PY
done
echo "AI kaliti saqlandi. Serverni qayta ishga tushiring:  sh ~/pult/start_termux.sh"
