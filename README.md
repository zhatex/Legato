# Legato

[![Release](https://img.shields.io/github/v/release/zhatex/Myspot)](https://github.com/zhatex/Myspot/releases/latest)
[![License: GPL-3.0](https://img.shields.io/github/license/zhatex/Myspot)](LICENSE)
[![Stars](https://img.shields.io/github/stars/zhatex/Myspot?style=social)](https://github.com/zhatex/Myspot/stargazers)

**A free, open-source music player for Android, Android TV and Wear OS that uses your own Spotify account.**

No ads added by the app, no tracking, nothing sent to the developer. A free Spotify account is enough; ads on a free account are blocked during playback.

<p align="center">
  <a href="https://github.com/zhatex/Myspot/releases/latest"><b>⬇ Download the latest release</b></a>
</p>

> Legato is a community fork of [Orpheon](https://github.com/kota-zo/Orpheon) (formerly [Myspoti](https://github.com/kota-zo/myspoti)) by kota-zo and its contributors, released under GPL-3.0. See [Origin](#origin) and [Credits](#credits).

---

## Origin

Legato is based on [Orpheon](https://github.com/kota-zo/Orpheon), an extension-based music player for Android, Android TV and Wear OS created by kota-zo and contributors. The project began as [Myspoti](https://github.com/kota-zo/myspoti) and was renamed Orpheon for version 1.0.0 by community choice. It is free software under GPL-3.0; the original source and release notes are available on the [Orpheon repository](https://github.com/kota-zo/Orpheon).

**Modifications by zhatex (2026-12-27).** Legato is a modified version: it was renamed from Myspoti to Legato, given a new icon and its own package identity, and its dependencies on the original author's metadata and extension repositories were removed. All original copyright and licence notices in `LICENSE`, `NOTICE`, `THIRD_PARTY_NOTICES.md` and the source files are kept. See [`NOTICE`](NOTICE).

## How it works

You sign in on Spotify's own login page, so the app never sees your password. Behind the scenes, Spotify's official Web Player plays the music in a hidden view, using your phone's DRM. Legato draws its own native screens on top and controls it.

Because playback goes through Spotify's own player, your plays are reported to Spotify just like in a browser. They count for the artists, in your listening history and in your Wrapped.

## Features

**Listening**
- Home, Search, Browse, New releases, Your Library (with folders), and artist, album, playlist and profile pages
- Shuffle, Smart Shuffle, repeat modes, crossfade, sleep timer and a drag-to-reorder queue
- Podcasts and audiobooks with their own player (speed, ±15 s skip, mark as played)
- Spotify Connect, Jam, Bluetooth, lock screen, notification, home-screen widget and Android Auto
- 10-band equalizer with AutoEQ ParametricEQ profile import, playback speed and "Stats for nerds" for downloaded, local and extension songs
- Optional Last.fm and ListenBrainz scrobbling, music videos (NewPipeExtractor) and share-as-image story cards

**Lyrics**
- Synced lyrics, word by word or line by line, with translation and romanization
- Enlarge / restore lyric size from the player, line selection to share as text
- Song meanings from Genius

**Playlists**
- Create, edit, sort, and make playlists public, private or collaborative
- Add songs from an in-playlist search with suggestions
- Share anything as a link, a scannable Spotify Code or a 1080×1920 story image

**Offline and local**
- Offline downloads: free legal copies found on Archive.org built in, or a download-source extension you install (encrypted on your phone)
- Downloaded playlists stay in sync with Spotify
- Plays your own local audio files

**Extensions**
- Sandboxed community scripts: extra lyrics sources, audio and download sources, Home sections and tools
- Before installing, you see every permission an extension asks for and why
- [User guide](docs/extensions/GUIDE.md) · [API for authors](docs/extensions/API.md)

**And more**
- Two looks: Classic and Immersive
- A private listening recap that stays on your phone
- Optional Live Radio from the [Radio Browser](https://www.radio-browser.info) directory
- 12 well-translated languages in the picker (English, French, German, Spanish, Italian, Portuguese, Brazilian Portuguese, European Portuguese, Polish, Greek, Russian, Chinese), data saver, battery saver, AMOLED black and accent colours

## Install

1. Download an APK from the [latest release](https://github.com/zhatex/Myspot/releases/latest). Android 8.0 or later is required.
2. Open it. Android asks once to allow installs from your browser or file manager.
3. Tap **Log in with Spotify**, sign in, pick your sound quality, and you're done.

| File | For |
|---|---|
| `Legato-<version>-ARMv8.apk` | Most phones from the last ten years (64-bit). **Pick this one if unsure.** |
| `Legato-<version>-ARMv7.apk` | Older or entry-level 32-bit phones |
| `Legato-<version>-universal.apk` | Both of the above in one larger file |
| `Legato-<version>-TV.apk` | Android TV and Google TV |

New versions are offered inside the app: one tap downloads and installs them.

### Upgrading from 1.0.6 or earlier

Version 1.0.7 uses Legato's own application id, `io.github.zhatex.legato`, instead of `app.myspoti`. Android treats it as a new app, so it cannot update the old one in place:

1. Install Legato 1.0.7. It appears next to the old Legato app.
2. Sign in to Spotify / YouTube Music again and re-add your extensions.
3. Check whether there is anything in the old app you still need (downloads and settings are not transferred).
4. Uninstall the old app (`app.myspoti`).

The 1.0.6 updater may offer 1.0.7; installing it creates the new app and leaves the old one in place. Update the Wear OS app too. Pass links now use `legato://pass` and watch links use `/legato/...`; old `orpheon://pass` and `orpheon-pass:` QR codes are still accepted by the new phone app.

## Privacy

- **Spotify** receives your plays, as with any Spotify client.
- **Lyrics sites, Genius and Google Translate** are queried for lyrics, song meanings and translations.
- **Extensions** contact only the hosts they list, shown to you before you install them.
- **Live Radio**, if you turn it on, queries Radio Browser and each station's own server.
- **Nothing is sent to the developer.**

## FAQ

**Is it safe for my account?**
Legato talks to Spotify the same way the Web Player does, and you sign in on Spotify's own page. On a free account, ads are blocked during playback: ad media and tracking requests are refused, the page's ad managers are switched off, ad breaks are muted and left out of Spotify's queue replies, and a break that still gets through is skipped to the next song. A Premium account is left untouched. See the [disclaimer](#disclaimer).

**Spotify's sign-in page fails (“Something went wrong”, Google is blocked, or it never finishes). What can I do?**
Legato detects the failure and offers **Use Spotify cookie** instead. On a computer, sign in at [open.spotify.com](https://open.spotify.com), open Developer tools (F12) → Application/Storage → Cookies → `https://open.spotify.com`, copy the **Value** of the `sp_dc` cookie, and paste it into Legato. Legato tests the cookie by loading the real Spotify session: a wrong or expired cookie is removed automatically, and a valid one is kept. The `sp_dc` cookie is a live session credential — treat it like your password, never share it, and sign out of that browser only after you no longer need the cookie. This is a workaround for Spotify's broken embedded-browser login, not a bypass of Spotify authentication.

**How do I switch to another Spotify account?**
Open the profile sheet behind your avatar → **Accounts** → **Add account**, and sign in to the other account. Each account stays signed in in its own WebView profile. Tap an account in the list (or its **Switch account** row) and confirm to switch back; the app restarts on that account with its own downloads, history and settings. You can also remove an account from the list. Version 1.0.2 fixes account switches that dropped the account in use when its profile had not been saved yet or waited for the wrong token. Version 1.0.3 brings back the original Myspoti wave launcher icon and restores ad blocking while playing music on free accounts. Version 1.0.4 renames the app to Legato (same package `app.myspoti` and signing key, so it updates in place and keeps your accounts, downloads and settings). Version 1.0.5 brings the new Legato icon: the yellow B–L wave on a brand-blue tile for the launcher, themed icon, Watch icon, splash mark, in-app mark and TV banner. Version 1.0.6 updates the status bar, notification and Samsung Now Bar icon to the same Legato B–L wave. Version 1.0.7 moves Legato to its own package id `io.github.zhatex.legato` and its own pass/watch identifiers; see [Upgrading from 1.0.6 or earlier](#upgrading-from-106-or-earlier). Version 1.0.8 improves TalkBack support for the sliders and buttons, adds a startup baseline profile for faster first launches, and adds release verification tooling. Version 1.0.9 replaces the full Material Icons library with just the 225 icons the app uses (about 10 MB smaller debug builds; signed release APKs and the app's look are unchanged). Version 1.0.10-beta.1 adds built-in downloads of free, legal copies from Archive.org without needing an extension (beta).

**How do I connect YouTube Music?**
Choose **Music account → YouTube Music** (in first-run setup or Settings) and sign in with your Google account. If Google blocks its sign-in page inside the app, a popup offers **Use cookies**: on a computer, sign in at [music.youtube.com](https://music.youtube.com), open Developer tools (F12) → Network, reload, select a `music.youtube.com` request, and copy the whole **Cookie** request header (including `SAPISID`, `SID` and the other cookies). Paste it into Legato and tap **Connect**. Legato verifies the cookies with YouTube Music before replacing the current session, keeps them on the phone, and signs out again from Settings. Treat the cookie like your password.

**My Spotify account switch / YouTube Music sign-in still fails. What can I do?**
Update to the latest release and, if needed, sign out of YouTube Music and reconnect with cookies. Report it with Settings → **Export a diagnostic report**; the report never includes your passwords or cookies.

**Spotify refused to play a song. What can I do?**
Some new or free accounts are refused by Spotify. Go to Settings → **Export a diagnostic report** and attach it to a [GitHub issue](https://github.com/zhatex/Myspot/issues). The report contains the app's recent log and your phone model, never your password or login tokens.

**Do downloaded songs count in my Wrapped?**
No. Downloaded songs play from your phone and aren't reported to Spotify. They still count in Legato's own recap. Streamed songs count as usual.

**Does Legato download Spotify audio?**
No. There's no DRM circumvention. Legato can save free legal copies from Archive.org (matched by title, artist and length) and files from a download-source extension you choose to install; it does not download Spotify's own stream.

## Building from source

The Android project is in [`base/`](base). You need JDK 17+ and the Android SDK (compileSdk 37).

```bash
cd base
./gradlew assembleDebug          # debug build
./gradlew testDebugUnitTest      # unit tests
```

Release APKs (signed with your own key in `base/keystore/keystore.properties`):

```bash
cd base
./gradlew assembleRelease collectApks -PappVersionName=1.0.10-beta.1 -PappVersionCode=210
```

Last.fm scrobbling needs API credentials from [last.fm/api/account/create](https://www.last.fm/api/account/create); pass them as `-PlastfmApiKey=… -PlastfmSecret=…` (or `LASTFM_API_KEY` / `LASTFM_SECRET` environment variables / repository secrets). Without them Last.fm is hidden and ListenBrainz still works.

The APKs end up in `base/app/build/release-apks/`. See [`docs/RELEASING.md`](docs/RELEASING.md) for the full release checklist: signing, version bump, tagging, publishing and checking that the in-app updater will find the release.

### Project layout

| Module | What it does |
|---|---|
| `:api` | Plain Kotlin models and interfaces the UI talks to |
| `:api-spotify` | That API implemented on Spotify's Web Player |
| `:host-android` | The hidden WebView, playback service, media session and Android Auto |
| `:host-cdp` | The same API on desktop Chrome, for testing without a phone |
| `:extensions` / `:extensions-cli` | The extension sandbox and its desktop runner |
| `:app` | The Compose UI (Classic and Immersive looks) |
| `:wear` | The Wear OS app |

More details: [`base/api-spotify/README.md`](base/api-spotify/README.md) and [`docs/api`](docs/api).

## Contributing

Bug reports, ideas and pull requests are welcome in [issues](https://github.com/zhatex/Myspot/issues). See [`CONTRIBUTING.md`](CONTRIBUTING.md).

If you enjoy Legato, a ⭐ on GitHub helps other people find it.

## Credits

**Orpheon (formerly Myspoti).** This app is a fork of [Orpheon](https://github.com/kota-zo/Orpheon) (formerly [Myspoti](https://github.com/kota-zo/myspoti)) by kota-zo and its contributors, under GPL-3.0. Nearly all of the code is their work.

**BitChord.** The Immersive look and the equalizer come from [BitChord](https://github.com/kushagrasinghx/BitChord) by kushagrasinghx and contributors (GPL-3.0-or-later). Each file taken from it keeps its original header.

**Others**
- [Spotui](https://github.com/Spotui/Spotui) and [Metrolist](https://github.com/MetrolistGroup/Metrolist) (GPL-3.0): parts of the UI and the DASH-to-FLAC remux
- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0): music videos
- [Reorderable](https://github.com/Calvin-LL/Reorderable) (Apache-2.0): queue drag and drop
- Lyrics from [LRCLIB](https://lrclib.net), LyricsPlus, lrc.red, Kugou and NetEase; song meanings from [Genius](https://genius.com)
- [Material Icons](https://github.com/google/material-design-icons) (Apache-2.0) and the [Manrope](https://github.com/googlefonts/manrope) font (SIL OFL 1.1)

Full notices: [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

## Disclaimer

Legato is not affiliated with, endorsed by or connected to Spotify, Orpheon, or any streaming service or content provider. Spotify is a trademark of Spotify AB. Legato hosts no content; its built-in download search only points at free recordings published on Archive.org (the Internet Archive), and extensions are made and published by third parties. You are responsible for the sources you use.

Blocking ads goes against Spotify's Terms of Use, and Spotify may suspend accounts that do it. Use this app at your own risk. If you can, support artists with Premium or by buying their music.

## License

[GPL-3.0](LICENSE). If you reuse this code, keep the copyright and license notices, credit the original [Orpheon](https://github.com/kota-zo/Orpheon) (formerly [Myspoti](https://github.com/kota-zo/myspoti)) project, and publish your complete source under GPL-3.0.
