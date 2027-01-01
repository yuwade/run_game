#!/bin/bash
# Test Android navigation logic and ensure the universal manifest can launch on a TV.
set -eu
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$PWD/.tools/jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"
bt="${ANDROID_BUILD_TOOLS:-$PWD/.tools/bt/android-15}"
sdk="${ANDROID_JAR:-$PWD/.tools/platform/android-35/android.jar}"
./build.sh
javac --release 8 -encoding UTF-8 -cp "build/local/app.jar:$sdk" -d build/local tests/TvRemoteTest.java
java -cp "build/local:build/local/app.jar:$sdk" com.cloudhop.game.TvRemoteTest
"$bt/aapt2" dump badging build/CloudHop.apk > build/local/badging.txt
grep -F "leanback-launchable-activity: name='com.cloudhop.game.TvActivity'" build/local/badging.txt
grep -F "launchable-activity: name='com.cloudhop.game.MainActivity'" build/local/badging.txt
for feature in android.hardware.sensor.accelerometer android.hardware.touchscreen android.hardware.wifi android.hardware.camera android.hardware.screen.portrait android.software.leanback; do
  grep -Fq "uses-feature-not-required: name='$feature'" build/local/badging.txt
done
"$bt/aapt2" dump xmltree build/CloudHop.apk --file AndroidManifest.xml > build/local/manifest.txt
grep -Fq 'android.permission.REQUEST_INSTALL_PACKAGES' build/local/manifest.txt
grep -Fq 'com.cloudhop.game.updates' build/local/manifest.txt
grep -Fq 'RaceActivity' build/local/manifest.txt
# Both launchers inherit the same name. Verify the title and adaptive icon
# survived the offline APK build, including Android 13 themed icons.
grep -Fxq "application-label:'跃动狐岛'" build/local/badging.txt
unzip -p build/CloudHop.apk assets/logo.png | cmp - app/src/main/assets/logo.png
unzip -Z1 build/CloudHop.apk > build/local/apk-files.txt
for variant in v26 v33; do
  entry="res/mipmap-anydpi-$variant/ic_launcher.xml"
  "$bt/aapt2" dump xmltree build/CloudHop.apk --file "$entry" > "build/local/icon-$variant.txt"
  grep -Fq 'E: foreground' "build/local/icon-$variant.txt"
  grep -Fq 'E: background' "build/local/icon-$variant.txt"
done
grep -Fq 'E: monochrome' build/local/icon-v33.txt
grep -Fq 'res/drawable-xhdpi-v4/tv_banner.png' build/local/apk-files.txt
grep -A4 'com.cloudhop.game.CameraActivity' build/local/manifest.txt | grep -Eq 'screenOrientation.*=10$'
if grep -Fq 'PortraitActivity' build/local/manifest.txt; then exit 1; fi
if unzip -Z1 build/CloudHop.apk | grep -Fxq 'assets/trail.png'; then exit 1; fi
# Verify the pose artwork and each layer used by the phone and TV renderer.
for atlas in coach coach_extra coach_step scenery path ridges flowers; do
  unzip -p build/CloudHop.apk "assets/$atlas.png" | cmp - "app/src/main/assets/$atlas.png"
done
for atlas in lagoon lagoon_floor tidepool caldera basalt cinders aurora floe tundra nebula orbit stardust \
             pitcrew circuit rush_title preview_grass preview_sea preview_volcano preview_polar preview_galaxy; do
  unzip -p build/CloudHop.apk "assets/$atlas.webp" | cmp - "app/src/main/assets/$atlas.webp"
done
# Startup cues must be present and immediately usable by SoundPool.
for cue in count start jump duck score crash end vroom slam cheer; do
  unzip -lv build/CloudHop.apk | grep -Eq "Stored .*assets/sfx/$cue[.]wav$"
  unzip -p build/CloudHop.apk "assets/sfx/$cue.wav" | cmp - "app/src/main/assets/sfx/$cue.wav"
done
# AssetFileDescriptor requires an uncompressed entry for MediaPlayer.
for track in meadow sprint; do
  unzip -lv build/CloudHop.apk | grep -E "Stored .*assets/music/$track[.]ogg$"
  unzip -p build/CloudHop.apk "assets/music/$track.ogg" | cmp - "app/src/main/assets/music/$track.ogg"
done
"$bt/aapt2" dump xmltree build/CloudHop.apk --file res/xml/shortcuts.xml > build/local/shortcuts.txt
grep -Fq 'com.cloudhop.game.CLASSIC' build/local/shortcuts.txt
echo "Mobile and TV launchers, optional features, landscape route, classic shortcut, scenery, coach artwork, countdown cues, effects and music verified"
