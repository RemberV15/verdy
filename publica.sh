#!/bin/bash
# Prepara la página de descargas en docs/: ./publica.sh <versión> <apk> <exe> "Qué cambió en pantalla" ["Detalle técnico, solo para quien administra" ...]
set -euo pipefail; D="$(cd "$(dirname "$0")" && pwd)/docs"; V=$1; F="Verdy-1.$V.apk"; W="Verdy-1.$V.exe"; [ -f "$2" ] && [ -f "$3" ]; rm -f "$D"/Verdy-*.apk "$D"/Verdy-*.exe; cp "$2" "$D/$F"; cp "$3" "$D/$W"
python3 - "$D" "$V" "$F" "$W" "${@:4}" <<'P'
import sys,json,hashlib,os
d,v,f,w,t,*tec=sys.argv[1:];b,e=(open(os.path.join(d,x),'rb').read() for x in (f,w));H=lambda x:hashlib.sha256(x).hexdigest()
json.dump({'vc':int(v),'v':'1.'+v,'f':f,'sz':len(b),'sha':H(b),'txt':t,'tec':tec,'win':{'f':w,'sz':len(e),'sha':H(e)}},open(os.path.join(d,'version.json'),'w'),ensure_ascii=False,indent=1)
P
