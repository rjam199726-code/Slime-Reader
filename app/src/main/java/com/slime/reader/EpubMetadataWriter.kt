package com.slime.reader

import android.content.Context
import android.net.Uri
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

// Writes title, author, series, genre and publisher into an EPUB's package file.
// Everything else in the book is copied across unchanged. The details go in the standard places
// that other reading apps look (Dublin Core, EPUB 3 collections and the calibre series tags),
// so the book looks the same wherever it is opened.
object EpubMetadataWriter {
    // A null field is left alone. An empty one clears that detail from the file.
    data class Changes(
        val title: String? = null,
        val author: String? = null,
        val series: String? = null,
        val genre: String? = null,
        val publisher: String? = null
    ) {
        val isEmpty get() = title == null && author == null && series == null && genre == null && publisher == null
    }

    data class Details(val title: String, val author: String, val series: String, val genre: String, val publisher: String)

    // Reads the details stored inside an EPUB, or null if the file can't be read.
    fun read(context: Context, uri: Uri): Details? {
        val temp = File(context.cacheDir, "metadata_read_${uri.toString().hashCode()}.epub")
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { source -> temp.outputStream().use { source.copyTo(it) } }
            ZipFile(temp).use { zip ->
                val packageFile = zip.getEntry(findPackagePath(zip)) ?: return null
                val root = parse(zip.getInputStream(packageFile).use { it.readBytes() }).documentElement
                val metadata = children(root).firstOrNull { it.localName == "metadata" } ?: return null
                val all = children(metadata)
                fun dc(name: String) = all.filter { it.namespaceURI == DC && it.localName == name }.map { it.textContent.trim() }.filter { it.isNotEmpty() }
                val metas = all.filter { it.localName == "meta" }
                val series = metas.firstOrNull { it.getAttribute("name") == "calibre:series" }?.getAttribute("content")?.trim()
                    ?: metas.firstOrNull { collection ->
                        collection.getAttribute("property") == "belongs-to-collection" &&
                            metas.any { it.getAttribute("refines") == "#${collection.getAttribute("id")}" && it.getAttribute("property") == "collection-type" && it.textContent.trim() == "series" }
                    }?.textContent?.trim()
                Details(
                    title = dc("title").firstOrNull().orEmpty(),
                    author = dc("creator").joinToString(", "),
                    series = series.orEmpty(),
                    genre = dc("subject").joinToString(", "),
                    publisher = dc("publisher").firstOrNull().orEmpty()
                )
            }
        } catch (_: Exception) {
            null
        } finally {
            temp.delete()
        }
    }

    sealed class Outcome {
        object Saved : Outcome()
        object NeedsWriteAccess : Outcome()
        data class Failed(val reason: String) : Outcome()
    }

    private const val DC = "http://purl.org/dc/elements/1.1/"

    fun apply(context: Context, bookId: Long, uri: Uri, changes: Changes): Outcome {
        val work = File(context.cacheDir, "metadata_edit_$bookId.epub")
        val edited = File(context.cacheDir, "metadata_edit_${bookId}_new.epub")
        try {
            val input = try {
                context.contentResolver.openInputStream(uri)
            } catch (_: FileNotFoundException) {
                null
            } ?: return Outcome.Failed("The book file could not be opened. Choose it again first.")
            input.use { source -> work.outputStream().use { source.copyTo(it) } }

            rewrite(work, edited, changes)
            check(isValidEpub(edited)) { "The edited copy didn't pass its check, so the book was left as it was." }

            // Keep the very first original of each book, in case you want it back.
            val backups = File(context.filesDir, "original_epubs").apply { mkdirs() }
            val backup = File(backups, "$bookId.epub")
            if (!backup.exists()) work.copyTo(backup)

            try {
                val output = context.contentResolver.openOutputStream(uri, "wt")
                    ?: return Outcome.NeedsWriteAccess
                output.use { sink -> edited.inputStream().use { it.copyTo(sink) } }
            } catch (_: SecurityException) {
                return Outcome.NeedsWriteAccess
            } catch (_: FileNotFoundException) {
                return Outcome.NeedsWriteAccess
            } catch (_: UnsupportedOperationException) {
                return Outcome.NeedsWriteAccess
            }

            // Read it back. If the write went wrong, put the original back immediately.
            val readBack = File(context.cacheDir, "metadata_edit_${bookId}_check.epub")
            try {
                context.contentResolver.openInputStream(uri)!!.use { source -> readBack.outputStream().use { source.copyTo(it) } }
                if (!isValidEpub(readBack)) {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { sink -> backup.inputStream().use { it.copyTo(sink) } }
                    return Outcome.Failed("Saving to the file didn't work, so the original was put back.")
                }
            } finally {
                readBack.delete()
            }
            return Outcome.Saved
        } catch (error: Exception) {
            return Outcome.Failed(error.localizedMessage ?: "The book file could not be updated.")
        } finally {
            work.delete()
            edited.delete()
        }
    }

    private fun rewrite(source: File, target: File, changes: Changes) {
        ZipFile(source).use { zip ->
            val opfPath = findPackagePath(zip)
            ZipOutputStream(target.outputStream().buffered()).use { out ->
                for (entry in zip.entries()) {
                    val bytes = if (entry.isDirectory) ByteArray(0) else zip.getInputStream(entry).use { it.readBytes() }
                    val data = if (entry.name == opfPath) editPackage(bytes, changes) else bytes
                    val copy = ZipEntry(entry.name)
                    copy.time = entry.time
                    if (entry.name == "mimetype" || entry.method == ZipEntry.STORED) {
                        // The mimetype entry has to stay uncompressed.
                        copy.method = ZipEntry.STORED
                        copy.size = data.size.toLong()
                        copy.compressedSize = data.size.toLong()
                        copy.crc = CRC32().also { it.update(data) }.value
                    } else {
                        copy.method = ZipEntry.DEFLATED
                    }
                    out.putNextEntry(copy)
                    out.write(data)
                    out.closeEntry()
                }
            }
        }
    }

    private fun isValidEpub(file: File): Boolean = try {
        ZipFile(file).use { zip ->
            val first = zip.entries().nextElement()
            first.name == "mimetype" &&
                zip.getInputStream(first).use { String(it.readBytes()).trim() } == "application/epub+zip" &&
                zip.getEntry(findPackagePath(zip))?.let { parse(zip.getInputStream(it).use { s -> s.readBytes() }) } != null
        }
    } catch (_: Exception) {
        false
    }

    private fun parse(bytes: ByteArray): Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    private fun findPackagePath(zip: ZipFile): String {
        val container = zip.getEntry("META-INF/container.xml") ?: error("This isn't a valid EPUB.")
        val doc = parse(zip.getInputStream(container).use { it.readBytes() })
        val root = doc.getElementsByTagNameNS("*", "rootfile").item(0) as? Element ?: error("This EPUB has no package file.")
        return root.getAttribute("full-path")
    }

    private fun children(parent: Element): List<Element> =
        (0 until parent.childNodes.length).map { parent.childNodes.item(it) }.filterIsInstance<Element>()

    private fun editPackage(bytes: ByteArray, changes: Changes): ByteArray {
        val doc = parse(bytes)
        val root = doc.documentElement
        val metadata = children(root).firstOrNull { it.localName == "metadata" } ?: error("This EPUB has no metadata section.")
        val epub3 = root.getAttribute("version").startsWith("3")

        fun dc(name: String) = children(metadata).filter { it.namespaceURI == DC && it.localName == name }
        fun metas() = children(metadata).filter { it.localName == "meta" }
        val dcPrefix = children(metadata).firstOrNull { it.namespaceURI == DC }?.prefix ?: "dc"

        // A removed element's id may be the target of refinements; remove those too.
        fun drop(element: Element) {
            val id = element.getAttribute("id")
            if (id.isNotEmpty()) metas().filter { it.getAttribute("refines") == "#$id" }.forEach { metadata.removeChild(it) }
            metadata.removeChild(element)
        }
        fun addDc(name: String, text: String) {
            val element = doc.createElementNS(DC, "$dcPrefix:$name")
            element.textContent = text
            metadata.appendChild(element)
        }
        fun addMeta(attributes: Map<String, String>, text: String? = null): Element {
            val element = doc.createElementNS(root.namespaceURI, "meta")
            attributes.forEach { (key, value) -> element.setAttribute(key, value) }
            if (text != null) element.textContent = text
            metadata.appendChild(element)
            return element
        }
        fun setSingle(name: String, value: String) {
            val existing = dc(name)
            when {
                value.isBlank() -> existing.forEach { drop(it) }
                existing.isEmpty() -> addDc(name, value)
                else -> { existing.first().textContent = value; existing.drop(1).forEach { drop(it) } }
            }
        }

        changes.title?.let { value ->
            // Keep any extra titles (such as subtitles) and change the main one.
            val existing = dc("title")
            if (existing.isEmpty()) addDc("title", value) else existing.first().textContent = value
        }
        changes.author?.let { setSingle("creator", it.trim()) }
        changes.publisher?.let { setSingle("publisher", it.trim()) }
        changes.genre?.let { value ->
            dc("subject").forEach { drop(it) }
            value.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { addDc("subject", it) }
        }
        changes.series?.let { value ->
            val name = value.trim()
            val calibreSeries = metas().filter { it.getAttribute("name") == "calibre:series" }
            val collections = metas().filter {
                it.getAttribute("property") == "belongs-to-collection" && it.getAttribute("refines").isEmpty() &&
                    metas().any { refine ->
                        refine.getAttribute("refines") == "#${it.getAttribute("id")}" &&
                            refine.getAttribute("property") == "collection-type" && refine.textContent.trim() == "series"
                    }
            }
            if (name.isEmpty()) {
                calibreSeries.forEach { drop(it) }
                metas().filter { it.getAttribute("name") == "calibre:series_index" }.forEach { drop(it) }
                collections.forEach { drop(it) }
            } else {
                if (calibreSeries.isEmpty()) addMeta(mapOf("name" to "calibre:series", "content" to name))
                else calibreSeries.first().setAttribute("content", name)
                if (epub3) {
                    if (collections.isEmpty()) {
                        addMeta(mapOf("property" to "belongs-to-collection", "id" to "slime-series"), name)
                        addMeta(mapOf("refines" to "#slime-series", "property" to "collection-type"), "series")
                    } else {
                        collections.first().textContent = name
                    }
                }
            }
        }

        // EPUB 3 books record when they were last changed.
        val modified = metas().firstOrNull { it.getAttribute("property") == "dcterms:modified" }
        if (modified != null) {
            modified.textContent = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
        }

        val transformer = TransformerFactory.newInstance().newTransformer()
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8")
        transformer.setOutputProperty(OutputKeys.INDENT, "no")
        val output = ByteArrayOutputStream()
        transformer.transform(DOMSource(doc as Node), StreamResult(output))
        return output.toByteArray()
    }
}
