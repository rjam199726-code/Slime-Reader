package com.slime.reader

import android.net.Uri
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.fragment.compose.AndroidFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.epub.EpubDefaults
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.FontFamily as ReadiumFontFamily
import org.readium.r2.navigator.preferences.TextAlign as ReadiumTextAlign
import org.readium.r2.navigator.preferences.Theme as ReadiumTheme
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.resource.TransformingContainer
import org.readium.r2.shared.util.resource.map
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toAbsoluteUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

private data class EpubLoadResult(val publication: Publication? = null, val error: String? = null)
private data class TocEntry(val link: Link, val title: String, val depth: Int)

private fun flattenToc(links: List<Link>, depth: Int = 0): List<TocEntry> =
    links.flatMap { link ->
        val title = link.title?.takeIf { it.isNotBlank() }
            ?: link.href.toString().substringAfterLast('/').ifBlank { "Untitled section" }
        listOf(TocEntry(link, title, depth)) + flattenToc(link.children, depth + 1)
    }

// Measures the screen pages actually laid out for the current chapter. Works for swiped and
// scrolled text, horizontal or vertical.
// Readium shows vertical Japanese text as one scrolling strip per chapter, and its "next page" jumps to the
// next chapter. These scripts add real pages: one turn moves exactly one screen, and swipes settle on a page.
private fun turnScript(forward: Boolean, smooth: Boolean) =
    "(function(forward,smooth){var e=document.scrollingElement;if(!e)return 'none';" +
        "var v=getComputedStyle(document.documentElement).writingMode.indexOf('vertical')===0||getComputedStyle(document.body).writingMode.indexOf('vertical')===0;" +
        "var size=v?window.innerWidth:window.innerHeight;var full=v?e.scrollWidth:e.scrollHeight;" +
        "var at=Math.abs(v?window.scrollX:window.scrollY);var max=Math.max(0,full-size);" +
        "if(forward&&at>=max-2)return 'end';if(!forward&&at<=2)return 'start';" +
        "var page=at/size;var target=forward?Math.floor(page+0.02)+1:Math.ceil(page-0.02)-1;" +
        "var pos=Math.min(Math.max(target*size,0),max);var o={behavior:smooth?'smooth':'auto'};" +
        "if(v)o.left=-pos;else o.top=pos;window.scrollTo(o);return 'ok';})($forward,$smooth);"

private const val SNAP_SCRIPT =
    "(function(){if(window.__slimeSnap)return 'on';" +
        "var v=getComputedStyle(document.documentElement).writingMode.indexOf('vertical')===0||getComputedStyle(document.body).writingMode.indexOf('vertical')===0;" +
        "if(!v)return 'skip';window.__slimeSnap=true;var touching=false,timer=null;" +
        "function snap(){if(touching)return;var e=document.scrollingElement,size=window.innerWidth,at=Math.abs(window.scrollX)," +
        "max=Math.max(0,e.scrollWidth-size),near=Math.min(Math.round(at/size)*size,max);" +
        "if(Math.abs(at-near)>2)window.scrollTo({left:-near,behavior:'smooth'});}" +
        "function schedule(){clearTimeout(timer);timer=setTimeout(snap,140);}" +
        "addEventListener('touchstart',function(){touching=true;clearTimeout(timer);},{passive:true});" +
        "addEventListener('touchend',function(){touching=false;schedule();},{passive:true});" +
        "addEventListener('touchcancel',function(){touching=false;schedule();},{passive:true});" +
        "addEventListener('scroll',schedule,{passive:true});return 'installed';})();"

// Turns one real page. At the end or start of a chapter it moves to the next or previous chapter.
private suspend fun EpubNavigatorFragment.turnPage(forward: Boolean, animated: Boolean): Boolean {
    if (settings.value.scroll) {
        val result = runCatching { evaluateJavascript(turnScript(forward, animated)) }.getOrNull().orEmpty()
        if (result.contains("ok")) return true
    }
    return if (forward) goForward(animated) else goBackward(animated)
}

