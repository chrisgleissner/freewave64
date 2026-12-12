# 🏄 FreeWave 64

A pocket Android browser with a retro shortcut grid. Tap a tile to catch
the next wave, or type an address or search in the bar at the top.

## Get it on your phone

1. Open [Releases](../../releases/latest) and download the file ending in
   **.apk**. The **.sha256** file is for anyone who wants to verify the download.
2. If you downloaded the APK on your computer, connect your phone by USB,
   choose **File transfer** on the phone, and copy the APK to **Downloads**.
3. On the phone, open **Files** or **Downloads**, select the APK, and tap
   **Install**. Some Android devices ask you to allow that file app to install
   APKs. Only enable it if you trust the download. You can turn it off afterward.
4. Open **FreeWave 64** from your app launcher. Tap a tile or type a site or
   search at the top. On the start screen, type what you want to find and
   tap **Google** or **DuckDuckGo**. Use **⌂** to get back to the start screen.

Use the next APK from Releases to update a release installation. If Android
reports a different signature, see **Release signing** below before removing
the installed copy. Device policies and network restrictions still apply.

## Make your own copy with GitHub

You can pick a new Android app ID to install an independent copy alongside
another build. Each ID gets its own tabs, bookmarks and shortcuts.

1. Sign in to GitHub and **fork** this repository if your access permits it.
   In your copy, open **Actions** and enable workflows if GitHub asks.
2. Open the **Build APK** workflow. Choose **Run workflow**, then enter an
   app ID such as `com.jamie.freewave64`. Use at least two dot-separated
   parts. Start each part with a letter, then use letters, digits or underscores.
3. Choose **Run workflow** again. When the run turns green, open it, scroll
   to **Artifacts** and download the FreeWave64 ZIP.
4. Unzip it on your computer to get the APK, then follow the phone
   installation steps above.

The Actions build uses a temporary signing key. For a copy you plan to keep
updating, build with the same local key each time. Set
`FREEWAVE_APP_ID=com.jamie.freewave64` when running `bash build.sh`. Keep the
app ID and signing key consistent across updates. This repository is private,
so you need GitHub access to it to use these instructions.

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

Install JDK 17, Python 3, curl, and the Android SDK. Set `ANDROID_HOME`
to the SDK directory and install Android platform 35 and build tools 35.0.0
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
The build validates the shortcuts and verifies the signed build/FreeWave64.apk.
GitHub Actions runs the same build on pushes, pull requests and manual runs.
Download the versioned debug artifact from the run summary.

CI generates a temporary debug key each run. Use a consistent local key for
updates that preserve data. An APK with a different signing key cannot update
an installed copy. Keep private keys outside the repository.

## Browsing with a keypad

Use the directional keys to move between controls, and the select key to open a
focused item. On the shortcut grid, keys 1–9 open the first nine sites when the
address field is out of focus. On keyboards with Ctrl, Ctrl+L selects the address.
Choose fullscreen from the menu and press Back to exit. Hold Home to return to the
shortcut grid if you've set a different homepage. The app saves tab addresses
and the selected tab when backgrounded. Each tab's full history stays in memory.

The menu also supports editing and exporting the whole shortcut list. Move or
delete lines to reorder or remove entries. For a category and optional Unicode
icon, use `@Category|Icon|Label=example.org`. Start a different group by changing
the category. Import and edit validation leave the previous list in place if any
entry is invalid.

## Media and voice

Choose **Voice address or search**, a language, and **Offline (FreeWave)**.
The first use downloads the selected model from [Vosk][models]. FreeWave verifies
the model checksum, then requests microphone permission. Press Done to review and
edit the transcription before visiting any page. Audio stays on the device during
offline recognition. The Android recognizer option delegates to the installed
recognizer and requests offline operation. Availability depends on its provider.

Choose **Read article aloud / Stop** to read selected text or the main article.
This requires an Android TTS engine with an offline voice for the page language.
Website microphone access is unsupported. Direct HTTP(S) file downloads use
Android's Download Manager without forwarding WebView login cookies.

[models]: https://alphacephei.com/vosk/models

## Release signing

Push a tag matching the manifest version, such as `v1.6`, to publish an APK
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
