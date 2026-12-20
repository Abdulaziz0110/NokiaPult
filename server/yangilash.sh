#!/data/data/com.termux/files/usr/bin/sh
# NokiaPult serverini yangilash (Termux). PIN, AI kaliti va ngrok_domen.txt saqlanib qoladi.
# Ishlatish:  curl -sL https://github.com/Abdulaziz0110/NokiaPult/releases/download/nokiapult-latest/yangilash.sh | sh
set -e
URL="${NP_URL:-https://github.com/Abdulaziz0110/NokiaPult/releases/download/nokiapult-latest/NokiaPult-server.zip}"
D="$HOME/pult"
mkdir -p "$D"
cd "$D"
OLD=""
if [ -f pult-termux.json ]; then
  OLD=$(cat pult-termux.json)
fi
echo "Yuklanmoqda..."
curl -sSL -o NokiaPult-server.zip "$URL"
unzip -o -q NokiaPult-server.zip
rm -f NokiaPult-server.zip
if [ -n "$OLD" ]; then
  printf '%s' "$OLD" > .eski-sozlama.json
  python - <<'PY'
import json
old = json.load(open(".eski-sozlama.json", encoding="utf-8"))
p = "pult-termux.json"
d = json.load(open(p, encoding="utf-8"))
pin = old.get("pin", "")
if pin and pin != "ALMASHTIRING":
    d["pin"] = pin
    print("PIN saqlandi.")
else:
    print("DIQQAT: pult-termux.json dagi \"pin\" ni o'z PIN ingizga almashtiring.")
oai = old.get("ai") or {}
ai = d.get("ai") or {}
for k in ("api_key", "model"):
    if oai.get(k):
        ai[k] = oai[k]
d["ai"] = ai
if ai.get("api_key"):
    print("AI kaliti saqlandi.")
json.dump(d, open(p, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
PY
  rm -f .eski-sozlama.json
else
  echo "DIQQAT: pult-termux.json dagi \"pin\" ni o'z PIN ingizga almashtiring."
fi

# Termux ochilganda server o'zi ishga tushsin (~/.bashrc)
RC="$HOME/.bashrc"
touch "$RC"
sed -i '/# >>> NokiaPult >>>/,/# <<< NokiaPult <<</d' "$RC"
cat >> "$RC" <<'RCEOF'
# >>> NokiaPult >>>
if [ -f "$HOME/pult/start_termux.sh" ] && ! pgrep -f "pult.py pult-termux.json" >/dev/null 2>&1; then
  (cd "$HOME/pult" && nohup sh start_termux.sh > "$HOME/pult/server.log" 2>&1 &)
  echo "NokiaPult server ishga tushdi (log: ~/pult/server.log)"
fi
# <<< NokiaPult <<<
RCEOF
echo "Avtostart yoqildi: endi Termux ni ochishning o'zi yetarli."
echo "Tayyor! Hozir ishga tushirish uchun Termux ni yoping va qayta oching (yoki: sh ~/pult/start_termux.sh)."
