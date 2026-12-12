# 🏄 FreeWave 64

[![APK build](https://github.com/chrisgleissner/freewave64/actions/workflows/build.yml/badge.svg?branch=main)](../../actions/workflows/build.yml)
[![Coverage](https://codecov.io/gh/chrisgleissner/freewave64/graph/badge.svg)](https://codecov.io/gh/chrisgleissner/freewave64)
[![Latest release](https://img.shields.io/github/v/release/chrisgleissner/freewave64)](../../releases/latest)
[![License 0BSD](https://img.shields.io/badge/license-0BSD-blue)](LICENSE)

**Your phone. Your browser. Your waves.**

FreeWave 64 is a small Android browser with your favourite websites, your choice of search engine and offline voice recognition. Because surfing the web shouldn't require a degree in navigation.

No unnecessary bells and whistles. Just the ones you actually want.

🌐 [Homepage](https://chrisgleissner.github.io/freewave64/) · 📦 [Latest release](../../releases/latest) · 🧪 [Freshly baked daily APK](../../releases/download/daily/FreeWave64-daily.apk)

<p align="center">
  <img src="docs/screenshots/demo.gif" width="300" alt="FreeWave 64 in use: jumping between colour-coded themes, voice search, changing the text size and opening a site">
</p>

Over a hundred hand-picked places to go: retro computing, art, nature and animals, world news, science, tech and the outdoors. Every theme has its own colour, the text grows as large as you like, and it feels just as at home under a thumb on glass as on real keys.

<p align="center">
  <img src="docs/screenshots/art.png" width="180" alt="Art and design shortcuts">
  <img src="docs/screenshots/nature.png" width="180" alt="Nature and animals shortcuts">
  <img src="docs/screenshots/large.png" width="180" alt="Large text in two columns">
  <img src="docs/screenshots/speak.png" width="180" alt="Offline voice search">
</p>

## 📱 Get on board

Getting FreeWave onto your phone is considerably easier than learning to surf.

1. Download an **APK** using one of the links above. If you're on a computer, copy it to your phone's **Downloads** folder using USB file transfer.
2. On your phone, open **Files → Downloads**, tap the APK and select **Install**. Android may ask whether you trust the app opening the file.
3. Launch **FreeWave 64**. Happy surfing!

For updates, select **⋮ → Check for updates**.

Regular releases update in place when signed with the same key. Daily builds each install as a separate app, complete with their own bookmarks and shortcuts. Your inner software tester can rejoice.

## 🎙️ Less typing, more surfing

Tap **Speak to open or search**, wait for **Speak now**, and give it a go:

- **“Lemon64”** - straight to your favourite retro computing community.
- **“Best pizza near me”** - important research.
- **“Video on how to fix a leaking tap”** - cheaper than a plumber, potentially.
- **“Search YouTube for steam trains”** - for the serious researcher.
- **“Play first result”** - because tapping is so last century.
- **“Play Commodore 64 SID music”** - excellent life choices.

FreeWave opens a matching shortcut or searches for what you said. Tap **Edit first** while listening if you'd rather double-check what it understood.

### Look, no hands!

Select **⋮ → Start hands-free session** and try:

- **“FreeWave, open Lemon64”**
- **“FreeWave, stop listening”**

Each session lasts five minutes and only listens while FreeWave is in the foreground. It has no interest in your conversations with the cat.

### Parlez-vous FreeWave?

English works offline straight out of the box.

Hold the voice button to choose Spanish, French, German, Italian, Polish, Portuguese or Dutch. These require a one-time download or a [Vosk ZIP import](https://alphacephei.com/vosk/models).

Voice recognition stays offline. The internet itself, rather inconveniently, still requires an internet connection.

## 🛠️ Build your very own browser

Why settle for someone else's browser when you can have one with your own name on it?

No local development environment required. GitHub does the heavy lifting.

1. Sign in to GitHub and select **Fork → Create fork**. Open **Actions** in your copy and enable workflows if prompted.
2. Select **Build APK → Run workflow** and keep **main** selected.
3. Enter `auto` as the **app ID** to generate a fresh one, or choose your own, such as `com.grandma.freewave64`.
4. Optionally give your browser a name. **Grandma Wave**, anyone?
5. Click **Run workflow**. Once the build turns green, download the ZIP under **Artifacts**, unzip it and install the `.apk`.

Keep `app-id.txt` if you want to reuse the same ID.

Your app ID also becomes your Java namespace. GitHub uses a temporary signing key for each custom build. For repeat updates with the same ID and signing key, follow the [local build guide](BUILDING.md).

Congratulations. You're now the proud owner of your very own Android browser.

## 🧭 Your shortcuts, your rules

Customise your favourite destinations directly in FreeWave using **⋮ → Edit shortcuts**, or edit [sites.txt](app/src/main/assets/sites.txt) before building.

The format is delightfully uncomplicated:

```text
Lemon64=lemon64.com
Wikipedia=wikipedia.org
GitHub=github.com
```

Start a line with `@Theme||` to put the shortcut under a heading, as the bundled list does. Each theme gets its own colour, in the order the themes appear.

Text too small or too big? Tap **Aa** on the start page or choose **⋮ → Text size**. The start page, bars and web pages all follow it. The coloured strip at the top jumps between themes.

To transfer a list by USB, copy it to your phone's **Downloads** folder and select **⋮ → Import shortcuts**.

No elaborate configuration ceremony required.

## 🍿 A little entertainment

Try the [YouTube viewer](https://chrisgleissner.github.io/freewave64/watch.html) to search for videos by topic or open a video link directly.

Tap the player's fullscreen control and rotate your phone for landscape viewing, provided your device allows it.

Retro computing documentaries, cooking tutorials, questionable DIY projects - the choice is yours.

## 🏝️ A small reality check

Your device may restrict app installation or access to certain websites. Each new app ID identifies a separate installation, but it isn't a magic wand that guarantees access.

Even FreeWave has to contend with the occasional breakwater.

## ❤️ Free as in freedom

FreeWave's code and artwork are released under the [0BSD licence](LICENSE).

Use it. Fork it. Rename it. Improve it. Build something wonderfully strange with it.

[Third-party components retain their respective licences](THIRD_PARTY_NOTICES.md).

**Life's too short to surf someone else's wave.** 🏄
