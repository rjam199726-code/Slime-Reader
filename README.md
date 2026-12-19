# Slime Reader

An Android-first, local-first ebook reader project.

## Alpha 1.11 status

Alpha 1.11 replaces the external Google Translate handoff with in-app, on-device translation for selected EPUB and TXT text:
- The reader opens a translation dialog without leaving Slime Reader
- ML Kit identifies the selected text's source language automatically
- Choose a target language from English, Japanese, Korean, Simplified Chinese, Spanish, French, German, Italian, Portuguese, Russian, Arabic and Hindi
- Translation models download on first use; once downloaded, those language pairs can translate on-device without an internet connection
- The APK requests internet access only so ML Kit can download language models
- Translation depends on Google's supported on-device language pairs; unsupported or undetected source languages show an in-app message

This feature has been added to the source but has not yet been compiled or tested on a device. Version 1.11.0-alpha uses version code 21.

# Slime Reader

An Android-first, local-first ebook reader project.

## Alpha 1.8 status

Alpha 1.8 adds a local vocabulary notebook:
- Open the vocabulary notebook from the library or any EPUB, PDF or TXT reader
- Save a word or phrase with a definition, translation, source and target language, and an example sentence
- Search saved entries across words, definitions, translations, examples and source-book titles
- Delete individual entries
- Vocabulary is stored locally in SQLite; database version 11 adds the vocabulary table without removing earlier library data

The current version is a manual vocabulary and translation notebook. It does not yet fetch dictionary definitions or machine translations automatically, and it does not yet offer audio pronunciation or spaced-repetition review. These changes have not yet been compiled or device-tested.

# Alpha 1.7 status

Alpha 1.7 introduces a local annotations organizer for EPUB, PDF and TXT:
- Add bookmarks, saved highlight passages/labels, and free-form notes from each reader toolbar
- Each item is associated with a reading location: TXT scroll offset, PDF page, or the current EPUB reading context
- Browse saved items for the current book and delete individual entries
- Annotation records are stored in SQLite and are removed when the corresponding book is removed
- Database version 10 adds the annotations table while preserving existing library and reading data

Highlights are currently stored as user-entered passage text or labels. Automatic text selection, colored in-page highlighting, and one-tap navigation back to an annotation are not implemented yet. These changes have not yet been compiled or device-tested.

# Alpha 1.6 status

Alpha 1.6 adds saved reading progress across supported formats:
- A local progress record stores percentage complete and the most recent reading timestamp for each book
- TXT progress is estimated from scroll position, PDF progress from the current page, and EPUB progress from the current page callback
- Grid cards and list entries show a progress bar and percentage once progress is available
- Existing reading positions and reading-time history are preserved; database version 9 adds the progress table
- Progress is approximate for paginated EPUB/PDF content and scroll-based TXT content; it is not a precise word-count estimate

These changes have not yet been compiled or device-tested.

# Alpha 1.5 status

Alpha 1.5 adds a local reading-time tracker and a basic statistics dashboard:
- Reading sessions are recorded for EPUB, PDF and TXT readers
- Time is counted only while the app is in the foreground and the reader is active
- Session duration is measured with the monotonic elapsed-realtime clock and saved when the app leaves the foreground or the reader closes
- The dashboard shows total recorded reading time, session count, distinct books opened and books marked Finished
- Reading sessions are stored locally in SQLite and removed when their book is removed from the library
- Database version 8 adds the reading_sessions table; existing library data and reading locations are preserved

Statistics begin accumulating after Alpha 1.5 is installed; earlier reading time cannot be reconstructed. These changes have not yet been compiled or device-tested.

## Alpha 1.4 status

Alpha 1.4 introduces custom collections (shelves):
- Create named shelves for any reading category
- Assign one book to multiple shelves from its book-details editor
- Browse a shelf using the collection chips above the library
- Manage and delete shelves without deleting the books inside them
- Collection membership is stored locally in SQLite
- Database version 7 creates the collections and book-to-collection relationship tables

These changes have not yet been compiled or device-tested.

## Alpha 1.3 status

Alpha 1.3 adds basic library organization:
- Reading status for each book: Want to Read, Currently Reading, or Finished
- Reading status is stored in SQLite and remains after app restarts
- Sort the library by recently added, title, author, or series
- Filter the library by EPUB, PDF or TXT format
- Filter the library by reading status
- Search matches book title, author, series and genre
- Existing metadata editor now includes reading status

The database is upgraded to version 6. Existing books are assigned the default status "Want to Read" during migration. These changes have not yet been compiled or device-tested.

## Alpha 1.2 status

Alpha 1.2 expands the library experience:
- EPUB cover artwork is extracted from EPUB package metadata when available
- PDF books use a generated first-page cover preview
- Folder import recursively discovers EPUB, PDF and TXT files in selected folders and subfolders
- Duplicate document URIs are skipped
- Library entries can edit title, author, series, genre and publisher
- Book metadata is stored locally in SQLite and survives app restarts
- Android status and navigation bar insets are applied to the main app surface
- Custom pink slime-with-book adaptive launcher icon

These additions have not yet been compiled or device-tested. Folder scanning and cover extraction currently run during import and should be performance-tested with large libraries.

## Alpha 1.1 status