private const val SCREEN_PAGE_SCRIPT =
    "(function(){var e=document.scrollingElement;if(!e)return null;" +
        "var across=e.scrollWidth>window.innerWidth+1;" +
        "var size=across?window.innerWidth:window.innerHeight;" +
        "var full=across?e.scrollWidth:e.scrollHeight;" +
        "var at=Math.abs(across?window.scrollX:window.scrollY);" +
        "var total=Math.max(1,Math.ceil(full/size-0.05));" +
        "var page=at>=full-size-2?total:Math.min(total,Math.round(at/size)+1);" +
        "var ready=document.readyState==='complete'&&document.fonts.status==='loaded'&&" +
        "Array.prototype.every.call(document.images,function(i){return i.complete;});" +
        "return [page,total,ready,location.pathname];})();"

// Readium adds its own style attribute to <html> without merging. A book that already has one there
// ends up with two, which is an XML error. This moves the book's styling into a <style> block.
// ISO-8859-1 keeps every byte unchanged, whatever ASCII-compatible encoding the book uses.
private val rootTag = Regex("<html\\b[^>]*>")
private val styleAttribute = Regex("""\sstyle\s*=\s*("[^"]*"|'[^']*')""")

private fun moveRootStyle(path: String, resource: Resource): Resource {
    val name = path.substringBefore('#').lowercase()
    if (!(name.endsWith(".xhtml") || name.endsWith(".html") || name.endsWith(".htm"))) return resource
    return resource.map { bytes ->
        val text = String(bytes, Charsets.ISO_8859_1)
        val tag = rootTag.find(text)
        val style = tag?.let { styleAttribute.find(it.value) }
        if (tag == null || style == null) {
            Try.success(bytes)
        } else {
            val css = style.groupValues[1].drop(1).dropLast(1)
            val fixed = text.replaceRange(tag.range, tag.value.removeRange(style.range))
                .replaceFirst("</head>", "<style type=\"text/css\">html { $css }</style></head>")
            Try.success(fixed.toByteArray(Charsets.ISO_8859_1))
        }
    }
}

private const val UNCOUNTED = -1

private fun loadPageCounts(context: android.content.Context, key: String, chapters: Int): List<Int> {
    val saved = context.getSharedPreferences("page_counts", android.content.Context.MODE_PRIVATE)
        .getString(key, null)?.split(",")?.mapNotNull { it.toIntOrNull() }
    return if (saved?.size == chapters) saved else List(chapters) { UNCOUNTED }
}

private fun savePageCounts(context: android.content.Context, key: String, counts: List<Int>) {
    context.getSharedPreferences("page_counts", android.content.Context.MODE_PRIVATE)
        .edit().putString(key, counts.joinToString(",")).apply()
}

// Opens each uncounted chapter in an invisible reader and records how many screen pages it has.
@Composable
private fun PageCounter(
    publication: Publication,
    preferences: EpubPreferences,
    counts: MutableList<Int>,
    onCounted: () -> Unit,
    modifier: Modifier
) {
    var counter by remember { mutableStateOf<EpubNavigatorFragment?>(null) }
    AndroidFragment<EpubNavigatorFragment>(modifier = modifier, onUpdate = { counter = it })

    LaunchedEffect(counter) {
        val reader = counter ?: return@LaunchedEffect
        reader.submitPreferences(preferences)
        kotlinx.coroutines.delay(1500)
        publication.readingOrder.forEachIndexed { index, link ->
            if (counts[index] != UNCOUNTED) return@forEachIndexed
            val path = Uri.decode(link.url().toString().substringBefore('#'))
            reader.go(link, animated = false)
            var previous = 0
            var matches = 0
            var attempts = 0
            // Wait for the same answer several times so late fonts and images are included.
            while (matches < 3 && attempts < 50) {
                kotlinx.coroutines.delay(200)
                attempts++
                val result = runCatching { org.json.JSONArray(reader.evaluateJavascript(SCREEN_PAGE_SCRIPT)) }.getOrNull()
                if (result == null || !result.getBoolean(2) || !Uri.decode(result.getString(3)).endsWith(path)) continue
                val total = result.getInt(1)
                matches = if (total == previous) matches + 1 else 1
                previous = total
            }
            // A chapter that never settles stays estimated.
            if (matches >= 3) {
                counts[index] = previous
                onCounted()
            }
        }
    }
}

