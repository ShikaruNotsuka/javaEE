package uy.cargauy.mobile.ui.event

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Almacenamiento y compresión local de fotos de incidentes en ruta (M8a).
 * Las fotos se comprimen a JPEG (máx. 1280px, calidad 80%) y se guardan en el almacenamiento
 * interno de la app (`filesDir/incident_photos/`) para que persistan tras cerrar y abrir la app
 * incluso en modo avión, quedando marcadas como pendientes de subir (M12).
 */
object IncidentPhotoStorage {

    private const val PHOTOS_DIR = "incident_photos"
    private const val CAMERA_CACHE_DIR = "camera"
    private const val MAX_DIMENSION_PX = 1280
    private const val JPEG_QUALITY = 80

    fun createTempCameraDestination(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, CAMERA_CACHE_DIR).apply { mkdirs() }
        val tempFile = File(dir, "capture_${UUID.randomUUID()}.jpg")
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, tempFile)
        return tempFile to uri
    }

    suspend fun compressAndSaveFromUri(context: Context, sourceUri: Uri): String? =
        withContext(Dispatchers.IO) {
            try {
                val boundsOptions = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOptions)
                }
                if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                    return@withContext null
                }

                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(
                        boundsOptions.outWidth,
                        boundsOptions.outHeight,
                        MAX_DIMENSION_PX
                    )
                }

                val decoded = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOptions)
                } ?: return@withContext null

                val scaled = scaleDownIfNeeded(decoded, MAX_DIMENSION_PX)
                if (scaled !== decoded) {
                    decoded.recycle()
                }

                val outputDir = File(context.filesDir, PHOTOS_DIR).apply { mkdirs() }
                val outputFile = File(outputDir, "incident_${UUID.randomUUID()}.jpg")
                FileOutputStream(outputFile).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                    out.flush()
                }
                scaled.recycle()

                outputFile.absolutePath
            } catch (_: Exception) {
                null
            }
        }

    suspend fun loadBitmap(photoLocalPath: String?): Bitmap? = withContext(Dispatchers.IO) {
        val path = photoLocalPath?.takeIf { it.isNotBlank() } ?: return@withContext null
        val file = File(path)
        if (!file.exists() || !file.isFile) return@withContext null
        try {
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    fun fileSizeKb(photoLocalPath: String?): Long? {
        val path = photoLocalPath?.takeIf { it.isNotBlank() } ?: return null
        val file = File(path)
        return if (file.exists()) max(1L, file.length() / 1024L) else null
    }

    fun deleteFileQuietly(photoLocalPath: String?) {
        val path = photoLocalPath?.takeIf { it.isNotBlank() } ?: return
        runCatching { File(path).delete() }
    }

    internal fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        val largest = max(width, height)
        while (largest / (inSampleSize * 2) >= maxDimension) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val largest = max(width, height)
        if (largest <= maxDimension) return bitmap

        val ratio = maxDimension.toFloat() / largest.toFloat()
        val targetWidth = max(1, (width * ratio).roundToInt())
        val targetHeight = max(1, (height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }
}
