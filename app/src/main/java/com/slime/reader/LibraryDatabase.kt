package com.slime.reader

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class BookRecord(val id: Long, val name: String, val uri: String, val format: String)

class LibraryDatabase(context: Context) : SQLiteOpenHelper(context.applicationContext, "slime_reader.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE books (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, uri TEXT NOT NULL UNIQUE, format TEXT NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun addBook(name: String, uri: String, format: String) {
        val values = ContentValues().apply {
            put("name", name)
            put("uri", uri)
            put("format", format)
        }
        writableDatabase.insertWithOnConflict("books", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun getBooks(): List<BookRecord> {
        val result = mutableListOf<BookRecord>()
        readableDatabase.query("books", arrayOf("id", "name", "uri", "format"), null, null, null, null, "id DESC").use { cursor ->
            while (cursor.moveToNext()) {
                result += BookRecord(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getString(3))
            }
        }
        return result
    }

    fun removeBook(id: Long) {
        writableDatabase.delete("books", "id = ?", arrayOf(id.toString()))
    }
}
