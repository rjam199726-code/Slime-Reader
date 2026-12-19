# Slime Reader

An Android-first, local-first ebook reader project.

## Alpha 0.3 status

The app currently includes:
- Jetpack Compose library with grid/list layouts
- Import and catalog EPUB, PDF and TXT files
- SQLite-backed library entries that persist between launches
- Best-effort persistable read access to imported document URIs
- Filename search and safe removal of library entries
- Basic TXT reading with adjustable text size and continuous scrolling
- Saved TXT scroll position, restored when reopening a book
- Light/dark library appearance toggle (not yet persisted)

**Not implemented yet:** EPUB rendering, PDF rendering, TXT highlights/bookmarks/notes, metadata extraction, persistent appearance preferences, drawing, translation, dictionary, TTS, custom fonts, additional formats or synchronization. EPUB and PDF files can be imported and cataloged but cannot yet be read in this alpha.

## Open in Android Studio

1. Install Android Studio and a compatible Android SDK (API 35).
2. Open this folder as an existing Gradle project.
3. Allow Gradle to sync.
4. Connect an Android device with USB debugging enabled, or use an emulator.
5. Press Run.

The project uses Android Gradle Plugin 8.7.3 and Kotlin 2.0.21.

## Planned architecture

- `reader/`: EPUB/PDF reading engines and reading preferences
- `library/`: document import, metadata and collections
- `annotations/`: highlights, notes and drawings
- `translation/`: dictionary and translation providers
- `data/`: persistence and preferences
- `sync/`: optional WebDAV/Nextcloud synchronization

## Project identity

App name: Slime Reader  
Application ID: `com.slime.reader`  
Version: `0.3.0-alpha`
