# Changelog

Each release on GitHub takes its notes from the matching section below.

## [1.3.5] - 2026-12-20

### Changed
- New app banner and icon: Ganymede, the moon, on a night sky. The icon is now a vector, sharp on every TV.

## [1.3.4] - 2026-12-19

### Fixed
- The home screen decides where the selection goes when it gets the focus (at start-up and back from the player), instead of Android picking the settings gear. Nothing is selected while the lists load, then the most recently watched video is.

## [1.3.3] - 2026-12-19

### Changed
- "Continue watching" keeps its cards and order until the app is restarted; coming back from the player only updates the progress bars.

### Fixed
- Back from the player, the selection reliably stays on the video that was playing.
- A move made on the remote right after coming back is no longer undone.

## [1.3.2] - 2026-12-19

### Fixed
- Back from the player, the video that was playing stays selected instead of the settings gear.

## [1.3.1] - 2026-12-19

### Fixed
- Home screen: on arrival, the most recently watched video (top left of "Continue watching") is selected, instead of the newest video of the grid.
- Back from the player, the video that was playing stays selected, on the card it was opened from.
- The focused card of "Continue watching" is no longer cut when it grows.

## [1.3.0] - 2026-12-19

### Added
- The app is available in English and French and follows the TV language (English for any other language).
- Settings screen (gear on the home screen): language (automatic, English, French), account and sign-out.
- Version number shown next to the title on the home screen.

### Changed
- Dates are shown in the app's language.
- Sign-out moved from the home screen to Settings.
- The APK only contains English and French.

## [1.2.0] - 2026-12-19

### Changed
- The chat over the video is glued to the screen edges; only the corners facing the picture are rounded.

### Fixed
- The newest chat message is always shown in full; only the oldest messages are cut, at the top.

## [1.1.0] - 2026-12-19

### Added
- Chat over the video, with an adjustable background from transparent to opaque.
- CH+ moves the chat around the screen (8 spots), CH− changes its height (20 to 100 %), like SmartTwitchTV.
- Chat menu on the Down key: display (beside, over, hidden), position, height, background, side, width, text size.
- Chat settings are kept from one video to the next.

## [1.0.0] - 2026-12-19

### Added
- Sign-in to a Ganymede server, with automatic sign-in again when the session expires.
- Archived videos with a channel filter and a "Continue watching" row.
- Direct MP4 playback with remote-control shortcuts (pause, −10 s / +10 s, faster when held).
- Chat replayed in sync, with Twitch, 7TV, BTTV and FFZ emotes and badges.
- Watch progress shared with Ganymede's web player.
