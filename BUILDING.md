# Building FreeWave 64

FreeWave is written in Kotlin and built by one shell script, `build.sh`. The
project does not use Gradle, so it cannot be built from Android Studio's Run
button.

## Requirements

- Linux. The script uses GNU tools. CI runs on Ubuntu.
- JDK 17, which provides `java` and `keytool`.
- Python 3, `curl` and `unzip`.
- The Android SDK with platform 35 and build tools 36.0.0. Set `ANDROID_HOME`
  to the SDK directory.

With the SDK command-line tools installed, this adds the two SDK packages:

```bash
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-35" "build-tools;36.0.0"
```

You do not need to install Kotlin. The first build downloads the pinned Kotlin
compiler from GitHub, the Vosk and JNA libraries and JaCoCo from Maven Central,
and the English speech model from alphacephei.com. The script verifies each
download against a SHA-256 hash and keeps it in `build/deps/`.

## Build a debug APK

Create a debug key once, if you do not already have one:

```bash
mkdir -p ~/.android
keytool -genkeypair -keystore ~/.android/debug.keystore -storepass android \
  -keypass android -alias androiddebugkey -keyalg RSA -validity 3650 \
  -dname "CN=FreeWave local build"
```

Then build from the checkout:

```bash
bash build.sh
```

The signed APK is `build/FreeWave64.apk`. Two optional variables change the
identity of the copy:

| Variable | Effect |
| --- | --- |
| `FREEWAVE_APP_ID` | Android app ID, for example `com.jamie.freewave64`. `auto` picks a random one. The default is `uk.gleissner.webstarter`. |
| `FREEWAVE_APP_NAME` | Name shown in the launcher, up to 32 characters. |

The build writes the app ID it used to `build/app-id.txt`.

## Install and update

```bash
adb install -r build/FreeWave64.apk
```

Android updates an installed app only if the new APK has the same app ID and
signing key, and its version is not older. Release APKs, local debug builds and
CI debug builds use different keys. To switch between them, export your
shortcuts, uninstall the old copy and then install the new one. Uninstalling
deletes that copy's shortcuts, bookmarks, tabs and downloaded speech models.

```bash
adb uninstall uk.gleissner.webstarter
```

To keep both copies, build with a different `FREEWAVE_APP_ID` instead.

## Tests

`build.sh` runs the Kotlin logic tests and then checks the contents of the APK.
The coverage report is written to `build/coverage.xml`. It covers the shortcut
parser, voice command routing and video URL logic. Handset and browser UI
checks are separate.

The video viewer in `docs/` has its own tests, which need Node.js:

```bash
node --test tests/watch.test.cjs
```

## Source layout

| Path | Contents |
| --- | --- |
| `app/src/main/kotlin/…/webstarter/` | `Main.kt`, the single activity |
| `…/browser/` | Tab WebViews, address handling, downloads, read-aloud |
| `…/shortcuts/` | Shortcut parsing and storage |
| `…/ui/` | Start page, error panel, dialogs and shared widgets |
| `…/update/` | In-app updates |
| `…/video/` | Video links and the viewer URL |
| `…/voice/` | Offline speech recognition and spoken commands |
| `app/src/main/` | Android manifest, resources and bundled assets |
| `app/src/test/kotlin/` | Kotlin logic tests |
| `scripts/` | APK packaging and verification |
| `docs/` | Homepage and video viewer, published with GitHub Pages |
| `tests/` | Tests for the video viewer |

## CI builds

GitHub Actions runs `build.sh` on pushes, pull requests and manual runs.
Download the debug APK from the artifacts of the run. Each run signs it with a
new temporary key, so it cannot update a copy installed from an earlier run.

## Release signing

To release, set `versionName` and increase `versionCode` in
`app/src/main/AndroidManifest.xml`, then push a tag matching the version name,
such as `v1.15`. The workflow publishes the APK and its checksum in GitHub
Releases. It requires the `FREEWAVE_KEYSTORE_BASE64`,
`FREEWAVE_STORE_PASSWORD` and `FREEWAVE_KEY_PASSWORD` secrets and the
`FREEWAVE_KEY_ALIAS` variable. Keep a backup of the release key and passwords
outside GitHub, and keep all private keys out of the repository.

To sign a local build with your own release key, set `FREEWAVE_KEYSTORE` to the
keystore file and set `FREEWAVE_KEY_ALIAS`, `FREEWAVE_STORE_PASSWORD` and
`FREEWAVE_KEY_PASSWORD`.

The APK archive uses fixed timestamps and entry order. Byte-for-byte identical
rebuilds also need identical tools, inputs and signing key.
