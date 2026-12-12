# 🏄 FreeWave 64

A pocket Android browser with a retro shortcut grid. Pick your own destinations,
choose Google or DuckDuckGo, and catch the next wave when you feel like it.

**[Visit the FreeWave 64 homepage](https://chrisgleissner.github.io/freewave64/)**

## Download and install

**[Download today's APK](../../releases/download/daily/FreeWave64-daily.apk)**.
No GitHub account or build tools are needed. An APK is an Android installer.
Follow [Install on your phone](#install-on-your-phone) after downloading it.

GitHub builds the daily APK with a new Android app ID, Java namespace and
launcher suffix. It installs as a separate app each time, with its own
bookmarks and preferences. Export your shortcuts if you want to bring them
along when switching.

If you want updates that keep your existing app data, open
[Releases](../../releases/latest) and download the **.apk** under **Assets**.
That is the regular release. Both types of APK are signed by FreeWave 64.

## Make your own copy with GitHub

You need a free GitHub account, a web browser, and a phone that allows Android
APK installs. GitHub does the building for you.

### 1. Make a copy of this repository

1. Sign in to [GitHub](https://github.com/).
2. Click **Fork** at the top of this repository, then click **Create fork**.
   A fork is a copy under your GitHub account. Its address should start with
   your GitHub username, followed by `/freewave64`.
3. In your copy, click the **Actions** tab. If you see **I understand my
   workflows, go ahead and enable them**, click it.

### 2. Name your copy and start the build

1. Under **Actions**, select **Build APK** in the left sidebar.
2. Click **Run workflow** on the right. Leave the branch set to **main**.
3. In the app ID box, type **`auto`** to get a new random ID. If you
   prefer to pick one, type a name such as `com.grandma.freewave64`.
   An app ID is Android's internal name for your copy. When choosing your
   own, use at least two parts separated by dots. Start each part with a
   letter, then use letters, numbers or underscores.
4. Optionally type a short **app name**, such as **Grandma Wave**. Use
   up to 32 letters, numbers, spaces, dots, underscores or hyphens.
5. Click the green **Run workflow** button inside the form. Refresh the page
   if the new run takes a moment to appear.

A different app ID gives your copy its own bookmarks, tabs and shortcuts.
FreeWave uses that ID as its Android package and Java namespace. With `auto`,
the launcher shows **FreeWave 64** plus the last six characters of your ID
so you can tell your copies apart. A custom name you enter takes precedence.

### 3. Download your installer

1. Open the newest **Build APK** run. Wait for the green check mark.
2. Scroll to **Artifacts** near the bottom and click the item ending in
   **-debug**. GitHub downloads a ZIP file. Stay signed in to see the download.
3. Open the ZIP and choose **Extract** or **Unzip**. Inside, find
   **FreeWave64-… .apk**. Use the APK for installation. Save **app-id.txt**
   if you used `auto`. It contains the ID that Android will see. The checksum
   file is optional.

If the run shows a red X, open it and select the **apk** job to find the
failed step. If there is no **Run workflow** button, check that you are
signed in and looking at your fork with Actions enabled.

## Install on your phone

1. If the APK is on your computer, plug your phone in with a USB data cable.
   Unlock the phone, choose **File transfer** when prompted, and copy the
   APK to the phone's **Downloads** folder. If you downloaded it directly
   on the phone, it may already be there.
2. Open the phone's **Files** app, go to **Downloads**, tap the APK and
   choose **Install**. If Android asks you to let Files install an APK,
   follow the phone's prompt only if you trust the file. You can turn that
   permission off afterward.
3. Open **FreeWave 64** from the app launcher. Type in the address bar and
   tap **Google** or **DuckDuckGo**, or pick a shortcut tile.

Your phone decides which apps and sites it allows. If the phone rejects the
file, a different app ID does not guarantee it will install. If Android
reports a signature conflict, keep the existing app installed if you want
to keep its data. GitHub gives each custom Actions build a temporary debug
key. For repeat updates, use [the same signing key](#release-signing) and
app ID when building locally. Reuse the ID recorded in **app-id.txt** when
you want to retain the same Android app identity. Each `auto` build generates
a separate identity.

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

## Can my device still block it?

Yes. An app ID and name identify your copy to Android. The device maker can
still decide which apps can install and which websites are reachable. A fresh
copy does not guarantee compatibility. Use the regular release as long as it
works for you.

The [YouTube viewer](https://chrisgleissner.github.io/freewave64/watch.html)
uses YouTube's official privacy-enhanced player. Paste a link or an
11-character video ID, choose **Load player**, then press Play. Some videos
cannot be embedded, and playback depends on your browser and network.
[Vimeo](https://vimeo.com/) and [PeerTube](https://joinpeertube.org/) have
their own video libraries.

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

Tap the big **Speak to search** button on the start screen for offline English voice input. The
English [Vosk][models] model is included in the APK. No Wi-Fi, mobile data,
or separate download is needed to recognize your speech, even on first use.
Allow microphone access when asked, then say a site name or search. Tap
**Done** to check the text before opening anything. Web searches and sites
still need an internet connection.

Hold **Speak to search**, or choose **⋮ → Offline voice language**, to
switch to Spanish, French, German, Italian, Polish, Portuguese or Dutch.
Tap **Speak to search** again to set up the model. Choose **Download** for a
one-time download, or get the matching ZIP from the [Vosk models page][models]
on your computer, copy it over USB, and choose **Import ZIP**. You can use the
language offline after setup.

Choose **Read article aloud / Stop** to read selected text or the main article.
This requires an Android TTS engine with an offline voice for the page language.
Website microphone access is unsupported. Direct HTTP(S) file downloads use
Android's Download Manager without forwarding WebView login cookies.

[models]: https://alphacephei.com/vosk/models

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
