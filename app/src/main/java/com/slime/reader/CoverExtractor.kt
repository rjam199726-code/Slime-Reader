package com.slime.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import java.io.File
import java.util.zip.ZipFile

object CoverExtractor {
    fun createCover(context: Context, uri: Uri, extension: String): Uri? {
        return try {
        val output = File(context.cacheDir, "cover_${uri.toString().hashCode()}.jpg")
        if (output.exists()) return Uri.fromFile(output)
        when (extension) {
            "pdf" -> {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
                    PdfRenderer(fd).use { pdf ->
                        if (pdf.pageCount > 0) pdf.openPage(0).use { page ->
                            val scale = minOf(900f / page.width, 1200f / page.height, 1f)
                            val bitmap = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            output.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                        }
                    }
                }
                if (output.exists()) Uri.fromFile(output) else null
            }
            "epub" -> extractEpub(context, uri, output)
            else -> null
        }
        } catch (_: Exception) { null }
    }

    private fun extractEpub(context: Context, uri: Uri, output: File): Uri? {
        val temp = File(context.cacheDir, "epub_${uri.toString().hashCode()}.zip")
        context.contentResolver.openInputStream(uri)?.use { input -> temp.outputStream().use { input.copyTo(it) } } ?: return null
        try {
            ZipFile(temp).use { zip ->
                val container = zip.getEntry("META-INF/container.xml") ?: return null
                val containerText = zip.getInputStream(container).bufferedReader().use { it.readText() }
                val opfPath = Regex("full-path=[\\\"']([^\\\"']+)").find(containerText)?.groupValues?.get(1) ?: return null
                val opfEntry = zip.getEntry(opfPath) ?: return null
                val opfText = zip.getInputStream(opfEntry).bufferedReader().use { it.readText() }
                val items = Regex("<item\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(opfText).map { it.value }.toList()
                val coverItem = items.firstOrNull { Regex("properties=[\\\"'][^\\\"']*cover-image").containsMatchIn(it) }
                    ?: run {
                        val coverId = Regex("<meta\\b[^>]*name=[\\\"']cover[\\\"'][^>]*content=[\\\"']([^\\\"']+)", RegexOption.IGNORE_CASE).find(opfText)?.groupValues?.get(1)
                        items.firstOrNull { Regex("id=[\\\"']${Regex.escape(coverId ?: "___")}[\\\"']").containsMatchIn(it) }
                    } ?: return null
                val href = Regex("href=[\\\"']([^\\\"']+)").find(coverItem)?.groupValues?.get(1) ?: return null
                val imagePath = File(File(opfPath).parent ?: "", href).path.replace('\\\\', '/')
                val imageEntry = zip.getEntry(imagePath) ?: return null
                zip.getInputStream(imageEntry).use { input -> output.outputStream().use { input.copyTo(it) } }
                return Uri.fromFile(output)
            }
        } finally { temp.delete() }
    }
}
