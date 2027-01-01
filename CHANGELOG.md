# Changelog

All notable changes to Merlin for Android are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added
- New first-run setup: welcome page, sign-in, a short setup (accent color, library card,
  deletion period) and saving the first article. Existing users see none of it.
- A one-time card on the first text article explains highlighting, reading aloud, the quote
  card and public links. "App tour" shows it again.
- The empty "Unread" list offers "Add link" and explains sharing.

### Changed
- The app tour is down to four cards (saving, navigation, reading menu, other Merlin apps).

### Fixed
- A single connection error while waiting for the login no longer aborts it.
- Sign-in errors are shown as understandable messages in the app's language.
- Rotating the device keeps the login page and the entered address.
- "Cancel" during a running check no longer saves the credentials anyway.

## [1.0.4]

### Changed
- The app starts with the saved article list right away and updates it from the server
  afterwards, instead of keeping the splash screen up until the server answered.
- Saved text articles open immediately; the server's state follows in the background.
- The app tour now also offers to share the link to the Firefox add-on.
- Settings are a short overview with subpages; every row shows the current state.
- Merlin detects by itself whether the server is the Nextcloud app or the standalone
  server; the choice at sign-in is gone. Servers without `/api/capabilities` are rejected.
- "Clear cache" no longer signs you out. Signing out now removes the saved articles,
  highlights and pending changes from the device (like iOS).

### Added
- Unread articles and their images are fetched in the background about every three hours,
  so they are available offline without opening the app (images only on Wi-Fi if that
  option is on; off when articles are not saved offline).
- Updates from GitHub (Settings → About, on by default): Merlin checks for a new release
  once a day or on demand, downloads the APK and opens the Android installer. Android 7 or
  later; not in the Google Play build.
- Reading statistics: places are shown on an OpenStreetMap map (Leaflet, BSD-2-Clause, bundled).
- Reading statistics (Settings → Statistics): websites, times of day, waiting times, places.
- Measured reading time, and optional places at full GPS accuracy when saving, archiving and
  reading (off by default, per device).
- New menu entry “Merlin apps and extensions” in the article list with links to the other Merlin platforms.
- Retention period for archived articles and favorites in the settings (like iOS and web).
- Appearance options (theme, font, size, line spacing, accent color) also in the settings.
- The settings show how much storage Merlin uses on the server and on the device,
  including downloaded read-aloud audio (like iOS).
- Share a subscription login with other accounts on your server (username or
  e-mail address), and remove logins shared with you. Needs a server with
  subscription sharing.
- Preparation for F-Droid: reproducible release builds, a GitHub Actions workflow
  that publishes the signed APK for `v*` tags, store metadata under `fastlane/`,
  and the AGPL `LICENSE` file (see `FDROID.md`).
- Read aloud: a download button in the player saves the audio for offline
  listening. The first download asks how long to keep it (until archived, 7 days
  or a custom number of days); it can be changed in the settings. Archiving or
  deleting an article always removes its audio.
  The download shows its progress in percent. Cards and list rows mark
  articles whose audio is on the device.
- "Read from here": select a word (or tap a highlight) in an article and tap the
  new button next to "Quote card" to have it read aloud from there. Needs a server
  with the matching merlin-nextcloud change; older servers start at the beginning.

### Changed
- Reports go to your own Merlin server instead of an external report backend.
  They are anonymous; by default the server passes them on to the Merlin
  developers, and the report sheet says so. Needs the matching merlin-nextcloud or standalone server.
- No more side menus, as on iOS: the article list has floating buttons at the top
  (tag filter, reminders, settings, search, add) and a floating dock at the bottom
  (text, video, audio, files, view menu, tags). The reader has a floating dock with
  back, archive, share and "…", and a fan button in landscape on phones.
- Hands-free reading now starts from the "…" menu; the button setting under
  Appearance is gone.
- The article list hides the Android navigation bar while you scroll down, as the
  reader already does.

### Added
- Read aloud, as on iOS: "Read Aloud" in the reader's "…" menu plays the article
  as spoken by the server's voice (Merlin server or merlin-nextcloud with the TTS
  daemon). A small player sits at the reader's dock and, as a mini player, at the
  bottom of the list. Playback continues with the screen off; the notification
  offers play/pause and stop.
- "Hide archived" as the first item of the gear menu while a tag is open. It
  replaces the eye button there, and the choice is remembered.
