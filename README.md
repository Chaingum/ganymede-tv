# Ganymede TV

**English** · [Français](README.fr.md)

Unofficial Android TV app to watch the archives of a [Ganymede](https://github.com/Zibbp/ganymede) server, with the chat replayed in sync.

- Archived videos, filter by channel, "Continue watching" row
- Direct MP4 playback: no transcoding on your server
- Synced chat with Twitch, 7TV, BTTV and FFZ emotes and badges (provided by Ganymede)
- Chat beside the video, or over it with adjustable position, height and transparency
- Watch progress shared with Ganymede's web player (same account)

> [!WARNING]
> **Personal project, shared as is.** I made this app for my own use and I'm sharing it in case it helps others.
> It comes with no warranty and no support commitment: use it at your own risk.
>
> **Only connect it to a Ganymede server you trust, on your local network.** The app talks to the server over
> plain HTTP when given an `http://` address, so your Ganymede password travels unencrypted on the network,
> and it keeps that password (encrypted by the Android keystore) on the TV to sign in again by itself.
> Do not point it at a server exposed on the internet without HTTPS.

## Screenshots

<p>
  <img src="docs/screenshots/home.jpg" width="49%" alt="Home screen: Continue watching and the videos">
  <img src="docs/screenshots/chat-beside.jpg" width="49%" alt="Playback with the chat beside the video">
  <img src="docs/screenshots/chat-over.jpg" width="49%" alt="Playback with the chat over the video, bottom right">
  <img src="docs/screenshots/chat-settings.jpg" width="49%" alt="Chat settings menu over the video">
</p>

Home screen · chat beside the video · chat over the video · chat settings (Down key). Titles and chat blurred.

## Remote control during playback

| Key | Action |
|---|---|
| OK / Play-Pause | Pause / resume |
| Left / Right | −10 s / +10 s (hold to go faster) |
| Up | Progress bar and controls |
| Down or Menu | Chat settings (beside, over the video, hidden, background, text size) |
| CH+ | Chat over the video: position (8 spots) · Chat beside: left / right |
| CH− | Chat over the video: height (20 → 100 %) · Chat beside: width |
| Back | Leave (position is saved) |

## Install

Download the APK from the latest [release](../../releases), then with developer mode enabled on the TV:

```
adb connect TV-IP-ADDRESS
adb install -r GanymedeTV-x.y.z.apk
adb disconnect TV-IP-ADDRESS
```

On first launch, enter your Ganymede server address (e.g. `http://192.168.1.20:4800`) and your Ganymede account.

### Update

Download the new APK from the [releases](../../releases) and install it over the previous one:

```
adb connect TV-IP-ADDRESS
adb install -r GanymedeTV-x.y.z.apk
adb disconnect TV-IP-ADDRESS
```

`-r` replaces the app and keeps your server, account and chat settings.
If `adb` answers `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, the installed copy was signed with another key
(e.g. built by yourself): remove it with `adb uninstall app.ganymedetv`, then install again (you will have to sign in again).

The app follows the TV language (English, French; English for any other language). To choose another one, open the gear on the home screen → Language.

To add a language: copy `app/src/main/res/values/strings.xml` into `values-xx/`, translate it, and add `xx` to `AppLanguage.AVAILABLE` and to `resourceConfigurations` in `app/build.gradle.kts`. A test checks that nothing is missing.

## Build

```
./gradlew assembleDebug
```

→ `app/build/outputs/apk/debug/app-debug.apk`, signed with Android's debug key and installable with `adb install`.
(`assembleRelease` gives an unsigned APK unless a signing key is set up in `keystore/signing.properties`.)
A build of your own cannot be installed over the releases, which are signed with another key: uninstall first.

Every push to `main` is tested and built by GitHub Actions. When `versionName` (in `app/build.gradle.kts`)
changes, the `vX.Y.Z` release is created automatically with the signed APK, and its notes come from
[CHANGELOG.md](CHANGELOG.md) (a new version needs its section there).

## Thanks

- [Ganymede](https://github.com/Zibbp/ganymede), whose API this app uses.
- [SmartTwitchTV](https://github.com/fgl27/SmartTwitchTV), for the idea of a chat adjusted with CH+ / CH−.

Not affiliated with Twitch or with the Ganymede authors.

## License

[GPL-3.0](LICENSE)
