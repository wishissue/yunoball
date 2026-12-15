# Changelog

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
