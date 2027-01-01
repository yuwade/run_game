#!/bin/bash
# Offline packaging with JDK 17 and Google's platform + build-tools archives.
set -eu
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$PWD/.tools/jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"
bt="${ANDROID_BUILD_TOOLS:-$PWD/.tools/bt/android-15}"
sdk="${ANDROID_JAR:-$PWD/.tools/platform/android-35/android.jar}"
# Keep offline and Gradle version numbers identical.
version_code=$(awk '$1=="versionCode" {print $2}' app/build.gradle)
version_name=$(awk '$1=="versionName" {print $2}' app/build.gradle | tr -d "'\"")
[[ "$version_code" =~ ^[1-9][0-9]*$ && "$version_name" =~ ^[0-9]+([.][0-9]+)+$ ]] || { echo "Check app/build.gradle version" >&2; exit 1; }
out="$PWD/build/local"
key="$PWD/.local/cloudhop.jks"
mkdir -p "$out" .local
rm -rf "$out/classes" "$out/dex" "$out/lib"
mkdir -p "$out/classes" "$out/dex"
cp -R app/src/main/jniLibs "$out/lib"
"$bt/aapt2" compile --dir app/src/main/res -o "$out/res.zip"
sed 's/<manifest /<manifest package="com.cloudhop.game" /' app/src/main/AndroidManifest.xml > "$out/AndroidManifest.xml"
"$bt/aapt2" link -I "$sdk" -o "$out/raw.apk" --manifest "$out/AndroidManifest.xml" \
    --rename-manifest-package com.cloudhop.game --min-sdk-version 26 --target-sdk-version 34 --version-code "$version_code" --version-name "$version_name" \
    -A app/src/main/assets -0 wav -0 tflite -0 ogg "$out/res.zip"
javac -encoding UTF-8 --release 8 -classpath "$sdk:app/libs/*" -d "$out/classes" $(find app/src/main/java -name '*.java')
jar cf "$out/app.jar" -C "$out/classes" .
"$bt/d8" --min-api 26 --lib "$sdk" --output "$out/dex" "$out/app.jar" app/libs/*.jar
(cd "$out"; zip -qjr raw.apk dex/*.dex; zip -qr raw.apk lib)
"$bt/zipalign" -f 4 "$out/raw.apk" "$out/aligned.apk"
umask 077
pass="$PWD/.local/cloudhop.pass"
if [ ! -f "$key" ]; then
  if [ ! -s "$pass" ]; then
    openssl rand -hex 24 > "$pass"
  fi
  keytool -genkeypair -keystore "$key" -alias cloudhop -storepass:file "$pass" -keypass:file "$pass" -dname "CN=CloudHop Local" -keyalg RSA -keysize 2048 -validity 10000
fi
[ -s "$pass" ] || { echo "Missing local signing password file" >&2; exit 1; }
"$bt/apksigner" sign --ks "$key" --ks-pass "file:$pass" --out build/CloudHop.apk "$out/aligned.apk"
"$bt/apksigner" verify build/CloudHop.apk
ls -lh build/CloudHop.apk
