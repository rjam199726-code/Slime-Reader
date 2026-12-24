package com.slime.reader

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.File

data class MangaSeriesRecord(
    val id: Long, val title: String, val author: String, val description: String,
    val sourceName: String, val status: String, val sourceUrl: String = "",
    val coverUrl: String = "", val genres: String = "", val publicationStatus: String = ""
)
data class MangaChapterRecord(
    val id: Long, val mangaId: Long, val title: String, val chapterNumber: Double,
    val sourceUrl: String, val isRead: Boolean, val isDownloaded: Boolean,
    val language: String = "", val groupName: String = "", val volume: String = "", val localPath: String = ""
)
data class MangaDexImport(
    val mangaId: String, val title: String, val author: String, val description: String,
    val publicationStatus: String, val coverUrl: String, val genres: String,
    val chapters: List<MangaDexChapter>
)
data class MangaDexChapter(
    val id: String, val title: String, val number: Double, val volume: String,
    val language: String, val groupName: String, val externalUrl: String = ""
)
data class MangaDexPageSet(val urls: List<String>, val chapterName: String)
data class MangaSourceChapter(
    val sourceId: String, val title: String, val number: Double, val volume: String = "",
    val language: String = "", val groupName: String = "", val sourceUrl: String = ""
)
data class MangaSourceImport(
    val sourceName: String, val sourceId: String, val sourceUrl: String,
    val title: String, val author: String, val description: String,
    val publicationStatus: String, val coverUrl: String, val genres: String,
    val chapters: List<MangaSourceChapter>
)


