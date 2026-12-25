#!/bin/bash
# Arma la app con Firebase en dist/ (la usan la web y el APK)
set -euo pipefail; cd "$(dirname "$0")"; rm -rf dist; mkdir dist
sed 's#<!--FB-->#<script src="config.js"></script><script src="fb.js"></script>#' web/index.html > dist/index.html
cp firebase/config.js firebase/fb.js web/pdf.js web/ocr.js web/ocrw.js web/spa.bin dist/