- Card view shows two columns in landscape, on phones and tablets.
- The full-screen image viewer shows the image caption and credit. Long captions
  are shortened; tap to read them in full. Tap the image to hide the caption
  and the page counter. Status and navigation bar are hidden while viewing.
- Sites Merlin cannot read are reported as soon as you save them (share sheet and
  "+"), and no article is created. Needs the matching merlin-nextcloud or
  standalone server.
- "Search on Genios" button on articles that are behind a paywall, for newspapers
  and magazines that public libraries offer through GENIOS, as on iOS and the web. It sits
  centred below the title image and appears
  once you tick a library you have a card for (under the subscription logins, or
  in the app tour) and opens that library's search in the browser with the author
  and the publication week; you sign in yourself. Not shown for sites where your
  own subscription login works.
- Videos remember their playback position and resume there, synced across
  devices with the server (Merlin server 1.1.1 or newer), as on iOS and the
  web. This covers the ARD/ZDF/3sat/Arte player, the lead video of an article
  and YouTube when the video is the article. Every video, and audio with a cover,
  now starts as cover plus play button, as on iOS; the player appears on tap
  and "Resume at …" is shown below the button. "Save reading position" also controls this.
- Audio players in the middle of an article (e.g. ARD Sounds episodes on ard.de)
  show the episode cover, and every player remembers its own playback position,
  synced across devices. Needs merlin-nextcloud 1.1.2.
- Reminders when saving: the share sheet has a "Remind me" row with quick
  choices (this evening, tomorrow, weekend, next week, own date and time). The
  reader's reminder sheet offers the same choices, and their times are set in
  Settings.
- Reminders and quick-choice times sync with the server across all devices
  (on app start and about every 15 minutes; needs merlin-nextcloud 1.1.4 or the
  matching standalone server). A hint warns when a reminder is less than 30
  minutes away.
- App tour on first start, as on iOS: a dimmed overlay with a spotlight on the
  element being explained and a card with progress dots, Back/Next and "Skip
  Tour". It covers adding articles (+), the navigation menu and view switch,
  swipe actions and sharing (list view only), the reader menu with Appearance,
  Tags, Reminders and Report on a demo article, highlights, undo via the
  snackbar, and finally the accent color. It appears once after login and can be
  started again from "App Tour" in the navigation menu.
- Requests to the Merlin server (API and file uploads) now send the User-Agent
  `MerlinApp-Android/<version>` instead of `okhttp/…`, matching
  `MerlinApp-iOS/1.0`, so the server can tell the platform.
- Quote card, as on iOS: selecting text (or tapping a highlight) shows a
  "Quote card" button above the color bar. It puts the passage on its own on
  blurred glass over the whole screen, with status and navigation bars hidden.
  Swipe sideways for eight backgrounds (the article itself, bubbles, sunset,
  ocean, hearts, rainbow, aurora, candy), drag the text, pinch to zoom it.
  "Design" offers font, size, color, blur strength and a glow behind the text;
  "Author"/"Source" add a "— Author · site.com" line. "Save Image" stores a PNG
  in Pictures/Merlin, "Share" opens the share sheet; both use exactly what is
  on screen, minus the buttons. A few seconds after opening, a hint suggests
  turning the phone for the other format ("Rotate phone for 16:9" in portrait,
  "… for 9:16" in landscape); the card stays open when the phone is turned and
  re-captures the article in the new format. Tap the glass, ✕ or Back to close. The button
  can be turned off in the Appearance sheet; all choices are stored on the
  device only. Text articles only.
- The app is now fully available in English and German. All screens, menus,
  dialogs, error messages, notifications and the reader header use string
  resources generated from `merlin-translations`. German devices get German;
  every other device language falls back to English. On Android 13+ the
  language can also be chosen per app in the system settings.
- Dates and times (reminders, share-link expiry, reader header) follow the
  app language, and reminder times respect the device's 12/24-hour setting.
- Free font choice in the reader's Appearance sheet: besides the four presets,
  "Installed font" opens a searchable list of every font family installed on
  the device (each shown in its own typeface). The chosen font applies to the
  article text and is stored on the device only; the server keeps receiving
  the preset, which also serves as fallback. Lists the system fonts
  (Android 10+: SystemFonts API, older: /system/fonts). Only fonts with Latin
  letters are listed; from font collections (.ttc) only the first face.

