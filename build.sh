#!/bin/bash
set -eu
cd "$(dirname "$0")"
export PATH="$ANDROID_HOME/build-tools/35.0.0:$PATH"
jar="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p build/classes build/tests
javac --release 8 -d build/tests Sites.java CheckSites.java
java -ea -cp build/tests uk.gleissner.webstarter.CheckSites assets/sites.txt
cd build
javac --release 8 -cp "$jar" -d classes ../Main.java ../Sites.java
d8 --lib "$jar" --min-api 26 classes/uk/gleissner/webstarter/*.class
aapt package -S ../res -A ../assets -f -M ../AndroidManifest.xml -I "$jar" -F unsigned.apk
aapt add unsigned.apk classes.dex
zipalign -f 4 unsigned.apk aligned.apk
apksigner sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out FreeWave64.apk aligned.apk
apksigner verify FreeWave64.apk
