#!/data/data/com.termux/files/usr/bin/sh
# NokiaPult serverini yangilash (Termux). PIN va ngrok_domen.txt saqlanib qoladi.
# Ishlatish:  curl -sL https://github.com/Abdulaziz0110/NokiaPult/releases/download/nokiapult-latest/yangilash.sh | sh
set -e
URL="${NP_URL:-https://github.com/Abdulaziz0110/NokiaPult/releases/download/nokiapult-latest/NokiaPult-server.zip}"
D="$HOME/pult"
mkdir -p "$D"
cd "$D"
PIN=""
if [ -f pult-termux.json ]; then
  PIN=$(python -c "import json;print(json.load(open('pult-termux.json',encoding='utf-8')).get('pin',''))" 2>/dev/null || true)
fi
echo "Yuklanmoqda..."
curl -sSL -o NokiaPult-server.zip "$URL"
unzip -o -q NokiaPult-server.zip
rm -f NokiaPult-server.zip
if [ -n "$PIN" ] && [ "$PIN" != "ALMASHTIRING" ]; then
  python - "$PIN" <<'PY'
import json, sys
p = "pult-termux.json"
d = json.load(open(p, encoding="utf-8"))
d["pin"] = sys.argv[1]
json.dump(d, open(p, "w", encoding="utf-8"), ensure_ascii=False, indent=2)
PY
  echo "PIN saqlandi."
else
  echo "DIQQAT: pult-termux.json dagi \"pin\" ni o'z PIN ingizga almashtiring."
fi
echo "Tayyor! Ishga tushirish:  cd ~/pult && sh start_termux.sh"
