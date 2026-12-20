package com.connect.app.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.time.Instant

/**
 * Small per-account, per-conversation disk cache.
 * Cached chat data is intentionally temporary and never outlives the server's 48-hour retention.
 */
class ChatMessageCache(context: Context) {
    private val directory = File(context.cacheDir, "connect_chat_cache/messages")
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Envelope(
        val savedAt: Long,
        val messages: List<ChatMessage>
    )

    suspend fun read(userId: String, conversationId: String): List<ChatMessage> =
        withContext(Dispatchers.IO) {
            cleanupExpired()
            val file = cacheFile(userId, conversationId)
            if (!file.exists()) return@withContext emptyList()
            runCatching {
                val envelope = json.decodeFromString<Envelope>(AtomicFile(file).readFully().decodeToString())
                val cutoff = Instant.now().minusSeconds(48 * 60 * 60)
                val fresh = envelope.messages.filter { message ->
                    runCatching { Instant.parse(message.createdAt).isAfter(cutoff) }.getOrDefault(false)
                }.takeLast(MAX_MESSAGES)
                if (fresh.isEmpty()) {
                    file.delete()
                } else if (fresh.size != envelope.messages.size) {
                    val atomic = AtomicFile(file)
                    val output = atomic.startWrite()
                    try {
                        output.write(json.encodeToString(Envelope(System.currentTimeMillis(), fresh)).encodeToByteArray())
                        atomic.finishWrite(output)
                    } catch (error: Exception) {
                        atomic.failWrite(output)
                        throw error
                    }
                }
                fresh
            }.getOrElse {
                file.delete()
                emptyList()
            }
        }

    suspend fun write(userId: String, conversationId: String, messages: List<ChatMessage>) =
        withContext(Dispatchers.IO) {
            directory.mkdirs()
            val cutoff = Instant.now().minusSeconds(48 * 60 * 60)
            val fresh = messages
                .filter { runCatching { Instant.parse(it.createdAt).isAfter(cutoff) }.getOrDefault(false) }
                .distinctBy { it.id }
                .takeLast(MAX_MESSAGES)
            val file = cacheFile(userId, conversationId)
            if (fresh.isEmpty()) {
                file.delete()
                return@withContext
            }
            val atomic = AtomicFile(file)
            val output = atomic.startWrite()
            try {
                output.write(json.encodeToString(Envelope(System.currentTimeMillis(), fresh)).encodeToByteArray())
                atomic.finishWrite(output)
            } catch (error: Exception) {
                atomic.failWrite(output)
                throw error
            }
            cleanupExpired()
        }

    private fun cacheFile(userId: String, conversationId: String): File {
        val key = "$userId:$conversationId"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(directory, "$digest.json")
    }

    suspend fun cleanupExpiredMessages() = withContext(Dispatchers.IO) {
        cleanupExpired()
    }

    private fun cleanupExpired() {
        if (!directory.exists()) return
        val cutoff = Instant.now().minusSeconds(48 * 60 * 60)
        val fileExpiry = System.currentTimeMillis() - RETENTION_MILLIS
        directory.listFiles()?.forEach { file ->
            if (file.lastModified() < fileExpiry || file.length() == 0L) {
                file.delete()
            } else {
                runCatching {
                    val envelope = json.decodeFromString<Envelope>(AtomicFile(file).readFully().decodeToString())
                    val fresh = envelope.messages.filter { message ->
                        runCatching { Instant.parse(message.createdAt).isAfter(cutoff) }.getOrDefault(false)
                    }.takeLast(MAX_MESSAGES)
                    if (fresh.isEmpty()) {
                        file.delete()
                    } else if (fresh.size != envelope.messages.size) {
                        val atomic = AtomicFile(file)
                        val output = atomic.startWrite()
                        try {
                            output.write(json.encodeToString(Envelope(System.currentTimeMillis(), fresh)).encodeToByteArray())
                            atomic.finishWrite(output)
                        } catch (error: Exception) {
                            atomic.failWrite(output)
                            throw error
                        }
                    }
                }.onFailure { file.delete() }
            }
        }
    }

    companion object {
        private const val MAX_MESSAGES = 150
        private const val RETENTION_MILLIS = 48L * 60L * 60L * 1000L
    }
}