class MangaDatabase(context: Context) : SQLiteOpenHelper(context.applicationContext, "slime_manga.db", null, 3) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE manga_series (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, author TEXT NOT NULL DEFAULT '', description TEXT NOT NULL DEFAULT '', source_name TEXT NOT NULL DEFAULT 'Local', status TEXT NOT NULL DEFAULT 'Plan to Read', source_url TEXT NOT NULL DEFAULT '', source_id TEXT NOT NULL DEFAULT '', cover_url TEXT NOT NULL DEFAULT '', genres TEXT NOT NULL DEFAULT '', publication_status TEXT NOT NULL DEFAULT '')")
        db.execSQL("CREATE TABLE manga_chapters (id INTEGER PRIMARY KEY AUTOINCREMENT, manga_id INTEGER NOT NULL, title TEXT NOT NULL, chapter_number REAL NOT NULL DEFAULT 0, source_url TEXT NOT NULL DEFAULT '', is_read INTEGER NOT NULL DEFAULT 0, is_downloaded INTEGER NOT NULL DEFAULT 0, chapter_id TEXT NOT NULL DEFAULT '', language TEXT NOT NULL DEFAULT '', group_name TEXT NOT NULL DEFAULT '', volume TEXT NOT NULL DEFAULT '', local_path TEXT NOT NULL DEFAULT '', FOREIGN KEY(manga_id) REFERENCES manga_series(id) ON DELETE CASCADE)")
        db.execSQL("CREATE UNIQUE INDEX manga_chapter_source_id ON manga_chapters(chapter_id) WHERE chapter_id != ''")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE manga_series ADD COLUMN source_url TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE manga_series ADD COLUMN source_id TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE manga_series ADD COLUMN cover_url TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE manga_series ADD COLUMN genres TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE manga_chapters ADD COLUMN chapter_id TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE manga_chapters ADD COLUMN language TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE manga_chapters ADD COLUMN group_name TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE manga_chapters ADD COLUMN volume TEXT NOT NULL DEFAULT ''")
            db.execSQL("CREATE UNIQUE INDEX manga_chapter_source_id ON manga_chapters(chapter_id) WHERE chapter_id != ''")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE manga_series ADD COLUMN publication_status TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE manga_chapters ADD COLUMN local_path TEXT NOT NULL DEFAULT ''")
        }
    }

    fun getMangaSeries(): List<MangaSeriesRecord> {
        val rows = mutableListOf<MangaSeriesRecord>()
        readableDatabase.query("manga_series", arrayOf("id","title","author","description","source_name","status","source_url","cover_url","genres","publication_status"), null,null,null,null,"title COLLATE NOCASE ASC").use { c ->
            while (c.moveToNext()) rows += MangaSeriesRecord(c.getLong(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),c.getString(7),c.getString(8),c.getString(9))
        }
        return rows
    }
    fun addMangaSeries(title: String, author: String, description: String, source: String): Long {
        val values = ContentValues().apply { put("title",title.trim()); put("author",author.trim()); put("description",description.trim()); put("source_name",source.trim().ifBlank { "Local" }) }
        return writableDatabase.insert("manga_series",null,values)
    }
    fun addExternalMangaSeries(title: String, url: String): Long {
        val uri = Uri.parse(url.trim())
        require(uri.scheme == "https" || uri.scheme == "http") { "Enter a complete website URL beginning with https://." }
        val host = uri.host?.removePrefix("www.")?.ifBlank { "Website" } ?: "Website"
        val values = ContentValues().apply {
            put("title", title.trim().ifBlank { host })
            put("source_name", host)
            put("source_url", uri.toString())
            put("status", "Plan to Read")
        }
        return writableDatabase.insertOrThrow("manga_series", null, values)
    }
    fun importSourceManga(manga: MangaSourceImport): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val existing = db.query("manga_series", arrayOf("id"), "source_name = ? AND source_id = ?",
                arrayOf(manga.sourceName, manga.sourceId), null, null, null).use {
                if (it.moveToFirst()) it.getLong(0) else null
            }
            val values = ContentValues().apply {
                put("title", manga.title); put("author", manga.author); put("description", manga.description)
                put("source_name", manga.sourceName); put("source_url", manga.sourceUrl)
                put("source_id", manga.sourceId); put("cover_url", manga.coverUrl)
                put("genres", manga.genres); put("publication_status", manga.publicationStatus)
                if (existing == null) put("status", "Plan to Read")
            }
            val seriesId = if (existing == null) db.insertOrThrow("manga_series", null, values) else {
                db.update("manga_series", values, "id = ?", arrayOf(existing.toString()))
                existing
            }
            manga.chapters.forEach { chapter ->
                val cv = ContentValues().apply {
                    put("manga_id", seriesId); put("title", chapter.title); put("chapter_number", chapter.number)
                    put("source_url", chapter.sourceUrl); put("chapter_id", "${manga.sourceName.lowercase()}:${chapter.sourceId}")
                    put("language", chapter.language); put("group_name", chapter.groupName); put("volume", chapter.volume)
                }
                db.insertWithOnConflict("manga_chapters", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
            return seriesId
        } finally { db.endTransaction() }
    }

    fun importMangaDex(manga: MangaDexImport): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val existing = db.query("manga_series", arrayOf("id"), "source_id = ?", arrayOf(manga.mangaId), null, null, null).use { if (it.moveToFirst()) it.getLong(0) else null }
            val values = ContentValues().apply {
                put("title",manga.title); put("author",manga.author); put("description",manga.description)
                put("source_name","MangaDex"); put("source_url","https://mangadex.org/title/${manga.mangaId}")
                put("source_id",manga.mangaId); put("cover_url",manga.coverUrl); put("genres",manga.genres); put("publication_status",manga.publicationStatus)
                if (existing == null) put("status","Plan to Read")
            }
            val seriesId = if (existing == null) db.insertOrThrow("manga_series",null,values) else {
                db.update("manga_series",values,"id = ?", arrayOf(existing.toString())); existing
            }
            manga.chapters.forEach { chapter ->
                val cv = ContentValues().apply {
                    put("manga_id",seriesId); put("title",chapter.title); put("chapter_number",chapter.number)
                    put("source_url",chapter.externalUrl.ifBlank { "https://mangadex.org/chapter/${chapter.id}" }); put("chapter_id",chapter.id)
                    put("language",chapter.language); put("group_name",chapter.groupName); put("volume",chapter.volume)
                }
                db.insertWithOnConflict("manga_chapters",null,cv,SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
            return seriesId
        } finally { db.endTransaction() }
    }
    fun getMangaChapters(mangaId: Long): List<MangaChapterRecord> {
        val rows = mutableListOf<MangaChapterRecord>()
        readableDatabase.query("manga_chapters",arrayOf("id","manga_id","title","chapter_number","source_url","is_read","is_downloaded","language","group_name","volume","local_path"),"manga_id = ?",arrayOf(mangaId.toString()),null,null,"chapter_number ASC, title ASC").use { c ->
            while (c.moveToNext()) rows += MangaChapterRecord(c.getLong(0),c.getLong(1),c.getString(2),c.getDouble(3),c.getString(4),c.getInt(5) != 0,c.getInt(6) != 0,c.getString(7),c.getString(8),c.getString(9),c.getString(10))
        }
        return rows
    }
    fun addMangaChapter(mangaId: Long, title: String, number: Double, url: String): Long {
        val values = ContentValues().apply { put("manga_id",mangaId); put("title",title.trim()); put("chapter_number",number); put("source_url",url.trim()) }
        return writableDatabase.insert("manga_chapters",null,values)
    }
    fun setChapterDownload(id: Long, path: String) { val v = ContentValues().apply { put("is_downloaded", 1); put("local_path", path) }; writableDatabase.update("manga_chapters",v,"id = ?",arrayOf(id.toString())) }
    fun updateMangaStatus(id: Long, status: String) { val v = ContentValues().apply { put("status",status) }; writableDatabase.update("manga_series",v,"id = ?",arrayOf(id.toString())) }
    fun updateMangaChapterRead(id: Long, read: Boolean) { val v = ContentValues().apply { put("is_read",if(read) 1 else 0) }; writableDatabase.update("manga_chapters",v,"id = ?",arrayOf(id.toString())) }
}

