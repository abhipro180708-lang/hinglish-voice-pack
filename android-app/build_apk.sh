#!/usr/bin/env bash
set -euo pipefail

APP_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$APP_DIR/.." && pwd)"
BUILD_DIR="$APP_DIR/build"
SDK="${ANDROID_HOME:-/opt/android-sdk}"
BT="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-35/android.jar"
KEYSTORE="${KEYSTORE_PATH:-$HOME/.android/texttomyvoice_debug.keystore}"
OUT_APK="$ROOT_DIR/TextToMyVoice.apk"

rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/compiled_res" "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex"

echo "[1/6] Compiling resources with aapt2..."
"$BT/aapt2" compile --dir "$APP_DIR/res" -o "$BUILD_DIR/compiled_res"

echo "[2/6] Linking resources and generating R.java..."
"$BT/aapt2" link \
  -I "$PLATFORM" \
  --manifest "$APP_DIR/AndroidManifest.xml" \
  --java "$BUILD_DIR/gen" \
  -o "$BUILD_DIR/unsigned.apk" \
  "$BUILD_DIR"/compiled_res/*.flat

echo "[3/6] Compiling Java sources..."
javac -source 11 -target 11 \
  -encoding UTF-8 \
  -cp "$PLATFORM" \
  -d "$BUILD_DIR/classes" \
  "$BUILD_DIR"/gen/com/abhipro/texttomyvoice/R.java \
  "$APP_DIR"/src/com/abhipro/texttomyvoice/*.java

echo "[4/6] Converting bytecode to DEX with d8..."
"$BT/d8" \
  --lib "$PLATFORM" \
  --min-api 26 \
  --output "$BUILD_DIR/dex" \
  "$BUILD_DIR"/classes/com/abhipro/texttomyvoice/*.class

echo "[5/6] Adding classes.dex and zipaligning..."
cp "$BUILD_DIR/unsigned.apk" "$BUILD_DIR/with_dex.apk"
(cd "$BUILD_DIR/dex" && zip -q -u "$BUILD_DIR/with_dex.apk" classes.dex)
"$BT/zipalign" -f 4 "$BUILD_DIR/with_dex.apk" "$BUILD_DIR/aligned.apk"

echo "[6/6] Signing APK..."
if [ ! -f "$KEYSTORE" ]; then
  mkdir -p "$(dirname "$KEYSTORE")"
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -alias texttomyvoice \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android \
    -dname "CN=TextToMyVoice, OU=VoicePack, O=HinglishStudio, L=India, S=IN, C=IN" >/dev/null 2>&1
fi

"$BT/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-key-alias texttomyvoice \
  --ks-pass pass:android \
  --key-pass pass:android \
  --out "$OUT_APK" \
  "$BUILD_DIR/aligned.apk"

echo "Verifying APK signature..."
"$BT/apksigner" verify --verbose "$OUT_APK" | head -n 10
echo ""
echo "APK built successfully: $OUT_APK"
ls -lh "$OUT_APK"