Alpha 1.1 brings customizable reading appearance to EPUB books using Readium's EPUB preference API:
- Adjustable text size
- Serif, sans-serif, monospace and OpenDyslexic font choices
- Light, sepia and dark reading themes
- Adjustable line height
- Adjustable page margins
- Left-aligned or justified text
- EPUB appearance preferences are saved locally and restored when the book is reopened
- Preferences are applied when the navigator opens and updated while the reader is active
- Existing EPUB table of contents and saved reading-location behavior remain in place

The appearance settings are applied through Readium's `EpubPreferences` and `EpubNavigatorFragment.submitPreferences` APIs. These changes have not yet been compiled or device-tested. Some publisher-authored EPUB styling may be overridden so the reader's appearance settings can take effect; individual books may still render differently depending on their markup and CSS.

## Alpha 1.0 foundation

- EPUB table of contents is available from the reader toolbar when the book provides one
- Nested EPUB contents entries are displayed with indentation
- Selecting a contents entry navigates directly to that location using Readium
- PDF page indicator is an actionable page-jump control
- PDF page jumping validates the requested page and limits navigation to the document's valid range
- EPUB locator and PDF page progress continue to be saved locally

## Alpha 0.9 foundation

- Serif, sans-serif and monospace font choices for TXT
- Default, warm cream and dark reading-page colors
- Compact, normal and relaxed line spacing
- Left-aligned or justified text
- Appearance choices are saved locally and restored when the TXT reader is reopened
- Font size remains adjustable from 12–32 sp and persists between sessions

These TXT controls apply only to TXT books. EPUB now has its own independent appearance settings.

## Alpha 0.8 foundation

- Light/dark app theme is remembered after closing and reopening the app
- Library grid/list choice is remembered
- TXT reader font size is remembered
- Preferences are stored locally on the device and do not require an account or network connection

## Earlier reader foundation

- Jetpack Compose library with grid/list layouts
- Import and catalog EPUB, PDF and TXT files
- SQLite-backed library entries that persist between launches
- Best-effort persistable read access to imported document URIs
- Filename search and safe removal of library entries
- TXT reader with continuous scrolling, adjustable text size and saved scroll position
- PDF reader using Android's native PdfRenderer, previous/next navigation and saved page position
- Background PDF rendering with an error/retry state
- Readium Kotlin Toolkit 3.0.0 opens imported EPUB publications in its native Android navigator
- EPUB reading locations are saved as Readium Locators in SQLite and restored when reopening a book
- Java 17 compile options and core-library desugaring configured for Readium

**Important:** The EPUB reader, EPUB appearance integration and table-of-contents integration have not yet been compiled or device-tested. EPUB continuous-scroll progress callbacks need device verification. PDF zoom and continuous multi-page reading, PDF appearance settings, PDF text-selection highlights, annotation jump-back, metadata extraction, imported custom fonts, drawing tools, built-in dictionary/translation services, TTS, additional formats and synchronization are not implemented yet. EPUB and TXT currently provide selection-based Google Translate shortcuts, not an offline translation engine.

## Open in Android Studio

1. Install Android Studio and a compatible Android SDK (API 35).
2. Open this folder as an existing Gradle project.
3. Allow Gradle to sync and download dependencies.
4. Connect an Android device with USB debugging enabled, or use an emulator.
5. Press Run.

The project currently uses Android Gradle Plugin 8.7.3 and Kotlin 2.0.21. Readium 3.0.0 is the EPUB engine dependency baseline; its integration and build compatibility still need verification in Android Studio.

## Planned architecture

- reader/: Readium EPUB/PDF navigator integration and reading preferences
- library/: document import, metadata and collections
- annotations/: highlights, notes and drawings
- translation/: dictionary and translation providers
- data/: persistence and preferences
- sync/: optional WebDAV/Nextcloud synchronization

## Project identity

App name: Slime Reader  
Application ID: `com.slime.reader`  
Version: `1.10.0-alpha`


## Alpha 1.9 — selectable TXT text, real highlights and translation actions

- TXT reading now uses selectable native text. Long-press and select a word or passage to open the contextual actions.
- Added yellow, pink and green persistent highlights. Highlight ranges are saved against the original TXT character offsets and rendered with colored background spans when the book is reopened.
- Added Translate from the text-selection menu, opening Google Translate with the selected text and English as the target language.
- Added Save to vocabulary from the same selection menu.
- The annotations list now creates bookmarks and notes; actual text highlights are created from a text selection rather than manually typing a passage.
- Important format limitation: this selection/highlight implementation currently applies to TXT books. The current PDF reader displays rasterized pages and the EPUB reader uses Readium's navigator, so their selectable-text highlighting and selection translation need separate format-specific integrations; they are not claimed as fixed in this release.
- Version 1.9.0-alpha, version code 19.


## Alpha 1.10 — EPUB text selection, highlights and translation

- Added Readium's EPUB text-selection context menu with yellow, pink and green highlight actions.
- EPUB highlights are stored using the selected Readium Locator and rendered through Readium's Decoration API, so they follow the selected text when font size, margins or pagination change.
- EPUB selection actions include Translate (Google Translate, auto-detect to English) and Save to vocabulary.
- Saved EPUB highlights are restored when the book is reopened.
- TXT selection/highlight/translation actions from Alpha 1.9 remain available.
- Version 1.10.0-alpha, version code 20.
- Build and on-device verification are still required; the APK workflow remains manual-only.