object MangaDexClient {
    private const val API = "https://api.mangadex.org"
    private fun getJson(path: String): JSONObject {
        val connection = URL(API + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "SlimeReader/1.18.0 (Android)")
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) throw IllegalStateException("MangaDex returned HTTP $code")
            return JSONObject(body)
        } finally { connection.disconnect() }
    }
    suspend fun downloadChapter(chapterId: String, directory: File): File = withContext(Dispatchers.IO) {
        val pageSet = fetchChapterPages(chapterId, "Offline chapter")
        if (directory.exists()) directory.deleteRecursively()
        require(directory.mkdirs() || directory.isDirectory) { "Could not create the chapter download folder." }
        pageSet.urls.forEachIndexed { index, pageUrl ->
            val connection = URL(pageUrl).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15000
                connection.readTimeout = 45000
                connection.setRequestProperty("User-Agent", "SlimeReader/1.18.0 (Android)")
                connection.setRequestProperty("Referer", "https://mangadex.org/")
                connection.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                val code = connection.responseCode
                require(code in 200..299) { "Page ${index + 1} download failed (HTTP $code)." }
                val extension = URL(pageUrl).path.substringAfterLast(".", "jpg").take(5).ifBlank { "jpg" }
                File(directory, "%04d.%s".format(index + 1, extension)).outputStream().use { output -> connection.inputStream.use { input -> input.copyTo(output) } }
            } finally { connection.disconnect() }
        }
        require(directory.listFiles()?.isNotEmpty() == true) { "No chapter pages were saved." }
        directory
    }

    suspend fun fetchChapterPages(chapterId: String, title: String): MangaDexPageSet = withContext(Dispatchers.IO) {
        val response = getJson("/at-home/server/$chapterId?forcePort443=true")
        val chapter = response.getJSONObject("chapter")
        val hash = chapter.getString("hash")
        val saverFiles = chapter.optJSONArray("dataSaver")
        val originalFiles = chapter.optJSONArray("data")
        val useSaver = saverFiles != null && saverFiles.length() > 0
        val files = if (useSaver) saverFiles!! else originalFiles ?: org.json.JSONArray()
        val quality = if (useSaver) "data-saver" else "data"
        val base = response.getString("baseUrl").trimEnd('/')
        val urls = (0 until files.length()).map { index -> "$base/$quality/$hash/" + files.getString(index) }
        require(urls.isNotEmpty()) { "MangaDex did not return any pages for this chapter." }
        MangaDexPageSet(urls, title)
    }

    suspend fun importFromUrl(rawUrl: String, languageCode: String = "en"): MangaDexImport = withContext(Dispatchers.IO) {
        val uri = Uri.parse(rawUrl.trim())
        val host = uri.host?.lowercase()
        require(host == "mangadex.org" || host == "www.mangadex.org") { "For now, paste a MangaDex series link." }
        val id = uri.pathSegments.let { segments ->
            val titleIndex = segments.indexOf("title")
            if (titleIndex >= 0 && titleIndex + 1 < segments.size) segments[titleIndex + 1] else ""
        }
        require(id.matches(Regex("[0-9a-fA-F-]{36}"))) { "That doesn't look like a valid MangaDex series link." }
        val mangaJson = getJson("/manga/$id?includes[]=author&includes[]=artist&includes[]=cover_art")
        val data = mangaJson.getJSONObject("data")
        val attrs = data.getJSONObject("attributes")
        val titles = attrs.optJSONObject("title") ?: JSONObject()
        val title = titles.optString("en").takeIf { it.isNotBlank() }
            ?: titles.optString("ja-ro").takeIf { it.isNotBlank() }
            ?: titles.keys().asSequence().map { titles.optString(it) }.firstOrNull { it.isNotBlank() }
            ?: "Untitled manga"
        val descriptionObject = attrs.optJSONObject("description") ?: JSONObject()
        val description = descriptionObject.optString("en").ifBlank {
            descriptionObject.keys().asSequence().map { descriptionObject.optString(it) }.firstOrNull().orEmpty()
        }
        val relationships = data.optJSONArray("relationships") ?: org.json.JSONArray()
        var author = ""
        var coverFile = ""
        for (i in 0 until relationships.length()) {
            val rel = relationships.optJSONObject(i) ?: continue
            when (rel.optString("type")) {
                "author", "artist" -> if (author.isBlank()) author = rel.optJSONObject("attributes")?.optString("name").orEmpty()
                "cover_art" -> coverFile = rel.optJSONObject("attributes")?.optString("fileName").orEmpty()
            }
        }
        val cover = if (coverFile.isNotBlank()) "https://uploads.mangadex.org/covers/$id/$coverFile.256.jpg" else ""
        val tags = attrs.optJSONObject("tags")?.optJSONArray("data")
        val tagNames = mutableListOf<String>()
        val tagArray = attrs.optJSONArray("tags")
        if (tagArray != null) for (i in 0 until tagArray.length()) {
            val nameMap = tagArray.optJSONObject(i)?.optJSONObject("attributes")?.optJSONObject("name")
            nameMap?.optString("en")?.takeIf { it.isNotBlank() }?.let { tagNames.add(it) }
        }
        val publicationStatus = when (attrs.optString("status")) {
            "completed" -> "Completed"
            "hiatus" -> "Hiatus"
            "cancelled" -> "Cancelled"
            "ongoing" -> "Ongoing"
            else -> attrs.optString("status").replaceFirstChar { it.uppercase() }
        }
        val chapters = mutableListOf<MangaDexChapter>()
        var offset = 0
        while (offset < 10000) {
            val feed = getJson("/manga/$id/feed?limit=500&offset=$offset&translatedLanguage[]=$languageCode&order[chapter]=asc&includes[]=scanlation_group")
            val list = feed.optJSONArray("data") ?: break
            for (i in 0 until list.length()) {
                val item = list.optJSONObject(i) ?: continue
                val a = item.optJSONObject("attributes") ?: continue
                val chapterId = item.optString("id")
                if (chapterId.isBlank()) continue
                val numberText = a.optString("chapter")
                val number = numberText.toDoubleOrNull() ?: 0.0
                val chapterTitle = a.optString("title").takeIf { it.isNotBlank() } ?: if (numberText.isNotBlank()) "Chapter $numberText" else "Extra"
                var group = ""
                val rels = item.optJSONArray("relationships") ?: org.json.JSONArray()
                for (j in 0 until rels.length()) {
                    val rel = rels.optJSONObject(j) ?: continue
                    if (rel.optString("type") == "scanlation_group") group = rel.optJSONObject("attributes")?.optString("name").orEmpty()
                }
                val externalUrl = a.optString("externalUrl").takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()
                chapters.add(MangaDexChapter(chapterId,chapterTitle,number,a.optString("volume"),a.optString("translatedLanguage"),group,externalUrl))
            }
            if (list.length() < 500) break
            offset += list.length()
        }
        MangaDexImport(id,title,author,description,publicationStatus,cover,tagNames.distinct().joinToString(", "),chapters)
    }
}

