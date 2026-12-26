#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${PICO_JAVA_HOME:-$PWD/tools/java/usr/lib/jvm/java-17-openjdk-amd64}"
export PATH="$JAVA_HOME/bin:$PATH"
PICO_BUILD_TOOLS="${PICO_BUILD_TOOLS:-$PWD/tools/sdk/android-14}"
PICO_ANDROID_JAR="${PICO_ANDROID_JAR:-$PWD/tools/sdk/android-10/android.jar}"
rm -rf build/classes build/dex
mkdir -p build/classes build/dex dist tools
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$PICO_ANDROID_JAR:$PICO_BUILD_TOOLS/core-lambda-stubs.jar" -d build/classes src/ru/local/picotuner/*.java
"$PICO_BUILD_TOOLS/d8" --lib "$PICO_ANDROID_JAR" --min-api 26 --output build/dex build/classes/ru/local/picotuner/*.class
"$PICO_BUILD_TOOLS/aapt" package -f -M AndroidManifest.xml -I "$PICO_ANDROID_JAR" -A assets -S res -F build/unsigned.apk
python3 - <<'PY'
from zipfile import ZipFile
with ZipFile('build/unsigned.apk', 'a') as z:
    z.write('build/dex/classes.dex', 'classes.dex')
PY
"$PICO_BUILD_TOOLS/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [ ! -f tools/signing.p12 ]; then
  keytool -genkeypair -keystore tools/signing.p12 -storetype PKCS12 -storepass pico-local-build -keypass pico-local-build -alias pico -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=PICO Tuner Local Build'
fi
"$PICO_BUILD_TOOLS/apksigner" sign --ks tools/signing.p12 --ks-pass pass:pico-local-build --out dist/PICO-Tuner.apk build/aligned.apk
"$PICO_BUILD_TOOLS/apksigner" verify --verbose dist/PICO-Tuner.apk
