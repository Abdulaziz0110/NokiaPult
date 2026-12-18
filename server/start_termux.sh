#!/data/data/com.termux/files/usr/bin/sh
# Termux: NokiaPult server + ngrok (Android telefonni boshqarish uchun)
cd "$(dirname "$0")"
# Oldin ishga tushirilganlarini to'xtatamiz ("Address already in use" bo'lmasligi uchun)
pkill -f "pult.py pult-termux.json" 2>/dev/null
pkill -f "ngrok http" 2>/dev/null
sleep 1
if [ -f ngrok_domen.txt ]; then
  DOMEN=$(head -n 1 ngrok_domen.txt | tr -d '\r\n ')
  if command -v ngrok >/dev/null 2>&1; then
    # Google Play dagi Termux da ngrok faqat termux-chroot orqali ishlaydi
    if command -v termux-chroot >/dev/null 2>&1; then
      termux-chroot ngrok http 8080 --url "http://$DOMEN" --log stdout > ngrok.log 2>&1 &
    else
      ngrok http 8080 --url "http://$DOMEN" --log stdout > ngrok.log 2>&1 &
    fi
    echo "ngrok ishga tushdi. Nokia ilovasiga: $DOMEN"
  else
    echo "ngrok topilmadi - README dagi Termux bo'limiga qarang"
  fi
fi
command -v termux-wake-lock >/dev/null 2>&1 && termux-wake-lock
exec python pult.py pult-termux.json
