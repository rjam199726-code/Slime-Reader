package com.slime.reader

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import java.io.InputStream
import java.io.OutputStream

data class CollectionRecord(val id: Long, val name: String)
data class BookAnnotation(val id: Long, val bookId: Long, val type: String, val content: String, val location: String, val createdAt: Long)
data class VocabularyEntry(val id: Long, val word: String, val definition: String, val translation: String, val sourceLanguage: String, val targetLanguage: String, val example: String, val bookTitle: String, val createdAt: Long)
data class ReadingStats(val totalSeconds: Long, val sessionCount: Int, val booksOpened: Int, val finishedBooks: Int)

data class BookRecord(val id: Long, val name: String, val uri: String, val format: String, val coverUri: String?, val author: String, val series: String, val genre: String, val publisher: String, val readingStatus: String, val progressPercent: Int, val lastReadAt: Long, val manualOrder: Int)

class LibraryDatabase(private val appContext: Context) : SQLiteOpenHelper(appContext.applicationContext, "slime_reader.db", null, 12) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE books (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, uri TEXT NOT NULL UNIQUE, format TEXT NOT NULL)")
        db.execSQL("CREATE TABLE reading_progress (book_id INTEGER PRIMARY KEY, scroll_px INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE)")
        db.execSQL("CREATE TABLE epub_progress (book_id INTEGER PRIMARY KEY, locator_json TEXT NOT NULL, FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE)")
        db.execSQL("ALTER TABLE books ADD COLUMN cover_uri TEXT")
        db.execSQL("ALTER TABLE books ADD COLUMN author TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE books ADD COLUMN series TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE books ADD COLUMN genre TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE books ADD COLUMN publisher TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE books ADD COLUMN reading_status TEXT NOT NULL DEFAULT 'Want to Read'")
        db.execSQL("ALTER TABLE books ADD COLUMN manual_order INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE TABLE collections (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE)")
        db.execSQL("CREATE TABLE book_collections (book_id INTEGER NOT NULL, collection_id INTEGER NOT NULL, PRIMARY KEY(book_id, collection_id), FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE, FOREIGN KEY(collection_id) REFERENCES collections(id) ON DELETE CASCADE)")
        db.execSQL("CREATE TABLE reading_sessions (id INTEGER PRIMARY KEY AUTOINCREMENT, book_id INTEGER NOT NULL, started_at INTEGER NOT NULL, duration_seconds INTEGER NOT NULL, FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE)")
        db.execSQL("CREATE TABLE book_progress (book_id INTEGER PRIMARY KEY, progress_percent INTEGER NOT NULL DEFAULT 0, last_read_at INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE)")
        db.execSQL("CREATE TABLE annotations (id INTEGER PRIMARY KEY AUTOINCREMENT, book_id INTEGER NOT NULL, type TEXT NOT NULL, content TEXT NOT NULL DEFAULT '', location TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL, FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE)")
        db.execSQL("CREATE TABLE vocabulary (id INTEGER PRIMARY KEY AUTOINCREMENT, word TEXT NOT NULL, definition TEXT NOT NULL DEFAULT '', translation TEXT NOT NULL DEFAULT '', source_language TEXT NOT NULL DEFAULT '', target_language TEXT NOT NULL DEFAULT '', example TEXT NOT NULL DEFAULT '', book_title TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE IF NOT EXISTS reading_progress (book_id INTEGER PRIMARY KEY, scroll_px INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE)")
        }
        if (oldVersion < 3) {
            db.execSQL("CREATE TABLE IF NOT EXISTS epub_progress (book_id INTEGER PRIMARY KEY, locator_json TEXT NOT NULL, FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE)")
        }
        if (oldVersion < 4) db.execSQL("ALTER TABLE books ADD COLUMN cover_uri TEXT")
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE books ADD COLUMN author TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE books ADD COLUMN series TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE books ADD COLUMN genre TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE books ADD COLUMN publisher TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 6) db.execSQL("ALTER TABLE books ADD COLUMN reading_status TEXT NOT NULL DEFAULT 'Want to Read'")
        if (oldVersion < 7) {
            db.execSQL("CREATE TABLE collections (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE)")
            db.execSQL("CREATE TABLE book_collections (book_id INTEGER NOT NULL, collection_id INTEGER NOT NULL, PRIMARY KEY(book_id, collection_id), FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE, FOREIGN KEY(collection_id) REFERENCES collections(id) ON DELETE CASCADE)")
        }
        if (oldVersion < 8) {
            db.execSQL("CREATE TABLE reading_sessions (id INTEGER PRIMARY KEY AUTOINCREMENT, book_id INTEGER NOT NULL, started_at INTEGER NOT NULL, duration_seconds INTEGER NOT NULL, FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE)")
        }
        if (oldVersion < 9) db.execSQL("CREATE TABLE book_progress (book_id INTEGER PRIMARY KEY, progress_percent INTEGER NOT NULL DEFAULT 0, last_read_at INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE)")
        if (oldVersion < 10) db.execSQL("CREATE TABLE annotations (id INTEGER PRIMARY KEY AUTOINCREMENT, book_id INTEGER NOT NULL, type TEXT NOT NULL, content TEXT NOT NULL DEFAULT '', location TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL, FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE)")
        if (oldVersion < 11) db.execSQL("CREATE TABLE vocabulary (id INTEGER PRIMARY KEY AUTOINCREMENT, word TEXT NOT NULL, definition TEXT NOT NULL DEFAULT '', translation TEXT NOT NULL DEFAULT '', source_language TEXT NOT NULL DEFAULT '', target_language TEXT NOT NULL DEFAULT '', example TEXT NOT NULL DEFAULT '', book_title TEXT NOT NULL DEFAULT '', created_at INTEGER NOT NULL)")
        if (oldVersion < 12) {
            db.execSQL("ALTER TABLE books ADD COLUMN manual_order INTEGER NOT NULL DEFAULT 0")
            val legacyBookIds = mutableListOf<Long>()
            db.query("books", arrayOf("id"), null, null, null, null, "id DESC").use { cursor ->
                while (cursor.moveToNext()) legacyBookIds += cursor.getLong(0)
            }
            legacyBookIds.forEachIndexed { position, bookId ->
                val values = ContentValues().apply { put("manual_order", position) }
                db.update("books", values, "id = ?", arrayOf(bookId.toString()))
            }
        }
    }

    fun getEpubLocator(bookId: Long): String? {
        readableDatabase.query("epub_progress", arrayOf("locator_json"), "book_id = ?", arrayOf(bookId.toString()), null, null, null).use {
            return if (it.moveToFirst()) it.getString(0) else null
        }
    }

    fun saveEpubLocator(bookId: Long, locatorJson: String) {
        val values = ContentValues().apply {
            put("book_id", bookId)
            put("locator_json", locatorJson)
        }
        writableDatabase.insertWithOnConflict("epub_progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun addBook(name: String, uri: String, format: String, coverUri: String? = null) {
        val nextOrder = (readableDatabase.rawQuery("SELECT COALESCE(MAX(manual_order), -1) + 1 FROM books", null).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 })
        val values = ContentValues().apply { put("name", name); put("uri", uri); put("format", format); put("cover_uri", coverUri); put("manual_order", nextOrder) }
        writableDatabase.insertWithOnConflict("books", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun getBooks(): List<BookRecord> {
        val result = mutableListOf<BookRecord>()
        readableDatabase.query("books", arrayOf("id", "name", "uri", "format", "cover_uri", "author", "series", "genre", "publisher", "reading_status", "manual_order"), null, null, null, null, "manual_order ASC, id DESC").use { cursor ->
            while (cursor.moveToNext()) result += BookRecord(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getString(3), if (cursor.isNull(4)) null else cursor.getString(4), cursor.getString(5), cursor.getString(6), cursor.getString(7), cursor.getString(8), cursor.getString(9), getProgressPercent(cursor.getLong(0)), getLastReadAt(cursor.getLong(0)), cursor.getInt(10))
        }
        return result
    }

    fun updateBookMetadata(id: Long, name: String, author: String, series: String, genre: String, publisher: String) {
        val values = ContentValues().apply { put("name", name.trim()); put("author", author.trim()); put("series", series.trim()); put("genre", genre.trim()); put("publisher", publisher.trim()) }
        writableDatabase.update("books", values, "id = ?", arrayOf(id.toString()))
    }

    fun getCollections(): List<CollectionRecord> {
        val result = mutableListOf<CollectionRecord>()
        readableDatabase.query("collections", arrayOf("id", "name"), null, null, null, null, "name COLLATE NOCASE ASC").use { cursor ->
            while (cursor.moveToNext()) result += CollectionRecord(cursor.getLong(0), cursor.getString(1))
        }
        return result
    }

    fun addCollection(name: String): Long {
        val values = ContentValues().apply { put("name", name.trim()) }
        return writableDatabase.insertWithOnConflict("collections", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun addBookToCollection(bookId: Long, collectionId: Long) {
        val values = ContentValues().apply { put("book_id", bookId); put("collection_id", collectionId) }
        writableDatabase.insertWithOnConflict("book_collections", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    // Points a book at a new file. Progress, shelves and highlights stay attached to the book.
    // Returns false if another library entry already uses that file.
    fun updateBookUri(bookId: Long, uri: String): Boolean {
        val values = ContentValues().apply { put("uri", uri) }
        return writableDatabase.updateWithOnConflict("books", values, "id = ?", arrayOf(bookId.toString()), SQLiteDatabase.CONFLICT_IGNORE) > 0
    }

    fun updateCover(bookId: Long, coverUri: String) {
        val values = ContentValues().apply { put("cover_uri", coverUri) }
        writableDatabase.update("books", values, "id = ?", arrayOf(bookId.toString()))
    }

    fun saveManualOrder(bookIds: List<Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            bookIds.forEachIndexed { index, bookId ->
                val values = ContentValues().apply { put("manual_order", index) }
                db.update("books", values, "id = ?", arrayOf(bookId.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun deleteCollection(id: Long) {
        writableDatabase.delete("book_collections", "collection_id = ?", arrayOf(id.toString()))
        writableDatabase.delete("collections", "id = ?", arrayOf(id.toString()))
    }

    fun getBookCollectionIds(bookId: Long): Set<Long> {
        val result = mutableSetOf<Long>()
        readableDatabase.query("book_collections", arrayOf("collection_id"), "book_id = ?", arrayOf(bookId.toString()), null, null, null).use { cursor ->
            while (cursor.moveToNext()) result.add(cursor.getLong(0))
        }
        return result
    }

    fun setBookCollections(bookId: Long, collectionIds: Set<Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("book_collections", "book_id = ?", arrayOf(bookId.toString()))
            collectionIds.forEach { collectionId ->
                val values = ContentValues().apply { put("book_id", bookId); put("collection_id", collectionId) }
                db.insertWithOnConflict("book_collections", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateReadingStatus(id: Long, status: String) {
        val values = ContentValues().apply { put("reading_status", status) }
        writableDatabase.update("books", values, "id = ?", arrayOf(id.toString()))
    }

    fun getProgress(bookId: Long): Int {
        readableDatabase.query("reading_progress", arrayOf("scroll_px"), "book_id = ?", arrayOf(bookId.toString()), null, null, null).use {
            return if (it.moveToFirst()) it.getInt(0) else 0
        }
    }

    fun saveProgress(bookId: Long, scrollPx: Int) {
        val values = ContentValues().apply { put("book_id", bookId); put("scroll_px", scrollPx.coerceAtLeast(0)) }
        writableDatabase.insertWithOnConflict("reading_progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getProgressPercent(bookId: Long): Int = readableDatabase.query("book_progress", arrayOf("progress_percent"), "book_id = ?", arrayOf(bookId.toString()), null, null, null).use { if (it.moveToFirst()) it.getInt(0).coerceIn(0, 100) else 0 }

    fun getLastReadAt(bookId: Long): Long = readableDatabase.query("book_progress", arrayOf("last_read_at"), "book_id = ?", arrayOf(bookId.toString()), null, null, null).use { if (it.moveToFirst()) it.getLong(0) else 0L }

    fun saveBookProgress(bookId: Long, percent: Int) {
        val values = ContentValues().apply { put("book_id", bookId); put("progress_percent", percent.coerceIn(0, 100)); put("last_read_at", System.currentTimeMillis() / 1000L) }
        writableDatabase.insertWithOnConflict("book_progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun recordReadingSession(bookId: Long, startedAt: Long, durationSeconds: Long) {
        val stamp = ContentValues().apply { put("last_read_at", System.currentTimeMillis() / 1000L) }
        val changed = writableDatabase.update("book_progress", stamp, "book_id = ?", arrayOf(bookId.toString()))
        if (changed == 0) { stamp.put("book_id", bookId); stamp.put("progress_percent", 0); writableDatabase.insert("book_progress", null, stamp) }
        if (durationSeconds <= 0) return
        val values = ContentValues().apply {
            put("book_id", bookId)
            put("started_at", startedAt)
            put("duration_seconds", durationSeconds.coerceAtMost(86400L))
        }
        writableDatabase.insert("reading_sessions", null, values)
    }

    fun getReadingStats(): ReadingStats {
        var totalSeconds = 0L
        var sessionCount = 0
        var booksOpened = 0
        readableDatabase.rawQuery("SELECT COALESCE(SUM(duration_seconds), 0), COUNT(*), COUNT(DISTINCT book_id) FROM reading_sessions", null).use { cursor ->
            if (cursor.moveToFirst()) {
                totalSeconds = cursor.getLong(0)
                sessionCount = cursor.getInt(1)
                booksOpened = cursor.getInt(2)
            }
        }
        val finishedBooks = readableDatabase.rawQuery("SELECT COUNT(*) FROM books WHERE reading_status = ?", arrayOf("Finished")).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
        return ReadingStats(totalSeconds, sessionCount, booksOpened, finishedBooks)
    }

    fun getBookReadingSeconds(bookId: Long): Long {
        readableDatabase.rawQuery("SELECT COALESCE(SUM(duration_seconds), 0) FROM reading_sessions WHERE book_id = ?", arrayOf(bookId.toString())).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
    }

    fun getVocabulary(): List<VocabularyEntry> {
        val result = mutableListOf<VocabularyEntry>()
        readableDatabase.query("vocabulary", arrayOf("id", "word", "definition", "translation", "source_language", "target_language", "example", "book_title", "created_at"), null, null, null, null, "word COLLATE NOCASE ASC").use { cursor ->
            while (cursor.moveToNext()) result += VocabularyEntry(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getString(3), cursor.getString(4), cursor.getString(5), cursor.getString(6), cursor.getString(7), cursor.getLong(8))
        }
        return result
    }

    fun addVocabulary(word: String, definition: String, translation: String, sourceLanguage: String, targetLanguage: String, example: String, bookTitle: String): Long {
        val values = ContentValues().apply {
            put("word", word.trim()); put("definition", definition.trim()); put("translation", translation.trim())
            put("source_language", sourceLanguage.trim()); put("target_language", targetLanguage.trim())
            put("example", example.trim()); put("book_title", bookTitle.trim())
            put("created_at", System.currentTimeMillis() / 1000L)
        }
        return writableDatabase.insert("vocabulary", null, values)
    }

    fun deleteVocabulary(id: Long) {
        writableDatabase.delete("vocabulary", "id = ?", arrayOf(id.toString()))
    }

    fun getAnnotations(bookId: Long): List<BookAnnotation> {
        val result = mutableListOf<BookAnnotation>()
        readableDatabase.query("annotations", arrayOf("id", "book_id", "type", "content", "location", "created_at"), "book_id = ?", arrayOf(bookId.toString()), null, null, "created_at DESC").use { cursor ->
            while (cursor.moveToNext()) result += BookAnnotation(cursor.getLong(0), cursor.getLong(1), cursor.getString(2), cursor.getString(3), cursor.getString(4), cursor.getLong(5))
        }
        return result
    }

    fun addAnnotation(bookId: Long, type: String, content: String, location: String): Long {
        val values = ContentValues().apply {
            put("book_id", bookId); put("type", type); put("content", content.trim())
            put("location", location); put("created_at", System.currentTimeMillis() / 1000L)
        }
        return writableDatabase.insert("annotations", null, values)
    }

    fun deleteAnnotation(id: Long) {
        writableDatabase.delete("annotations", "id = ?", arrayOf(id.toString()))
    }

    fun removeBook(id: Long) {
        writableDatabase.delete("reading_sessions", "book_id = ?", arrayOf(id.toString()))
        writableDatabase.delete("reading_progress", "book_id = ?", arrayOf(id.toString()))
        writableDatabase.delete("epub_progress", "book_id = ?", arrayOf(id.toString()))
        writableDatabase.delete("book_progress", "book_id = ?", arrayOf(id.toString()))
        writableDatabase.delete("book_collections", "book_id = ?", arrayOf(id.toString()))
        writableDatabase.delete("annotations", "book_id = ?", arrayOf(id.toString()))
        writableDatabase.delete("books", "id = ?", arrayOf(id.toString()))
    }

    fun exportBackup(output: OutputStream) {
        val db = writableDatabase
        db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
            if (cursor.moveToFirst() && cursor.getInt(0) != 0) {
                throw IllegalStateException("The library database is busy. Close the reader and try the backup again.")
            }
        }
        close()
        appContext.getDatabasePath("slime_reader.db").inputStream().use { it.copyTo(output) }
        output.flush()
    }

    fun restoreBackup(input: InputStream) {
        val databaseFile = appContext.getDatabasePath("slime_reader.db")
        val temporaryFile = File(appContext.cacheDir, "slime-reader-restore-" + System.currentTimeMillis() + ".db")
        try {
            input.use { source -> temporaryFile.outputStream().use { destination -> source.copyTo(destination) } }
            val checkDb = SQLiteDatabase.openDatabase(temporaryFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            try {
                if (checkDb.version != 12) {
                    throw IllegalArgumentException("This backup was made with an incompatible Slime Reader database version.")
                }
                checkDb.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                    if (!cursor.moveToFirst() || cursor.getString(0) != "ok") {
                        throw IllegalArgumentException("The selected file is not a valid Slime Reader database backup.")
                    }
                }
                val requiredTables = setOf("books", "reading_progress", "epub_progress", "collections", "book_collections", "reading_sessions", "book_progress", "annotations", "vocabulary")
                val foundTables = mutableSetOf<String>()
                checkDb.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { cursor ->
                    while (cursor.moveToNext()) foundTables += cursor.getString(0)
                }
                if (!foundTables.containsAll(requiredTables)) {
                    throw IllegalArgumentException("This database backup is missing Slime Reader data tables.")
                }
            } finally {
                checkDb.close()
            }
            close()
            databaseFile.parentFile?.mkdirs()
            temporaryFile.copyTo(databaseFile, overwrite = true)
            File(databaseFile.absolutePath + "-wal").delete()
            File(databaseFile.absolutePath + "-shm").delete()
            writableDatabase
        } finally {
            temporaryFile.delete()
        }
    }

}
