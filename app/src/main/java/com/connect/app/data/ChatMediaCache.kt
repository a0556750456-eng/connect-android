package com.connect.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.Instant

/**
 * Image-only local cache. It is private to the app, capped, and expires after 48 hours.
 * Signed URLs are requested only on a cache miss and are never persisted.
 */
class ChatMediaCache(context: Context) {
    private val directory = File(context.cacheDir, "connect_chat_cache/media")

    suspend fun getImageFile(repository: ChatRepository, storagePath: String, messageCreatedAt: String): File {
        val target = withContext(Dispatchers.IO) {
            cleanupExpiredAndEnforceLimit()
            File(directory, "${hash(storagePath)}.img").takeIf {
                it.isFile && System.currentTimeMillis() - it.lastModified() < RETENTION_MILLIS
            }
        }
        if (target != null) return target

        val signedUrl = repository.createAttachmentUrl(storagePath)
        return withContext(Dispatchers.IO) {
            cleanupExpiredAndEnforceLimit()
            val destination = File(directory, "${hash(storagePath)}.img")
            if (destination.isFile &&
                System.currentTimeMillis() - destination.lastModified() < RETENTION_MILLIS
            ) return@withContext destination

            directory.mkdirs()
            val temporary = File(directory, "${hash(storagePath)}.tmp")
            val connection = (URL(signedUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                requestMethod = "GET"
            }
            try {
                connection.connect()
                check(connection.responseCode in 200..299) { "לא ניתן להוריד את התמונה (${connection.responseCode})" }
                val declaredLength = connection.contentLengthLong
                require(declaredLength <= MAX_IMAGE_BYTES) { "התמונה גדולה מדי להורדה" }
                connection.inputStream.use { input ->
                    FileOutputStream(temporary).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= MAX_IMAGE_BYTES) { "התמונה גדולה מדי להורדה" }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                check(temporary.length() > 0L) { "קובץ התמונה שהתקבל ריק" }
                if (destination.exists()) destination.delete()
                check(temporary.renameTo(destination)) { "לא ניתן לשמור את התמונה במכשיר" }
                val messageTime = runCatching { Instant.parse(messageCreatedAt).toEpochMilli() }
                    .getOrDefault(System.currentTimeMillis())
                destination.setLastModified(messageTime)
                cleanupExpiredAndEnforceLimit()
                destination
            } catch (error: Exception) {
                temporary.delete()
                throw error
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun cleanup() = withContext(Dispatchers.IO) {
        cleanupExpiredAndEnforceLimit()
    }

    private fun cleanupExpiredAndEnforceLimit() {
        if (!directory.exists()) return
        val now = System.currentTimeMillis()
        val files = directory.listFiles()?.filter { it.isFile }.orEmpty()
        files.filter {
            now - it.lastModified() >= RETENTION_MILLIS ||
                (it.name.endsWith(".tmp") && now - it.lastModified() > TEMP_FILE_MAX_AGE_MILLIS)
        }
            .forEach { it.delete() }

        val remaining = directory.listFiles()?.filter { it.isFile }.orEmpty()
        var totalBytes = remaining.sumOf { it.length() }
        if (totalBytes > MAX_CACHE_BYTES) {
            remaining.sortedBy { it.lastModified() }.forEach { file ->
                if (totalBytes <= MAX_CACHE_BYTES) return@forEach
                val size = file.length()
                if (file.delete()) totalBytes -= size
            }
        }
    }

    private fun hash(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }

    companion object {
        private const val RETENTION_MILLIS = 48L * 60L * 60L * 1000L
        private const val MAX_IMAGE_BYTES = 20L * 1024L * 1024L
        private const val MAX_CACHE_BYTES = 120L * 1024L * 1024L
        private const val TEMP_FILE_MAX_AGE_MILLIS = 10L * 60L * 1000L
    }
}
