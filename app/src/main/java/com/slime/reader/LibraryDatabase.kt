package com.slime.reader

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class BookRecord(val id: Long, val name: String, val uri: String, val format: String, val coverUri: String?, val author: String, val series: String, val genre: String, val publisher: String, val readingStatus: String)

class LibraryDatabase(context: Context) : SQLiteOpenHelper(context.applicationContext, "slime_reader.db", null, 6) {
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
        val values = ContentValues().apply { put("name", name); put("uri", uri); put("format", format); put("cover_uri", coverUri) }
        writableDatabase.insertWithOnConflict("books", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun getBooks(): List<BookRecord> {
        val result = mutableListOf<BookRecord>()
        readableDatabase.query("books", arrayOf("id", "name", "uri", "format", "cover_uri", "author", "series", "genre", "publisher", "reading_status"), null, null, null, null, "id DESC").use { cursor ->
            while (cursor.moveToNext()) result += BookRecord(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getString(3), if (cursor.isNull(4)) null else cursor.getString(4), cursor.getString(5), cursor.getString(6), cursor.getString(7), cursor.getString(8), cursor.getString(9))
        }
        return result
    }

    fun updateBookMetadata(id: Long, name: String, author: String, series: String, genre: String, publisher: String) {
        val values = ContentValues().apply { put("name", name.trim()); put("author", author.trim()); put("series", series.trim()); put("genre", genre.trim()); put("publisher", publisher.trim()) }
        writableDatabase.update("books", values, "id = ?", arrayOf(id.toString()))
    }

    fun updateReadingStatus(id: Long, status: String) {\n        val values = ContentValues().apply { put("reading_status", status) }\n        writableDatabase.update("books", values, "id = ?", arrayOf(id.toString()))\n    }\n\n    fun getProgress(bookId: Long): Int {
        readableDatabase.query("reading_progress", arrayOf("scroll_px"), "book_id = ?", arrayOf(bookId.toString()), null, null, null).use {
            return if (it.moveToFirst()) it.getInt(0) else 0
        }
    }

    fun saveProgress(bookId: Long, scrollPx: Int) {
        val values = ContentValues().apply { put("book_id", bookId); put("scroll_px", scrollPx.coerceAtLeast(0)) }
        writableDatabase.insertWithOnConflict("reading_progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeBook(id: Long) {
        writableDatabase.delete("reading_progress", "book_id = ?", arrayOf(id.toString()))
        writableDatabase.delete("epub_progress", "book_id = ?", arrayOf(id.toString()))
        writableDatabase.delete("books", "id = ?", arrayOf(id.toString()))
    }
}
