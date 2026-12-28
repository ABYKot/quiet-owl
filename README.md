# Quiet Owl

A free, quiet browser for Android and Windows. It blocks ads, pop-ups, trackers and scam sites, and gives every video skip, speed and sleep controls.

**Download:** see [Releases](../../releases). Android 10 or later, Windows 10 or 11 (test version).

## What it does

- Blocks ads, pop-ups, forced redirects and trackers, with filters that update by themselves
- Warns about dangerous and copycat sites, tries secure connections first, cleans tracking codes from links and checks downloads
- Adds 10-second skip, speed, a sleep timer, Watch later and Continue watching to any site's video
- Reader view, private tabs, bookmarks, history, translation, in-app downloads, text size, wallpapers, a living owl with moving backgrounds, dark and light themes, backup file
- Android only: ad filter for Chrome, Brave, Opera and other browsers, offline pages, tab groups, QR scanner, app lock

It does not hide your IP address and cannot remove a virus already on a device. No blocker stops everything.

## What is in this repository

| Folder | Contents |
|---|---|
| `core/`, `app/`, `assets/`, `res/` | The Android app, in plain Java |
| `windows/` | The Windows app, in C# with WebView2. Its engine is generated from `core/` |
| `website/` | The download site |
| `libs/`, `stubs/` | QR reading library and build stubs |
| `tools/`, `test/` | Build scripts and tests |

`tools/build.sh` builds the APK and makes a new `signing.p12` on its first run. Keep yours private and never commit it. A build signed with another key cannot update the official app.

## Contact

Found an ad that gets through, a broken site or a security problem? Write to ayk.dev.arena@gmail.com.

## Licence

GPLv3, see [LICENSE.txt](LICENSE.txt). Other people's work used here is listed in [NOTICE.md](NOTICE.md).
