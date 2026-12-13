#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

tools=${B216_BUILD_TOOLS:-build/tools/android-14}
platform=${ANDROID_JAR:-build/tools/android-34/android.jar}
xposed=${XPOSED_API:-build/tools/api-82.jar}
keys=${B216_KEY_DIR:-"$HOME/.local/share/b216widgets"}
src=app/src/main
version=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' "$src/AndroidManifest.xml")
mkdir -p build
work=$(mktemp -d build/tmp.XXXXXXXX)
trap 'rm -rf -- "$work"' EXIT
mkdir "$work/classes" "$work/dex"
javac --release 11 -encoding UTF-8 -cp "$platform:$xposed" -d "$work/classes" \
    "$src/java/ru/wancheez/b216widgets/"*.java
"$tools/d8" --min-api 34 --lib "$platform" --classpath "$xposed" \
    --output "$work/dex" "$work/classes/ru/wancheez/b216widgets/"*.class
"$tools/aapt" package -I "$platform" -M "$src/AndroidManifest.xml" \
    -A "$src/assets" -S "$src/res" -F "$work/module.apk"
jar ufM "$work/module.apk" -C "$work/dex" .
"$tools/zipalign" 4 "$work/module.apk" "$work/aligned.apk"
"$tools/apksigner" sign --ks "$keys/release.p12" --ks-key-alias b216widgets \
    --ks-pass "file:$keys/password" --out "$work/signed.apk" "$work/aligned.apk"
"$tools/apksigner" verify --print-certs "$work/signed.apk"
"$tools/zipalign" -c 4 "$work/signed.apk"
mv "$work/signed.apk" "build/QWidgets-$version.apk"
