#!/bin/bash
# Uso: SDK_BT=<build-tools> ANDROID_JAR=<android.jar> R8_JAR=<r8 8.7+ de maven.google.com> ./build.sh   (crea ../Verdy-1.<VC>.apk)
set -euo pipefail; cd "$(dirname "$0")"; rm -rf build; mkdir -p build/{assets,cls,gen}
../build-web.sh; cp ../dist/* build/assets/
"$SDK_BT/aapt2" compile --dir res -o build/res.zip
"$SDK_BT/aapt2" link -o build/u.apk -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A build/assets --java build/gen --min-sdk-version 29 --target-sdk-version 34 --version-code "${VC:-24}" --version-name "1.${VC:-24}" build/res.zip
javac -nowarn --release 11 -cp "$ANDROID_JAR" -d build/cls $(find src build/gen -name '*.java')
java -cp "$R8_JAR" com.android.tools.r8.D8 --release --min-api 29 --lib "$ANDROID_JAR" --output build $(find build/cls -name '*.class')
(cd build && zip -q u.apk classes.dex)
"$SDK_BT/zipalign" -f 4 build/u.apk build/a.apk
KS=$(cat firma.txt)  # contraseña de la llave; ni la llave ni este archivo se suben
[ -f nido.jks ] || keytool -genkeypair -keystore nido.jks -storepass "$KS" -alias nido -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Nido" 
"$SDK_BT/apksigner" sign --ks nido.jks --ks-pass "pass:$KS" --out "../Verdy-1.${VC:-24}.apk" build/a.apk
"$SDK_BT/apksigner" verify --verbose "../Verdy-1.${VC:-24}.apk" | head -4
