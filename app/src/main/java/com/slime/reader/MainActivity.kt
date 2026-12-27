package com.slime.reader

import android.net.Uri
import android.graphics.Bitmap
import android.graphics.Typeface
import android.text.SpannableString
import android.text.style.BackgroundColorSpan
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.widget.TextView
import android.widget.Toast
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.app.Activity
import androidx.fragment.app.FragmentActivity
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyGridState

data class Book(val id: Long, val name: String, val uri: Uri, val format: String, val coverUri: String? = null, val author: String = "", val series: String = "", val genre: String = "", val publisher: String = "", val readingStatus: String = "Want to Read", val progressPercent: Int = 0, val lastReadAt: Long = 0L, val manualOrder: Int = 0)

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // If Android rebuilds the app (for example after closing it in the background), it tries to
        // restore the EPUB reader before the book is open. Restore a placeholder, then discard it.
        supportFragmentManager.fragmentFactory = EpubNavigatorFragment.createDummyFactory()
        super.onCreate(savedInstanceState)
        supportFragmentManager.fragments.filterIsInstance<EpubNavigatorFragment>().forEach {
            supportFragmentManager.beginTransaction().remove(it).commitNow()
        }
        PageTurn.init(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent { SlimeReaderApp() }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val code = event.keyCode
        val handler = PageTurn.keyHandler
        if (PageTurn.volumeKeys && handler != null &&
            (code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN || code == android.view.KeyEvent.KEYCODE_VOLUME_UP)) {
            if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                handler(code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
fun SlimeReaderApp() {
    val context = LocalContext.current
    val window = (context as? Activity)?.window
    val database = remember { LibraryDatabase(context) }
    val mangaDatabase = remember { MangaDatabase(context) }
    var books by remember { mutableStateOf(database.getBooks().map { Book(it.id, it.name, Uri.parse(it.uri), it.format, it.coverUri, it.author, it.series, it.genre, it.publisher, it.readingStatus, it.progressPercent, it.lastReadAt, it.manualOrder) }) }
    var collections by remember { mutableStateOf(database.getCollections()) }
    var activeCollectionId by remember { mutableStateOf<Long?>(null) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var newCollectionName by remember { mutableStateOf("") }
    var showManageCollections by remember { mutableStateOf(false) }
    var bookToRemove by remember { mutableStateOf<Book?>(null) }
    var query by remember { mutableStateOf("") }
    val readerSettings = remember { ReaderSettings(context) }
    var showIconPicker by remember { mutableStateOf(false) }
    var grid by remember { mutableStateOf(readerSettings.gridLayout) }
    var dark by remember { mutableStateOf(readerSettings.darkTheme) }
    var themeColor by remember { mutableStateOf(readerSettings.themeColor) }
    var showThemePicker by remember { mutableStateOf(false) }
    var headerCollapsed by remember { mutableStateOf(false) }
    val homeScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -6f) headerCollapsed = true
                else if (available.y > 6f) headerCollapsed = false
                return Offset.Zero
            }
        }
    }
    var selected by remember { mutableStateOf<Book?>(null) }
    var editingBook by remember { mutableStateOf<Book?>(null) }
    var sortBy by remember(activeCollectionId) { mutableStateOf(readerSettings.getSortOrder(activeCollectionId)) }
    // Books can only be dragged after tapping "Rearrange books", and the new order is kept only when it is saved.
    var rearranging by remember(activeCollectionId, sortBy) { mutableStateOf(false) }
    var rearrangeSession by remember { mutableIntStateOf(0) }
    var shelfOrderRevision by remember { mutableIntStateOf(0) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedBookIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulkShelfDialog by remember { mutableStateOf(false) }
    var showBulkRemove by remember { mutableStateOf(false) }
    fun reloadBooks() {
        books = database.getBooks().map { row -> Book(row.id, row.name, Uri.parse(row.uri), row.format, row.coverUri, row.author, row.series, row.genre, row.publisher, row.readingStatus, row.progressPercent, row.lastReadAt, row.manualOrder) }
    }
    var bulkShelfIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var formatFilter by remember { mutableStateOf("All formats") }
    var statusFilter by remember(activeCollectionId) { mutableStateOf(readerSettings.getStatusFilter(activeCollectionId)) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showFormatMenu by remember { mutableStateOf(false) }
    var showStatusMenu by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var showVocabulary by remember { mutableStateOf(false) }
    var showMangaLibrary by remember { mutableStateOf(false) }
    var iconsOnly by remember { mutableStateOf(readerSettings.homeIconsOnly) }
    // Back steps out one level at a time and only leaves the app from the main library.
    BackHandler(enabled = !showMangaLibrary && (selected != null || showStats || showVocabulary || selectionMode || rearranging || activeCollectionId != null)) {
        when {
            selected != null -> selected = null
            rearranging -> { rearranging = false; rearrangeSession++ }
            showStats -> showStats = false
            showVocabulary -> showVocabulary = false
            selectionMode -> { selectionMode = false; selectedBookIds = emptySet() }
            else -> activeCollectionId = null
        }
    }
    var readingStats by remember { mutableStateOf(database.getReadingStats()) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    var refreshing by remember { mutableStateOf(false) }
    val refreshScope = rememberCoroutineScope()
    // Rebuilds covers that have gone missing (for example after moving to a new phone) and, when
    // asked, fills in details the library doesn't have yet. Details you already entered are kept.
    fun refreshLibrary(coversOnly: Boolean, quiet: Boolean) {
        if (refreshing) return
        refreshing = true
        refreshScope.launch {
            var coversFixed = 0
            var detailsFilled = 0
            var unreadable = 0
            withContext(Dispatchers.IO) {
                fun coverWorks(cover: String?): Boolean = cover != null && try {
                    val uri = Uri.parse(cover)
                    if (uri.scheme == "file") java.io.File(uri.path.orEmpty()).exists()
                    else context.contentResolver.openInputStream(uri)?.use { true } ?: false
                } catch (_: Exception) { false }

                books.forEach { book ->
                    // At startup only repair covers that used to exist. A manual refresh also tries books without one.
                    val needsCover = !coverWorks(book.coverUri) && (!coversOnly || !quiet || book.coverUri != null)
                    if (needsCover) {
                        val cover = CoverExtractor.createCover(context, book.uri, book.format.lowercase())
                        if (cover != null) { database.updateCover(book.id, cover.toString()); coversFixed++ }
                        else if (!quiet) unreadable++
                    }
                    if (!coversOnly && book.format == "EPUB") {
                        val details = EpubMetadataWriter.read(context, book.uri)
                        if (details == null) {
                            if (!needsCover) unreadable++
                        } else {
                            val looksLikeFileName = book.name.lowercase().let { it.endsWith(".epub") || it.endsWith(".pdf") || it.endsWith(".txt") }
                            val title = if (looksLikeFileName && details.title.isNotBlank()) details.title else book.name
                            val author = book.author.ifBlank { details.author }
                            val series = book.series.ifBlank { details.series }
                            val genre = book.genre.ifBlank { details.genre }
                            val publisher = book.publisher.ifBlank { details.publisher }
                            if (title != book.name || author != book.author || series != book.series || genre != book.genre || publisher != book.publisher) {
                                database.updateBookMetadata(book.id, title, author, series, genre, publisher)
                                detailsFilled++
                            }
                        }
                    }
                }
            }
            reloadBooks()
            refreshing = false
            if (!quiet) {
                Toast.makeText(
                    context,
                    "Covers rebuilt: $coversFixed. Details filled in: $detailsFilled." + if (unreadable > 0) " $unreadable book(s) couldn't be read. Their files may be missing." else "",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
    LaunchedEffect(Unit) { refreshLibrary(coversOnly = true, quiet = true) }

    fun importFromFolder(uri: Uri) {
        val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "Imported book"
        val ext = name.substringAfterLast(".", "").lowercase()
        if (ext in listOf("epub", "pdf", "txt") && books.none { it.uri.toString() == uri.toString() }) {
            val cover = CoverExtractor.createCover(context, uri, ext)
            database.addBook(name, uri.toString(), ext.uppercase(), cover?.toString())
            books = database.getBooks().map { row -> Book(row.id, row.name, Uri.parse(row.uri), row.format, row.coverUri, row.author, row.series, row.genre, row.publisher, row.readingStatus, row.progressPercent, row.lastReadAt, row.manualOrder) }
        }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        tree?.let { try { context.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) { }; scanBookFolder(context, it).forEach { child -> importFromFolder(child) } }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            try {
                context.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) { }
            importFromFolder(it)
        }
    }

    val coverScope = rememberCoroutineScope()
    var coverBookId by rememberSaveable { mutableStateOf(-1L) }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val bookId = coverBookId
        if (uri != null && bookId >= 0) coverScope.launch {
            val cover = withContext(Dispatchers.IO) { CoverExtractor.saveCustomCover(context, bookId, uri) }
            if (cover == null) {
                Toast.makeText(context, "Could not use that image.", Toast.LENGTH_LONG).show()
            } else {
                val old = books.firstOrNull { it.id == bookId }?.coverUri
                database.updateCover(bookId, cover.toString())
                CoverExtractor.deleteCustomCover(context, old)
                books = books.map { if (it.id == bookId) it.copy(coverUri = cover.toString()) else it }
                editingBook = editingBook?.let { if (it.id == bookId) it.copy(coverUri = cover.toString()) else it }
            }
        }
    }

    val backupExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let {
            try {
                context.contentResolver.openOutputStream(it)?.use { output -> database.exportBackup(output) }
                    ?: throw IllegalStateException("Could not open the selected backup destination.")
                Toast.makeText(context, "Slime Reader backup saved.", Toast.LENGTH_LONG).show()
            } catch (error: Exception) {
                Toast.makeText(context, "Backup failed: ${error.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    var offerFileEdit by remember { mutableStateOf<Pair<Book, EpubMetadataWriter.Changes>?>(null) }
    var needsWriteAccess by remember { mutableStateOf<Pair<Book, EpubMetadataWriter.Changes>?>(null) }
    val fileEditScope = rememberCoroutineScope()
    fun writeToFile(book: Book, changes: EpubMetadataWriter.Changes) {
        fileEditScope.launch {
            when (val outcome = withContext(Dispatchers.IO) { EpubMetadataWriter.apply(context, book.id, book.uri, changes) }) {
                EpubMetadataWriter.Outcome.Saved -> Toast.makeText(context, "Saved into the book file.", Toast.LENGTH_LONG).show()
                EpubMetadataWriter.Outcome.NeedsWriteAccess -> needsWriteAccess = book to changes
                is EpubMetadataWriter.Outcome.Failed -> Toast.makeText(context, outcome.reason, Toast.LENGTH_LONG).show()
            }
        }
    }
    val writeAccessPicker = rememberLauncherForActivityResult(object : ActivityResultContracts.OpenDocument() {
        override fun createIntent(context: android.content.Context, input: Array<String>) =
            super.createIntent(context, input).addFlags(
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
    }) { uri ->
        val pending = needsWriteAccess
        needsWriteAccess = null
        if (uri != null && pending != null) {
            if (uri != pending.first.uri) {
                Toast.makeText(context, "That's a different file. Nothing was changed.", Toast.LENGTH_LONG).show()
            } else {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (_: SecurityException) { }
                writeToFile(pending.first, pending.second)
            }
        }
    }

    var relocatingBookId by rememberSaveable { mutableStateOf(-1L) }
    val relocatePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val bookId = relocatingBookId
        if (uri != null && bookId >= 0) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) { }
            if (database.updateBookUri(bookId, uri.toString())) {
                reloadBooks()
                selected = books.firstOrNull { it.id == bookId } // reopens the book from the new file
            } else {
                Toast.makeText(context, "That file is already in your library as another book.", Toast.LENGTH_LONG).show()
            }
        }
    }
    val locateFile = { book: Book -> relocatingBookId = book.id; relocatePicker.launch(arrayOf("*/*")) }

    val backupImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingRestoreUri = uri
    }

    SideEffect {
        window?.let { currentWindow ->
            val systemBarBackground = if (dark) android.graphics.Color.rgb(21, 19, 22) else android.graphics.Color.rgb(255, 251, 252)
            // Edge-to-edge makes the status bar transparent on newer Android versions.
            // Set the window/decor background too, otherwise the exposed inset can remain white.
            currentWindow.statusBarColor = systemBarBackground
            currentWindow.decorView.setBackgroundColor(systemBarBackground)
            WindowInsetsControllerCompat(currentWindow, currentWindow.decorView).isAppearanceLightStatusBars = !dark
        }
    }

    MaterialTheme(colorScheme = slimeColorScheme(dark, themeColor)) {
        Surface(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            val screen: Any = when { showMangaLibrary -> "manga"; selected != null -> selected!!; else -> "library" }
            AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    val deeper = targetState is Book || (targetState == "manga" && initialState == "library")
                    val shift = if (deeper) 1 else -1
                    (slideInHorizontally(tween(300)) { shift * it / 10 } + fadeIn(tween(300))) togetherWith
                        (slideOutHorizontally(tween(300)) { -shift * it / 10 } + fadeOut(tween(200)))
                },
                label = "screen"
            ) { target ->
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            if (target == "manga") {
                MangaLibraryScreen(database = mangaDatabase, onBack = { showMangaLibrary = false })
            } else if (target is Book) {
                if (target.format == "TXT") {
                    TxtReader(book = target, database = database, onBack = { selected = null })
                } else if (target.format == "PDF") {
                    androidx.compose.runtime.key(target.uri) { PdfReader(book = target, database = database, onBack = { selected = null }, onLocateFile = { locateFile(target) }) }
                } else if (target.format == "EPUB") {
                    androidx.compose.runtime.key(target.uri) { EpubReader(book = target, database = database, onBack = { selected = null }, onRemoved = { reloadBooks(); selected = null }, onLocateFile = { locateFile(target) }) }
                } else {
                    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        IconButton(onClick = { selected = null }) { Icon(Icons.Default.ArrowBack, "Back") }
                        Text(target.name, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        BookCover(target, Modifier.fillMaxWidth().height(180.dp))
                        Text("This format is not supported by the current reader yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = { bookToRemove = target }) { Icon(Icons.Default.DeleteOutline, null); Spacer(Modifier.width(8.dp)); Text("Remove from library") }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 20.dp).nestedScroll(homeScrollConnection)) {
                    AnimatedVisibility(
                        visible = !headerCollapsed,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("SLIME READER", fontSize = 12.sp, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.primary)
                            Text("Your library.", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { showVocabulary = true }) { Icon(Icons.Default.Translate, "Vocabulary notebook") }
                        IconButton(onClick = { readingStats = database.getReadingStats(); showStats = true }) { Icon(Icons.Default.BarChart, "Reading statistics") }
                        IconButton(onClick = { showThemePicker = true }) { Icon(Icons.Default.Palette, "Choose theme color") }
                        IconButton(onClick = { selectionMode = !selectionMode; selectedBookIds = emptySet() }) { Icon(if (selectionMode) Icons.Default.Close else Icons.Default.Checklist, if (selectionMode) "Exit selection" else "Select books") }
                        IconButton(onClick = { dark = !dark; readerSettings.darkTheme = dark }) { Icon(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Toggle theme") }
                    }
                    Spacer(Modifier.height(18.dp))
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search your books") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true, shape = RoundedCornerShape(18.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(books.size.toString(), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(7.dp))
                        Text("books in your library", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(onClick = { grid = !grid; readerSettings.gridLayout = grid }) {
                            Icon(if (grid) Icons.Default.ViewList else Icons.Default.GridView, "Change layout")
                        }
                        Spacer(Modifier.width(4.dp))
                        IconButton(onClick = { iconsOnly = !iconsOnly; readerSettings.homeIconsOnly = iconsOnly }) {
                            Icon(if (iconsOnly) Icons.Default.Label else Icons.Default.LabelOff, if (iconsOnly) "Show button names" else "Icons only")
                        }
                        Spacer(Modifier.width(4.dp))
                        HomeAction("Manga", Icons.Default.MenuBook, iconsOnly) { showMangaLibrary = true }
                        Spacer(Modifier.width(4.dp))
                        HomeAction("App icon", Icons.Default.Face, iconsOnly) { showIconPicker = true }
                        Spacer(Modifier.width(4.dp))
                        HomeAction("Folder", Icons.Default.FolderOpen, iconsOnly) { folderPicker.launch(null) }
                        Spacer(Modifier.width(4.dp))
                        HomeAction("Backup", Icons.Default.SaveAlt, iconsOnly) { backupExporter.launch("slime-reader-backup.db") }
                        Spacer(Modifier.width(4.dp))
                        HomeAction("Restore", Icons.Default.Restore, iconsOnly) { backupImporter.launch(arrayOf("application/octet-stream", "application/x-sqlite3", "*/*")) }
                        Spacer(Modifier.width(4.dp))
                        HomeAction(if (refreshing) "Refreshing…" else "Refresh", Icons.Default.Refresh, iconsOnly, enabled = !refreshing) { refreshLibrary(coversOnly = false, quiet = false) }
                        Spacer(Modifier.width(6.dp))
                        HomeAction("Import", Icons.Default.Add, iconsOnly, filled = true) { picker.launch(arrayOf("application/epub+zip", "application/pdf", "text/plain", "*/*")) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            TextButton(onClick = { showFormatMenu = true }) { Text(formatFilter) }
                            DropdownMenu(expanded = showFormatMenu, onDismissRequest = { showFormatMenu = false }) {
                                listOf("All formats", "EPUB", "PDF", "TXT").forEach { option ->
                                    DropdownMenuItem(text = { Text(option) }, onClick = { formatFilter = option; showFormatMenu = false })
                                }
                            }
                        }
                        Box {
                            TextButton(onClick = { showStatusMenu = true }) { Text(statusFilter) }
                            DropdownMenu(expanded = showStatusMenu, onDismissRequest = { showStatusMenu = false }) {
                                listOf("All statuses", "Want to Read", "Currently Reading", "Finished").forEach { option ->
                                    DropdownMenuItem(text = { Text(option) }, onClick = { statusFilter = option; readerSettings.setStatusFilter(activeCollectionId, option); showStatusMenu = false })
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("My shelves", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { showManageCollections = true }) { Text("Manage") }
                        TextButton(onClick = { showCollectionDialog = true }) { Icon(Icons.Default.Add, null); Text("New") }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = activeCollectionId == null, onClick = { activeCollectionId = null }, label = { Text("All books") })
                        collections.forEach { shelf ->
                            FilterChip(selected = activeCollectionId == shelf.id, onClick = { activeCollectionId = shelf.id }, label = { Text(shelf.name) })
                        }
                    }
                        }
                    }
                    if (headerCollapsed) {
                        Row(
                            Modifier.fillMaxWidth().clickable { headerCollapsed = false }.padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("SLIME READER", Modifier.weight(1f), fontSize = 11.sp, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.primary)
                            Text("Show library controls", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            Icon(Icons.Default.ExpandMore, "Show library controls", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Box(Modifier.padding(vertical = 4.dp)) {
                        OutlinedButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.Default.Sort, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Sort: $sortBy")
                            Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            listOf("Recently added", "Title", "Author", "Series", "Manual").forEach { option ->
                                DropdownMenuItem(text = { Text(option) }, onClick = {
                                    showSortMenu = false
                                    sortBy = option
                                    readerSettings.setSortOrder(activeCollectionId, option)
                                    val shelfId = activeCollectionId
                                    if (option == "Manual" && shelfId != null && readerSettings.getShelfOrder(shelfId) == null) {
                                        // Give this shelf its own starting order so later changes elsewhere don't move it.
                                        readerSettings.setShelfOrder(shelfId, books.filter { shelfId in database.getBookCollectionIds(it.id) }.sortedBy { it.manualOrder }.map { it.id })
                                        shelfOrderRevision++
                                    }
                                })
                            }
                        }
                    }
                    val filtered = books.filter { book ->
                        (book.name.contains(query, ignoreCase = true) || book.author.contains(query, ignoreCase = true) || book.series.contains(query, ignoreCase = true) || book.genre.contains(query, ignoreCase = true)) &&
                        (formatFilter == "All formats" || book.format.equals(formatFilter, ignoreCase = true)) &&
                        (statusFilter == "All statuses" || book.readingStatus == statusFilter) &&
                        (activeCollectionId == null || database.getBookCollectionIds(book.id).contains(activeCollectionId))
                    }
                    val shown = when (sortBy) {
                        "Title" -> filtered.sortedBy { it.name.lowercase() }
                        "Author" -> filtered.sortedBy { it.author.lowercase() }
                        "Series" -> filtered.sortedWith(compareBy<Book> { it.series.isBlank() }.thenBy { it.series.lowercase() }.thenBy { it.name.lowercase() })
                        "Manual" -> {
                            shelfOrderRevision // re-sort after a shelf is rearranged
                            inShelfOrder(filtered, activeCollectionId?.let { readerSettings.getShelfOrder(it) })
                        }
                        else -> filtered.sortedByDescending { it.id }
                    }
                    if (selectionMode) {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "${selectedBookIds.size} selected",
                                    modifier = Modifier.weight(1f),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                                Text(
                                    "All",
                                    modifier = Modifier.clickable { selectedBookIds = shown.map { it.id }.toSet() }.padding(horizontal = 4.dp, vertical = 6.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 12.sp
                                )
                                Text(
                                    "Clear",
                                    modifier = Modifier.clickable { selectedBookIds = emptySet() }.padding(horizontal = 4.dp, vertical = 6.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 12.sp
                                )
                                IconButton(
                                    onClick = { bulkShelfIds = emptySet(); showBulkShelfDialog = true },
                                    enabled = selectedBookIds.isNotEmpty(),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.FolderSpecial, "Add selected books to shelves", modifier = Modifier.size(19.dp))
                                }
                                IconButton(
                                    onClick = { showBulkRemove = true },
                                    enabled = selectedBookIds.isNotEmpty(),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, "Remove selected books from library", modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                    if (shown.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("📚", fontSize = 48.sp)
                                Text(if (books.isEmpty()) "Your shelf is waiting." else "No matching books.", fontWeight = FontWeight.SemiBold)
                                Text("Import an EPUB, PDF or TXT file to get started.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        val canDrag = sortBy == "Manual" && !selectionMode && rearranging
                        val arranged = remember(shown, rearrangeSession) { mutableStateListOf<Book>().apply { addAll(shown) } }
                        var dragging by remember { mutableStateOf(false) }
                        val haptic = LocalHapticFeedback.current
                        fun moveArranged(from: Int, to: Int) {
                            if (from in arranged.indices && to in arranged.indices) {
                                arranged.add(to, arranged.removeAt(from))
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        val saveOrder = rememberUpdatedState {
                            val visibleIds = arranged.map { it.id }
                            val shelfId = activeCollectionId
                            if (shelfId == null) {
                                database.saveManualOrder(mergeOrder(books.sortedBy { it.manualOrder }.map { it.id }, visibleIds))
                                books = database.getBooks().map { row -> Book(row.id, row.name, Uri.parse(row.uri), row.format, row.coverUri, row.author, row.series, row.genre, row.publisher, row.readingStatus, row.progressPercent, row.lastReadAt, row.manualOrder) }
                            } else {
                                val members = books.filter { shelfId in database.getBookCollectionIds(it.id) }
                                val current = inShelfOrder(members, readerSettings.getShelfOrder(shelfId)).map { it.id }
                                readerSettings.setShelfOrder(shelfId, mergeOrder(current, visibleIds))
                                shelfOrderRevision++
                            }
                            Unit
                        }
                        fun dragStarted() {
                            dragging = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        fun dragStopped() {
                            dragging = false
                        }
                        fun openOrSelect(book: Book) {
                            if (selectionMode) selectedBookIds = if (book.id in selectedBookIds) selectedBookIds - book.id else selectedBookIds + book.id
                            else selected = book
                        }
                        // Screen reader alternative to dragging.
                        fun moveActions(book: Book): Modifier = if (!canDrag) Modifier else Modifier.semantics {
                            customActions = listOf("Move earlier" to -1, "Move later" to 1).map { (label, step) ->
                                CustomAccessibilityAction(label) {
                                    val from = arranged.indexOfFirst { it.id == book.id }
                                    moveArranged(from, from + step)
                                    true
                                }
                            }
                        }
                        if (sortBy == "Manual" && !selectionMode) {
                            if (!rearranging) {
                                TextButton(onClick = { rearranging = true }) {
                                    Icon(Icons.Default.SwapVert, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Rearrange books")
                                }
                            } else {
                                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Hold a book, then drag.", Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    TextButton(onClick = { rearranging = false; rearrangeSession++ }) { Text("Cancel") }
                                    Button(onClick = { saveOrder.value(); rearranging = false }) { Text("Save order") }
                                }
                            }
                        }
                        if (grid) {
                        val gridState = rememberLazyGridState()
                        val reorderableState = rememberReorderableLazyGridState(gridState) { from, to -> moveArranged(from.index, to.index) }
                        LazyVerticalGrid(columns = GridCells.Fixed(2), state = gridState, contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(arranged, key = { it.id }) { book ->
                                ReorderableItem(reorderableState, key = book.id, enabled = canDrag) { isDragging ->
                                    val scale by animateFloatAsState(if (isDragging) 1.05f else 1f, label = "scale")
                                    BookCard(
                                        book,
                                        onClick = { if (!dragging) openOrSelect(book) },
                                        onEdit = { editingBook = book },
                                        selectionMode = selectionMode,
                                        isSelected = book.id in selectedBookIds,
                                        onToggleSelection = { selectedBookIds = if (book.id in selectedBookIds) selectedBookIds - book.id else selectedBookIds + book.id },
                                        modifier = moveActions(book)
                                            .graphicsLayer { scaleX = scale; scaleY = scale }
                                            .longPressDraggableHandle(
                                                enabled = canDrag,
                                                onDragStarted = { dragStarted() },
                                                onDragStopped = { dragStopped() }
                                            )
                                    )
                                }
                            }
                        }
                    } else {
                        val listState = rememberLazyListState()
                        val listReorderState = rememberReorderableLazyListState(listState) { from, to -> moveArranged(from.index, to.index) }
                        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                            items(arranged, key = { it.id }) { book ->
                                ReorderableItem(listReorderState, key = book.id, enabled = canDrag) { isDragging ->
                                val elevation by animateDpAsState(if (isDragging) 8.dp else 0.dp, label = "lift")
                                ListItem(
                                    shadowElevation = elevation,
                                    headlineContent = { Text(book.name, maxLines = 2) },
                                    supportingContent = { Column { Text(listOf(book.author, book.series, book.format, book.readingStatus).filter { it.isNotBlank() }.joinToString(" • ")); if (book.progressPercent > 0) { LinearProgressIndicator(progress = { book.progressPercent / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 5.dp)); Text("${book.progressPercent}% read", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } } },
                                    leadingContent = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (selectionMode) Checkbox(checked = book.id in selectedBookIds, onCheckedChange = { checked -> selectedBookIds = if (checked) selectedBookIds + book.id else selectedBookIds - book.id })
                                            BookCover(book, Modifier.size(58.dp, 76.dp))
                                        }
                                    },
                                    trailingContent = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = { editingBook = book }) { Icon(Icons.Default.Edit, "Edit book details") }
                                        }
                                    },
                                    modifier = moveActions(book)
                                        .longPressDraggableHandle(enabled = canDrag, onDragStarted = { dragStarted() }, onDragStopped = { dragStopped() })
                                        .clickable { if (!dragging) openOrSelect(book) }
                                )
                                }
                            }
                        }
                    }
                    }
                }
            }
            }
            }
        }
        if (showVocabulary) VocabularyDialog(database, onDismiss = { showVocabulary = false })
        if (pendingRestoreUri != null) {
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            title = { Text("Restore library backup?") },
            text = { Text("This replaces the current Slime Reader library with the selected backup, including reading progress, shelves, highlights, notes, vocabulary and statistics. Make a backup of the current library first if you may need it.") },
            confirmButton = {
                TextButton(onClick = {
                    val uri = pendingRestoreUri
                    pendingRestoreUri = null
                    if (uri != null) {
                        try {
                            context.contentResolver.openInputStream(uri)?.use { database.restoreBackup(it) }
                                ?: throw IllegalStateException("Could not read the selected backup.")
                            books = database.getBooks().map { row -> Book(row.id, row.name, Uri.parse(row.uri), row.format, row.coverUri, row.author, row.series, row.genre, row.publisher, row.readingStatus, row.progressPercent, row.lastReadAt, row.manualOrder) }
                            collections = database.getCollections()
                            readingStats = database.getReadingStats()
                            activeCollectionId = null
                            Toast.makeText(context, "Library backup restored.", Toast.LENGTH_LONG).show()
                        } catch (error: Exception) {
                            Toast.makeText(context, "Restore failed: ${error.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("Restore backup") }
            },
            dismissButton = { TextButton(onClick = { pendingRestoreUri = null }) { Text("Cancel") } }
        )
    }

    if (showIconPicker) AppIconDialog(onDismiss = { showIconPicker = false })

    if (showThemePicker) ThemeColorDialog(
            selected = themeColor,
            onSelect = { themeColor = it; readerSettings.themeColor = it },
            onDismiss = { showThemePicker = false }
        )

    if (showStats) {
            AlertDialog(
                onDismissRequest = { showStats = false },
                title = { Text("Reading statistics") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val hours = readingStats.totalSeconds / 3600
                        val minutes = (readingStats.totalSeconds % 3600) / 60
                        Text("Total reading time", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Reading sessions"); Text("${readingStats.sessionCount}", fontWeight = FontWeight.SemiBold) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Books opened"); Text("${readingStats.booksOpened}", fontWeight = FontWeight.SemiBold) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Books finished"); Text("${readingStats.finishedBooks}", fontWeight = FontWeight.SemiBold) }
                        Text("Time is counted while a reader is open and the app is in the foreground.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                confirmButton = { TextButton(onClick = { showStats = false }) { Text("Done") } }
            )
        }
        if (showCollectionDialog) {
            AlertDialog(
                onDismissRequest = { showCollectionDialog = false; newCollectionName = "" },
                title = { Text("Create a shelf") },
                text = { OutlinedTextField(newCollectionName, { newCollectionName = it }, label = { Text("Shelf name") }, singleLine = true) },
                confirmButton = {
                    TextButton(onClick = {
                        if (newCollectionName.isNotBlank()) {
                            database.addCollection(newCollectionName)
                            collections = database.getCollections()
                        }
                        newCollectionName = ""
                        showCollectionDialog = false
                    }, enabled = newCollectionName.isNotBlank()) { Text("Create") }
                },
                dismissButton = { TextButton(onClick = { showCollectionDialog = false; newCollectionName = "" }) { Text("Cancel") } }
            )
        }
        if (showManageCollections) {
            AlertDialog(
                onDismissRequest = { showManageCollections = false },
                title = { Text("Manage shelves") },
                text = {
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (collections.isEmpty()) Text("You haven't created any shelves yet.")
                        collections.forEach { shelf ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(shelf.name, Modifier.weight(1f))
                                IconButton(onClick = {
                                    database.deleteCollection(shelf.id)
                                    collections = database.getCollections()
                                    if (activeCollectionId == shelf.id) activeCollectionId = null
                                }) { Icon(Icons.Default.DeleteOutline, "Delete shelf") }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showManageCollections = false }) { Text("Done") } }
            )
        }
        if (showBulkShelfDialog) {
            AlertDialog(
                onDismissRequest = { showBulkShelfDialog = false },
                title = { Text("Add ${selectedBookIds.size} books to shelves") },
                text = {
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (collections.isEmpty()) {
                            Text("Create a shelf first using My shelves → New.")
                        } else {
                            Text("Choose one or more shelves. Existing shelf assignments will be kept.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            collections.forEach { shelf ->
                                Row(Modifier.fillMaxWidth().clickable { bulkShelfIds = if (shelf.id in bulkShelfIds) bulkShelfIds - shelf.id else bulkShelfIds + shelf.id }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = shelf.id in bulkShelfIds, onCheckedChange = { checked -> bulkShelfIds = if (checked) bulkShelfIds + shelf.id else bulkShelfIds - shelf.id })
                                    Text(shelf.name)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        selectedBookIds.forEach { bookId -> bulkShelfIds.forEach { shelfId -> database.addBookToCollection(bookId, shelfId) } }
                        showBulkShelfDialog = false
                        selectionMode = false
                        selectedBookIds = emptySet()
                        if (activeCollectionId != null) books = database.getBooks().map { row -> Book(row.id, row.name, Uri.parse(row.uri), row.format, row.coverUri, row.author, row.series, row.genre, row.publisher, row.readingStatus, row.progressPercent, row.lastReadAt, row.manualOrder) }
                    }, enabled = bulkShelfIds.isNotEmpty() && selectedBookIds.isNotEmpty()) { Text("Add to selected shelves") }
                },
                dismissButton = { TextButton(onClick = { showBulkShelfDialog = false }) { Text("Cancel") } }
            )
        }
        if (editingBook != null) {
            BookMetadataDialog(editingBook!!, collections, database.getBookCollectionIds(editingBook!!.id), onDismiss = { editingBook = null }, onRemove = { bookToRemove = editingBook; editingBook = null }, onChangeCover = {
                coverBookId = editingBook!!.id
                coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { title, author, series, genre, publisher, readingStatus, collectionIds ->
                editingBook?.let { original ->
                    database.updateBookMetadata(original.id, title, author, series, genre, publisher); database.updateReadingStatus(original.id, readingStatus); database.setBookCollections(original.id, collectionIds)
                    if (original.format == "EPUB") {
                        fun changed(old: String, new: String) = if (old.trim() != new.trim()) new.trim() else null
                        val changes = EpubMetadataWriter.Changes(
                            title = changed(original.name, title), author = changed(original.author, author), series = changed(original.series, series),
                            genre = changed(original.genre, genre), publisher = changed(original.publisher, publisher)
                        )
                        if (!changes.isEmpty) offerFileEdit = original to changes
                    }
                }
                books = database.getBooks().map { row -> Book(row.id, row.name, Uri.parse(row.uri), row.format, row.coverUri, row.author, row.series, row.genre, row.publisher, row.readingStatus, row.progressPercent, row.lastReadAt, row.manualOrder) }
                editingBook = null
            }
        }
        offerFileEdit?.let { (book, changes) ->
            val list = listOfNotNull(
                changes.title?.let { "Title: ${it.ifBlank { "(none)" }}" }, changes.author?.let { "Author: ${it.ifBlank { "(none)" }}" },
                changes.series?.let { "Series: ${it.ifBlank { "(none)" }}" }, changes.genre?.let { "Genre: ${it.ifBlank { "(none)" }}" },
                changes.publisher?.let { "Publisher: ${it.ifBlank { "(none)" }}" }
            ).joinToString("\n")
            AlertDialog(
                onDismissRequest = { offerFileEdit = null },
                title = { Text("Update the book file too?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Your changes are saved in Slime Reader:")
                        Text(list, fontWeight = FontWeight.Medium)
                        Text(
                            "You can also write them into the EPUB itself so other reading apps show the same details. " +
                                "They're saved in the standard places those apps read, and nothing else in the book changes. " +
                                "Slime Reader keeps a copy of the original file.",
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { offerFileEdit = null; writeToFile(book, changes) }) { Text("Update file") } },
                dismissButton = { TextButton(onClick = { offerFileEdit = null }) { Text("Only in this app") } }
            )
        }
        needsWriteAccess?.let { (book, _) ->
            AlertDialog(
                onDismissRequest = { needsWriteAccess = null },
                title = { Text("Allow editing this file") },
                text = { Text("Android needs your permission before Slime Reader can change this book's file. Choose the same file (\"${book.name}\") on the next screen.") },
                confirmButton = { TextButton(onClick = { writeAccessPicker.launch(arrayOf("application/epub+zip", "*/*")) }) { Text("Choose file") } },
                dismissButton = { TextButton(onClick = { needsWriteAccess = null }) { Text("Cancel") } }
            )
        }
        if (showBulkRemove) {
            AlertDialog(
                onDismissRequest = { showBulkRemove = false },
                title = { Text("Remove ${selectedBookIds.size} books?") },
                text = { Text("The original files will not be deleted. Only their library entries will be removed.") },
                confirmButton = {
                    TextButton(onClick = {
                        selectedBookIds.forEach { database.removeBook(it) }
                        reloadBooks()
                        selectedBookIds = emptySet()
                        selectionMode = false
                        showBulkRemove = false
                    }) { Text("Remove") }
                },
                dismissButton = { TextButton(onClick = { showBulkRemove = false }) { Text("Cancel") } }
            )
        }
        if (bookToRemove != null) {
            AlertDialog(
                onDismissRequest = { bookToRemove = null },
                title = { Text("Remove this book?") },
                text = { Text("The original file will not be deleted. Only its library entry will be removed.") },
                confirmButton = {
                    TextButton(onClick = {
                        bookToRemove?.let { database.removeBook(it.id) }
                        books = database.getBooks().map { row -> Book(row.id, row.name, Uri.parse(row.uri), row.format, row.coverUri, row.author, row.series, row.genre, row.publisher, row.readingStatus, row.progressPercent, row.lastReadAt, row.manualOrder) }
                        selected = null
                        bookToRemove = null
                    }) { Text("Remove") }
                },
                dismissButton = { TextButton(onClick = { bookToRemove = null }) { Text("Cancel") } }
            )
        }
    }
}


private data class SlimePalette(val light: Color, val dark: Color)

private fun slimeColorScheme(dark: Boolean, name: String): androidx.compose.material3.ColorScheme {
    val palette = when (name) {
        "lavender" -> SlimePalette(Color(0xFF7555A6), Color(0xFFC6A8F2))
        "ocean" -> SlimePalette(Color(0xFF287C9E), Color(0xFF83D0ED))
        "mint" -> SlimePalette(Color(0xFF287A60), Color(0xFF82D8B6))
        "sunset" -> SlimePalette(Color(0xFFC26342), Color(0xFFF2A17C))
        "amber" -> SlimePalette(Color(0xFF927018), Color(0xFFE8C56B))
        "berry" -> SlimePalette(Color(0xFFA44787), Color(0xFFE6A0CE))
        "slate" -> SlimePalette(Color(0xFF5D718B), Color(0xFFB4C7E2))
        else -> SlimePalette(Color(0xFFB9577B), Color(0xFFE89AB5))
    }
    return if (dark) darkColorScheme(
        primary = palette.dark,
        secondary = palette.dark.copy(alpha = 0.78f),
        background = Color(0xFF151316),
        surface = Color(0xFF211D22)
    ) else lightColorScheme(
        primary = palette.light,
        secondary = palette.light.copy(alpha = 0.82f),
        background = Color(0xFFFFFBFC),
        surface = Color(0xFFFFF7F9)
    )
}

@Composable
private fun ThemeColorDialog(selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val themes = listOf(
        "rose" to "Rose",
        "lavender" to "Lavender",
        "ocean" to "Ocean",
        "mint" to "Mint",
        "sunset" to "Sunset",
        "amber" to "Amber",
        "berry" to "Berry",
        "slate" to "Slate"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Home theme color") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Choose an accent color. Your light or dark appearance setting stays independent.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                themes.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (key, label) ->
                            FilterChip(
                                selected = selected == key,
                                onClick = { onSelect(key) },
                                label = { Text(label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
fun TxtReader(book: Book, database: LibraryDatabase, onBack: () -> Unit) {
    TrackReadingSession(book.id, database)
    val context = LocalContext.current
    val loadedText by produceState<String?>(initialValue = null, key1 = book.id) {
        value = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(book.uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: "Unable to open this text file."
            } catch (error: Exception) {
                "Unable to read this file. The original file may have been moved or access may have expired.\n\nDetails: ${error.localizedMessage ?: "Unknown error"}"
            }
        }
    }
    val savedPosition = remember(book.id) { database.getProgress(book.id) }
    val scrollState = rememberScrollState(initial = savedPosition)
    val readerSettings = remember { ReaderSettings(context) }
    var fontSize by remember(book.id) { mutableIntStateOf(readerSettings.txtFontSize) }
    var showAppearance by remember { mutableStateOf(false) }
    var showPageTurn by remember { mutableStateOf(false) }
    if (showPageTurn) PageTurnDialog { showPageTurn = false }
    ApplyReaderScreenSettings()
    var showAnnotations by remember { mutableStateOf(false) }
    var showVocabulary by remember { mutableStateOf(false) }
    var showTranslation by remember { mutableStateOf(false) }
    var showReaderToolbar by remember(book.id) { mutableStateOf(true) }
    var translationSelection by remember { mutableStateOf("") }
    var highlightRevision by remember(book.id) { mutableIntStateOf(0) }
    var viewportHeight by remember { mutableIntStateOf(0) }
    val txtScope = rememberCoroutineScope()
    VolumeKeyPaging { forward ->
        txtScope.launch { scrollState.animateScrollBy((if (forward) 1f else -1f) * viewportHeight * 0.9f) }
    }
    var fontFamily by remember { mutableStateOf(readerSettings.txtFontFamily) }
    var canvas by remember { mutableStateOf(readerSettings.txtCanvas) }
    var lineSpacing by remember { mutableIntStateOf(readerSettings.txtLineSpacing) }
    var alignment by remember { mutableStateOf(readerSettings.txtAlignment) }

    val pageColor = when (canvas) {
        "cream" -> Color(0xFFF2E7D2)
        "dark" -> Color(0xFF171519)
        else -> MaterialTheme.colorScheme.background
    }
    val pageTextColor = when (canvas) {
        "cream" -> Color(0xFF302820)
        "dark" -> Color(0xFFF1EAF0)
        else -> MaterialTheme.colorScheme.onBackground
    }
    val selectedFont = when (fontFamily) {
        "sans" -> FontFamily.SansSerif
        "mono" -> FontFamily.Monospace
        else -> FontFamily.Serif
    }

    val highlightRevisionSnapshot = highlightRevision

    LaunchedEffect(book.id, scrollState) {
        snapshotFlow { scrollState.value to scrollState.maxValue }.collect { (position, maximum) ->
            database.saveProgress(book.id, position)
            if (maximum > 0) database.saveBookProgress(book.id, (position * 100f / maximum).toInt())
        }
    }

    Column(Modifier.fillMaxSize().background(pageColor)) {
        if (showReaderToolbar) Surface(shadowElevation = 2.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back to library") }
                Text(book.name, Modifier.weight(1f), maxLines = 1, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = { showAnnotations = true }) { Icon(Icons.Default.Bookmarks, "Highlights, bookmarks and notes") }
                IconButton(onClick = { showVocabulary = true }) { Icon(Icons.Default.Translate, "Vocabulary and translations") }
                IconButton(onClick = { showAppearance = true }) { Icon(Icons.Default.Tune, "Reading appearance") }
                IconButton(onClick = { fontSize = (fontSize - 1).coerceAtLeast(12); readerSettings.txtFontSize = fontSize }) { Icon(Icons.Default.TextDecrease, "Decrease text size") }
                Text("$fontSize", fontSize = 12.sp)
                IconButton(onClick = { fontSize = (fontSize + 1).coerceAtMost(32); readerSettings.txtFontSize = fontSize }) { Icon(Icons.Default.TextIncrease, "Increase text size") }
                TextButton(onClick = { showReaderToolbar = false }) { Text("Hide") }
            }
        }
        if (loadedText == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { viewportHeight = it.height }) {
            AndroidView(
                modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(horizontal = 24.dp, vertical = 28.dp),
                factory = { viewContext ->
                    TextView(viewContext).apply {
                        setTextIsSelectable(true)
                        setTextColor(pageTextColor.toArgb())
                        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, fontSize.toFloat())
                        setLineSpacing(0f, lineSpacing / 100f)
                        typeface = when (fontFamily) {
                            "sans" -> Typeface.SANS_SERIF
                            "mono" -> Typeface.MONOSPACE
                            else -> Typeface.SERIF
                        }
                        gravity = if (alignment == "justify") android.view.Gravity.START else android.view.Gravity.START
                        setPadding(0, 0, 0, 0)
                        setCustomSelectionActionModeCallback(object : ActionMode.Callback {
                            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                                menu.add(0, 6, 0, "Select more ▶")
                                menu.add(0, 7, 1, "◀ Select less")
                                menu.add(0, 1, 2, "Highlight yellow")
                                menu.add(0, 2, 3, "Highlight pink")
                                menu.add(0, 3, 4, "Highlight green")
                                menu.add(0, 4, 5, "Translate")
                                menu.add(0, 5, 6, "Save to vocabulary")
                                return true
                            }
                            override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false
                            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                                val rawStart = selectionStart
                                val rawEnd = selectionEnd
                                if (rawStart < 0 || rawEnd < 0) return false
                                val start = minOf(rawStart, rawEnd).coerceAtLeast(0)
                                val end = maxOf(rawStart, rawEnd).coerceAtMost(text.length)
                                if (end <= start) return false
                                if (item.itemId == 6 || item.itemId == 7) {
                                    val characters = java.text.BreakIterator.getCharacterInstance()
                                    characters.setText(text.toString())
                                    val newEnd = if (item.itemId == 6) characters.following(end) else characters.preceding(end)
                                    if (newEnd != java.text.BreakIterator.DONE && newEnd > start) {
                                        (text as? android.text.Spannable)?.let { android.text.Selection.setSelection(it, start, newEnd) }
                                    }
                                    return true
                                }
                                val selectedText = text.subSequence(start, end).toString().trim()
                                if (selectedText.isBlank()) return false
                                when (item.itemId) {
                                    1, 2, 3 -> {
                                        val color = when (item.itemId) {
                                            2 -> "#F8BBD0"
                                            3 -> "#C8E6C9"
                                            else -> "#FFF59D"
                                        }
                                        database.addAnnotation(book.id, "Highlight", selectedText, "TXT_RANGE|$start|$end|$color")
                                        highlightRevision++
                                    }
                                    4 -> {
                                        translationSelection = selectedText
                                        showTranslation = true
                                    }
                                    5 -> {
                                        database.addVocabulary(selectedText, "", "", "Auto-detect", "English", "", book.name)
                                        showVocabulary = true
                                    }
                                }
                                mode.finish()
                                return true
                            }
                            override fun onDestroyActionMode(mode: ActionMode) = Unit
                        })
                    }
                },
                update = { textView ->
                    textView.tag = highlightRevisionSnapshot
                    val styled = SpannableString(loadedText!!)
                    database.getAnnotations(book.id).filter { it.type == "Highlight" }.forEach { annotation ->
                        val parts = annotation.location.split("|")
                        if (parts.size == 4 && parts[0] == "TXT_RANGE") {
                            val start = parts[1].toIntOrNull()
                            val end = parts[2].toIntOrNull()
                            val color = runCatching { android.graphics.Color.parseColor(parts[3]) }.getOrNull()
                            if (start != null && end != null && color != null && start >= 0 && end <= styled.length && end > start) {
                                styled.setSpan(BackgroundColorSpan(color), start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            }
                        }
                    }
                    textView.setText(styled, TextView.BufferType.SPANNABLE)
                    textView.setTextColor(pageTextColor.toArgb())
                    textView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, fontSize.toFloat())
                    textView.setLineSpacing(0f, lineSpacing / 100f)
                    textView.typeface = when (fontFamily) {
                        "sans" -> Typeface.SANS_SERIF
                        "mono" -> Typeface.MONOSPACE
                        else -> Typeface.SERIF
                    }
                    textView.gravity = android.view.Gravity.START
                }
            )
            if (!showReaderToolbar) {
                Box(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().height(24.dp)
                        .clickable { showReaderToolbar = true }
                )
            }
            }
            if (showReaderToolbar) TxtPageMeter(scrollState, { viewportHeight }, pageTextColor)
        }
    }

    if (showAnnotations) BookAnnotationsDialog(book, database, "Scroll position: ${scrollState.value}px", onDismiss = { showAnnotations = false })
    if (showVocabulary) VocabularyDialog(database, book.name, onDismiss = { showVocabulary = false })
    if (showTranslation) TranslationDialog(translationSelection, onDismiss = { showTranslation = false })

    if (showAppearance) {
        AlertDialog(
            onDismissRequest = { showAppearance = false },
            title = { Text("Reading appearance") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Font")
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { fontFamily = "serif"; readerSettings.txtFontFamily = fontFamily }) { Text("Serif") }
                        TextButton(onClick = { fontFamily = "sans"; readerSettings.txtFontFamily = fontFamily }) { Text("Sans") }
                        TextButton(onClick = { fontFamily = "mono"; readerSettings.txtFontFamily = fontFamily }) { Text("Mono") }
                    }
                    Text("Page color")
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { canvas = "paper"; readerSettings.txtCanvas = canvas }) { Text("Default") }
                        TextButton(onClick = { canvas = "cream"; readerSettings.txtCanvas = canvas }) { Text("Cream") }
                        TextButton(onClick = { canvas = "dark"; readerSettings.txtCanvas = canvas }) { Text("Dark") }
                    }
                    Text("Line spacing")
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { lineSpacing = 140; readerSettings.txtLineSpacing = lineSpacing }) { Text("Compact") }
                        TextButton(onClick = { lineSpacing = 165; readerSettings.txtLineSpacing = lineSpacing }) { Text("Normal") }
                        TextButton(onClick = { lineSpacing = 195; readerSettings.txtLineSpacing = lineSpacing }) { Text("Relaxed") }
                    }
                    Text("Alignment")
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { alignment = "start"; readerSettings.txtAlignment = alignment }) { Text("Left") }
                        TextButton(onClick = { alignment = "justify"; readerSettings.txtAlignment = alignment }) { Text("Justified") }
                    }
                    TextButton(onClick = { showAppearance = false; showPageTurn = true }) { Text("Page turning…") }
                }
            },
            confirmButton = { TextButton(onClick = { showAppearance = false }) { Text("Done") } }
        )
    }
}

fun progressLabel(page: Int, total: Int): String = "${page * 100 / total}%  $page/$total"

@Composable
fun PageMeter(page: Int, total: Int, color: Color = Color.Unspecified) {
    Text(
        progressLabel(page, total),
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    )
}

// TXT files have no pages, so one screenful counts as a page.
// Scroll state is read here so scrolling doesn't redraw the whole reader.
@Composable
private fun TxtPageMeter(scroll: androidx.compose.foundation.ScrollState, viewportHeight: () -> Int, color: Color) {
    val height = viewportHeight()
    val maximum = scroll.maxValue
    if (height <= 0 || maximum == Int.MAX_VALUE) return
    val total = (maximum + height - 1) / height + 1
    val page = if (scroll.value >= maximum) total else (scroll.value / height + 1).coerceAtMost(total)
    PageMeter(page, total, color)
}

data class PdfPageResult(val bitmap: Bitmap?, val pageCount: Int, val error: String? = null)

@Composable
fun PdfReader(book: Book, database: LibraryDatabase, onBack: () -> Unit, onLocateFile: () -> Unit = {}) {
    TrackReadingSession(book.id, database)
    val context = LocalContext.current
    var pageIndex by remember(book.id) { mutableIntStateOf(database.getProgress(book.id)) }
    var retry by remember { mutableIntStateOf(0) }
    var showPageJump by remember { mutableStateOf(false) }
    var showPageTurn by remember { mutableStateOf(false) }
    var showAnnotations by remember { mutableStateOf(false) }
    var showVocabulary by remember { mutableStateOf(false) }
    var showReaderToolbar by remember(book.id) { mutableStateOf(true) }
    var requestedPage by remember(book.id) { mutableStateOf("") }
    // Draw pages at the exact pixel width they're shown at (screen minus the 8dp side margins).
    androidx.compose.ui.platform.LocalConfiguration.current // redraw at the new width after rotating
    val metrics = context.resources.displayMetrics
    val targetWidth = (metrics.widthPixels - 16 * metrics.density).toInt().coerceAtLeast(1)
    val pageScroll = rememberScrollState()
    val pdfPreferences = remember { context.getSharedPreferences("pdf_reader", android.content.Context.MODE_PRIVATE) }
    var inverted by remember { mutableStateOf(pdfPreferences.getBoolean("inverted", false)) }
    LaunchedEffect(pageIndex) { pageScroll.scrollTo(0) }
    val pageResult by produceState<PdfPageResult?>(null, book.id, pageIndex, retry, targetWidth) {
        value = withContext(Dispatchers.IO) {
            try {
                val descriptor = context.contentResolver.openFileDescriptor(book.uri, "r")
                    ?: throw IllegalStateException("The PDF file could not be opened.")
                descriptor.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (renderer.pageCount == 0) {
                            PdfPageResult(null, 0, "This PDF has no pages.")
                        } else {
                            val safePage = pageIndex.coerceIn(0, renderer.pageCount - 1)
                            renderer.openPage(safePage).use { page ->
                                // PDF page sizes are in points, far smaller than screen pixels, so scale up.
                                // The height limit keeps very tall pages from running out of memory.
                                val scale = minOf(targetWidth / page.width.toFloat(), 4096f / page.height)
                                val bitmap = Bitmap.createBitmap(
                                    (page.width * scale).toInt().coerceAtLeast(1),
                                    (page.height * scale).toInt().coerceAtLeast(1),
                                    Bitmap.Config.ARGB_8888
                                )
                                bitmap.eraseColor(android.graphics.Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                PdfPageResult(bitmap, renderer.pageCount)
                            }
                        }
                    }
                }
            } catch (error: Exception) {
                PdfPageResult(null, 0, error.localizedMessage ?: "Unable to render this PDF.")
            }
        }
    }

    LaunchedEffect(book.id, pageIndex, pageResult?.pageCount) {
        database.saveProgress(book.id, pageIndex)
        val count = pageResult?.pageCount ?: 0
        if (count > 0) database.saveBookProgress(book.id, ((pageIndex + 1) * 100f / count).toInt())
    }

    fun turnPdfPage(forward: Boolean) {
        val count = pageResult?.pageCount ?: 0
        if (forward && pageIndex < count - 1) pageIndex++ else if (!forward && pageIndex > 0) pageIndex--
    }
    VolumeKeyPaging { forward -> turnPdfPage(forward) }
    ApplyReaderScreenSettings()
    if (showPageTurn) PageTurnDialog { showPageTurn = false }
    Column(Modifier.fillMaxSize()) {
        if (showReaderToolbar) Surface(shadowElevation = 2.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back to library") }
                Text(book.name, Modifier.weight(1f), maxLines = 1, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = { showAnnotations = true }) { Icon(Icons.Default.Bookmarks, "Highlights, bookmarks and notes") }
                IconButton(onClick = { showVocabulary = true }) { Icon(Icons.Default.Translate, "Vocabulary and translations") }
                IconButton(onClick = { showPageTurn = true }) { Icon(Icons.Default.TouchApp, "Page turning") }
                IconButton(onClick = {
                    inverted = !inverted
                    pdfPreferences.edit().putBoolean("inverted", inverted).apply()
                }) { Icon(Icons.Default.InvertColors, if (inverted) "Show original colors" else "Invert colors") }
                TextButton(onClick = { showReaderToolbar = false }) { Text("Hide") }
            }
        }
        when {
            pageResult == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            pageResult!!.error != null -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.PictureAsPdf, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                Text("Couldn't open this PDF", fontWeight = FontWeight.Bold)
                Text(pageResult!!.error!!, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("If the file was moved or renamed, choose it again to keep your progress.", fontSize = 13.sp)
                Button(onClick = onLocateFile) { Text("Choose the file again") }
                Button(onClick = { retry++ }) { Text("Try again") }
            }
            else -> {
                Box(
                    Modifier.weight(1f).fillMaxWidth().background(if (inverted) Color.Black else Color(0xFF454047))
                        .pointerInput(book.id) {
                            detectTapGestures { tap ->
                                if (!PageTurn.tapZones) return@detectTapGestures
                                val side = PageTurn.tapSide(tap.x, size.width.toFloat())
                                if (side != 0) turnPdfPage((side > 0) != PageTurn.reverseTaps)
                            }
                        }
                        .pointerInput(book.id) {
                            var distance = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { distance = 0f },
                                onDragEnd = {
                                    val count = pageResult?.pageCount ?: 0
                                    val threshold = 60.dp.toPx()
                                    if (distance < -threshold && pageIndex < count - 1) pageIndex++
                                    else if (distance > threshold && pageIndex > 0) pageIndex--
                                }
                            ) { change, amount ->
                                change.consume()
                                distance += amount
                            }
                        }
                        .verticalScroll(pageScroll),
                    contentAlignment = Alignment.TopCenter
                ) {
                    pageResult!!.bitmap?.let { bitmap ->
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "PDF page ${pageIndex + 1}",
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
                            contentScale = ContentScale.FillWidth,
                            colorFilter = if (inverted) androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                                androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(
                                    -1f, 0f, 0f, 0f, 255f,
                                    0f, -1f, 0f, 0f, 255f,
                                    0f, 0f, -1f, 0f, 255f,
                                    0f, 0f, 0f, 1f, 0f
                                ))
                            ) else null
                        )
                    }
                    if (!showReaderToolbar) {
                        Box(
                            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(24.dp)
                                .clickable { showReaderToolbar = true }
                        )
                    }
                }
                Surface(shadowElevation = 4.dp) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { if (pageIndex > 0) pageIndex-- }, enabled = pageIndex > 0) {
                            Icon(Icons.Default.ChevronLeft, "Previous page")
                        }
                        if (showReaderToolbar) TextButton(onClick = { showPageJump = true }) { Text(progressLabel(pageIndex + 1, pageResult!!.pageCount), fontWeight = FontWeight.Medium) }
                        IconButton(
                            onClick = { if (pageIndex < pageResult!!.pageCount - 1) pageIndex++ },
                            enabled = pageIndex < pageResult!!.pageCount - 1
                        ) { Icon(Icons.Default.ChevronRight, "Next page") }
                    }
                }
            }
        }
    }

    if (showAnnotations) BookAnnotationsDialog(book, database, "PDF page ${pageIndex + 1}", onDismiss = { showAnnotations = false })
    if (showVocabulary) VocabularyDialog(database, book.name, onDismiss = { showVocabulary = false })

    if (showPageJump && pageResult?.pageCount != null) {
        AlertDialog(
            onDismissRequest = { showPageJump = false; requestedPage = "" },
            title = { Text("Go to page") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter a page number from 1 to " + pageResult!!.pageCount + ".")
                    OutlinedTextField(
                        value = requestedPage,
                        onValueChange = { requestedPage = it.filter(Char::isDigit).take(6) },
                        label = { Text("Page number") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = requestedPage.toIntOrNull()
                        if (target != null) pageIndex = (target - 1).coerceIn(0, pageResult!!.pageCount - 1)
                        showPageJump = false
                        requestedPage = ""
                    },
                    enabled = requestedPage.toIntOrNull()?.let { it in 1..pageResult!!.pageCount } == true
                ) { Text("Go") }
            },
            dismissButton = {
                TextButton(onClick = { showPageJump = false; requestedPage = "" }) { Text("Cancel") }
            }
        )
    }
}

