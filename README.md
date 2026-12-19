# Slime Reader

An Android-first, local-first ebook reader project.

## Alpha 0.8 status

Alpha 0.8 adds persistent appearance preferences using Android SharedPreferences:
- Light/dark app theme is remembered after closing and reopening the app
- Library grid/list choice is remembered
- TXT reader font size is remembered (12–32 sp)
- Preferences are stored locally on the device and do not require an account or network connection

## Alpha 0.7 foundation

The app currently includes:
- Jetpack Compose library with grid/list layouts
- Import and catalog EPUB, PDF and TXT files
- SQLite-backed library entries that persist between launches
- Best-effort persistable read access to imported document URIs
- Filename search and safe removal of library entries
- TXT reader with continuous scrolling, adjustable text size and saved scroll position
- PDF reader using Android's native PdfRenderer
- PDF previous/next page controls and saved page position
- Background PDF rendering with an error/retry state
- Readium Kotlin Toolkit 3.0.0 opens imported EPUB publications
- EPUBs render through Readium’s native Android EPUB navigator, hosted inside the Compose app
- EPUB navigator currently starts in continuous scrolling mode
- EPUB reading locations are saved as Readium Locators in SQLite and restored when reopening a book
- Java 17 compile options and core-library desugaring configured for Readium

**Important:** The initial EPUB opening and rendering path is now implemented, but it has not yet been compiled or device-tested. EPUB table of contents UI, page/scroll mode preferences, and reader customization are not implemented yet. The saved-location callback currently uses Readium pagination events; continuous-scroll behavior needs device verification. PDF zoom and continuous multi-page reading, highlights, bookmarks, notes, metadata extraction, persistent appearance preferences, drawing, translation, dictionary, TTS, custom fonts, additional formats and synchronization are also not implemented yet.

## Open in Android Studio

1. Install Android Studio and a compatible Android SDK (API 35).
2. Open this folder as an existing Gradle project.
3. Allow Gradle to sync and download dependencies.
4. Connect an Android device with USB debugging enabled, or use an emulator.
5. Press Run.

The project currently uses Android Gradle Plugin 8.7.3 and Kotlin 2.0.21. Readium 3.0.0 is the EPUB engine dependency baseline; its integration and build compatibility still need verification in Android Studio.

## Planned architecture

- `reader/`: Readium EPUB/PDF navigator integration and reading preferences
- `library/`: document import, metadata and collections
- `annotations/`: highlights, notes and drawings
- `translation/`: dictionary and translation providers
- `data/`: persistence and preferences
- `sync/`: optional WebDAV/Nextcloud synchronization

## Project identity

App name: Slime Reader  
Application ID: `com.slime.reader`  
Version: `0.8.0-alpha`
