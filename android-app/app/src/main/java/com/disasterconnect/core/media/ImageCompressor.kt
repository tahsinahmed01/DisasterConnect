package com.disasterconnect.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CompressedImage(
    val filePath: String,
    val sizeBytes: Long,
    val mediaType: String = "image"
)

@Singleton
class ImageCompressor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun processMedia(uri: Uri): Result<CompressedImage> = withContext(Dispatchers.IO) {
        runCatching {
            val mimeType = context.contentResolver.getType(uri)?.lowercase()
            if (isVideoMimeOrPath(mimeType, uri)) {
                processVideo(uri, mimeType)
            } else {
                processPhoto(uri, mimeType)
            }
        }
    }

    suspend fun compressToMaxOneMb(uri: Uri): Result<CompressedImage> = processMedia(uri)

    private fun isVideoMimeOrPath(mimeType: String?, uri: Uri): Boolean {
        if (mimeType?.startsWith("video/") == true) return true
        val path = uri.lastPathSegment?.lowercase().orEmpty()
        return path.endsWith(".mp4") || path.endsWith(".mov") || path.endsWith(".webm")
    }

    private fun processVideo(uri: Uri, mimeType: String?): CompressedImage {
        val declaredSize = queryUriSizeBytes(uri)
        if (declaredSize != null && declaredSize > MAX_VIDEO_BYTES) {
            throw IllegalStateException("Video exceeds 100 MB limit.")
        }

        val ext = when {
            mimeType == "video/quicktime" || uri.lastPathSegment?.lowercase()?.endsWith(".mov") == true -> "mov"
            mimeType == "video/webm" || uri.lastPathSegment?.lowercase()?.endsWith(".webm") == true -> "webm"
            else -> "mp4"
        }

        val outDir = File(context.filesDir, "report_media").apply { mkdirs() }
        val targetFile = File(outDir, "vid_${UUID.randomUUID()}.$ext")
        var totalBytes = 0L

        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                targetFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        totalBytes += read
                        if (totalBytes > MAX_VIDEO_BYTES) {
                            throw IllegalStateException("Video exceeds 100 MB limit.")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw IllegalStateException("Unable to read selected video.")
        } catch (t: Throwable) {
            targetFile.delete()
            throw t
        }

        if (totalBytes <= 0L) {
            targetFile.delete()
            throw IllegalStateException("Selected video file is empty.")
        }

        return CompressedImage(
            filePath = targetFile.absolutePath,
            sizeBytes = totalBytes,
            mediaType = "video"
        )
    }

    private fun processPhoto(uri: Uri, mimeType: String?): CompressedImage {
        val outDir = File(context.filesDir, "report_images").apply { mkdirs() }
        val tempInput = File.createTempFile("raw_", ".img", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempInput.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Unable to read selected image")

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempInput.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw IllegalStateException("Selected file is not a valid image")
            }

            // Preserve original file when already <= 10 MB, supported format, and no rotation needed.
            val orientation = runCatching {
                ExifInterface(tempInput.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val supportedDirectExt = when (mimeType) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                "image/jpeg", "image/jpg" -> "jpg"
                else -> null
            }

            val rawLength = tempInput.length()
            if (supportedDirectExt != null &&
                rawLength in 1L..MAX_IMAGE_BYTES &&
                (orientation == ExifInterface.ORIENTATION_NORMAL ||
                    orientation == ExifInterface.ORIENTATION_UNDEFINED)
            ) {
                val targetFile = File(outDir, "img_${UUID.randomUUID()}.$supportedDirectExt")
                tempInput.copyTo(targetFile, overwrite = true)
                return CompressedImage(
                    filePath = targetFile.absolutePath,
                    sizeBytes = targetFile.length(),
                    mediaType = "image"
                )
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
            }
            val decoded = BitmapFactory.decodeFile(tempInput.absolutePath, decodeOpts)
                ?: throw IllegalStateException("Unable to decode image")

            var working = applyExifOrientation(decoded, tempInput.absolutePath)
            if (working !== decoded) {
                decoded.recycle()
            }
            working = scaleDownIfNeeded(working, MAX_DIMENSION_PX)

            val encodedBytes = encodeUnderLimit(working, MAX_IMAGE_BYTES.toInt())
            working.recycle()

            val targetFile = File(outDir, "img_${UUID.randomUUID()}.jpg")
            targetFile.writeBytes(encodedBytes)

            return CompressedImage(
                filePath = targetFile.absolutePath,
                sizeBytes = encodedBytes.size.toLong(),
                mediaType = "image"
            )
        } finally {
            tempInput.delete()
        }
    }

    private fun queryUriSizeBytes(uri: Uri): Long? {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && c.moveToFirst() && !c.isNull(idx)) {
                    return c.getLong(idx)
                }
            }
        }
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull()?.takeIf { it >= 0L }
    }

    private fun encodeUnderLimit(initialBitmap: Bitmap, maxBytes: Int): ByteArray {
        var bitmap = initialBitmap
        val qualities = listOf(92, 85, 75, 65, 55, 45)
        var attempts = 0

        try {
            while (attempts < 4) {
                for (q in qualities) {
                    val baos = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, q, baos)
                    val bytes = baos.toByteArray()
                    if (bytes.size <= maxBytes) {
                        return bytes
                    }
                }
                val nextW = (bitmap.width * 0.75f).toInt().coerceAtLeast(320)
                val nextH = (bitmap.height * 0.75f).toInt().coerceAtLeast(320)
                val scaled = Bitmap.createScaledBitmap(bitmap, nextW, nextH, true)
                if (bitmap !== initialBitmap) {
                    bitmap.recycle()
                }
                bitmap = scaled
                attempts++
            }

            val finalStream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 35, finalStream)
            return finalStream.toByteArray()
        } finally {
            if (bitmap !== initialBitmap) {
                bitmap.recycle()
            }
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun applyExifOrientation(bitmap: Bitmap, filePath: String): Bitmap {
        val exif = runCatching { ExifInterface(filePath) }.getOrNull() ?: return bitmap
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sampleSize = 1
        while ((width / sampleSize) > maxDim * 2 || (height / sampleSize) > maxDim * 2) {
            sampleSize *= 2
        }
        return sampleSize
    }

    companion object {
        const val MAX_IMAGE_BYTES = 10L * 1024 * 1024 // 10 MB per photo
        const val MAX_VIDEO_BYTES = 100L * 1024 * 1024 // 100 MB per video
        private const val MAX_DIMENSION_PX = 4096

        fun createCameraOutputUri(context: Context): Pair<Uri, File> {
            val dir = File(context.cacheDir, "camera_images").apply { mkdirs() }
            val photoFile = File(dir, "capture_${UUID.randomUUID()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
            return uri to photoFile
        }

        fun createVideoOutputUri(context: Context): Pair<Uri, File> {
            val dir = File(context.cacheDir, "camera_media").apply { mkdirs() }
            val videoFile = File(dir, "vid_${UUID.randomUUID()}.mp4")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                videoFile
            )
            return uri to videoFile
        }
    }
}
