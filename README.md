# 🏄 FreeWave 64

[![APK build](https://github.com/chrisgleissner/freewave64/actions/workflows/build.yml/badge.svg?branch=main)](../../actions/workflows/build.yml)
[![Coverage](https://codecov.io/gh/chrisgleissner/freewave64/graph/badge.svg)](https://codecov.io/gh/chrisgleissner/freewave64)
[![Latest release](https://img.shields.io/github/v/release/chrisgleissner/freewave64)](../../releases/latest)
[![License 0BSD](https://img.shields.io/badge/license-0BSD-blue)](LICENSE)

Pick where you surf. FreeWave is a small Android browser with your shortcuts,
your choice of search engine, and offline voice input.

[Visit the homepage](https://chrisgleissner.github.io/freewave64/) ·
[Regular release](../../releases/latest) ·
[Download today’s APK](../../releases/download/daily/FreeWave64-daily.apk)

## Install on your phone

1. Download an **APK** using one of the links above. If you downloaded it on
   a computer, copy it to your phone’s **Downloads** folder with USB file transfer.
2. On the phone, open **Files → Downloads**, tap the APK, and tap **Install**.
   Follow Android’s prompts if it asks whether to trust the app that opened the file.
3. Open **FreeWave 64** from the app launcher.

Choose **⋮ → Check for updates** inside FreeWave. Regular releases update in
place when signed with the same key. Every daily APK installs as a separate
app and starts with its own bookmarks and shortcuts.

## Speak to surf

Tap **Speak to open or search** once. When it says **Speak now**, say
**“Lemon64”** or **“menu for [restaurant name]”**, then pause. FreeWave opens
a matching shortcut or searches for what you said. Try **“video on how to
fix a leaking tap”**, then **“play first result”**. Say **“play Tracy Chapman Fast Car”** to try the closest video match. Tap **Edit first** while
listening if you want to check the text yourself.

For several commands without touching the screen, choose **⋮ → Start
hands-free session**. Say **“FreeWave, open Lemon64”** or
**“FreeWave, stop listening”**. The five-minute session only listens while
FreeWave is in the foreground.

English is included and works offline from the first use. Hold the voice
button to pick Spanish, French, German, Italian, Polish, Portuguese or Dutch.
These need a one-time download or [Vosk ZIP import](https://alphacephei.com/vosk/models).
Recognition stays offline. Websites and searches still need internet access.

## Make your own copy with GitHub

1. Sign in to GitHub, click **Fork → Create fork**, then open **Actions** in your
   copy. Enable workflows if GitHub asks.
2. Choose **Build APK → Run workflow**. Keep **main** selected. Type **auto** in
   **app ID** for a fresh ID, or enter your own, such as `com.grandma.freewave64`.
   Optionally give your app a name, such as **Grandma Wave**. Click **Run workflow**.
3. Open the new run. When it turns green, download the ZIP under **Artifacts**.
   Unzip it and install the **.apk**. Keep **app-id.txt** if you want to reuse
   the same ID.

That ID also becomes your copy’s Java namespace. GitHub gives each custom build
a temporary signing key. Use the [local build guide](BUILDING.md) for repeat
updates with the same ID and key.

## Shortcuts and video

- Edit [sites.txt](assets/sites.txt) before building, or use **⋮ → Edit shortcuts**
  inside the app. To move a list by USB, copy the text file to **Downloads**,
  then choose **⋮ → Import shortcuts**. Use one `Name=example.org` per line.
- Try the [YouTube viewer](https://chrisgleissner.github.io/freewave64/watch.html)
  to search by topic or open a video link. Tap the player’s fullscreen control
  and rotate your phone for a landscape view when the phone allows rotation.
- A device can still restrict installation or access to particular websites.
  Each new app ID identifies a separate install. It does not guarantee access.

FreeWave’s code and artwork are [0BSD](LICENSE). Reuse it however you like.
[Third-party components keep their licenses](THIRD_PARTY_NOTICES.md).
