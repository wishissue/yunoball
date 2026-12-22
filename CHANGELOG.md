# Changelog

## 0.28.0
- Cocoa, Forest, Ocean and Yellow redone: near-white or charcoal pages, one muted accent and two pale companion colours.
- Every theme has its own shape again: Forest's leaf is back, plus new ones for Cocoa, Ocean and Yellow.
- In those four themes the updates card is a soft panel instead of a solid block of colour.
- Featured cards take a gentler tint from their app icon.

## 0.27.0
- The widget and the app now agree about updates: skipped, pinned and already updated apps drop off the widget.
- Cleaner widget: flat panels and slim bars instead of the waves along the bottom.
- The Yellow theme now matches the icon.

## 0.26.0
**New face**
- The yellow smiley is the app icon.
- Six redone themes: Mono, Cocoa, Clay, Forest, Ocean and Yellow, with previews in Settings.

**Widget**
- Rebuilt around waves: tiles and downloads fill like liquid, with layouts for small, wide, tall and large sizes.
- New "Match app" look (the default) follows your theme. Pick again if you had chosen another look.

**Speed**
- The widget is drawn in the background, so tapping Get or Cancel no longer waits for it.
- Unchanged widgets and resting waves are no longer redrawn.

## 0.25.0
**Fewer permissions**
- Yunoball no longer asks to see every app on your phone, or to delete apps. It only sees apps you can open or switch on, so a few apps with no icon may not be recognised as installed.
- Uninstall now opens Android's own app page, where you tap Uninstall.
- Built for Android 16.
- "Update all" from a notification or another app always asks first.

**Looks**
- Wave progress on the install buttons, the Updates card and the Yunoball update window.

## 0.24.2
**Updates**
- Yunoball checks for its own update each time you open it.
- The background check now notifies you about a new Yunoball version.

## 0.24.1
**Sources**
- If the main IzzyOnDroid server can't be reached, Yunoball now uses one of its official mirrors.

## 0.24.0
**Updates**
- If a download is signed with a different key than the app on your phone, Yunoball stops before installing and explains why, including that switching means uninstalling and losing the app's data.
- The Updates screen shows a short "What's new" line under an app when its listing has notes for that version.
- New **Only while charging on Wi-Fi** switch in Settings, for the background update check.

**App page**
- A pinned app, or one whose current version you skipped, says so on its page.
- "Fits your phone" appears when the listing has a build for your device.

**Backup**
- A backup now includes your library. After you restore it, Yunoball offers to install the apps that aren't on the phone yet.

**Shortcuts**
- Long-press the Yunoball icon for Updates and Search (Android 7.1 and newer).

## 0.23.2
**Widget keeps up**
- Download progress now moves on the widget while the download runs, not only when it starts and ends.
- Finishing an install removes it from the widget's update count straight away.
- The widget's 15-minute refresh now also looks for new updates every couple of hours, so "N apps need an update" shows up without opening Yunoball. It follows your Wi-Fi-only setting.

## 0.23.1
**Updates arrive sooner**
- Yunoball now asks each installed app's own project for its newest release (GitHub, GitLab or Codeberg) instead of trusting a list that can be hours or days behind. An update is only shown when that release really has an APK. Mods and repositories that hold many apps still follow the catalog.
- Checked when you open the app, on pull-to-refresh (which now waits for the answer before saying "All up to date"), and by the background check, which now runs every 6 hours instead of 12.

## 0.23.0
**Home screen widget**
- **One widget that shows what matters right now.** While an app downloads: a wavy progress ring or bar with its name, size and speed. When there are updates: "4 apps need an update", and only then. Otherwise: how your phone is doing (battery, memory, storage, and uptime or temperature on bigger sizes).
- No buttons to tap or hunt for. Tap it and it opens the right place in Yunoball.
- Drawn in Material 3 Expressive style: big rounded shape, scalloped cookie shapes, big friendly numbers. It is painted at the exact size you give it, in separate small, wide and tall layouts, so it never stretches or squeezes.
- Six looks: Dynamic (wallpaper colors, Android 12+), Mono, Ocean, Sunset, Forest and Berry, each with light and dark. Change it in Settings > Widget look, or from the widget's Reconfigure option.
- Phone stats refresh about every 15 minutes while the widget is on your home screen. It adds no permissions.

## 0.22.0
**Feels better**
- **Install button redesigned.** A lone app now says *Getting…* instead of *Queued*; *Queued* only shows when another app is genuinely ahead of it. A smooth liquid fill follows the percentage, then *Installing*, then a small spring pop when it becomes *Open*.
- The line under each app shows live progress: size so far and download speed.
- Sheets and app pages open with a soft spring. What is behind them gently blurs and steps back (Android 12+).
- **Gestures:** swipe from the left edge to go back (the page follows your finger), pull a sheet down to close it, swipe sideways between tabs, long-press an app for quick actions.

**Faster**
- Big files download over several connections at once. If a server does not support it, Yunoball quietly uses the normal resumable download.

