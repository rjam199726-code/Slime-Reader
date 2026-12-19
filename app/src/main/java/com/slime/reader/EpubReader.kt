package com.slime.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.fragment.compose.AndroidFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubDefaults
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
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

@OptIn(ExperimentalReadiumApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EpubReader(book: Book, database: LibraryDatabase, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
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
                val publication = opener.open(asset, allowUserInteraction = false)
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
    var showContents by remember(book.id) { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    Column(Modifier.fillMaxSize()) {
        Surface(shadowElevation = 2.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back to library") }
                Text(book.name, Modifier.weight(1f), maxLines = 1, fontWeight = FontWeight.SemiBold)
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
            }
            activity == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("The EPUB reader needs an Android Fragment host.")
            }
            else -> {
                val publication = loadResult!!.publication!!
                val savedLocator = remember(book.id) {
                    database.getEpubLocator(book.id)?.let { saved ->
                        runCatching { Locator.fromJSON(JSONObject(saved)) }.getOrNull()
                    }
                }
                val paginationListener = remember(book.id) {
                    object : EpubNavigatorFragment.PaginationListener {
                        override fun onPageChanged(pageIndex: Int, totalPages: Int, locator: Locator) {
                            database.saveEpubLocator(book.id, locator.toJSON().toString())
                        }
                    }
                }
                val navigatorFactory = EpubNavigatorFactory(
                    publication = publication,
                    configuration = EpubNavigatorFactory.Configuration(defaults = EpubDefaults(scroll = true))
                )
                activity.supportFragmentManager.fragmentFactory =
                    navigatorFactory.createFragmentFactory(
                        initialLocator = savedLocator,
                        listener = null,
                        paginationListener = paginationListener
                    )
                AndroidFragment<EpubNavigatorFragment>(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onUpdate = { fragment -> navigator = fragment }
                )
            }
        }
    }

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
}