// Whole-book page numbers. Chapters still being counted are estimated from their length.
@Composable
private fun EpubPageMeter(
    navigator: EpubNavigatorFragment?,
    publication: Publication,
    positions: List<Locator>,
    counts: MutableList<Int>,
    onCounted: () -> Unit,
    bookPercent: Int
) {
    var current by remember(counts) { mutableStateOf<Pair<Int, Int>?>(null) } // chapter to page
    val chapters = remember(publication) { publication.readingOrder.map { it.url().toString() } }

    LaunchedEffect(navigator, counts) {
        if (navigator == null) return@LaunchedEffect
        var previous: Pair<Int, Int>? = null
        while (true) {
            val chapter = chapters.indexOf(navigator.currentLocator.value.href.toString())
            val result = runCatching { org.json.JSONArray(navigator.evaluateJavascript(SCREEN_PAGE_SCRIPT)) }.getOrNull()
            if (chapter >= 0 && result != null && result.getBoolean(2)) {
                val reading = chapter to result.getInt(1)
                // What is on screen wins over the background count, once it has read the same twice.
                if (reading == previous && counts[chapter] != reading.second) {
                    counts[chapter] = reading.second
                    onCounted()
                }
                if (reading == previous || counts[chapter] == reading.second) current = chapter to result.getInt(0)
                previous = reading
            }
            kotlinx.coroutines.delay(250)
        }
    }

    val shown = current
    val label = if (shown == null) {
        "$bookPercent%"
    } else {
        val lengths = remember(positions) { positions.groupingBy { it.href.toString() }.eachCount() }
        val weights = chapters.map { lengths[it] ?: 1 }
        val counted = counts.indices.filter { counts[it] != UNCOUNTED }
        val perUnit = counted.sumOf { counts[it] }.toFloat() / counted.sumOf { weights[it] }.coerceAtLeast(1)
        val all = counts.mapIndexed { index, count ->
            if (count != UNCOUNTED) count else Math.round(weights[index] * perUnit).coerceAtLeast(1)
        }
        val page = all.take(shown.first).sum() + shown.second
        if (counted.size == counts.size) progressLabel(page, all.sum())
        else "${progressLabel(page, all.sum())}  (counting ${counted.size}/${counts.size})"
    }

    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    )
}

// "vertical" forces vertical text, "horizontal" forces horizontal, and "auto" lets the book decide.
private fun verticalTextChoice(choice: String): Boolean? = when (choice) {
    "vertical" -> true
    "horizontal" -> false
    else -> null
}

@OptIn(ExperimentalReadiumApi::class)
private fun createEpubPreferences(
    fontSize: Float,
    fontFamily: String,
    theme: String,
    lineHeight: Float,
    margins: Float,
    alignment: String,
    verticalText: Boolean?,
    verticalScroll: Boolean,
    bookStyles: Boolean
): EpubPreferences = EpubPreferences(
    fontFamily = when (fontFamily) {
        "sans" -> ReadiumFontFamily.SANS_SERIF
        "mono" -> ReadiumFontFamily.MONOSPACE
        "dyslexic" -> ReadiumFontFamily.OPEN_DYSLEXIC
        else -> ReadiumFontFamily.SERIF
    },
    fontSize = fontSize.toDouble(),
    lineHeight = lineHeight.toDouble(),
    pageMargins = margins.toDouble(),
    textAlign = if (alignment == "justify") ReadiumTextAlign.JUSTIFY else ReadiumTextAlign.START,
    theme = when (theme) {
        "sepia" -> ReadiumTheme.SEPIA
        "dark" -> ReadiumTheme.DARK
        else -> ReadiumTheme.LIGHT
    },
    // Preserve the EPUB's own layout CSS (especially vertical Japanese typography).
    publisherStyles = bookStyles,
    verticalText = verticalText,
    scroll = verticalScroll
)

