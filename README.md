# Verdy

App para organizar tareas, estudio, dinero, familia y pareja. Página web, app de Android y programa de Windows con Firebase.

**Descargar:** https://remberv15.github.io/verdy/

## Qué hay aquí

- `web/`: la app completa en un solo HTML, con la lectura de PDF y de fotos dentro del teléfono.
- `android/`: la app de Android (WebView, avisos, widgets y actualizaciones).
- `windows/`: el programa de Windows (C# con WebView2: ventana, avisos, instalación y actualizaciones).
- `firebase/`: conexión y reglas de Firestore.
- `docs/`: la página de descargas, con el APK, el instalador de Windows y `version.json`.

## Compilar

1. Copia `firebase/config.ejemplo.js` como `firebase/config.js` y pon los datos de tu proyecto.
2. En `firebase/firestore.rules`, cambia `TU_CORREO@ejemplo.com` por el correo de quien administra.
3. Compila `firebase/fb.src.js` a `firebase/fb.js` con esbuild (`--bundle --minify --format=iife`).
4. Pon la contraseña de tu llave en `android/firma.txt` y ejecuta `android/build.sh`.
5. Para Windows, ejecuta `VC=31 windows/construir.sh` con el SDK de .NET 8 (también sirve en Linux).
6. `./publica.sh 31 Verdy-1.31.apk Verdy-1.31.exe "Qué cambió"` deja lista la página de descargas.

La llave de firma y la configuración de Firebase no se incluyen.

## Licencias

© 2026 Rember. Todos los derechos reservados sobre Verdy.

Componentes de otros autores: [pdf.js](https://github.com/mozilla/pdf.js), [Tesseract.js](https://github.com/naptha/tesseract.js) y sus datos de español: Apache 2.0. [WebView2](https://www.nuget.org/packages/Microsoft.Web.WebView2) de Microsoft: BSD de 3 cláusulas.