// Reorders the visible books within the places they already occupy, leaving hidden books where they are.
private fun mergeOrder(allIds: List<Long>, visibleIds: List<Long>): List<Long> {
    val visible = visibleIds.toHashSet()
    val next = visibleIds.iterator()
    return allIds.map { if (it in visible) next.next() else it }
}

// A shelf with its own saved order uses it; books added since then go at the end.
private fun inShelfOrder(books: List<Book>, savedIds: List<Long>?): List<Book> {
    val position = savedIds.orEmpty().withIndex().associate { it.value to it.index }
    return books.sortedWith(compareBy<Book> { position[it.id] ?: Int.MAX_VALUE }.thenBy { it.manualOrder })
}

// A home-screen action: icon and name, or just the icon when "icons only" is on.
@Composable
fun HomeAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, iconsOnly: Boolean, enabled: Boolean = true, filled: Boolean = false, onClick: () -> Unit) {
    if (iconsOnly) {
        if (filled) FilledIconButton(onClick = onClick, enabled = enabled) { Icon(icon, label) }
        else OutlinedIconButton(onClick = onClick, enabled = enabled) { Icon(icon, label) }
    } else {
        val content: @Composable RowScope.() -> Unit = { Icon(icon, null); Spacer(Modifier.width(4.dp)); Text(label) }
        if (filled) Button(onClick = onClick, enabled = enabled, content = content)
        else OutlinedButton(onClick = onClick, enabled = enabled, content = content)
    }
}

