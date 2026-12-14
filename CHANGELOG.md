# Changelog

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
