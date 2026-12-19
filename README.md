# Slime Reader

An Android-first, local-first ebook reader project.

## Alpha 0.2 status

The app currently includes:
- Jetpack Compose library interface
- Grid/list library layout toggle
- Import picker for EPUB, PDF and TXT files
- SQLite-backed library entries that survive app restarts
- Best-effort persistable read access to imported document URIs
- Filename search
- Remove a library entry without deleting the original file
- Light/dark appearance toggle (the selected appearance is not yet saved)

**Not implemented yet:** EPUB/PDF/TXT rendering, metadata extraction, reading progress, saved appearance preferences, highlights, notes, drawing, translation, dictionary, TTS, custom fonts, additional formats or synchronization. These remain planned features.

## Open in Android Studio

1. Install Android Studio and a compatible Android SDK (API 35).
2. Open this folder as an existing Gradle project.
3. Allow Gradle to sync.
4. Connect an Android device with USB debugging enabled, or use an emulator.
5. Press Run.

The project uses Android Gradle Plugin 8.7.3 and Kotlin 2.0.21.

## Planned architecture

- `reader/`: format-specific reading engines (Readium integration planned)
- `library/`: document import, metadata and collections
- `annotations/`: highlights, notes and drawings
- `translation/`: dictionary and translation providers
- `data/`: persistence and preferences
- `sync/`: optional WebDAV/Nextcloud synchronization

## Project identity

App name: Slime Reader  
Application ID: `com.slime.reader`  
Version: `0.2.0-alpha`