- Comments like on iOS (merlin-nextcloud only): "Kommentare (n)" in the reader
  menu opens a sheet with all threads (replies, edit own, delete, sort by text
  order or newest/oldest reply, links in comments are tappable). Selecting text
  offers "Kommentieren" next to the colors; commented passages are underlined in
  the author's color with a count badge, and tapping one opens its threads with
  "Im Text zeigen". Comments and highlights of guests arrive live over the
  server's push channel (SSE), which is closed while the reader is in the
  background. The share-link sheet gets the switch "Besucher dürfen markieren
  und kommentieren". Not compiled or run on a device yet.
- Tapping a highlight shows the color bar with the current color: change the
  color (keeps the id and its comments via `PUT api/highlights/{id}` where the
  server supports it), comment on it or remove it (with a confirmation when it
  has comments).
- Search in the article ("Im Artikel suchen" in the reader menu) for text and
  PDF articles, with "x von y" and previous/next.
- PDF reader with pdf.js (bundled, 4.10.38) instead of `PdfRenderer`: pinch zoom
  up to 5x with sharp re-rendering, text selection, highlights and comments
  stored as page + rectangles like on iOS and the web, search, and links in the
  PDF (opened in the browser). The WebView only loads the bundled assets and
  the cached PDF. Adds about 4 MB to the APK. Not compiled or run on a device
  yet.

### Changed

- Android backup no longer includes the login credentials. They are encrypted
  with a key from the device's keystore that is not backed up, so a restored
  copy could not be read on a new device. After a restore you log in again.
- HTTP request logging (method and URL in logcat) now only runs in debug
  builds.
- The app now targets Android 16 (API level 36), as Google Play requires for
  new apps and updates. Android 15 and later always draw apps edge to edge, so
  the app now does that too: the system bars are transparent and the app paints
  the areas behind them itself (app background, or the reader's background or
  accent color), keeping all content out of the bars, the camera cutout and the
  keyboard as before. The share sheet dims the sharing app up to the top edge
  and reaches down behind the navigation bar.
- Site icons are no longer fetched from DuckDuckGo. They were downloaded and
  cached for every article but never shown, and the request told DuckDuckGo
  the domain of each saved article (as on iOS).
- Privacy policy: removed the DuckDuckGo site icons, added archive.ph to the
  German version and the storage permission (Android 9 and older) to both.
- Highlights in text articles are applied by script instead of being baked into
  the HTML, so new highlights or comments no longer reload the page. Marks are
  wrapped in creation order like on iOS.
- Highlight and comment positions (XPaths) now count from the article content
  instead of `<body>`, like iOS and the web reader, so passages marked on
  Android show up there too. Highlights saved by older Android builds are still
  found by comparing their text.

### Added

- File metadata below file entries (merlin-nextcloud only): the "Metadaten"
  section the server puts below the content (file, EXIF/GPS, IPTC, XMP, ID3,
  QuickTime/MP4, PDF info) is now styled in the reader like on iOS, with
  collapsible groups. PDF entries, which render natively, open it from the
  reader menu as a sheet. Not compiled or run on a device yet.
- File entries share the file itself instead of the link (rows, cards,
  context menu and reader menu): the file is downloaded through the signed
  link from the metadata section with a "Datei wird geladen …" dialog
  (cancellable) and handed to the share sheet under its entry name, so
  Telegram, Signal, Gallery or Files get the real photo, video or PDF. Not
  compiled or run on a device yet.
- Paper texture as reader background like on iOS: the same tile (as black
  with alpha, which equals multiplying) is drawn in Compose behind the now
  transparent reader WebView over the light or sepia background and scrolls with the text;
  dark stays pure black. Switch "Papierstruktur" in the appearance sheet, on
  by default, local only. Not compiled or run on a device yet.
- Sepia: side menu, cards, dropdown menus and sheets use sepia tones instead
  of the light default surface colors.
- Settings → About links the privacy policy (PRIVACY.md) and offers "Entwickler
  kontaktieren", which opens a mail to the developer like on iOS.
- Share sheet like on iOS: a bottom sheet over the dimmed sharing app with the
  Merlin logo and a status line, tags as an indented tree (selecting a sub-tag
  selects its parents, deselecting a tag deselects its sub-tags), "Neuer Tag"
  for comma-separated new tags (Done on the keyboard saves) and the save button
  pinned below the scrolling content. Files can be shared too (one or several
  photos, videos, audio, PDFs or other files, merlin-nextcloud only): they are
  uploaded to the Nextcloud folder "Merlin Dateien" (large files in chunks)
  with progress, and get an entry with the chosen tags. Photos offer strong,
  light or no compression, each with a preview crop and the resulting size
  (last choice is remembered; EXIF incl. location is kept). Errors stay for
  10 s or until tapped. Unlike iOS there is no text recognition in photos yet.
  Not compiled or run on a device yet.