**Modes**
- New **Device mode** in Settings: Auto, Mobile or TV. Mobile shows only phone apps, TV only TV apps. Auto picks by the device.

**Safer**
- Removed the "update without asking twice" feature and its permission, and the large-heap flag. Cleartext traffic is now explicitly off.
- The bundled first-run app list no longer includes patching tools or apps that mention unofficial Spotify/YouTube clients. They still load from your sources if you add them.

## 0.21.0
**Faster**
- Sources load **side by side**, so one slow server no longer holds the others back.
- Each app list is read once and remembered until it changes. Changing the theme no longer reads everything again.
- Refreshing no longer rebuilds the whole home screen over and over, and other tabs are built when first opened.

**Downloads and installs**
- Downloads keep going when you leave Yunoball, with a progress notification and a **Cancel** button.
- A dropped connection picks up where it stopped. A file that changed on the server starts again instead of being mixed up.
- Cancelling a queued app takes effect at once.
- A new version at the same address is no longer mistaken for an old download.
- On Android 12 and newer, apps that Yunoball installed can update without a second prompt.

**Adding apps**
- **Add an app** (Settings > Help and community, or share a link to Yunoball): paste a GitHub, GitLab or Codeberg link and Yunoball checks it, finds the APK, icon, screenshots, description and category by itself, then opens a ready GitHub request. Nothing to type but the link. **Add just for me** keeps it on your phone only.
- Pictures are found by reading the project’s own files, and every one is checked to be a real picture of a sensible size. They are checked again every three days: dead ones are dropped and the project is searched afresh. Losing internet never removes anything.
- Before sending, you can see the icon and screenshots that were found, remove any that are wrong, or add your own links. Every link is checked to be a real picture first. A profile picture is never taken as the app icon; if no icon exists, the first letter is shown.
- Pictures you choose travel in the request, so nothing is lost when it is approved.
- The approval workflow ignores an app that is already listed.

**Pictures that stop working fix themselves**
- If an app’s icon or screenshots are missing or don’t load, Yunoball looks through the project’s own files on your phone: first the same folder the old pictures were in (for a renamed screenshot, the closest name wins), then other languages’ store folders, screenshot folders and launcher icons. Only real pictures of a sensible size are used.
- This happens when an app’s page opens or its icon fails in a list, at most every three days per app, and only for projects hosted on GitHub or GitLab. It never removes anything when you are offline.

**Looks**
- New pop-ups and notifications in the app’s own style.
- Release notes show *bold*, lists, links and code properly.
- A new Yunoball version tells you what is inside, before and after updating.

**Fixes**
- The update check still runs after the phone restarts.
- The keyboard no longer covers text boxes on Android 15.
- Favorite, Pin and Skip no longer close the app page.
- Sharing an F-Droid app sends a real link.

## 0.20.0
**Install and trust**
- Signing key: an app's page shows the SHA-256 fingerprint of the installed copy, and of a kept download, so it can be compared with the developer's. Tap to copy.
- The stored signer id is now derived from SHA-256 instead of `hashCode()`. Older stored ids are still accepted, so mods installed before the upgrade keep matching.
- Optional GitHub token (Settings > Updates) lifts the anonymous rate limit. It is only ever sent to `api.github.com`.

**Finding apps**
- Favorites: a Favorite button on every app page, a Favorites shelf on Home, and a Favorites chip.
- Sort the app list: best match, recently updated, name A to Z or Z to A.
- Search now needs every word to match, so "video player" finds apps that mention both words anywhere.

**Updates**
- The "updates ready" notification opens the Updates tab. Names are sorted.
- New switch: Check on mobile data (the background check used to need an unmetered network).
- New row: Check for updates now (useful where there is no pull-to-refresh, like TV).

**TV, remote and keyboard**
- Focus can no longer escape to the screen behind a sheet or app page; it returns to where it was when the page closes.
- Starts focused on the tab bar on TV. Gamepad L1/R1 switch tabs, Search jumps to search, Menu opens Settings, F5 or Y refreshes.
- Proper 16:9 TV launcher banner.
- Content is a centred column up to 720dp wide on tablets and TVs.

**Accessibility**
- Get / Update / Open buttons name their app. Tabs announce their selected state and update count.
- Settings switches are announced as switches with their state, and read their description.
- Titles are marked as headings. Category chips announce when selected.

**Settings**
- Back up settings / Restore settings (Settings > Storage and sources): theme, sources, favorites, pins and skipped versions as a small JSON file. Restore only accepts known keys and https sources.

**Project**
- `strings.xml` added; text touched in this release lives there (older screens still have text in Java).
- ProGuard rules keep line numbers in crash reports. `build.sh` finds the JDK by itself. New `check` workflow compiles pull requests.
- Docs brought up to date.

## 0.19.0 and earlier
See the git history. Highlights: 0.6.0 icon-coloured banners, screenshot viewer with zoom, focus sheets, shorter home and settings, new smile logo.
