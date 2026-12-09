package app.kurgu.chat.util

import android.content.Context
import java.io.File
import java.util.UUID

class MediaStorage(context: Context) {

    private val imageDir = File(context.filesDir, "generated_images").apply { mkdirs() }
    private val videoDir = File(context.filesDir, "generated_videos").apply { mkdirs() }

    fun saveImage(bytes: ByteArray, extension: String = "png"): String =
        save(imageDir, "img", bytes, sanitizeExt(extension, allowed = IMAGE_EXTS, fallback = "png"))

    fun saveVideo(bytes: ByteArray, extension: String = "mp4"): String =
        save(videoDir, "vid", bytes, sanitizeExt(extension, allowed = VIDEO_EXTS, fallback = "mp4"))

    /** Uygulamanın ürettiği bir medya dosyasını siler (yalnızca kendi klasörlerimizdekileri). */
    fun deleteIfOwned(path: String) {
        val file = File(path).canonicalFile
        val owned = file.parentFile == imageDir.canonicalFile || file.parentFile == videoDir.canonicalFile
        if (owned) file.delete()
    }

    private fun save(dir: File, prefix: String, bytes: ByteArray, ext: String): String {
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}_${UUID.randomUUID()}.$ext")
        file.writeBytes(bytes)
        return file.absolutePath
    }

    // Sunucudan gelen dosya adına güvenmeyiz: uzantıyı beyaz listeyle sınırlarız (yol enjeksiyonunu önler).
    private fun sanitizeExt(ext: String, allowed: Set<String>, fallback: String): String {
        val normalized = ext.trim().lowercase()
        return if (normalized in allowed) normalized else fallback
    }

    private companion object {
        val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "webp")
        val VIDEO_EXTS = setOf("mp4", "webm")
    }
}
