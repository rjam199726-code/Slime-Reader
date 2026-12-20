package com.slime.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
fun MangaLibraryScreen(database: LibraryDatabase, onBack: () -> Unit) {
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
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
