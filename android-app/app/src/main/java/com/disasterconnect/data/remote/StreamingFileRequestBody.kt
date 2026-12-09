package com.disasterconnect.data.remote

import java.io.File
import java.io.FileInputStream
import okhttp3.MediaType
import okhttp3.RequestBody
import okio.BufferedSink

/**
 * Streams large media files (up to 100 MB videos) in 64 KB chunks without buffering
 * the entire payload into RAM.
 */
class StreamingFileRequestBody(
    private val file: File,
    private val contentType: MediaType
) : RequestBody() {

    override fun contentType(): MediaType = contentType

    override fun contentLength(): Long = file.length()

    override fun writeTo(sink: BufferedSink) {
        val buffer = ByteArray(CHUNK_SIZE_BYTES)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                sink.write(buffer, 0, read)
            }
        }
    }

    private companion object {
        const val CHUNK_SIZE_BYTES = 64 * 1024
    }
}
