# TLRecord

**Never miss a TikTok LIVE.** TLRecord is an Android app that watches the creators you choose and records their LIVE streams to your phone the moment they go on air, so you can rewatch them later. It's a self-hosted take on apps like TKRec: everything runs on your own device, with no account, no server and no subscription. The free version records one LIVE at a time; **TLRecord Pro**, a one-time purchase on Samsung Galaxy Store, records several at once.

![TLRecord screens: Watching, Library, a creator page and the player](docs/screenshots.png)

<sub>Screens captured by CI on an Android emulator, with sample data.</sub>

## Features

- **Watchlist.** Add creators by username or by sharing their profile from the TikTok app. Each one shows whether they're LIVE, how many people are watching, and when they were last on.
- **Automatic recording.** With watching switched on, TLRecord checks your watchlist on a schedule you pick (30 s to 10 min) and starts recording as soon as someone goes LIVE. If the stream drops while they're still live, it reconnects and keeps going.
- **Record now.** Start or stop a recording by hand from any creator's page or from the notification.
- **Library.** Every recording with its cover, length and size. Play it in the built-in player, save it to your gallery, share it or open it in another app.
- **MP4 conversion.** LIVEs arrive as FLV. TLRecord rewrites them into MP4 afterwards with its own FLV parser and Android's MediaMuxer (no re-encoding, so it's quick and lossless) so they play everywhere.
- **Past recordings you're allowed to keep.** See [below](#past-lives).
- **LIVE alerts.** Get notified when a creator goes LIVE, with a one-tap Record button if auto-record is off for them.
- **TLRecord Pro.** The free version records one LIVE at a time; if a second creator goes LIVE, TLRecord tells you instead of silently skipping them. Pro is a one-time unlock that records several at once.
- **Liquid-glass design.** On Android 13+ the floating tab bar is real liquid glass: it bends, magnifies and lights what scrolls beneath it, and its selection is a lens that rests as a frosted pill, then clears, swells and magnifies the tabs as it travels. Press and drag along the bar and the lens follows your finger. The round action button is tinted glass that lights up where you press it. Frosted top bars blur the list beneath them, glass cards sit over a soft brand glow, and the player has smoked-glass controls. Light and dark themes, Inter typeface, adaptive/themed icon. Android 12 gets blurred glass instead, Android 10–11 a solid frosted tint.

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

- **Samsung Galaxy Store** (once published): search for TLRecord. This version can unlock Pro in the app.
- **GitHub**: download `TLRecord.apk` from the [Releases](../../releases) page (or the latest **Android** workflow run under [Actions](../../actions)) and open it on your phone. Android asks you to allow installs from your browser the first time. This version has the same free limit, and its Pro button links to Galaxy Store.

Then add a creator and leave **Watching** on.

For reliable background recording, open TLRecord's **Settings → Battery optimisation** and set TLRecord to *Unrestricted*. Some phones (Xiaomi, Huawei, Samsung and others) also have their own "app sleep" lists that TLRecord should be kept out of.

## How it works

- `tiktok/` reads the same public endpoints tiktok.com uses to show a LIVE: the creator's room, whether it's on air, and its stream addresses. It prefers H.264 streams so recordings can become MP4s.
- `record/RecorderService` is a foreground service that runs only while watching or recording, with a persistent notification. Between checks it lets the phone sleep: `MonitorAlarmReceiver` wakes it for the next check, and a wake lock is held only for the few seconds a check takes and while a stream is being saved. When the phone is idle, Android may space checks out.
- `record/LiveRecorder` streams the FLV straight to disk, starts a new part if the connection drops mid-LIVE, and hands finished parts to `FlvToMp4` for MP4 conversion (Media3 Transformer is the fallback).
- `data/Store` keeps the watchlist, library and settings in a small JSON file.
- `pro/` decides who has Pro. The `galaxy` build flavor sells it with Samsung In-App Purchase (item `tlrecord_pro`); the `github` flavor links to Galaxy Store.
- `ui/` is Jetpack Compose with Material 3. `ui/glass/` holds the glass system: liquid glass (an AGSL shader run as a `RenderEffect` over a live recording of the screen, in `LiquidGlass.kt` and `LiquidGlassShader.kt`), live backdrop blur via [Haze](https://github.com/chrisbanes/haze), lit edges, the floating tab bar and the frosted scaffold every screen uses.

Recordings are saved in the app's own folder (`Android/data/com.tlrecord.app/files/Movies/TLRecord`) until you save them to your gallery.

### Age-restricted LIVEs

TikTok only serves 18+ LIVEs to signed-in adults. If you want to record those, paste the `sessionid` cookie from a browser where you're signed in to tiktok.com into **Settings → Age-restricted LIVEs**. It stays on your phone and is only sent to tiktok.com.

## Build from source

Requirements: JDK 17 and the Android SDK (Android Studio Ladybug or newer works).

```bash
./gradlew assembleGalaxyDebug       # Galaxy Store build
./gradlew assembleGithubRelease     # GitHub build
./gradlew testGalaxyDebugUnitTest   # parser and FLV tests
```

Every push runs `.github/workflows/android.yml`. It builds both APKs and runs the unit tests. It then installs the app on an emulator, records a creator who is LIVE at that moment, walks through every screen and saves screenshots. Pushing a tag like `v1.0.0` attaches `TLRecord.apk` to a GitHub release.

### Publishing on Galaxy Store

See [docs/GALAXY_STORE.md](docs/GALAXY_STORE.md) for the step-by-step guide. The listing text, icon and screenshots are in [store/galaxy](store/galaxy), and the privacy policy is at [docs/privacy-policy.md](docs/privacy-policy.md).

### Signing

Release builds are signed with the key in the repository secrets `TLRECORD_KEYSTORE_BASE64`, `TLRECORD_KEYSTORE_PASSWORD`, `TLRECORD_KEY_ALIAS` and `TLRECORD_KEY_PASSWORD`. Without them CI falls back to a throwaway debug key, which Galaxy Store won't accept for updates.

## Limits

- TikTok changes its web endpoints from time to time. If lookups start failing for every creator, the parsers in `tiktok/TikTokParsers.kt` are the place to update.
- Android may still stop background work on some manufacturers' builds; see the battery note above. On Samsung phones, also remove TLRecord from **Settings → Battery → Background usage limits → Sleeping apps**.
- Some LIVEs are only offered in H.265. Those stay as FLV and may need a player like VLC.

## Responsible use

TLRecord isn't affiliated with TikTok. Recording a stream doesn't give you the right to republish it: keep recordings for personal viewing unless the creator says otherwise, and follow TikTok's terms and the law where you live.

The Inter typeface is used under the SIL Open Font License (see `app/src/main/assets/inter-font-license.txt`).

The liquid glass optics are ported from the WebGL shader of [liquid-glass](https://github.com/bilalgursen/liquid-glass) by Bilal Abdullah Gürşen, under the MIT License. Its licence is shown in the app under Settings › About › Open-source licences.
