package com.slime.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import java.io.File
import java.util.zip.ZipFile

object CoverExtractor {
    fun createCover(context: Context, uri: Uri, extension: String): Uri? {
        return try {
        // Kept with the app's files, not the cache, so Android clearing the cache doesn't erase covers.
        val output = File(File(context.filesDir, "covers").apply { mkdirs() }, "cover_${uri.toString().hashCode()}.jpg")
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

    // Copies a gallery image into app storage so the cover survives cache clearing and lost photo access.
    fun saveCustomCover(context: Context, bookId: Long, image: Uri): Uri? {
        return try {
            val bitmap = if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, image)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val scale = minOf(900f / info.size.width, 1200f / info.size.height, 1f)
                    decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(image)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 1200 || bounds.outHeight / sample > 1600) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(image)?.use { BitmapFactory.decodeStream(it, null, options) }
            } ?: return null
            val output = File(context.filesDir, "custom_cover_${bookId}_${System.currentTimeMillis()}.jpg")
            output.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            Uri.fromFile(output)
        } catch (_: Exception) { null }
    }

    fun deleteCustomCover(context: Context, coverUri: String?) {
        val file = File(Uri.parse(coverUri ?: return).path ?: return)
        if (file.parentFile == context.filesDir && file.name.startsWith("custom_cover_")) file.delete()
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
                val imagePath = File(File(opfPath).parent ?: "", href).path.replace('\\', '/')
                val imageEntry = zip.getEntry(imagePath) ?: return null
                zip.getInputStream(imageEntry).use { input -> output.outputStream().use { input.copyTo(it) } }
                return Uri.fromFile(output)
            }
        } finally { temp.delete() }
    }
}