@OptIn(ExperimentalReadiumApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EpubReader(book: Book, database: LibraryDatabase, onBack: () -> Unit, onRemoved: () -> Unit = onBack, onLocateFile: () -> Unit = {}) {
    TrackReadingSession(book.id, database)
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    SideEffect {
        activity?.window?.let { window ->
            window.statusBarColor = android.graphics.Color.rgb(33, 29, 34)
            WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false
        }
    }
    val readerSettings = remember(context) { ReaderSettings(context) }
    var fontSize by remember(book.id) { mutableFloatStateOf(readerSettings.epubFontSize) }
    var fontFamily by remember(book.id) { mutableStateOf(readerSettings.epubFontFamily) }
    var theme by remember(book.id) { mutableStateOf(readerSettings.epubTheme) }
    var lineHeight by remember(book.id) { mutableFloatStateOf(readerSettings.epubLineHeight) }
    var margins by remember(book.id) { mutableFloatStateOf(readerSettings.epubMargins) }
    var alignment by remember(book.id) { mutableStateOf(readerSettings.epubAlignment) }
    var verticalText by remember(book.id) { mutableStateOf(readerSettings.epubVerticalText) }
    var pageLayout by remember(book.id) { mutableStateOf(readerSettings.epubPageLayout) }
    var showAppearance by remember(book.id) { mutableStateOf(false) }
    var showPageTurn by remember(book.id) { mutableStateOf(false) }
    if (showPageTurn) PageTurnDialog { showPageTurn = false }
    var showAnnotations by remember(book.id) { mutableStateOf(false) }
    var showVocabulary by remember(book.id) { mutableStateOf(false) }
    var showTranslation by remember(book.id) { mutableStateOf(false) }
    var showReaderToolbar by remember(book.id) { mutableStateOf(true) }
    var translationSelection by remember(book.id) { mutableStateOf("") }

    val loadResult by produceState<EpubLoadResult?>(initialValue = null, key1 = book.id) {
        value = withContext(Dispatchers.IO) {
            try {
                val httpClient = DefaultHttpClient()
                val assetRetriever = AssetRetriever(context.contentResolver, httpClient)
                val url = book.uri.toAbsoluteUrl()
                    ?: throw IllegalStateException("The selected file URI is not valid.")
                val asset = assetRetriever.retrieve(url)
                    .getOrElse { throw IllegalStateException(it.message) }
                val opener = PublicationOpener(DefaultPublicationParser(context, httpClient, assetRetriever, null))
                val publication = opener.open(asset, allowUserInteraction = false, onCreatePublication = {
                    container = TransformingContainer(container) { url, resource -> moveRootStyle(url.toString(), resource) }
                })
                    .getOrElse {
                        asset.close()
                        throw IllegalStateException(it.message)
                    }
                if (!publication.conformsTo(Publication.Profile.EPUB)) {
                    publication.close()
                    throw IllegalStateException("This file is not a supported EPUB publication.")
                }
                EpubLoadResult(publication = publication)
            } catch (error: Exception) {
                EpubLoadResult(error = error.localizedMessage ?: "Unable to open this EPUB.")
            }
        }
    }

    var navigator by remember(book.id) { mutableStateOf<EpubNavigatorFragment?>(null) }
    val pageTurnScope = rememberCoroutineScope()
    VolumeKeyPaging { forward -> navigator?.let { nav -> pageTurnScope.launch { nav.turnPage(forward, PageTurn.animate) } } }
    LaunchedEffect(navigator, PageTurn.snapPages) {
        val reader = navigator ?: return@LaunchedEffect
        while (PageTurn.snapPages) {
            if (reader.settings.value.verticalText) runCatching { reader.evaluateJavascript(SNAP_SCRIPT) }
            kotlinx.coroutines.delay(400)
        }
    }
    ApplyReaderScreenSettings()
    LaunchedEffect(navigator) {
        val reader = navigator ?: return@LaunchedEffect
        val taps = object : org.readium.r2.navigator.input.InputListener {
            override fun onTap(event: org.readium.r2.navigator.input.TapEvent): Boolean {
                if (!PageTurn.tapZones) return false
                val side = PageTurn.tapSide(event.point.x, reader.publicationView.width.toFloat())
                if (side == 0) return false
                val rightToLeft = reader.overflow.value.readingProgression == org.readium.r2.navigator.preferences.ReadingProgression.RTL
                // Tapping the right side normally goes forward, except in right-to-left text.
                val forward = (side > 0) != rightToLeft != PageTurn.reverseTaps
                pageTurnScope.launch { reader.turnPage(forward, PageTurn.animate) }
                return true
            }
        }
        reader.addInputListener(taps)
    }
    val readerScope = rememberCoroutineScope()
    var currentLocator by remember(book.id) { mutableStateOf<Locator?>(null) }
    var showContents by remember(book.id) { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val publicationLanguages = loadResult?.publication?.metadata?.languages.orEmpty()
    // Pages are the default. Scrolling is kept as an option because paging vertical text is less proven.
    val verticalScroll = pageLayout == "scroll"

    LaunchedEffect(navigator, fontSize, fontFamily, theme, lineHeight, margins, alignment, verticalText, verticalScroll, PageTurn.bookStyles) {
        navigator?.submitPreferences(
            createEpubPreferences(fontSize, fontFamily, theme, lineHeight, margins, alignment, verticalTextChoice(verticalText), verticalScroll, PageTurn.bookStyles)
        )
    }

    // Android 15+ enforces edge-to-edge. Keep EPUB pages clear of system bars.
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        if (showReaderToolbar) Surface(shadowElevation = 2.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back to library") }
                Text(book.name, Modifier.weight(1f), maxLines = 1, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = { showAnnotations = true }) { Icon(Icons.Default.Bookmarks, "Highlights, bookmarks and notes") }
                IconButton(onClick = { showVocabulary = true }) { Icon(Icons.Default.Translate, "Vocabulary and translations") }
                IconButton(onClick = {
                    theme = if (theme == "dark") "light" else "dark"
                    readerSettings.epubTheme = theme
                }) { Icon(Icons.Default.InvertColors, if (theme == "dark") "Show light page" else "Invert colors") }
                IconButton(onClick = { showAppearance = true }) { Icon(Icons.Default.Tune, "Reading appearance") }
                TextButton(onClick = { showReaderToolbar = false }) { Text("Hide") }
                IconButton(
                    onClick = { showContents = true },
                    enabled = loadResult?.publication?.tableOfContents?.isNotEmpty() == true
                ) { Icon(Icons.Default.MenuBook, "Table of contents") }
            }
        }

        when {
            loadResult == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            loadResult!!.error != null -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Couldn't open this EPUB", fontWeight = FontWeight.Bold)
                Text(loadResult!!.error!!, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("The file may have been moved or renamed. Choose it again to keep your progress, highlights and shelves.", fontSize = 13.sp)
                Button(onClick = onLocateFile) { Text("Choose the file again") }
                OutlinedButton(onClick = { database.removeBook(book.id); onRemoved() }) { Text("Remove from library") }
                TextButton(onClick = onBack) { Text("Back") }
            }
            activity == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("The EPUB reader needs an Android Fragment host.")
            }
            else -> {
                val publication = loadResult!!.publication!!
                val positionList by produceState<List<Locator>>(initialValue = emptyList(), key1 = publication) {
                    value = withContext(Dispatchers.IO) {
                        runCatching { publication.positions() }.getOrDefault(emptyList())
                    }
                }
                LaunchedEffect(navigator, positionList.size) {
                    navigator?.currentLocator?.collect { locator ->
                        currentLocator = locator
                        database.saveEpubLocator(book.id, locator.toJSON().toString())
                        val total = positionList.size
                        val position = locator.locations.position
                        if (total > 0 && position != null) {
                            database.saveBookProgress(book.id, (position * 100f / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
                val currentPosition = currentLocator?.locations?.position
                val savedLocator = remember(book.id) {
                    database.getEpubLocator(book.id)?.let { saved ->
                        runCatching { Locator.fromJSON(JSONObject(saved)) }.getOrNull()
                    }
                }
                val navigatorFactory = EpubNavigatorFactory(
                    publication = publication,
                    // Vertical CJK text uses horizontal viewport scrolling, not CSS-column pagination.
                    configuration = EpubNavigatorFactory.Configuration(defaults = EpubDefaults(scroll = verticalScroll))
                )
                val selectionCallback = remember(book.id) {
                    object : ActionMode.Callback {
                        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                            menu.add(0, 106, 0, "Select more ▶")
                            menu.add(0, 107, 1, "◀ Select less")
                            menu.add(0, 101, 2, "Highlight yellow")
                            menu.add(0, 102, 3, "Highlight pink")
                            menu.add(0, 103, 4, "Highlight green")
                            menu.add(0, 104, 5, "Translate")
                            menu.add(0, 105, 6, "Save to vocabulary")
                            return true
                        }
                        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false
                        override fun onDestroyActionMode(mode: ActionMode) = Unit
                        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                            val activeNavigator = navigator ?: return false
                            if (item.itemId == 106 || item.itemId == 107) {
                                val direction = if (item.itemId == 106) "forward" else "backward"
                                // Keep the menu open and move only the end of the selection by one character.
                                readerScope.launch {
                                    activeNavigator.evaluateJavascript(
                                        "(function(){var s=window.getSelection();if(!s||!s.rangeCount)return;" +
                                            "var r=s.getRangeAt(0);s.setBaseAndExtent(r.startContainer,r.startOffset,r.endContainer,r.endOffset);" +
                                            "s.modify('extend','$direction','character');})();"
                                    )
                                }
                                return true
                            }
                            readerScope.launch {
                                val selection = runCatching { activeNavigator.currentSelection() }.getOrNull()
                                val selectedText = selection?.locator?.text?.highlight?.trim().orEmpty()
                                if (selection == null || selectedText.isBlank()) {
                                    Toast.makeText(context, "Couldn't read the selected text. Please select it again.", Toast.LENGTH_SHORT).show()
                                    return@launch
                                }
                                when (item.itemId) {
                                    101, 102, 103 -> {
                                        val label = when (item.itemId) { 101 -> "Yellow"; 102 -> "Pink"; else -> "Green" }
                                        val tint = when (item.itemId) { 101 -> AndroidColor.rgb(255, 235, 59); 102 -> AndroidColor.rgb(248, 187, 208); else -> AndroidColor.rgb(200, 230, 201) }
                                        database.addAnnotation(book.id, "Highlight $label", selectedText, selection.locator.toJSON().toString())
                                        val decorations = database.getAnnotations(book.id).mapNotNull { annotation ->
                                            if (!annotation.type.startsWith("Highlight ")) return@mapNotNull null
                                            val locator = runCatching { Locator.fromJSON(JSONObject(annotation.location)) }.getOrNull() ?: return@mapNotNull null
                                            val color = when (annotation.type) {
                                                "Highlight Yellow" -> AndroidColor.rgb(255, 235, 59)
                                                "Highlight Pink" -> AndroidColor.rgb(248, 187, 208)
                                                "Highlight Green" -> AndroidColor.rgb(200, 230, 201)
                                                else -> tint
                                            }
                                            Decoration(
                                                id = annotation.id.toString(),
                                                locator = locator,
                                                style = Decoration.Style.Highlight(tint = color)
                                            )
                                        }
                                        activeNavigator.applyDecorations(decorations, "slime-reader-highlights")
                                        activeNavigator.clearSelection()
                                        Toast.makeText(context, "$label highlight saved", Toast.LENGTH_SHORT).show()
                                    }
                                    104 -> {
                                        translationSelection = selectedText
                                        showTranslation = true
                                        activeNavigator.clearSelection()
                                    }
                                    105 -> {
                                        database.addVocabulary(selectedText, "", "", "Auto-detect", "English", "", book.name)
                                        activeNavigator.clearSelection()
                                        Toast.makeText(context, "Saved to vocabulary", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                            mode.finish()
                            return true
                        }
                    }
                }
                activity.supportFragmentManager.fragmentFactory =
                    navigatorFactory.createFragmentFactory(
                        initialLocator = savedLocator,
                        initialPreferences = createEpubPreferences(fontSize, fontFamily, theme, lineHeight, margins, alignment, verticalTextChoice(verticalText), verticalScroll, PageTurn.bookStyles),
                        listener = null,
                        configuration = EpubNavigatorFragment.Configuration(
                            selectionActionModeCallback = selectionCallback
                        )
                    )
                // Pages are counted at the size the text has while the meter is showing.
                var pageSize by remember(book.id) { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
                val countKey = "${book.id}|$fontSize|$fontFamily|$lineHeight|$margins|$alignment|$verticalText|$verticalScroll|${PageTurn.bookStyles}|${pageSize.width}x${pageSize.height}"
                val pageCounts = remember(countKey) {
                    mutableStateListOf<Int>().apply { addAll(loadPageCounts(context, countKey, publication.readingOrder.size)) }
                }
                val storeCounts = { savePageCounts(context, countKey, pageCounts) }
                Column(Modifier.weight(1f).fillMaxWidth()) {
                Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { if (showReaderToolbar) pageSize = it }) {
                if (positionList.isNotEmpty() && pageSize.width > 0 && UNCOUNTED in pageCounts) {
                    // Drawn first and fully transparent, so it sits unseen beneath the real reader.
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    androidx.compose.runtime.key(countKey) {
                        PageCounter(
                            publication,
                            createEpubPreferences(fontSize, fontFamily, theme, lineHeight, margins, alignment, verticalTextChoice(verticalText), verticalScroll, PageTurn.bookStyles),
                            pageCounts,
                            storeCounts,
                            with(density) { Modifier.requiredSize(pageSize.width.toDp(), pageSize.height.toDp()) }
                                .alpha(0f)
                                .clearAndSetSemantics { }
                        )
                    }
                }
                AndroidFragment<EpubNavigatorFragment>(
                    modifier = Modifier.fillMaxSize(),
                    onUpdate = { fragment ->
                        navigator = fragment
                        readerScope.launch {
                            val decorations = database.getAnnotations(book.id).mapNotNull { annotation ->
                                if (!annotation.type.startsWith("Highlight ")) return@mapNotNull null
                                val locator = runCatching { Locator.fromJSON(JSONObject(annotation.location)) }.getOrNull() ?: return@mapNotNull null
                                val tint = when (annotation.type) {
                                    "Highlight Yellow" -> AndroidColor.rgb(255, 235, 59)
                                    "Highlight Pink" -> AndroidColor.rgb(248, 187, 208)
                                    "Highlight Green" -> AndroidColor.rgb(200, 230, 201)
                                    else -> AndroidColor.YELLOW
                                }
                                Decoration(
                                    id = annotation.id.toString(),
                                    locator = locator,
                                    style = Decoration.Style.Highlight(tint = tint)
                                )
                            }
                            fragment.applyDecorations(decorations, "slime-reader-highlights")
                        }
                    }
                )
                if (!showReaderToolbar) {
                    Box(
                        Modifier.align(Alignment.TopCenter).fillMaxWidth().height(24.dp)
                            .clickable { showReaderToolbar = true }
                    )
                }
                }
                if (positionList.isNotEmpty() && (verticalScroll || showReaderToolbar)) {
                    val index = ((currentPosition ?: 1) - 1).coerceIn(0, positionList.lastIndex)
                    Surface(shadowElevation = 3.dp) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (verticalScroll) IconButton(
                                onClick = { if (index > 0) navigator?.go(positionList[index - 1]) },
                                enabled = index > 0
                            ) { Icon(Icons.Default.ChevronLeft, "Previous reading position") }
                            if (showReaderToolbar) Box(Modifier.weight(1f)) { EpubPageMeter(navigator, publication, positionList, pageCounts, storeCounts, (index + 1) * 100 / positionList.size) }
                            else Spacer(Modifier.weight(1f))
                            if (verticalScroll) IconButton(
                                onClick = { if (index < positionList.lastIndex) navigator?.go(positionList[index + 1]) },
                                enabled = index < positionList.lastIndex
                            ) { Icon(Icons.Default.ChevronRight, "Next reading position") }
                        }
                    }
                }
                }
            }
        }
    }

    if (showAnnotations) BookAnnotationsDialog(book, database, "Saved EPUB reading location", onDismiss = { showAnnotations = false })
    if (showVocabulary) VocabularyDialog(database, book.name, onDismiss = { showVocabulary = false })
    if (showTranslation) TranslationDialog(translationSelection, onDismiss = { showTranslation = false })

    if (showContents) {
        val publication = loadResult?.publication
        val entries = remember(publication) { publication?.let { flattenToc(it.tableOfContents) } ?: emptyList() }
        ModalBottomSheet(onDismissRequest = { showContents = false }, sheetState = sheetState) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text("Table of contents", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (entries.isEmpty()) {
                    Text("This EPUB does not provide a table of contents.", Modifier.padding(vertical = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn {
                        items(entries) { entry ->
                            TextButton(
                                onClick = {
                                    navigator?.go(entry.link)
                                    showContents = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(entry.title, modifier = Modifier.fillMaxWidth().padding(start = (entry.depth * 18).dp), maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAppearance) {
        AlertDialog(
            onDismissRequest = { showAppearance = false },
            title = { Text("EPUB reading appearance") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Font size: ${(fontSize * 100).toInt()}%")
                    Slider(value = fontSize, onValueChange = {
                        fontSize = it
                        readerSettings.epubFontSize = it
                    }, valueRange = 0.7f..1.8f)
                    Text("Font family")
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { fontFamily = "serif"; readerSettings.epubFontFamily = fontFamily }) { Text("Serif (Mincho)") }
                        TextButton(onClick = { fontFamily = "sans"; readerSettings.epubFontFamily = fontFamily }) { Text("Sans (Gothic)") }
                        TextButton(onClick = { fontFamily = "mono"; readerSettings.epubFontFamily = fontFamily }) { Text("Mono") }
                        TextButton(onClick = { fontFamily = "dyslexic"; readerSettings.epubFontFamily = fontFamily }) { Text("Dyslexic") }
                    }
                    Text("Reading theme")
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { theme = "light"; readerSettings.epubTheme = theme }) { Text("Light") }
                        TextButton(onClick = { theme = "sepia"; readerSettings.epubTheme = theme }) { Text("Sepia") }
                        TextButton(onClick = { theme = "dark"; readerSettings.epubTheme = theme }) { Text("Dark") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Use the book's own layout")
                            Text("Keeps the publisher's spacing, which is best for Japanese novels. Turn off to use the spacing and alignment settings below.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = PageTurn.bookStyles, onCheckedChange = { PageTurn.chooseBookStyles(it) })
                    }
                    Text("Line spacing: ${String.format("%.1f", lineHeight)}")
                    Slider(value = lineHeight, onValueChange = {
                        lineHeight = it
                        readerSettings.epubLineHeight = it
                    }, valueRange = 1.0f..2.2f)
                    Text("Page margins: ${String.format("%.1f", margins)}")
                    Slider(value = margins, onValueChange = {
                        margins = it
                        readerSettings.epubMargins = it
                    }, valueRange = 0.5f..2.0f)
                    Text("Page layout")
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { pageLayout = "pages"; readerSettings.epubPageLayout = pageLayout }) { Text(if (pageLayout == "pages") "● Pages" else "Pages") }
                        TextButton(onClick = { pageLayout = "scroll"; readerSettings.epubPageLayout = pageLayout }) { Text(if (pageLayout == "scroll") "● Scroll" else "Scroll") }
                    }
                    Text("This applies to horizontal books. Vertical Japanese text always scrolls, and Slime Reader splits it into pages for you.", fontSize = 12.sp)
                    Text("Writing direction")
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { verticalText = "auto"; readerSettings.epubVerticalText = verticalText }) { Text("Auto") }
                        TextButton(onClick = { verticalText = "vertical"; readerSettings.epubVerticalText = verticalText }) { Text("Vertical") }
                        TextButton(onClick = { verticalText = "horizontal"; readerSettings.epubVerticalText = verticalText }) { Text("Horizontal") }
                    }
                    Text("Auto follows the EPUB language. Vertical is recommended for Japanese light novels.")
                    Text("Text alignment")
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { alignment = "start"; readerSettings.epubAlignment = alignment }) { Text("Left") }
                        TextButton(onClick = { alignment = "justify"; readerSettings.epubAlignment = alignment }) { Text("Justified") }
                    }
                    TextButton(onClick = { showAppearance = false; showPageTurn = true }) { Text("Page turning…") }
                }
            },
            confirmButton = { TextButton(onClick = { showAppearance = false }) { Text("Done") } }
        )
    }
}
