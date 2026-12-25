#!/bin/bash
# Arma firebase/public (página web con ícono) a partir de dist/
set -euo pipefail; cd "$(dirname "$0")"; ./build-web.sh; mkdir -p firebase/public; cp dist/* firebase/public/
cat > firebase/public/manifest.json <<'J'
{"name":"Verdy","short_name":"Verdy","start_url":"./","display":"standalone","background_color":"#d5f0dc","theme_color":"#d5f0dc","icons":[{"src":"icon.png","sizes":"512x512","type":"image/png"}]}
J
sed -i 's#<title>#<link rel="manifest" href="manifest.json"><link rel="icon" href="icon.png"><link rel="apple-touch-icon" href="icon.png"><meta name="apple-mobile-web-app-title" content="Verdy"><meta name="theme-color" content="\#d5f0dc"><title>#' firebase/public/index.html
