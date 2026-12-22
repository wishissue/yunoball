# Yunoball design (0.20.0)

Six themes on one native Android layout (Material 3 shapes, ripples, tonal surfaces).
All UI is code (`Main.java`, `Views.java`); the tokens live in `Main.tokens()`.

## Colour (neutral only)
| Token | Light | Dark | Used for |
|---|---|---|---|
| bg0 | #FFFFFF | #000000 | page |
| sc / sch / schh | #F4F4F4 / #EDEDED / #E5E5E5 | #141414 / #1C1C1C / #262626 | tonal surfaces (cards, nav bar, search) |
| fg / dim | #0D0D0D / #5F5F5F | #F2F2F2 / #A0A0A0 | text |
| pri / onPri | #0D0D0D / #FFFFFF | #F2F2F2 / #0A0A0A | filled buttons, selected chip, updates banner |
| secC | #E3E3E3 | #333333 | nav indicator, tonal buttons |
| outline / line | #C4C4C4 / #E6E6E6 | #4A4A4A / #262626 | strokes, dividers |

The table above is Mono. Other themes tint these tokens (see `Main.tokens`). Theme follows the system by default (Settings > Appearance: System / Light / Dark).

## Type
Plus Jakarta Sans (Regular, Medium, Bold, ExtraBold) for the interface; Bagel Fat One only for the hero line and big numbers. Fonts ship as static TTFs in `assets/fonts`.

## Shape
Icons 27% rounded square, buttons and chips pill, cards 24-28dp, banners and status cards 28-32dp, screenshots 24-28dp.

## Layouts
- **Home (Store, All):** search bar, hero line, updates banner (only when there are updates), Featured carousel (tall screenshot cards), Browse (two-column category tiles), shelves of the top categories.
- **Category / search:** filter chips, title with count, list rows. Each row: icon, name, one line, install button (Get / Update / Open / progress pill).
- **Updates:** large title, status card (inverted black/white with a big count and Update all, or a calm "all caught up" card), then rows showing `installed -> new` versions.
- **Library:** count, rows with Open (and "update ready" notes), friendly empty state.
- **Settings:** identity card, then grouped sections (Appearance, Updates, Catalog, Community). Material switches, segmented theme picker.
- **App detail:** big icon and name, full-width primary button plus tonal icon buttons, install state, three info tiles, screenshots, About card.
- **Navigation:** Material 3 navigation bar with a spring pill indicator and an updates badge.

## Motion
Same spring language as before (`Fx`): nav indicator, switch, page fade/slide, detail sheet, home reveal. "Animations" in Settings turns all of it off.

## Waves
Waves mean work: progress edges, and the Updates card. They move only while something is happening, and stand still when "Animations" is off.

## Themes
Six palettes (`Main.PAL`), light and dark. Mono is black and white and Clay is terracotta on paper. Cocoa, Forest, Ocean and Yellow follow one recipe: a near-neutral page, a muted accent (`pri`), and two pale companions (`secC`, `ter`). Large areas are never a saturated colour (`Main.soft`). Shapes live in `Shapes.java`:

| Theme | Cards | Badges |
|---|---|---|
| Mono | even | circle |
| Cocoa | neat top, round base | squircle |
| Clay | crisp | circle |
| Forest | leaf | leaf |
| Ocean | high crest, flat base | drop |
| Yellow | very round | scalloped sun |

## Mods
Patched third-party clients are off by default and need agreement to the terms screen (the Mods switch under the repository list). They are labelled in lists and on their page, and get a Browse tile. Paid-feature cracks and piracy apps are never listed.

## Remote, keyboard and screen readers (0.20)
- Everything focusable shows the same 2dp ring. While a sheet, app page, viewer or settings overlay is open, focus is held inside it (`Main.trapFocus`) and goes back to the previous control when it closes.
- TV: starts on the tab bar. L1/R1 switch tabs, Search focuses search, Menu opens Settings, F5 or Y refreshes. Content is a centred column, never wider than 720dp (`Main.colW`).
- TalkBack: buttons name their app, tabs and chips announce selection, switches announce on/off, titles are headings. New text goes in `res/values/strings.xml`.

## Favorites and sorting (0.20)
Favorites is a chip and a Home shelf (heart icon), stored as the `fav` set. The list has one Sort button (outlined, under the title) that opens a sheet with four choices.