- Hands-free reading (auto-scroll) like on iOS: a new button in the middle of
  the reader's bottom bar starts it. While it runs, the bottom bar becomes a
  bar with pause/resume, a speed slider (10–150 dp/s, quadratic like on iOS,
  last setting is remembered) and a button to stop; it stays visible while
  scrolling. Touching the article pauses briefly and continues 1.5 s after
  letting go (and after a fling has stopped). Text selection, the menu, sheets,
  dialogs, the image viewer and leaving the app pause it until resumed; it
  stops at the end of the article and keeps the screen on while running.
  Works for PDFs too. The button can be hidden with "Freihand-Lesemodus" in
  the appearance sheet (on by default; local only, not synced). Not compiled
  or run on a device yet.
- Nested tags (merlin-nextcloud): the side menu shows tags as a tree whose
  parents expand and collapse (remembered across launches). Long-press a tag
  for "Umbenennen…", "Verschieben nach…" (pick a new parent or the top
  level; merlin-nextcloud) and "Tag löschen" (removes the tag and its sub-tags from all articles, articles are
  kept). Opening a tag and hiding a tag include its sub-tags, also offline.
  "Tags bearbeiten" and "Artikel hinzufügen" pick tags from the tree (a
  sub-tag selects its parents) and can create a new tag below another one.
  Not compiled or run on a device yet.
- Files tab (merlin-nextcloud): entries from "Merlin Dateien" appear under a
  new "Dateien" tab in the side menu with "Nicht geöffnet", favorites and
  archive. File entries can be renamed from the long-press menu and the
  reader menu ("Umbenennen…"); the extension stays and a taken name shows an
  error. PDF files open from the signed link in the entry instead of the
  Nextcloud Files URL. Not compiled or run on a device yet.

### Changed

- Setup: the server URL field on the onboarding screen now starts with
  "https://" like on iOS (Settings already did), so only the domain has to be
  typed; the login button stays disabled while only "https://" is there, and
  both URL fields open the URL keyboard without autocorrect. Not compiled or
  run on a device yet.
- Appearance sheet: the accent color circles show their colors again (they
  were empty unless selected). Not compiled or run on a device yet.
- Smoother scrolling. In the reader, the reading progress bar no longer
  rebuilds the whole screen on every scroll step; only the bar is redrawn.
  In the article list, the tag line of each row is a plain scrollable row
  instead of a nested lazy list. Not compiled or run on a device yet.
- Splash screen like on iOS: the logo now shows in full instead of being cut
  to a circle (it is drawn smaller so it fits inside the system's round icon
  area), and a loading indicator appears below it. The splash stays until the
  server settings and the first article list have loaded. If that takes more
  than 3 seconds, it asks "Im Offlinemodus starten?" and "Offline starten"
  opens the cached articles right away. The splash is white in light and dark
  mode, as on iOS. Not compiled or run on a device yet.