/**
 * Provider routing is deliberately separate from the bookshelf and reader.
 * New connectors can implement this contract without changing those screens.
 */
interface MangaSourceConnector {
    val sourceName: String
    fun supports(host: String): Boolean
    suspend fun importSeries(url: String, languageCode: String): MangaSourceImport
}

private object MangaDexConnector : MangaSourceConnector {
    override val sourceName = "MangaDex"
    override fun supports(host: String): Boolean =
        host == "mangadex.org" || host == "www.mangadex.org"
    override suspend fun importSeries(url: String, languageCode: String): MangaSourceImport {
        val imported = MangaDexClient.importFromUrl(url, languageCode)
        return MangaSourceImport(
            sourceName = sourceName,
            sourceId = imported.mangaId,
            sourceUrl = "https://mangadex.org/title/${imported.mangaId}",
            title = imported.title,
            author = imported.author,
            description = imported.description,
            publicationStatus = imported.publicationStatus,
            coverUrl = imported.coverUrl,
            genres = imported.genres,
            chapters = imported.chapters.map { chapter ->
                MangaSourceChapter(
                    sourceId = chapter.id, title = chapter.title, number = chapter.number,
                    volume = chapter.volume, language = chapter.language,
                    groupName = chapter.groupName,
                    sourceUrl = chapter.externalUrl.ifBlank { "https://mangadex.org/chapter/${chapter.id}" }
                )
            }
        )
    }
}

object MangaSourceRegistry {
    private val connectors: List<MangaSourceConnector> = listOf(MangaDexConnector)

    suspend fun importSeries(url: String, languageCode: String): MangaSourceImport {
        val uri = Uri.parse(url.trim())
        require(uri.scheme == "https" || uri.scheme == "http") {
            "Enter a complete website link beginning with https://."
        }
        val host = uri.host?.lowercase()
            ?: throw IllegalArgumentException("That link does not contain a valid website address.")
        val connector = connectors.firstOrNull { it.supports(host) }
            ?: throw IllegalArgumentException(
                "Slime Reader recognizes this as $host, but does not have a compatible connector for it yet. The link is valid; importing its chapters requires a source-specific integration."
            )
        return connector.importSeries(url.trim(), languageCode)
    }
}

