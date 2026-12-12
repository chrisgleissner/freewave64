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