@Composable
fun BookCard(
    book: Book,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelection: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Card(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(18.dp), border = if (isSelected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            if (selectionMode) {
                Row(
                    Modifier.fillMaxWidth().clickable { onToggleSelection() }.padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isSelected) "Selected" else "Select this book", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                    Checkbox(checked = isSelected, onCheckedChange = { onToggleSelection() })
                }
            }
            BookCover(book, Modifier.fillMaxWidth().aspectRatio(0.68f))
            Spacer(Modifier.height(10.dp))
            Text(book.name, fontWeight = FontWeight.SemiBold, maxLines = 2)
            Text(if (book.author.isNotBlank()) book.author else book.format, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
            Text(book.readingStatus, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, maxLines = 1)
            if (book.progressPercent > 0) { LinearProgressIndicator(progress = { book.progressPercent / 100f }, modifier = Modifier.fillMaxWidth()); Text("${book.progressPercent}% read", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit book details") }
            }
        }
    }
}

@Composable
fun BookCover(book: Book, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, book.coverUri) {
        value = withContext(Dispatchers.IO) {
            try { book.coverUri?.let { android.graphics.BitmapFactory.decodeStream(context.contentResolver.openInputStream(Uri.parse(it))) } }
            catch (_: Exception) { null }
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = .08f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        if (bitmap != null) Image(bitmap!!.asImageBitmap(), "Cover of ${book.name}", Modifier.fillMaxSize().padding(3.dp), contentScale = ContentScale.Fit)
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("📖", fontSize = 34.sp)
            Text(book.format, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

private fun scanBookFolder(context: android.content.Context, tree: Uri): List<Uri> {
    val found = mutableListOf<Uri>()
    val resolver = context.contentResolver
    val rootId = android.provider.DocumentsContract.getTreeDocumentId(tree)
    fun visit(parentId: String) {
        val children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        resolver.query(children, arrayOf(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID, android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val mimeColumn = cursor.getColumnIndexOrThrow(android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getString(idColumn)
                if (cursor.getString(mimeColumn) == android.provider.DocumentsContract.Document.MIME_TYPE_DIR) visit(id)
                else {
                    val child = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    val name = resolver.query(child, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else "" } ?: ""
                    if (name.substringAfterLast(".", "").lowercase() in listOf("epub", "pdf", "txt")) found.add(child)
                }
            }
        }
    }
    visit(rootId)
    return found
}
@Composable
fun BookMetadataDialog(book: Book, collections: List<CollectionRecord>, initialCollectionIds: Set<Long>, onDismiss: () -> Unit, onRemove: () -> Unit, onChangeCover: () -> Unit, onSave: (String, String, String, String, String, String, Set<Long>) -> Unit) {
    var title by remember(book.id) { mutableStateOf(book.name) }
    var author by remember(book.id) { mutableStateOf(book.author) }
    var series by remember(book.id) { mutableStateOf(book.series) }
    var genre by remember(book.id) { mutableStateOf(book.genre) }
    var publisher by remember(book.id) { mutableStateOf(book.publisher) }
    var readingStatus by remember(book.id) { mutableStateOf(book.readingStatus) }
    var statusMenu by remember { mutableStateOf(false) }
    val selectedCollectionIds = remember(book.id) { mutableStateListOf<Long>().apply { addAll(initialCollectionIds) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit book details") },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BookCover(book, Modifier.size(84.dp, 116.dp).align(Alignment.CenterHorizontally))
                TextButton(onClick = onChangeCover, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.Default.Image, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Change cover")
                }
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(author, { author = it }, label = { Text("Author") }, singleLine = true)
                OutlinedTextField(series, { series = it }, label = { Text("Series") }, singleLine = true)
                OutlinedTextField(genre, { genre = it }, label = { Text("Genre") }, singleLine = true)
                OutlinedTextField(publisher, { publisher = it }, label = { Text("Publisher") }, singleLine = true)
                Box {
                    OutlinedButton(onClick = { statusMenu = true }) { Text("Reading status: " + readingStatus) }
                    DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                        listOf("Want to Read", "Currently Reading", "Finished").forEach { option ->
                            DropdownMenuItem(text = { Text(option) }, onClick = { readingStatus = option; statusMenu = false })
                        }
                    }
                }
                if (collections.isNotEmpty()) {
                    Text("Shelves", fontWeight = FontWeight.SemiBold)
                    collections.forEach { shelf ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = selectedCollectionIds.contains(shelf.id), onCheckedChange = { checked ->
                                if (checked) { if (!selectedCollectionIds.contains(shelf.id)) selectedCollectionIds.add(shelf.id) }
                                else selectedCollectionIds.remove(shelf.id)
                            })
                            Text(shelf.name)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title.ifBlank { book.name }, author, series, genre, publisher, readingStatus, selectedCollectionIds.toSet()) }, enabled = title.isNotBlank()) { Text("Save") } },
        dismissButton = {
            Row {
                TextButton(onClick = onRemove) { Text("Remove from library", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}


@Composable
fun TrackReadingSession(bookId: Long, database: LibraryDatabase) {
    val context = LocalContext.current
    val lifecycleOwner = context as? LifecycleOwner ?: return
    DisposableEffect(bookId, lifecycleOwner) {
        var sessionStartedAt = 0L
        var sessionStartedElapsed = 0L
        fun finishSession() {
            if (sessionStartedAt != 0L) {
                val seconds = ((android.os.SystemClock.elapsedRealtime() - sessionStartedElapsed) / 1000L).coerceAtLeast(1L)
                database.recordReadingSession(bookId, sessionStartedAt, seconds)
                sessionStartedAt = 0L
                sessionStartedElapsed = 0L
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (sessionStartedAt == 0L) {
                        sessionStartedAt = System.currentTimeMillis()
                        sessionStartedElapsed = android.os.SystemClock.elapsedRealtime()
                    }
                }
                Lifecycle.Event.ON_STOP -> finishSession()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            sessionStartedAt = System.currentTimeMillis()
            sessionStartedElapsed = android.os.SystemClock.elapsedRealtime()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            finishSession()
        }
    }
}


@Composable
fun BookAnnotationsDialog(book: Book, database: LibraryDatabase, location: String, onDismiss: () -> Unit) {
    var entries by remember(book.id) { mutableStateOf(database.getAnnotations(book.id)) }
    var type by remember(book.id) { mutableStateOf("Bookmark") }
    var content by remember(book.id) { mutableStateOf("") }
    var typeMenu by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Highlights, bookmarks & notes") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Select text in the EPUB or TXT reader and choose a color to create a real highlight. This list also stores bookmarks and notes. $location", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box {
                    OutlinedButton(onClick = { typeMenu = true }) { Text(type) }
                    DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                        listOf("Bookmark", "Note").forEach { option ->
                            DropdownMenuItem(text = { Text(option) }, onClick = { type = option; typeMenu = false })
                        }
                    }
                }
                OutlinedTextField(content, { content = it }, label = { Text(if (type == "Bookmark") "Label (optional)" else "Your note") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                Button(onClick = {
                    database.addAnnotation(book.id, type, content, location)
                    entries = database.getAnnotations(book.id)
                    content = ""
                }, modifier = Modifier.fillMaxWidth()) { Text("Save $type") }
                HorizontalDivider()
                Text("Saved items (${entries.size})", fontWeight = FontWeight.SemiBold)
                if (entries.isEmpty()) Text("Nothing saved here yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                entries.forEach { item ->
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(item.type, fontWeight = FontWeight.SemiBold)
                            if (item.content.isNotBlank()) Text(item.content)
                            Text(item.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { database.deleteAnnotation(item.id); entries = database.getAnnotations(book.id) }) {
                            Icon(Icons.Default.DeleteOutline, "Delete saved item")
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}


@Composable
fun VocabularyDialog(database: LibraryDatabase, bookTitle: String = "", onDismiss: () -> Unit) {
    val context = LocalContext.current
    var entries by remember { mutableStateOf(database.getVocabulary()) }
    var search by remember { mutableStateOf("") }
    var word by remember { mutableStateOf("") }
    var definition by remember { mutableStateOf("") }
    var translation by remember { mutableStateOf("") }
    var sourceLanguage by remember { mutableStateOf("Japanese") }
    var targetLanguage by remember { mutableStateOf("English") }
    var example by remember { mutableStateOf("") }
    var showEditor by remember { mutableStateOf(false) }
    var showTranslationDialog by remember { mutableStateOf(false) }
    val visible = entries.filter { listOf(it.word, it.definition, it.translation, it.example, it.bookTitle).any { value -> value.contains(search, ignoreCase = true) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vocabulary notebook") },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Save words, definitions, translations and example sentences for later review.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search saved vocabulary") }, leadingIcon = { Icon(Icons.Default.Search, null) })
                OutlinedButton(onClick = { showEditor = !showEditor }) { Text(if (showEditor) "Close word editor" else "Add vocabulary") }
                if (showEditor) {
                    OutlinedTextField(word, { word = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Word or phrase") })
                    OutlinedTextField(definition, { definition = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Definition") }, minLines = 2)
                    OutlinedTextField(translation, { translation = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Translation") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(sourceLanguage, { sourceLanguage = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("From") })
                        OutlinedTextField(targetLanguage, { targetLanguage = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("To") })
                    }
                    OutlinedTextField(example, { example = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Example sentence (optional)") }, minLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            if (word.isNotBlank()) context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("https://en.wiktionary.org/wiki/" + Uri.encode(word))))
                        }, enabled = word.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Dictionary") }
                        OutlinedButton(onClick = { if (word.isNotBlank()) showTranslationDialog = true }, enabled = word.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Translate") }
                    }
                    Button(onClick = {
                        database.addVocabulary(word, definition, translation, sourceLanguage, targetLanguage, example, bookTitle)
                        entries = database.getVocabulary()
                        word = ""; definition = ""; translation = ""; example = ""
                        showEditor = false
                    }, enabled = word.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Save word") }
                }
                HorizontalDivider()
                Text("Saved words (${visible.size})", fontWeight = FontWeight.SemiBold)
                if (visible.isEmpty()) Text("No matching vocabulary yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                visible.forEach { entry ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(entry.word, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                IconButton(onClick = { database.deleteVocabulary(entry.id); entries = database.getVocabulary() }) { Icon(Icons.Default.DeleteOutline, "Delete word") }
                            }
                            if (entry.definition.isNotBlank()) Text(entry.definition)
                            if (entry.translation.isNotBlank()) Text("${entry.sourceLanguage} → ${entry.targetLanguage}: ${entry.translation}", color = MaterialTheme.colorScheme.primary)
                            if (entry.example.isNotBlank()) Text(entry.example, style = MaterialTheme.typography.bodySmall, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                            if (entry.bookTitle.isNotBlank()) Text("From: ${entry.bookTitle}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
    if (showTranslationDialog) TranslationDialog(word, onDismiss = { showTranslationDialog = false }, initialTargetLanguage = targetLanguage, onTranslationResult = { translation = it })
}
