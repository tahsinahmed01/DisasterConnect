package com.disasterconnect.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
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
    val sizeBytes: Long
)

@Singleton
class ImageCompressor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun compressToMaxOneMb(uri: Uri): Result<CompressedImage> = withContext(Dispatchers.IO) {
        runCatching {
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

                val encodedBytes = encodeUnderLimit(working, MAX_BYTES)
                working.recycle()

                val targetFile = File(outDir, "img_${UUID.randomUUID()}.jpg")
                targetFile.writeBytes(encodedBytes)

                CompressedImage(
                    filePath = targetFile.absolutePath,
                    sizeBytes = encodedBytes.size.toLong()
                )
            } finally {
                tempInput.delete()
            }
        }
    }

    private fun encodeUnderLimit(initialBitmap: Bitmap, maxBytes: Int): ByteArray {
        var bitmap = initialBitmap
        val qualities = listOf(85, 75, 65, 55, 45, 35)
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
        const val MAX_BYTES = 1_048_576
        private const val MAX_DIMENSION_PX = 1600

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
    }
}
