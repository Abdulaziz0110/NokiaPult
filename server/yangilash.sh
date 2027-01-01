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
if [ -n "$NP_BRANCH" ]; then
  # sinov: hali asosiy versiyaga qo'shilmagan branch (NP_BRANCH=nomi)
  curl -fsSL -o .sinov.zip "https://codeload.github.com/Abdulaziz0110/NokiaPult/zip/refs/heads/$NP_BRANCH"
  rm -rf .sinov
  unzip -o -q .sinov.zip '*/server/*' -d .sinov
  cp -r .sinov/*/server/. .
  rm -rf .sinov .sinov.zip
else
  curl -fsSL -o NokiaPult-server.zip "$URL"
  unzip -o -q NokiaPult-server.zip
  rm -f NokiaPult-server.zip
fi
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
# foydalanuvchi o'zi qo'shgan buyruqlar yo'qolmasin
own = [k for k in (old.get("commands") or {}) if k not in d["commands"]]
for k in own:
    d["commands"][k] = old["commands"][k]
if own:
    print("O'zingiz qo'shgan buyruqlar saqlandi: " + ", ".join(own))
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
if grep -q ALMASHTIRING pult-termux.json; then
  echo "Avval PIN ni yozing, keyin: sh ~/pult/start_termux.sh"
elif [ -z "$NP_NOSTART" ]; then
  (nohup sh start_termux.sh > "$D/server.log" 2>&1 &)
  sleep 3
  if pgrep -f "pult.py pult-termux.json" >/dev/null 2>&1; then
    echo "TAYYOR! Yangi server ishlayapti."
  else
    echo "Server yonmadi. Sababi (server.log):"
    tail -5 "$D/server.log"
  fi
fi
