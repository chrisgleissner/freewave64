# FreeWave 64

A small Android WebView browser with a retro two-column start screen. Tap a
shortcut, enter a URL, or type a search for DuckDuckGo. The toolbar offers
Back, Forward, Reload/Stop, Home, tabs and a menu with bookmarks, history,
zoom and Find. Bookmarks persist locally. Tabs live in memory.

## Choose your waves

Edit [assets/sites.txt](assets/sites.txt) before building. Use UTF-8 with
one label and address per line. Blank lines and # comments are fine.
Use up to 64 entries and 16 KiB. Bare domains use HTTPS.

```text
Lemon64=www.lemon64.com
Wikipedia=en.wikipedia.org
The Guardian=https://www.theguardian.com/international
```

For changes without rebuilding, copy the edited text file to Documents or
Downloads over USB file transfer. In FreeWave 64 select **⋮ → Import shortcuts**
and choose the file. Repeat after editing. The app saves a copy. **Reset
shortcuts** restores the bundled list. This requires a document picker
with access to that folder. Shortcuts use the device's normal network settings.

## Build

Run `bash build.sh` with JDK 17, ANDROID_HOME, Android platform 35, build
tools 35.0.0 and a standard Android debug keystore at ~/.android/debug.keystore.
The build validates the shortcuts and verifies the signed build/FreeWave64.apk.
GitHub Actions runs the same build on pushes, pull requests and manual runs.
Download FreeWave64-debug from the run summary.

CI generates a temporary debug key each run. Use a consistent local key for
updates that preserve data. An APK with a different signing key cannot update
an installed copy. Keep private keys outside the repository.

Voice address entry requires an Android speech recognizer. You can review
the result before navigating. Website microphone capture is unsupported.
