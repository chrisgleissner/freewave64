# Building FreeWave 64

## Build

Install JDK 17, Python 3, curl, and the Android SDK. Set `ANDROID_HOME`
to the SDK directory and install Android platform 35 and build tools 36.0.0
using Android Studio's SDK Manager. Run `bash build.sh` from the checkout.
For a first local debug build, create a debug key if you do not already have one.

```bash
mkdir -p ~/.android
keytool -genkeypair -keystore ~/.android/debug.keystore -storepass android \
  -keypass android -alias androiddebugkey -keyalg RSA -validity 3650 \
  -dname "CN=FreeWave local build"
FREEWAVE_APP_ID=com.jamie.freewave64 bash build.sh
```

Keep the generated key to update your copy later. Omit `FREEWAVE_APP_ID`
to use the standard FreeWave 64 ID.
The build fetches a pinned Kotlin compiler and validates the shortcuts and verifies the signed build/FreeWave64.apk.
GitHub Actions runs the same build on pushes, pull requests and manual runs.
Download the versioned debug artifact from the run summary.

CI generates a temporary debug key each run. Use a consistent local key for
updates that preserve data. An APK with a different signing key cannot update
an installed copy. Keep private keys outside the repository.

## Release signing

Push a tag matching the manifest version, such as `v1.7`, to publish an APK
and checksum in GitHub Releases. The tag workflow requires the
`FREEWAVE_KEYSTORE_BASE64`, `FREEWAVE_STORE_PASSWORD` and
`FREEWAVE_KEY_PASSWORD` secrets and the `FREEWAVE_KEY_ALIAS` variable.
Keep a backup of the release key and passwords outside GitHub. Run Python 3
and curl alongside the Android tools for local builds. Native dependencies
are fetched from Maven Central and verified against pinned SHA-256 hashes.
The APK archive uses fixed timestamps and entry order. Repeated builds need
identical tools, inputs and signing key for byte-for-byte comparison.

Release APKs use a dedicated key. Existing debug installs must keep using their
original signing key to retain app data across an update. Export shortcuts before
moving to a separately signed install.

Every APK build runs Kotlin tests and checks the APK contents. The coverage
report is written to `build/coverage.xml`. It measures the shortcut parser,
voice command routing and video URL logic. Handset and browser UI checks
are separate.
