package app.shutterspeedlabs.prayasnow.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a Compose subtree to a PNG and hands it to another app.
 *
 * The image is captured from a real Composable rather than drawn by hand, so the card a
 * student shares is exactly what they see on screen — no second layout to keep in sync.
 *
 * Nothing here needs a storage permission: the file lives in the app's cache and is shared
 * as a content:// URI through [FileProvider].
 */
object ShareCardExporter {

    /** Subdirectory of the cache that [file_paths] exposes to the receiving app. */
    private const val DIR = "shared_cards"

    /**
     * Captures [view] to a PNG in the share cache and returns a content URI the share
     * intent can hand out, or null if the bitmap could not be written.
     */
    fun export(context: Context, view: android.view.View, fileName: String): Uri? {
        if (view.width <= 0 || view.height <= 0) return null
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        view.draw(canvas)

        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        val file = File(dir, "$fileName.png")
        return runCatching {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()?.also { bitmap.recycle() } ?: run {
            bitmap.recycle()
            null
        }
    }

    /**
     * Shares an already-exported image through the system chooser.
     *
     * `FLAG_GRANT_READ_URI_PERMISSION` is required: without it the receiving app cannot read
     * the content URI, and the share sheet opens with nothing attached.
     */
    fun share(context: Context, uri: Uri, text: String, chooserTitle: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}