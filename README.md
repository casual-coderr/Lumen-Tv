<p align="center"><img src="docs/images/hero.png" alt="Lumen: a minimal live-TV player for Android TV" width="100%"></p>

# Lumen TV

### The open-source IPTV player for Android TV, like you've never seen it before.

A minimal live-TV player: bring your own M3U playlist and (optionally) an XMLTV guide.
Black background, rounded shapes, one typeface, almost no chrome.

Lumen does not include any channels or content. You supply your own playlist from a source you are
entitled to use.

## Screenshots

Captured from a real Android TV box running Lumen, using a fictional demo playlist (see [tools/demo](tools/demo)).

| Browse | Guide |
|---|---|
| ![Browse](docs/images/01-browse.png) | ![Guide](docs/images/02-guide.png) |
| **Search** | **Favorites** |
| ![Search](docs/images/03-search.png) | ![Favorites](docs/images/04-favorites.png) |
| **Tuner strip** (Left / Right while watching) | |
| ![Tuner strip](docs/images/05-tuner.png) | |

## Features

- One or more M3U / M3U8 playlists (`tvg-id`, `tvg-logo`, `group-title`), merged, plus an optional pasted playlist
- XMLTV guide (plain or `.gz`), matched by `tvg-id`, then by channel name
- Tab bar of categories, a card grid with logos, Favorites, Recent
- A short, curated tab list from `assets/tabs.txt`; playlists that join categories with ";" (iptv-org) are split
- Your own extra categories from `assets/collections.txt` (language examples in [examples](examples/collections-languages.txt))
- Channel search by name with an on-screen keyboard (a USB keyboard works too)
- Now / next with progress on every channel, and a timeline guide
- Phone-based setup: scan the QR code on the TV (or type its address and code) and paste your playlist URL
- Playback with Media3 ExoPlayer (HLS, MPEG-TS and more); everything else is plain Android framework views

## Remote controls

| Where | Key | Action |
|---|---|---|
| Playing | Left / Right, Channel +/- | Open the tuner strip and step to the previous / next channel; it loads after a short rest and countdown (OK loads now, Back cancels) |
| Playing | OK | Browse channels |
| Playing | Hold OK | Add or remove Favorite (the highlighted tile if the strip is open) |
| Playing | Down, Menu, Guide | Open the guide (on the highlighted channel if the strip is open) |
| Playing | Up, Info | Show the channel banner |
| Browse | Left / Right | Switch category (top bar) or move in the grid |
| Browse | OK | Play (grid), open Search / Setup (top bar) |
| Browse, Search, Guide | Hold OK, or Menu | Add or remove Favorite |
| Browse | Left (first column), Back | Jump to the category bar from anywhere in a long list |
| Browse | Channel +/- | Page up / down (3 rows) |
| Anywhere | Back | Close the overlay / exit |

## Install

Download the APK from the repository's Releases page, if one has been published, then:

```powershell
adb connect <tv-ip>:5555
adb install -r lumen-<version>.apk
```

## Setup

1. Open Lumen on the TV. The first run shows a QR code, an address like `http://192.168.1.20:8080` and a six-digit code.
2. On a phone on the same Wi-Fi, scan the QR code, or open the address and type the code.
3. Enter your playlist URL (and a guide URL if you have one). Channels load on the TV. Use Setup in the top bar to come back later.

The setup page only runs while the Setup screen is open, and needs the code from the TV to show or change anything.
It is plain HTTP, so use it on a network you trust.

## Build

Requirements: JDK 17 and an Android SDK (set `ANDROID_HOME`). Works on Windows, macOS and Linux.

```powershell
.\gradlew assembleDebug        # APK in build\outputs\apk\debug
```

On macOS and Linux run `sh ./gradlew assembleDebug`.

There is also a Gradle-free build for Windows (needs `platforms/android-28` and `build-tools/35.0.0`):
`.\fetch-libs.ps1` once, then `.\build.ps1`. The two builds sign with different debug keys, so uninstall the app
before switching from one to the other.

## Publishing a release

Pushing a tag such as `v1.0.0` builds a signed APK and attaches it to a GitHub release
(see [.github/workflows/build.yml](.github/workflows/build.yml)). Create a release key once and keep a backup:
without it, installed copies can't be updated.

```powershell
keytool -genkeypair -keystore release.jks -alias lumen -keyalg RSA -keysize 4096 -validity 10000
```

Add these repository secrets: `LUMEN_KEYSTORE_BASE64` (the keystore file, base64-encoded),
`LUMEN_KEYSTORE_PASSWORD`, `LUMEN_KEY_ALIAS` and `LUMEN_KEY_PASSWORD`. Never commit the keystore.

## Project layout

```
src/app/lumentv/
  MainActivity.java   ExoPlayer, overlay switching, key handling
  BrowseView.java     categories + channel list (custom drawn)
  GuideView.java      timeline guide
  SetupView.java      setup screen
  InfoBanner.java     channel banner
  TunerStrip.java     bottom channel tuner (Left/Right while watching)
  Collections.java    custom categories from assets/collections.txt
  Library.java        loads / downloads playlist and guide
  M3uParser.java      EpgParser.java   Model.java (Channel, Program, Epg)
  WebSetup.java       tiny HTTP server for phone setup
  QrCode.java         small QR encoder for the setup screen
  ImageLoader.java    Net.java   Store.java   Ui.java
```

## Regenerating the screenshots

`tools/demo/make_demo_data.py` writes a fictional playlist, guide and logos, so no real channels or brands appear in the images.
Serve the folder, point Lumen at it from the phone setup page, then capture with `adb exec-out screencap -p`.

## Known limits and ideas

- ExoPlayer is used as-is; there is no player interface yet, so swapping engines means editing `MainActivity`.
- No number entry, audio/subtitle track picker, or recording yet.
- Guide parsing is a single pass and drops programmes outside a -3h / +36h window to save memory.
- Xtream Codes and Stalker portals are not supported (M3U only).
- Remote-driven UI only; no touch support.

Pull requests are welcome, see [CONTRIBUTING.md](CONTRIBUTING.md).

## License

MIT, see [LICENSE](LICENSE). Third-party licences (Outfit font, Media3, Guava) are in
[assets/licenses](assets/licenses/NOTICE.txt) and ship inside the APK.
