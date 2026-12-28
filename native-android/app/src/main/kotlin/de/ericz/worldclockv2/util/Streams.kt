package de.ericz.worldclockv2.util

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Not more than [limit] bytes are read, whatever the size a file or server tells. */
fun InputStream.readAtMost(limit: Int): ByteArray {
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (bytes.size() < limit) {
        val count = read(buffer, 0, minOf(buffer.size, limit - bytes.size()))
        if (count < 0) break
        bytes.write(buffer, 0, count)
    }
    return bytes.toByteArray()
}
