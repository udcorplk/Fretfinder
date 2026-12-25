#!/usr/bin/env bash
# Command-line APK build without Gradle (uses aapt, javac, dx, zipalign, apksigner).
# On Ubuntu: sudo apt install aapt apksigner dalvik-exchange android-sdk-platform-23 zipalign openjdk-17-jdk
set -euo pipefail
cd "$(dirname "$0")"

ANDROID_JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
SRC=app/src/main
OUT=build
rm -rf "$OUT" && mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

# Android Studio supplies package/SDK versions from app/build.gradle; add them here for aapt.
MANIFEST="$OUT/AndroidManifest.xml"
sed -e 's#<manifest xmlns:android="http://schemas.android.com/apk/res/android">#<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.fretfinder.app" android:versionCode="41" android:versionName="3.3">\n    <uses-sdk android:minSdkVersion="23" android:targetSdkVersion="36" />#' \
  "$SRC/AndroidManifest.xml" > "$MANIFEST"

echo "1/6 resources"
aapt package -f -m -J "$OUT/gen" -M "$MANIFEST" -S "$SRC/res" -I "$ANDROID_JAR"

echo "2/6 compile"
javac --release 8 -nowarn -Xlint:-options -encoding UTF-8 -classpath "$ANDROID_JAR" -d "$OUT/classes" \
  $(find "$SRC/java" "$OUT/gen" -name '*.java')

echo "3/6 dex"
dalvik-exchange --dex --min-sdk-version=23 --output="$OUT/dex/classes.dex" "$OUT/classes"

echo "4/6 package"
aapt package -f -M "$MANIFEST" -S "$SRC/res" -A "$SRC/assets" -I "$ANDROID_JAR" -F "$OUT/unsigned.apk"
(cd "$OUT/dex" && aapt add ../unsigned.apk classes.dex >/dev/null)

echo "5/6 align"
zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "6/6 sign"
KEYSTORE=${KEYSTORE:-fretfinder.keystore}
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android -alias fretfinder \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Fret Finder" >/dev/null 2>&1
fi
apksigner sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --out FretFinder.apk "$OUT/aligned.apk"
apksigner verify FretFinder.apk && echo "Built FretFinder.apk"
