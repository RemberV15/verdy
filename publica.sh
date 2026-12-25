#!/bin/bash
# Prepara la página de descargas en docs/: ./publica.sh <versión> <apk> "Qué cambió en pantalla" ["Detalle técnico, solo para quien administra" ...]
set -euo pipefail; D="$(cd "$(dirname "$0")" && pwd)/docs"; V=$1; F="Verdy-1.$V.apk"; rm -f "$D"/Verdy-*.apk; cp "$2" "$D/$F"
python3 - "$D" "$V" "$F" "${@:3}" <<'P'
import sys,json,hashlib,os
d,v,f,t,*tec=sys.argv[1:];b=open(os.path.join(d,f),'rb').read()
json.dump({'vc':int(v),'v':'1.'+v,'f':f,'sz':len(b),'sha':hashlib.sha256(b).hexdigest(),'txt':t,'tec':tec},open(os.path.join(d,'version.json'),'w'),ensure_ascii=False,indent=1)
P
