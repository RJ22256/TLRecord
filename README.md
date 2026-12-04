# TLRecord

**Never miss a TikTok LIVE.** TLRecord is an Android app that watches the creators you choose and records their LIVE streams to your phone the moment they go on air, so you can rewatch them later. It's a self-hosted take on apps like TKRec: everything runs on your own device, with no account, no server and no subscription.

![TLRecord screens: Watching, Library, a creator page and the player](docs/screenshots.png)

<sub>Screens captured by CI on an Android 14 emulator, with sample data.</sub>

## Features

- **Watchlist.** Add creators by username or by sharing their profile from the TikTok app. Each one shows whether they're LIVE, how many people are watching, and when they were last on.
- **Automatic recording.** With watching switched on, TLRecord checks your watchlist on a schedule you pick (30 s to 10 min) and starts recording as soon as someone goes LIVE. If the stream drops while they're still live, it reconnects and keeps going.
- **Record now.** Start or stop a recording by hand from any creator's page or from the notification.
- **Library.** Every recording with its cover, length and size. Play it in the built-in player, save it to your gallery, share it or open it in another app.
- **MP4 conversion.** LIVEs arrive as FLV. TLRecord rewrites them into MP4 afterwards with its own FLV parser and Android's MediaMuxer (no re-encoding, so it's quick and lossless) so they play everywhere.
- **Past recordings you're allowed to keep.** See [below](#past-lives).
- **LIVE alerts.** Get notified when a creator goes LIVE, with a one-tap Record button if auto-record is off for them.
- **Liquid-glass design.** A floating frosted tab bar whose selection lens glides and stretches between tabs, frosted top bars that blur the list scrolling beneath them, glass cards over a soft brand glow, and smoked-glass player controls. Light and dark themes, Inter typeface, adaptive/themed icon. Live blur needs Android 12+; Android 10–11 get a solid frosted tint instead.

## Past LIVEs

TikTok doesn't publish a public archive of past LIVEs, so TLRecord sticks to the ways you can legitimately get one:

| Source | How |
| --- | --- |
| LIVEs TLRecord recorded | Saved automatically in the Library. |
| LIVE replays a creator posted publicly | Library → link icon (or share the video to TLRecord from TikTok). Works for any public video. |
| Your own LIVEs | TikTok keeps your replays in **TikTok Studio → LIVE → LIVE recordings**, where you can download them. TikTok's "Download your data" export also lists replay links for your own LIVEs. |
| Recordings from another recorder | Library → folder icon to import, or copy files into the recordings folder and use **Rescan folder**. |

TLRecord doesn't scrape third-party sites that re-host other people's streams.

## Install

1. Open the latest run of the **Android** workflow under [Actions](../../actions), or the [Releases](../../releases) page once a version is tagged.
2. Download `TLRecord.apk` to your phone and open it. Android will ask you to allow installs from your browser or file manager the first time.
3. Open TLRecord, add a creator and leave **Watching** on.

For reliable background recording, open **Settings → Battery optimisation** and set TLRecord to *Unrestricted*. Some phones (Xiaomi, Huawei, Samsung and others) also have their own "app sleep" lists that TLRecord should be kept out of.

## How it works

- `tiktok/` reads the same public endpoints tiktok.com uses to show a LIVE: the creator's room, whether it's on air, and its stream addresses. It prefers H.264 streams so recordings can become MP4s.
- `record/RecorderService` is a foreground service that runs only while watching or recording. It shows a persistent notification and holds a partial wake lock so checks keep happening with the screen off.
- `record/LiveRecorder` streams the FLV straight to disk, starts a new part if the connection drops mid-LIVE, and hands finished parts to `FlvToMp4` for MP4 conversion (Media3 Transformer is the fallback).
- `data/Store` keeps the watchlist, library and settings in a small JSON file.
- `ui/` is Jetpack Compose with Material 3. `ui/glass/` holds the glass system: live backdrop blur via [Haze](https://github.com/chrisbanes/haze), lit edges, the floating tab bar and the frosted scaffold every screen uses.

Recordings are saved in the app's own folder (`Android/data/com.tlrecord.app/files/Movies/TLRecord`) until you save them to your gallery.

### Age-restricted LIVEs

TikTok only serves 18+ LIVEs to signed-in adults. If you want to record those, paste the `sessionid` cookie from a browser where you're signed in to tiktok.com into **Settings → Age-restricted LIVEs**. It stays on your phone and is only sent to tiktok.com.

## Build from source

Requirements: JDK 17 and the Android SDK (Android Studio Ladybug or newer works).

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # parser tests
```

Every push runs `.github/workflows/android.yml`, which builds both APKs, runs the unit tests, then installs the app on an emulator, walks through every screen and saves screenshots. Pushing a tag like `v0.1.0` attaches the APK to a GitHub release.

### Signing with your own key

Without extra setup the release APK is signed with a throwaway debug key, so each CI build can't update the previous install. To keep one signature, create a keystore and add these repository secrets: `TLRECORD_KEYSTORE_BASE64` (the `.jks` file, base64-encoded), `TLRECORD_KEYSTORE_PASSWORD`, `TLRECORD_KEY_ALIAS` and `TLRECORD_KEY_PASSWORD`.

## Limits

- TikTok changes its web endpoints from time to time. If lookups start failing for every creator, the parsers in `tiktok/TikTokParsers.kt` are the place to update.
- Android may still stop background work on some manufacturers' builds; see the battery note above.
- Some LIVEs are only offered in H.265. Those stay as FLV and may need a player like VLC.

## Responsible use

TLRecord isn't affiliated with TikTok. Recording a stream doesn't give you the right to republish it: keep recordings for personal viewing unless the creator says otherwise, and follow TikTok's terms and the law where you live.

The Inter typeface is used under the SIL Open Font License (see `app/src/main/assets/inter-font-license.txt`).
