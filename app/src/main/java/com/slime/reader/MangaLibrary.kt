package com.slime.reader


data class MangaSeriesRecord(val id: Long, val title: String, val author: String, val description: String, val sourceName: String, val status: String)
data class MangaChapterRecord(val id: Long, val mangaId: Long, val title: String, val chapterNumber: Double, val sourceUrl: String, val isRead: Boolean, val isDownloaded: Boolean)

class MangaDatabase(context: Context) : SQLiteOpenHelper(context.applicationContext, "slime_manga.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE manga_series (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, author TEXT NOT NULL DEFAULT '', description TEXT NOT NULL DEFAULT '', source_name TEXT NOT NULL DEFAULT 'Local', status TEXT NOT NULL DEFAULT 'Plan to Read')")
        db.execSQL("CREATE TABLE manga_chapters (id INTEGER PRIMARY KEY AUTOINCREMENT, manga_id INTEGER NOT NULL, title TEXT NOT NULL, chapter_number REAL NOT NULL DEFAULT 0, source_url TEXT NOT NULL DEFAULT '', is_read INTEGER NOT NULL DEFAULT 0, is_downloaded INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(manga_id) REFERENCES manga_series(id) ON DELETE CASCADE)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun getMangaSeries(): List<MangaSeriesRecord> {
        val rows = mutableListOf<MangaSeriesRecord>()
        readableDatabase.query("manga_series", arrayOf("id","title","author","description","source_name","status"), null,null,null,null,"title COLLATE NOCASE ASC").use { c ->
            while (c.moveToNext()) rows += MangaSeriesRecord(c.getLong(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5))
        }
        return rows
    }
    fun addMangaSeries(title: String, author: String, description: String, source: String): Long {
        val values = ContentValues().apply { put("title",title.trim()); put("author",author.trim()); put("description",description.trim()); put("source_name",source.trim().ifBlank { "Local" }) }
        return writableDatabase.insert("manga_series",null,values)
    }
    fun getMangaChapters(mangaId: Long): List<MangaChapterRecord> {
        val rows = mutableListOf<MangaChapterRecord>()
        readableDatabase.query("manga_chapters",arrayOf("id","manga_id","title","chapter_number","source_url","is_read","is_downloaded"),"manga_id = ?",arrayOf(mangaId.toString()),null,null,"chapter_number ASC").use { c ->
            while (c.moveToNext()) rows += MangaChapterRecord(c.getLong(0),c.getLong(1),c.getString(2),c.getDouble(3),c.getString(4),c.getInt(5) != 0,c.getInt(6) != 0)
        }
        return rows
    }
    fun addMangaChapter(mangaId: Long, title: String, number: Double, url: String): Long {
        val values = ContentValues().apply { put("manga_id",mangaId); put("title",title.trim()); put("chapter_number",number); put("source_url",url.trim()) }
        return writableDatabase.insert("manga_chapters",null,values)
    }
    fun updateMangaStatus(id: Long, status: String) { val v = ContentValues().apply { put("status",status) }; writableDatabase.update("manga_series",v,"id = ?",arrayOf(id.toString())) }
    fun updateMangaChapterRead(id: Long, read: Boolean) { val v = ContentValues().apply { put("is_read",if(read) 1 else 0) }; writableDatabase.update("manga_chapters",v,"id = ?",arrayOf(id.toString())) }
}

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MangaLibraryScreen(database: MangaDatabase, onBack: () -> Unit) {
    var series by remember { mutableStateOf(database.getMangaSeries()) }
    var selected by remember { mutableStateOf<MangaSeriesRecord?>(null) }
    var showAddSeries by remember { mutableStateOf(false) }
    var showAddChapter by remember { mutableStateOf(false) }
    var chapters by remember(selected?.id) { mutableStateOf(selected?.let { database.getMangaChapters(it.id) } ?: emptyList()) }
    var showDelete by remember { mutableStateOf(false) }

    fun refreshSeries() { series = database.getMangaSeries() }
    fun refreshChapters() { chapters = selected?.let { database.getMangaChapters(it.id) } ?: emptyList() }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (selected != null) selected = null else onBack() }) {
                Icon(Icons.Default.ArrowBack, "Back")
            }
            Column(Modifier.weight(1f)) {
                Text("SLIME READER", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, letterSpacing = 2.sp)
                Text(if (selected == null) "Manga library" else selected!!.title, fontSize = 25.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            if (selected == null) {
                IconButton(onClick = { showAddSeries = true }) { Icon(Icons.Default.Add, "Add manga") }
            } else {
                IconButton(onClick = { showAddChapter = true }) { Icon(Icons.Default.Add, "Add chapter") }
            }
        }
        if (selected == null) {
            Text("${series.size} series on your bookshelf", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            if (series.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.MenuBook, null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Your manga bookshelf is empty.", fontWeight = FontWeight.SemiBold)
                        Text("Add a series to create its chapter list.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = { showAddSeries = true }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Add manga") }
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(series, key = { it.id }) { manga ->
                        Card(Modifier.fillMaxWidth().clickable { selected = manga; chapters = database.getMangaChapters(manga.id) }, shape = RoundedCornerShape(16.dp)) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(Modifier.size(62.dp, 82.dp), shape = RoundedCornerShape(9.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.MenuBook, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(30.dp)) }
                                }
                                Spacer(Modifier.width(13.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(manga.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                    if (manga.author.isNotBlank()) Text(manga.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${database.getMangaChapters(manga.id).size} chapters • ${manga.sourceName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(manga.status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val manga = selected!!
            Text("${chapters.size} chapters • ${manga.sourceName}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (manga.description.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(manga.description, style = MaterialTheme.typography.bodySmall, maxLines = 4)
            }
            var statusMenu by remember(manga.id) { mutableStateOf(false) }
            Box {
                TextButton(onClick = { statusMenu = true }) { Text("Status: ${manga.status}") }
                DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                    listOf("Reading", "Plan to Read", "Completed", "On Hold", "Dropped").forEach { status ->
                        DropdownMenuItem(text = { Text(status) }, onClick = {
                            database.updateMangaStatus(manga.id, status)
                            selected = manga.copy(status = status)
                            refreshSeries()
                            statusMenu = false
                        })
                    }
                }
            }
            HorizontalDivider()
            if (chapters.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("No chapters added yet.", fontWeight = FontWeight.SemiBold)
                        Text("Chapter entries can be stored here while source integration is developed.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = { showAddChapter = true }) { Icon(Icons.Default.Add, null); Text("Add chapter") }
                    }
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(chapters, key = { it.id }) { chapter ->
                        ListItem(
                            headlineContent = { Text(chapter.title, fontWeight = FontWeight.Medium) },
                            supportingContent = { Text(if (chapter.isDownloaded) "Downloaded" else manga.sourceName, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                            leadingContent = { Checkbox(checked = chapter.isRead, onCheckedChange = { checked -> database.updateMangaChapterRead(chapter.id, checked); refreshChapters() }) },
                            trailingContent = { if (chapter.isDownloaded) Icon(Icons.Default.MenuBook, "Downloaded") },
                            modifier = Modifier.clickable { database.updateMangaChapterRead(chapter.id, !chapter.isRead); refreshChapters() }
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    if (showAddSeries) {
        var title by remember { mutableStateOf("") }
        var author by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var source by remember { mutableStateOf("Local") }
        AlertDialog(
            onDismissRequest = { showAddSeries = false },
            title = { Text("Add manga to bookshelf") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Manga title") }, singleLine = true)
                    OutlinedTextField(author, { author = it }, label = { Text("Author (optional)") }, singleLine = true)
                    OutlinedTextField(description, { description = it }, label = { Text("Description (optional)") }, minLines = 2)
                    OutlinedTextField(source, { source = it }, label = { Text("Source name") }, singleLine = true)
                }
            },
            confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = { database.addMangaSeries(title, author, description, source.ifBlank { "Local" }); refreshSeries(); showAddSeries = false }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { showAddSeries = false }) { Text("Cancel") } }
        )
    }

    if (showAddChapter && selected != null) {
        var title by remember { mutableStateOf("") }
        var number by remember { mutableStateOf("") }
        var sourceUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddChapter = false },
            title = { Text("Add chapter") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Chapter title") }, singleLine = true)
                    OutlinedTextField(number, { number = it }, label = { Text("Chapter number") }, singleLine = true)
                    OutlinedTextField(sourceUrl, { sourceUrl = it }, label = { Text("Source URL (optional)") }, singleLine = true)
                }
            },
            confirmButton = { TextButton(enabled = title.isNotBlank() && number.toDoubleOrNull() != null, onClick = {
                database.addMangaChapter(selected!!.id, title, number.toDouble(), sourceUrl)
                refreshChapters()
                showAddChapter = false
            }) { Text("Add chapter") } },
            dismissButton = { TextButton(onClick = { showAddChapter = false }) { Text("Cancel") } }
        )
    }
}
