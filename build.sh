#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-}"
platform="${PLATFORM:-$sdk/platforms/android-34/android.jar}"
bt="${BUILD_TOOLS:-$sdk/build-tools/34.0.0}"
out=build
mkdir -p "$out"/{classes,tests,dex}
tink="$out/tink-android-1.16.0.jar"
if [[ ! -f "$tink" ]]; then
  curl --retry 3 -fsSL https://repo.maven.apache.org/maven2/com/google/crypto/tink/tink-android/1.16.0/tink-android-1.16.0.jar -o "$tink"
fi
echo "67f015a5b046aa9dca7673c1a0cf6b0fc6ed3532737e3db7ef6cc3da46126da8  $tink" | sha256sum --check
compiler=(javac -source 8 -target 8 -encoding UTF-8)
if [[ -n "${ECJ_JAR:-}" ]]; then compiler=(java -jar "$ECJ_JAR" -8 -encoding UTF-8 -proc:none); fi
"${compiler[@]}" -cp "$platform:$tink" -d "$out/classes" src/dev/folderseal/*.java
"${compiler[@]}" -cp "$out/classes:$tink" -d "$out/tests" tests/RoundTrip.java
java -cp "$out/tests:$out/classes:$tink" dev.folderseal.RoundTrip
(cd "$out/classes" && zip -q -r -FS ../classes.jar .)
dexer=("$bt/d8")
if [[ -n "${D8_JAR:-}" ]]; then dexer=(java -cp "$D8_JAR" com.android.tools.r8.D8); fi
"${dexer[@]}" --min-api 28 --lib "$platform" --output "$out/dex" "$out/classes.jar" "$tink"
"$bt/aapt" package -f -M AndroidManifest.xml -I "$platform" -F "$out/base.apk"
(cd "$out/dex" && zip -q -0 ../base.apk classes*.dex)
"$bt/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
if [[ ! -e "$out/build-key.p12" ]]; then
  keytool -genkeypair -storetype PKCS12 -keystore "$out/build-key.p12" -alias folderseal -keyalg RSA -keysize 3072 -validity 3650 -dname "CN=FolderSeal local build" -storepass android -keypass android
fi
"$bt/apksigner" sign --ks "$out/build-key.p12" --ks-pass pass:android --out "$out/FolderSeal.apk" "$out/aligned.apk"
"$bt/apksigner" verify "$out/FolderSeal.apk"
