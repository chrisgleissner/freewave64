#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
export PATH="$ANDROID_HOME/build-tools/36.0.0:$PATH"
jar="$ANDROID_HOME/platforms/android-35/android.jar"
rm -rf build/classes build/dex build/source build/tests
mkdir -p build/classes build/tests build/deps build/dex build/source
main=app/src/main
sources="$main/kotlin"
app_id="${FREEWAVE_APP_ID:-uk.gleissner.webstarter}"
if [[ "$app_id" == auto ]]; then
    app_id="$(python3 -c 'import secrets; print("app.local.a" + secrets.token_hex(12))')"
fi
if [[ ! "$app_id" =~ ^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$ || ${#app_id} -gt 150 ]]; then
    echo "Use a dotted Android app ID such as com.example.freewave64" >&2
    exit 2
fi
printf '%s\n' "$app_id" > build/app-id.txt
printf 'Android app ID: %s\n' "$app_id"
app_label="FreeWave 64"
if [[ "$app_id" =~ ^app\.local\.a[0-9a-f]{24}$ ]]; then
    app_label+=" ${app_id: -6}"
fi
if [[ -n "${FREEWAVE_APP_NAME:-}" ]]; then
    name_pattern='^[[:alnum:]][[:alnum:] ._-]{0,31}$'
    if [[ ! "$FREEWAVE_APP_NAME" =~ $name_pattern ]]; then
        echo "App name must have up to 32 letters, numbers, spaces, dots, underscores or hyphens" >&2
        exit 2
    fi
    app_label="$FREEWAVE_APP_NAME"
fi
sed -e "s/package=\"uk.gleissner.webstarter\"/package=\"$app_id\"/" \
    -e "s/android:label=\"FreeWave 64\"/android:label=\"$app_label\"/" \
    -e "s/android:authorities=\"uk.gleissner.webstarter.updates\"/android:authorities=\"$app_id.updates\"/" \
    "$main/AndroidManifest.xml" > build/AndroidManifest.xml
while IFS= read -r -d '' source; do
    target="build/source/${source#"$sources"/}"
    mkdir -p "${target%/*}"
    sed -E "s/^(package|import) uk\.gleissner\.webstarter/\1 $app_id/" "$source" > "$target"
done < <(find "$sources" -name '*.kt' -print0)

fetch_checked() {
    local url=$1 checksum=$2 target="build/deps/${1##*/}"
    if [[ ! -f "$target" ]] || ! printf '%s  %s\n' "$checksum" "$target" | sha256sum --check --status; then
        if ! curl --fail --silent --show-error --location --retry 3 --retry-delay 2 "$url" --output "$target.tmp"; then
            case "$url" in
                https://repo.maven.apache.org/maven2/*)
                    local mirror="https://maven-central.storage-download.googleapis.com/maven2/${url#*/maven2/}"
                    curl --fail --silent --show-error --location --retry 3 "$mirror" --output "$target.tmp"
                    ;;
                *) return 1 ;;
            esac
        fi
        printf '%s  %s\n' "$checksum" "$target.tmp" | sha256sum --check --status
        mv "$target.tmp" "$target"
    fi
}

fetch_checked https://github.com/JetBrains/kotlin/releases/download/v2.2.21/kotlin-compiler-2.2.21.zip \
    a623871f1cd9c938946948b70ef9170879f0758043885bbd30c32f024e511714
unzip -q -o build/deps/kotlin-compiler-2.2.21.zip -d build/kotlin
fetch_checked https://repo.maven.apache.org/maven2/org/jacoco/org.jacoco.agent/0.8.14/org.jacoco.agent-0.8.14-runtime.jar \
    3fb76eea65f81bd9415202bab34b6571728841dff1ab8e6bbe81adc2e299face
fetch_checked https://repo.maven.apache.org/maven2/org/jacoco/org.jacoco.cli/0.8.14/org.jacoco.cli-0.8.14-nodeps.jar \
    811c7f8c6b358c5d68a8973cfa867f6892be7a671b697a4b13c4b447e6daf75c
kotlinc=build/kotlin/kotlinc/bin/kotlinc
jvm_stdlib=build/kotlin/kotlinc/lib/kotlin-stdlib.jar
mkdir -p build/tests/classes build/tests/coverage
package="$sources/uk/gleissner/webstarter"
# Only the logic without Android dependencies runs on the build machine.
"$kotlinc" -jvm-target 1.8 "$package/shortcuts/Sites.kt" "$package/voice/VoiceQuery.kt" "$package/video/VideoLinks.kt" \
    app/src/test/kotlin -d build/tests/classes
java -javaagent:build/deps/org.jacoco.agent-0.8.14-runtime.jar=destfile=build/tests/coverage.exec,append=false \
    -cp "$jvm_stdlib:build/tests/classes" uk.gleissner.webstarter.CheckBuildKt "$main/assets/sites.txt"
(cd build/tests/classes && find . -name '*.class' ! -name 'CheckBuildKt*' -exec cp --parents {} ../coverage/ \;)
java -jar build/deps/org.jacoco.cli-0.8.14-nodeps.jar report build/tests/coverage.exec \
    --classfiles build/tests/coverage --sourcefiles "$sources" --xml build/coverage.xml

fetch_checked https://repo.maven.apache.org/maven2/com/alphacephei/vosk-android/0.3.75/vosk-android-0.3.75.aar \
    ab2f8b91ac8051561aa325546b35fed9a68b36b8121bac5c6fb927525c4adfad
fetch_checked https://repo.maven.apache.org/maven2/net/java/dev/jna/jna/5.18.1/jna-5.18.1.aar \
    7f053e3ec99e14dd71259c82c1c8a02738d64a13c31226b2acc170f3060951e0

fetch_checked https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip \
    30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498
for dependency in build/deps/*.aar; do
    unzip -p "$dependency" classes.jar > "${dependency%.aar}.jar"
done
mkdir -p build/apk-assets
rm -rf build/apk-assets/*
cp -R "$main/assets/." build/apk-assets/
cp build/kotlin/kotlinc/license/LICENSE.txt build/apk-assets/licenses/Kotlin.txt
cp build/kotlin/kotlinc/license/NOTICE.txt build/apk-assets/licenses/Kotlin-NOTICE.txt
cp build/deps/vosk-model-small-en-us-0.15.zip build/apk-assets/


cd build
vosk=deps/vosk-android-0.3.75.jar
jna=deps/jna-5.18.1.jar
stdlib=kotlin/kotlinc/lib/kotlin-stdlib.jar
kotlin/kotlinc/bin/kotlinc -jvm-target 1.8 -classpath "$jar:$vosk:$jna" -d classes source
mapfile -t classes < <(find classes -name '*.class')
d8 --lib "$jar" --min-api 26 --output dex "${classes[@]}" "$vosk" "$jna" "$stdlib"
aapt package -S ../app/src/main/res -A apk-assets -f -M AndroidManifest.xml -I "$jar" -F resources.apk
python3 ../scripts/package_apk.py
zipalign -f 4 unsigned.apk aligned.apk
if [[ -n "${FREEWAVE_KEYSTORE:-}" ]]; then
    apksigner sign --ks "$FREEWAVE_KEYSTORE" --ks-key-alias "$FREEWAVE_KEY_ALIAS" \
        --ks-pass env:FREEWAVE_STORE_PASSWORD --key-pass env:FREEWAVE_KEY_PASSWORD \
        --out FreeWave64.apk aligned.apk
else
    apksigner sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out FreeWave64.apk aligned.apk
fi
apksigner verify FreeWave64.apk
python3 ../scripts/check_apk.py
