@echo off
chcp 65001 >nul
cd /d "%~dp0"
title NokiaPult server
where python >nul 2>nul || (echo Python topilmadi. python.org dan o'rnating ^(Add to PATH belgisi bilan^). & pause & exit /b 1)
if exist ngrok_domen.txt (
  set /p DOMEN=<ngrok_domen.txt
)
if defined DOMEN (
  where ngrok >nul 2>nul && start "ngrok" ngrok http 8080 --url http://%DOMEN%
  echo Nokia ilovasiga yoziladigan manzil: %DOMEN%
) else (
  echo ngrok_domen.txt yo'q - faqat lokal tarmoqda ishlaydi. README ga qarang.
)
python pult.py pult.json
pause