- PDF articles: a saved link to a PDF (server category `PDF`, or a URL ending
  in `.pdf`) opens in the reader as the document itself. The server stores only
  the URL; the app downloads the PDF from the source when the article is
  opened (own OkHttp client without the Merlin login), renders it page by page
  with the framework `PdfRenderer` and keeps a local copy for offline reading
  (`PdfCacheService`, pruned by the cache retention, on delete and by "Clear
  cache"). Reading progress and position restore work as for text articles.
  Limitations: no pinch zoom, text selection, highlights or appearance
  settings for PDFs; password-protected PDFs show a notice with "Im Browser
  öffnen". Not compiled or run on a device yet.

- Article list matches the iOS app: a side menu with Text/Video/Audio tabs,
  each with Continue, Unread, Favorites and Archive views and their counts,
  plus tags, list/card view, reminders and settings; a search button next to
  the menu button shows the search field; older articles load while scrolling; rows and cards show reading
  progress, a lock for paywalled articles and an "Archived" marker in mixed
  lists; actions are on long press (and swipe in the list view) instead of the
  star and ⋮ buttons; the default view syncs with the same values as iOS and
  the web app

- Support box in the reader: a note between two paragraphs ("Enjoying this
  article from …? Consider a subscription or a donation") linking to the
  source's subscription/donation page, in the user's accent color and with the
  icon of the article page as its own column on the left (2.5 em wide), spanning
  the full height of the box, with the text beside it vertically centred. Hidden when a paywall subscription login is
  active; not shown offline
- Support for connecting to a standalone `merlin-server` backend in addition
  to Nextcloud, selectable in onboarding and Settings
  (`CredentialsStore.BackendKind`)
- Onboarding flow with server URL entry and Nextcloud/`merlin-server` Login
  Flow v2 via Custom Tabs
- Offline-first article cache, image cache, and mutation queue (Room +
  WorkManager), with automatic drain on reconnect
- Article list with unread/favorite/archived filters, search, tag filtering,
  and swipe actions (archive, favorite, delete, share)
- Reader with adjustable appearance (theme, font, size, line height, accent
  color, progress bar edge), text highlighting, image lightbox, and article
  reporting
- Video playback in the reader for every video source the iOS app supports:
  native ARD Mediathek/ZDF/3sat/Arte playback (Media3/ExoPlayer), resolving
  the `/video-stream` endpoint with variant and subtitle-track selection (the
  cover image stays when no stream is available); YouTube embeds as a tappable
  preview card that starts the youtube-nocookie player in place; videos inside
  the article text (`figure.merlin-inline-media`, e.g. rbb24.de) and lead
  videos from the media marker (e.g. tagesschau.de) as an inline HTML5 player
  on the cover image, with fullscreen support. Not compiled or run on a
  device yet.
- Reminders for articles via `AlarmManager`, with a dedicated overview screen
- Cross-device reading-position sync with last-write-wins conflict resolution
- Share-to-Merlin support via the Android share sheet (`ShareActivity`)
- Settings screen: account management, connection test, reading preferences,
  cache management, and a developer mode
- Haptic feedback for key interactions
- Localization pipeline: string resources (`res/values(-de)/strings_i18n.xml`)
  generated from the shared `merlin-translations` source of truth; onboarding
  and settings screens migrated to `stringResource()`/`pluralStringResource()`
- Settings sync with offline retry (`SettingsSyncQueue`, `SettingsSyncWorker`):
  a failed settings push is marked dirty and retried via WorkManager once
  connectivity returns, instead of being silently dropped

### Fixed
- Reminders never asked for the notification permission, so they could not be
  set on Android 13 and later without enabling it by hand.
- Reminders were lost after a restart or app update.
- A YouTube video at the top of an article (e.g. heise.de c't uplink) is shown in
  place of the lead image and can be played, flush below the header like the image.

- Logging out in Settings now always returns to the login screen instead of
  showing "Unable to resolve host 'example.invalid'". Whether the list or the
  onboarding is shown now follows the stored credentials directly, and API
  calls without a configured server fail locally ("Nicht angemeldet") instead
  of being sent to the Retrofit placeholder host

- Title images that are screenshots with a transparent border and drop shadow
  (PNG/WebP) now really fill the width: the reader loads the title image itself
  and trims fully transparent edges (at most 15 % per side, so cut-out logos
  stay as they are). Before, the accent color showed through the border and the
  image looked like a card with a margin. Not compiled or run on a device yet.
- A lead video (e.g. rbb24.de) now fills the width before it plays: the
  preview image is drawn as the player's CSS background (`cover`) instead of
  the video's `poster`, which Android's WebView drew left-aligned and narrower
  when its aspect ratio differed from 16:9, leaving a strip of accent color on
  the right. Not compiled or run on a device yet.
- Reader: the end of the article (source or byline) is no longer half hidden
  behind the bottom bar. The text keeps the bar's height plus some space free
  at the bottom.
- The list now loads with the saved default view on launch, and switches to
  the server's default view once the server settings arrive (as on iOS).
  Before, the first load always used the built-in default.
- Offline, the side menu no longer shows 0 for every count and no tags: the
  last known counts and tags are stored on the device and shown until the
  server answers again, also after a cold start without a connection. A
  failed tag refresh keeps the current tags instead of clearing them. Logout
  and "Cache leeren" remove the stored state. Not compiled or run on a device
  yet.

### Known limitations

- Text-to-speech playback (Media3/ExoPlayer) is not yet implemented
- Onboarding tour is not yet implemented
- Real-time article updates use polling instead of an SSE stream
- Reading-position sync is fire-and-forget with no offline retry
- Most screens (article list/reader, onboarding tour, reminders, share,
  sheets) still have hardcoded strings and are not yet migrated to string
  resources