@Composable
fun MangaLibraryScreen(database: MangaDatabase, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var series by remember { mutableStateOf(database.getMangaSeries()) }
    var selected by remember { mutableStateOf<MangaSeriesRecord?>(null) }
    var showAddSeries by remember { mutableStateOf(false) }
    var showAddChapter by remember { mutableStateOf(false) }
    var chapters by remember(selected?.id) { mutableStateOf(selected?.let { database.getMangaChapters(it.id) } ?: emptyList()) }
    var importUrl by remember { mutableStateOf("") }
    var importLanguage by remember { mutableStateOf("en") }
    var importing by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var importMessage by remember { mutableStateOf<String?>(null) }
    var readingChapter by remember { mutableStateOf<MangaChapterRecord?>(null) }
    androidx.activity.compose.BackHandler {
        if (readingChapter != null) readingChapter = null
        else if (selected != null) selected = null
        else onBack()
    }
    var downloadingChapterId by remember { mutableStateOf<Long?>(null) }
    var downloadMessage by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    fun refreshSeries() { series = database.getMangaSeries() }
    fun refreshChapters() { chapters = selected?.let { database.getMangaChapters(it.id) } ?: emptyList() }

    if (readingChapter != null) {
        MangaDexChapterReaderScreen(
            chapter = readingChapter!!,
            onBack = { readingChapter = null },
            onRead = {
                database.updateMangaChapterRead(readingChapter!!.id, true)
                refreshChapters()
            }
        )
    } else {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (selected != null) selected = null else onBack() }) { Icon(Icons.Default.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text("SLIME READER", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, letterSpacing = 2.sp)
                Text(if (selected == null) "Manga library" else selected!!.title, fontSize = 25.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            if (selected == null) IconButton(onClick = { showAddSeries = true }) { Icon(Icons.Default.Add, "Add manga") }
            else IconButton(onClick = { showAddChapter = true }) { Icon(Icons.Default.Add, "Add chapter") }
        }
        if (selected == null) {
            Text("${series.size} series on your bookshelf", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(12.dp))
            if (series.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.MenuBook, null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Your manga bookshelf is empty.", fontWeight = FontWeight.SemiBold)
                        Text("Add a series from a supported manga website or your local library.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = { showAddSeries = true }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Add manga") }
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(series, key = { it.id }) { manga ->
                        Card(Modifier.fillMaxWidth().clickable { selected = manga; chapters = database.getMangaChapters(manga.id) }, shape = RoundedCornerShape(16.dp)) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                MangaCover(manga.coverUrl, Modifier.size(62.dp, 82.dp))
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
            downloadMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall) }
            if (manga.coverUrl.isNotBlank()) Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Top) { MangaCover(manga.coverUrl, Modifier.size(92.dp, 128.dp)); Spacer(Modifier.width(12.dp)); Column { if (manga.author.isNotBlank()) Text(manga.author, fontWeight = FontWeight.SemiBold); if (manga.publicationStatus.isNotBlank()) Text("Publication: ${manga.publicationStatus}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); if (manga.genres.isNotBlank()) Text(manga.genres, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            if (manga.description.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(manga.description, style = MaterialTheme.typography.bodySmall, maxLines = 4) }
            if (manga.sourceUrl.startsWith("http://") || manga.sourceUrl.startsWith("https://")) {
                TextButton(onClick = {
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(manga.sourceUrl)))
                }) { Text("Open original website") }
            }
            if (manga.genres.isNotBlank()) Text(manga.genres, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            var statusMenu by remember(manga.id) { mutableStateOf(false) }
            Box {
                TextButton(onClick = { statusMenu = true }) { Text("Status: ${manga.status}") }
                DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                    listOf("Reading", "Plan to Read", "Completed", "On Hold", "Dropped").forEach { status ->
                        DropdownMenuItem(text = { Text(status) }, onClick = { database.updateMangaStatus(manga.id,status); selected = manga.copy(status=status); refreshSeries(); statusMenu = false })
                    }
                }
            }
            HorizontalDivider()
            if (chapters.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No chapters found for the selected language.") }
            else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(chapters, key = { it.id }) { chapter ->
                    ListItem(
                        headlineContent = { Text(if (chapter.chapterNumber > 0) "Chapter ${chapter.chapterNumber}: ${chapter.title}" else chapter.title, fontWeight = FontWeight.Medium) },
                        supportingContent = { Text(listOf(chapter.volume.takeIf { it.isNotBlank() }?.let { "Vol. $it" },chapter.language.uppercase(),chapter.groupName).filterNotNull().filter { it.isNotBlank() }.joinToString(" • ").ifBlank { manga.sourceName } + if (chapter.isDownloaded) " • Downloaded" else "", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                        leadingContent = { Checkbox(checked = chapter.isRead, onCheckedChange = { checked -> database.updateMangaChapterRead(chapter.id,checked); refreshChapters() }) },
                        trailingContent = {
                            if (chapter.isDownloaded) Text("Saved", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                            else TextButton(enabled = downloadingChapterId == null && chapter.sourceUrl.contains("mangadex.org/chapter/"), onClick = {
                                downloadingChapterId = chapter.id
                                downloadMessage = "Downloading ${chapter.title}…"
                                scope.launch {
                                    try {
                                        val chapterId = chapter.sourceUrl.substringAfterLast("/")
                                        val directory = File(context.filesDir, "manga/chapter_${chapter.id}")
                                        val saved = MangaDexClient.downloadChapter(chapterId, directory)
                                        database.setChapterDownload(chapter.id, saved.absolutePath)
                                        refreshChapters()
                                        downloadMessage = "Saved ${chapter.title} for offline reading."
                                    } catch (e: Exception) {
                                        downloadMessage = e.message ?: "Couldn't download this chapter."
                                    } finally { downloadingChapterId = null }
                                }
                            }) { if (downloadingChapterId == chapter.id) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Text("Save") }
                        },
                        modifier = Modifier.clickable { readingChapter = chapter }
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    if (showAddSeries) {
        var manualTitle by remember { mutableStateOf("") }
        var manualAuthor by remember { mutableStateOf("") }
        var manualDescription by remember { mutableStateOf("") }
        var manualSource by remember { mutableStateOf("Local") }
        AlertDialog(
            onDismissRequest = { if (!importing) showAddSeries = false },
            title = { Text("Add manga") },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Paste a manga series link. Slime Reader will use a compatible source connector when available.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    var languageMenu by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { languageMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Chapter language: " + (mapOf("en" to "English", "ja" to "Japanese", "ko" to "Korean", "zh" to "Chinese (Simplified)", "zh-hk" to "Chinese (Traditional)", "es" to "Spanish", "fr" to "French", "de" to "German", "pt-br" to "Portuguese (Brazil)", "it" to "Italian", "ru" to "Russian", "ar" to "Arabic", "hi" to "Hindi")[importLanguage] ?: importLanguage)) }
                        DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                            listOf("en" to "English", "ja" to "Japanese", "ko" to "Korean", "zh" to "Chinese (Simplified)", "zh-hk" to "Chinese (Traditional)", "es" to "Spanish", "fr" to "French", "de" to "German", "pt-br" to "Portuguese (Brazil)", "it" to "Italian", "ru" to "Russian", "ar" to "Arabic", "hi" to "Hindi").forEach { (code, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { importLanguage = code; languageMenu = false }) }
                        }
                    }
                    OutlinedTextField(importUrl,{ importUrl=it },label={ Text("Manga website URL") },singleLine=true,modifier=Modifier.fillMaxWidth(),placeholder={ Text("Paste a series link from a manga website") })
                    if (importing) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) { CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp); Text("Fetching manga details and chapters…") }
                    importError?.let { Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall) }
                    importMessage?.let { Text(it,color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.bodySmall) }
                    HorizontalDivider()
                    Text("Any other manga website",fontWeight=FontWeight.SemiBold)
                    Text("If this site does not have an importer yet, you can still save its link to your bookshelf and open the original page. Chapters can be added manually.", style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(
                        enabled = importUrl.startsWith("https://") || importUrl.startsWith("http://"),
                        onClick = {
                            try {
                                val uri = Uri.parse(importUrl.trim())
                                val title = uri.pathSegments.lastOrNull()?.replace('-', ' ')?.replace('_', ' ')?.ifBlank { uri.host ?: "Web manga" } ?: (uri.host ?: "Web manga")
                                val id = database.addExternalMangaSeries(title, importUrl)
                                refreshSeries()
                                selected = database.getMangaSeries().firstOrNull { it.id == id }
                                chapters = emptyList()
                                importMessage = "Saved this website link. You can add chapter links manually."
                            } catch (e: Exception) {
                                importError = e.message ?: "Could not save this website link."
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save as external manga link") }
                    HorizontalDivider()
                    Text("Or add a local/manual entry",fontWeight=FontWeight.SemiBold)
                    OutlinedTextField(manualTitle,{manualTitle=it},label={Text("Manga title")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(manualAuthor,{manualAuthor=it},label={Text("Author (optional)")},singleLine=true,modifier=Modifier.fillMaxWidth())
                    OutlinedTextField(manualDescription,{manualDescription=it},label={Text("Description (optional)")},modifier=Modifier.fillMaxWidth(),minLines=2)
                    OutlinedTextField(manualSource,{manualSource=it},label={Text("Source name")},singleLine=true,modifier=Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled=importUrl.isNotBlank() && !importing,onClick={
                    importing=true; importError=null; importMessage=null
                    scope.launch {
                        try {
                            val result=MangaSourceRegistry.importSeries(importUrl, importLanguage)
                            val id=database.importSourceManga(result)
                            refreshSeries()
                            selected=database.getMangaSeries().firstOrNull { it.id==id }
                            chapters=database.getMangaChapters(id)
                            importMessage="Added ${result.title} with ${result.chapters.size} ${mapOf("en" to "English", "ja" to "Japanese", "ko" to "Korean", "zh" to "Simplified Chinese", "zh-hk" to "Traditional Chinese", "es" to "Spanish", "fr" to "French", "de" to "German", "pt-br" to "Brazilian Portuguese", "it" to "Italian", "ru" to "Russian", "ar" to "Arabic", "hi" to "Hindi")[importLanguage] ?: importLanguage} chapters."
                            showAddSeries=false
                        } catch (e: Exception) {
                            importError=e.message ?: "Couldn't import this manga link. This website may not have a compatible connector yet."
                        } finally { importing=false }
                    }
                }) { Text("Import from link") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick={if(!importing) showAddSeries=false},enabled=!importing){Text("Cancel")}
                    TextButton(enabled=manualTitle.isNotBlank() && !importing,onClick={database.addMangaSeries(manualTitle,manualAuthor,manualDescription,manualSource);refreshSeries();showAddSeries=false}){Text("Add manually")}
                }
            }
        )
    }
    if (showAddChapter && selected != null) {
        var title by remember { mutableStateOf("") }
        var number by remember { mutableStateOf("") }
        var sourceUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest={showAddChapter=false},title={Text("Add chapter")},
            text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(title,{title=it},label={Text("Chapter title")},singleLine=true)
                OutlinedTextField(number,{number=it},label={Text("Chapter number")},singleLine=true)
                OutlinedTextField(sourceUrl,{sourceUrl=it},label={Text("Source URL (optional)")},singleLine=true)
            }},
            confirmButton={TextButton(enabled=title.isNotBlank() && number.toDoubleOrNull()!=null,onClick={database.addMangaChapter(selected!!.id,title,number.toDouble(),sourceUrl);refreshChapters();showAddChapter=false}){Text("Add chapter")}},
            dismissButton={TextButton(onClick={showAddChapter=false}){Text("Cancel")}}
        )
    }
}

}

@Composable
private fun MangaCover(url: String, modifier: Modifier = Modifier) {
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = url) {
        value = withContext(Dispatchers.IO) {
            if (url.isBlank()) null else try {
                val connection = URL(url).openConnection()
                connection.connectTimeout = 10000
                connection.readTimeout = 15000
                connection.setRequestProperty("User-Agent", "SlimeReader/1.18.0 (Android)")
                connection.getInputStream().use { BitmapFactory.decodeStream(it) }
            } catch (_: Exception) { null }
        }
    }
    Surface(modifier, shape = RoundedCornerShape(9.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        if (bitmap != null) Image(bitmap!!.asImageBitmap(), contentDescription = "Manga cover", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.MenuBook, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(30.dp)) }
    }
}


@Composable
private fun MangaPageMeter(state: androidx.compose.foundation.lazy.LazyListState, total: Int) {
    val page = if (!state.canScrollForward && state.firstVisibleItemIndex > 0) total
        else (state.firstVisibleItemIndex + 1).coerceAtMost(total)
    PageMeter(page, total)
}

@Composable
private fun MangaDexChapterReaderScreen(
    chapter: MangaChapterRecord,
    onBack: () -> Unit,
    onRead: () -> Unit
) {
    var pages by remember(chapter.id) { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember(chapter.id) { mutableStateOf(true) }
    var error by remember(chapter.id) { mutableStateOf<String?>(null) }
    var pageCount by remember(chapter.id) { mutableIntStateOf(0) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var localPages by remember(chapter.id) { mutableStateOf(false) }
    var showPageMeter by remember { mutableStateOf(true) }
    val pageListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val pagedMode = PageTurn.mangaMode != "scroll"
    val rightToLeft = PageTurn.mangaMode == "rtl"
    val pagerState = androidx.compose.foundation.pager.rememberPagerState { pages.size }
    val turnScope = rememberCoroutineScope()
    var showPageTurn by remember { mutableStateOf(false) }
    if (showPageTurn) PageTurnDialog { showPageTurn = false }
    ApplyReaderScreenSettings()
    VolumeKeyPaging { forward ->
        turnScope.launch {
            if (pagedMode) {
                val target = pagerState.currentPage + if (forward) 1 else -1
                if (target in 0 until pages.size) { if (PageTurn.animate) pagerState.animateScrollToPage(target) else pagerState.scrollToPage(target) }
            } else {
                pageListState.animateScrollBy((if (forward) 1f else -1f) * pageListState.layoutInfo.viewportSize.height * 0.9f)
            }
        }
    }
    val externalChapter = !chapter.sourceUrl.contains("mangadex.org/chapter/") && chapter.localPath.isBlank()
    LaunchedEffect(chapter.id, chapter.localPath) {
        loading = true
        error = null
        try {
            if (externalChapter) {
                pages = emptyList()
                localPages = false
            } else {
            val savedDirectory = chapter.localPath.takeIf { it.isNotBlank() }?.let(::File)
            val savedFiles = savedDirectory?.listFiles()?.filter { it.isFile }?.sortedBy { it.name }
            if (!savedFiles.isNullOrEmpty()) {
                pages = savedFiles.map { it.absolutePath }
                localPages = true
            } else {
                val result = MangaDexClient.fetchChapterPages(chapter.sourceUrl.substringAfterLast("/"), chapter.title)
                pages = result.urls
                localPages = false
            }
            }
            pageCount = pages.size
            onRead()
        } catch (e: Exception) {
            error = e.message ?: "Unable to load this chapter."
        } finally {
            loading = false
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back to chapters") }
            Column(Modifier.weight(1f)) {
                Text("SLIME READER", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, letterSpacing = 2.sp)
                Text(chapter.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text((if (localPages) "Offline copy" else "Online chapter") + " • ${chapter.groupName.ifBlank { "Scanlation group" }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            IconButton(onClick = { showPageTurn = true }) { Icon(Icons.Default.TouchApp, "Page turning") }
            if (pageCount > 0) TextButton(onClick = { showPageMeter = !showPageMeter }) { Text(if (showPageMeter) "Hide" else "Show") }
        }
        HorizontalDivider()
        when {
            externalChapter -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(Icons.Default.MenuBook, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Publisher-hosted chapter", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("This chapter is hosted outside MangaDex. Slime Reader can keep it in your chapter list, but the publisher controls how it can be read. If it requires a subscription or sign-in, use your authorized account.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(chapter.sourceUrl))) }) { Text("Open publisher") }
                }
            }
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Loading chapter pages…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                    Button(onClick = onBack) { Text("Back to chapters") }
                }
            }
            pagedMode -> androidx.compose.foundation.pager.HorizontalPager(
                state = pagerState,
                reverseLayout = rightToLeft,
                modifier = Modifier.weight(1f).fillMaxWidth().pointerInput(rightToLeft, pages.size) {
                    detectTapGestures { tap ->
                        val side = PageTurn.tapSide(tap.x, size.width.toFloat())
                        if (side == 0) return@detectTapGestures
                        // Right-to-left manga goes forward when the left side is tapped.
                        val forward = (side > 0) != rightToLeft
                        val target = pagerState.currentPage + if (forward) 1 else -1
                        if (target in 0 until pages.size) turnScope.launch { if (PageTurn.animate) pagerState.animateScrollToPage(target) else pagerState.scrollToPage(target) }
                    }
                }
            ) { index ->
                Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                    MangaDexPageImage(url = pages[index], pageNumber = index + 1, localFile = localPages)
                }
            }
            else -> LazyColumn(
                state = pageListState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(pages.size) { index ->
                    MangaDexPageImage(url = pages[index], pageNumber = index + 1, localFile = localPages)
                }
            }
        }
        if (showPageMeter && !loading && error == null && pages.isNotEmpty()) {
            if (pagedMode) PageMeter(pagerState.currentPage + 1, pages.size) else MangaPageMeter(pageListState, pages.size)
        }
    }
}

@Composable
private fun MangaDexPageImage(url: String, pageNumber: Int, localFile: Boolean) {
    var bitmap by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        withContext(Dispatchers.IO) {
            try {
                if (localFile) {
                    bitmap = BitmapFactory.decodeFile(url)
                    if (bitmap == null) failed = true
                    return@withContext
                }
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 30000
                connection.setRequestProperty("User-Agent", "SlimeReader/1.18.0 (Android)")
                connection.setRequestProperty("Referer", "https://mangadex.org/")
                connection.setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                val loaded = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                connection.disconnect()
                bitmap = loaded
                if (loaded == null) failed = true
            } catch (_: Exception) {
                failed = true
            }
        }
    }
    Box(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        when {
            bitmap != null -> Image(
                bitmap!!.asImageBitmap(),
                contentDescription = "Page $pageNumber",
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.FillWidth
            )
            failed -> Text("Couldn't load page $pageNumber", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.error)
            else -> Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Spacer(Modifier.height(8.dp))
                Text("Loading page $pageNumber", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
