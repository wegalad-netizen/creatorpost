#!/usr/bin/env bash
# Builds CreatorPost.apk without Gradle:
#   aapt2 -> kotlinc -> javac (R class) -> d8 -> package -> zipalign -> apksigner
set -euo pipefail

PROJ="$(cd "$(dirname "$0")" && pwd)"
SDK="${SDK:-/tmp/opencode}"
ANDROID_JAR="$SDK/sdk-platform/android-34/android.jar"
D8="$SDK/sdk-bt37/android-37.0/lib/d8.jar"
KOTLINC="$SDK/kotlinc/bin/kotlinc"
STDLIB="$SDK/kotlinc/lib/kotlin-stdlib.jar"
BUILD="$PROJ/build"
OUT="$PROJ/CreatorPost.apk"

[ -f "$ANDROID_JAR" ] || { echo "missing $ANDROID_JAR"; exit 1; }
[ -f "$D8" ] || { echo "missing $D8"; exit 1; }
[ -x "$KOTLINC" ] || { echo "missing $KOTLINC"; exit 1; }
[ -f "$STDLIB" ] || { echo "missing $STDLIB"; exit 1; }

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/rclasses" "$BUILD/dex"

echo "==> aapt2 compile"
aapt2 compile --dir "$PROJ/res" -o "$BUILD/res.zip"

echo "==> aapt2 link"
aapt2 link -o "$BUILD/base.apk" \
    -I "$ANDROID_JAR" \
    --manifest "$PROJ/AndroidManifest.xml" \
    --java "$BUILD/gen" \
    --min-sdk-version 26 \
    --target-sdk-version 34 \
    --version-code 14 \
    --version-name "5.0" \
    "$BUILD/res.zip"

echo "==> kotlinc"
"$KOTLINC" -classpath "$ANDROID_JAR" -d "$BUILD/classes" -nowarn \
    $(find "$PROJ/src" -name '*.kt') "$BUILD/gen/com/creatorpost/R.java"

echo "==> javac (R)"
javac --release 8 -Xlint:-options -cp "$ANDROID_JAR:$BUILD/classes" \
    -d "$BUILD/rclasses" "$BUILD/gen/com/creatorpost/R.java"

echo "==> d8"
java -cp "$D8" com.android.tools.r8.D8 --release --min-api 26 --lib "$ANDROID_JAR" \
    --output "$BUILD/dex" \
    $(find "$BUILD/classes" "$BUILD/rclasses" -name '*.class') \
    "$STDLIB"

echo "==> package classes.dex"
cp "$BUILD/base.apk" "$BUILD/unsigned.apk"
python3 - "$BUILD/unsigned.apk" "$BUILD/dex/classes.dex" <<'EOF'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, 'a', zipfile.ZIP_DEFLATED) as z:
    z.write(dex, 'classes.dex')
EOF

echo "==> sign"
KS="$PROJ/debug.keystore"
if [ ! -f "$KS" ]; then
    keytool -genkeypair -keystore "$KS" -storepass android -keypass android \
        -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US"
fi

zipalign -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"
apksigner sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
    --out "$OUT" "$BUILD/aligned.apk"
apksigner verify --print-certs "$OUT" >/dev/null && echo "==> verified"

echo "Built: $OUT"
ls -lh "$OUT"
