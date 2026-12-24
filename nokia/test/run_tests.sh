#!/bin/sh
# NokiaPult testlari: 1) PultCore birlik testlari  2) MIDlet oqimi haqiqiy pult.py serverga qarshi
set -e
cd "$(dirname "$0")/.."
ROOT=$(pwd)
OUT="$ROOT/build/test"
rm -rf "$OUT"
mkdir -p "$OUT/core" "$OUT/flow"

echo "== 1) PultCore birlik testlari"
javac -nowarn -Xlint:-options -d "$OUT/core" src/uz/pult/PultCore.java test/PultCoreTest.java
SIG=$(python3 -c "import sys;sys.path.insert(0,'../server');import pult;print(pult.sign('5829','9f1c','xabar',\"Salom o'rtoq\"))")
java -cp "$OUT/core" PultCoreTest 5829 9f1c xabar "Salom o'rtoq" "$SIG"

echo "== 2) MIDlet oqimi: Internet, Bluetooth, SMS, Avto, brauzer (soxta lcdui/bt/sms + haqiqiy server)"
javac -nowarn -Xlint:-options -d "$OUT/flow" $(find test/fake -name '*.java') src/uz/pult/*.java test/MidletFlowTest.java test/BtBridgeSim.java test/WebCanvasTest.java
java -Djava.awt.headless=true -cp "$OUT/flow" WebCanvasTest
PORT=$(python3 -c "import socket;s=socket.socket();s.bind(('127.0.0.1',0));print(s.getsockname()[1])")
PY=$(command -v python3)
cat > "$OUT/test.json" <<EOF
{"pin": "qwerty77", "port": $PORT, "host": "127.0.0.1", "commands": {
 "salom": {"title": "Salom", "group": "Sinov", "run": ["$PY", "-c", "print('salom dunyo')"]},
 "echo":  {"title": "Echo", "group": "Sinov", "arg": true, "variants": ["Tanlangan 1", "Tanlangan 2"], "run": ["$PY", "-c", "import sys;print(sys.argv[1])", "{arg}"]},
 "matn":  {"title": "Matn", "group": "Sinov", "arg": true, "run": ["$PY", "-c", "import sys;print(sys.argv[1])", "{arg}"]},
 "kod3":  {"title": "Kod3", "group": "Sinov", "run": ["$PY", "-c", "import sys;sys.exit(3)"]},
 "sekin": {"title": "Sekin", "group": "Sinov", "timeout": 10, "run": ["$PY", "-c", "import time;time.sleep(1.5);print('kech')"]},
 "ekran": {"title": "Ekranni o'qish", "group": "Ekran", "run": ["$PY", "$ROOT/test/fake_screen.py", "ekran"]},
 "ekran_rasm": {"title": "Ekran rasmi", "group": "Ekran", "run": ["$PY", "$ROOT/test/fake_screen.py", "ekran_rasm"]},
 "bos": {"title": "Bosish", "group": "Ekran", "arg": true, "run": ["$PY", "$ROOT/test/fake_screen.py", "bos", "{arg}"]},
 "surish": {"title": "Surish", "group": "Ekran", "arg": true, "run": ["$PY", "$ROOT/test/fake_screen.py", "surish", "{arg}"]},
 "yozish": {"title": "Yozish", "group": "Ekran", "arg": true, "run": ["$PY", "$ROOT/test/fake_screen.py", "yozish", "{arg}"]},
 "orqaga": {"title": "Orqaga", "group": "Ekran", "run": ["$PY", "$ROOT/test/fake_screen.py", "orqaga"]},
 "uy": {"title": "Bosh ekran", "group": "Ekran", "run": ["$PY", "$ROOT/test/fake_screen.py", "uy"]},
 "ai": {"title": "AI ga savol", "group": "AI yordamchi", "arg": true, "run": ["$PY", "$ROOT/test/fake_screen.py", "ai", "{arg}"]},
 "ai_yangi": {"title": "AI yangi", "group": "AI yordamchi", "run": ["$PY", "$ROOT/test/fake_screen.py", "ai_yangi"]},
 "xabarlar": {"title": "Kelgan xabarlar", "group": "Xabarlar", "run": ["$PY", "$ROOT/test/fake_screen.py", "xabarlar"]},
 "xabar_och": {"title": "Ochish", "group": "Xabarlar", "arg": true, "run": ["$PY", "$ROOT/test/fake_screen.py", "xabar_och", "{arg}"]},
 "xabar_javob": {"title": "Javob", "group": "Xabarlar", "arg": true, "run": ["$PY", "$ROOT/test/fake_screen.py", "xabar_javob", "{arg}"]},
 "jonli": {"title": "Jonli pult", "group": "~", "arg": true, "run": ["$PY", "$ROOT/test/fake_screen.py", "jonli", "{arg}"]},
 "musiqa_pult": {"title": "Musiqa pulti", "group": "~", "arg": true, "run": ["$PY", "$ROOT/test/fake_screen.py", "musiqa_pult", "{arg}"]},
 "kuzat": {"title": "Kuzatuv", "group": "~", "arg": true, "run": ["$PY", "$ROOT/test/fake_screen.py", "kuzat", "{arg}"]},
 "xabar_matn": {"title": "Xabar matni", "group": "~", "arg": true, "run": ["$PY", "$ROOT/test/fake_screen.py", "xabar_matn", "{arg}"]},
 "ai_javob": {"title": "AI javob", "group": "~", "arg": true, "run": ["$PY", "$ROOT/test/fake_screen.py", "ai_javob", "{arg}"]},
 "kamera": {"title": "Kamera", "group": "Kamera va joy", "arg": true, "variants": ["orqa", "old"], "run": ["$PY", "$ROOT/test/fake_screen.py", "kamera", "{arg}"]},
 "aqlli": {"title": "Aqlli buyruq", "group": "AI yordamchi", "arg": true, "variants": ["Fonarni yoq"], "run": ["$PY", "$ROOT/test/fake_screen.py", "aqlli", "{arg}"]},
 "brauzer": {"title": "Internet", "group": "~", "tool": "web", "arg": true, "variants": ["sinov.uz", "kun.uz"]}
}}
EOF
python3 test/web_server.py "$OUT/test.json" > "$OUT/server.log" 2>&1 &
SPID=$!
trap 'kill $SPID 2>/dev/null' EXIT
i=0
until python3 -c "import urllib.request;urllib.request.urlopen('http://127.0.0.1:$PORT/api/ping',timeout=1)" 2>/dev/null; do
  i=$((i+1)); [ $i -gt 50 ] && { echo "server ishga tushmadi"; cat "$OUT/server.log"; exit 1; }
  sleep 0.1
done
SMS1=$(python3 -c "import hashlib;print('NP1 1 salom '+hashlib.sha1(b'qwerty77|sms|1|salom|').hexdigest()[:12])")
java -Djava.awt.headless=true -Drasmlar="${RASMLAR:-}" -cp "$OUT/flow" MidletFlowTest "$PORT" qwerty77 "$SMS1"
