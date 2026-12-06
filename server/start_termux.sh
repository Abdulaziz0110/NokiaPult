#!/data/data/com.termux/files/usr/bin/sh
# Termux: NokiaPult server + ngrok (Android telefonni boshqarish uchun)
cd "$(dirname "$0")"
if [ -f ngrok_domen.txt ]; then
  DOMEN=$(head -n 1 ngrok_domen.txt | tr -d '\r\n ')
  if command -v ngrok >/dev/null 2>&1; then
    ngrok http 8080 --url "http://$DOMEN" --log stdout > ngrok.log 2>&1 &
    echo "ngrok ishga tushdi. Nokia ilovasiga: $DOMEN"
  else
    echo "ngrok topilmadi - README dagi Termux bo'limiga qarang"
  fi
fi
exec python pult.py pult-termux.json
