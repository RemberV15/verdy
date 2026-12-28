#!/bin/bash
# Crea ../Verdy-1.<VC>.exe con el SDK de .NET 8 (sirve en Linux): VC=31 ./construir.sh
set -euo pipefail; cd "$(dirname "$0")"; V=${VC:-31}; ../build-web.sh
rm -f web.zip; (cd ../dist && zip -q -9 -X ../windows/web.zip *)
dotnet build -c Release -v q --nologo -p:VC=$V -o build Verdy.csproj; cp build/Verdy.exe "../Verdy-1.$V.exe"
