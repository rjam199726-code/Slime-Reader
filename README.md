# Slime Reader

An Android-first, local-first ebook reader project.

## Alpha 0.1 status

This is the initial application shell:
- Jetpack Compose interface
- Library grid/list toggle
- Local document picker for EPUB, PDF and TXT
- In-memory catalog for the prototype
- Search by imported filename
- Light/dark appearance toggle

**Not implemented yet:** EPUB/PDF rendering, persistent database, reading progress, annotations, drawing, translation, TTS, custom fonts/themes, additional formats or synchronization. These are planned milestones, not working features in this starter.

## Open in Android Studio

1. Install Android Studio and a compatible Android SDK (API 35).
2. Open this folder as an existing Gradle project.
3. Allow Gradle to sync.
4. Connect an Android device with USB debugging enabled, or use an emulator.
5. Press Run.

The project uses Android Gradle Plugin 8.7.3 and Kotlin 2.0.21.

## Planned architecture

- `reader/`: format-specific reading engines (Readium for EPUB/PDF integration planned)
- `library/`: document import, metadata and collections
- `annotations/`: highlights, notes and drawings
- `translation/`: dictionary and translation providers
- `data/`: Room persistence and DataStore preferences
- `sync/`: optional WebDAV/Nextcloud synchronization

## Project identity

App name: Slime Reader  
Application ID: `com.slime.reader`  
Version: `0.1.0-alpha`
