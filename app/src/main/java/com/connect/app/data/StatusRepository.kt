package com.connect.app.data

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.storage.storage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.UUID
import kotlin.time.Duration.Companion.minutes

@Serializable
data class StatusUpdate(
    val id: String,
    @SerialName("author_id") val authorId: String,
    @SerialName("text_content") val textContent: String = "",
    @SerialName("media_type") val mediaType: String = "text",
    @SerialName("media_path") val mediaPath: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("recipient_id") val recipientId: String? = null,
    @SerialName("forwarded_from_id") val forwardedFromId: String? = null,
    @SerialName("audience_mode") val audienceMode: String = "contacts",
    @SerialName("audience_user_ids") val audienceUserIds: List<String> = emptyList()
)

data class StatusItem(
    val update: StatusUpdate,
    val author: PublicProfile?,
    val mediaUrl: String?,
    val viewedByMe: Boolean,
    val viewerCount: Int
)

@Serializable
private data class NewStatusUpdate(
    @SerialName("author_id") val authorId: String,
    @SerialName("text_content") val textContent: String,
    @SerialName("media_type") val mediaType: String,
    @SerialName("media_path") val mediaPath: String? = null,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("recipient_id") val recipientId: String? = null,
    @SerialName("forwarded_from_id") val forwardedFromId: String? = null,
    @SerialName("audience_mode") val audienceMode: String = "contacts",
    @SerialName("audience_user_ids") val audienceUserIds: List<String> = emptyList()
)

@Serializable
private data class MutedStatusAuthor(
    @SerialName("owner_id") val ownerId: String,
    @SerialName("muted_user_id") val mutedUserId: String
)

@Serializable
private data class StatusView(
    @SerialName("status_id") val statusId: String = "",
    @SerialName("viewer_id") val viewerId: String = ""
)

class StatusRepository {
    private val client get() = SupabaseProvider.client
    private val userId get() = client.auth.currentSessionOrNull()?.user?.id
        ?: error("צריך להתחבר מחדש לחשבון")

    fun currentUserId(): String = userId

    suspend fun loadStatuses(): List<StatusItem> {
        val now = Instant.now().toString()
        val mutedAuthorIds = loadMutedAuthorIds()
        val rows = client.postgrest["status_updates"].select(
            columns = Columns.list("id, author_id, text_content, media_type, media_path, created_at, expires_at, recipient_id, forwarded_from_id")
        ) {
            filter { gt("expires_at", now) }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(100)
        }.decodeList<StatusUpdate>().filter { it.authorId == userId || it.authorId !in mutedAuthorIds }

        val viewedIds = client.postgrest["status_views"].select(columns = Columns.list("status_id", "viewer_id")) {
            filter { eq("viewer_id", userId) }
            limit(200)
        }.decodeList<StatusView>().map { it.statusId }.toSet()

        val profiles = rows.map { it.authorId }.distinct().associateWith { id ->
            runCatching {
                client.postgrest["profiles"].select(
                    columns = Columns.list("id, username, display_name, bio, avatar_path")
                ) {
                    filter { eq("id", id) }
                    limit(1)
                }.decodeList<PublicProfile>().firstOrNull()
            }.getOrNull()
        }

        return rows.map { row ->
            val views = runCatching {
                client.postgrest["status_views"].select(columns = Columns.list("viewer_id")) {
                    filter { eq("status_id", row.id) }
                    limit(500)
                }.decodeList<StatusView>().size
            }.getOrDefault(0)
            StatusItem(
                update = row,
                author = profiles[row.authorId],
                mediaUrl = row.mediaPath?.let { runCatching { signedMediaUrl(it) }.getOrNull() },
                viewedByMe = row.authorId == userId || row.id in viewedIds,
                viewerCount = views
            )
        }
    }

    suspend fun createTextStatus(
        text: String,
        audienceMode: String = "contacts",
        audienceUserIds: List<String> = emptyList()
    ) {
        val clean = text.trim()
        require(clean.isNotEmpty()) { "יש לכתוב טקסט לסטטוס" }
        require(clean.length <= 700) { "הסטטוס יכול להכיל עד 700 תווים" }
        validateAudience(audienceMode, audienceUserIds)
        createRow(clean, "text", null, audienceMode = audienceMode, audienceUserIds = audienceUserIds)
    }

    suspend fun createMediaStatus(
        fileName: String,
        contentType: String,
        bytes: ByteArray,
        caption: String = "",
        audienceMode: String = "contacts",
        audienceUserIds: List<String> = emptyList()
    ) {
        require(bytes.isNotEmpty()) { "הקובץ ריק" }
        require(bytes.size <= 50 * 1024 * 1024) { "הקובץ גדול מדי (מקסימום 50MB)" }
        val type = when {
            contentType.startsWith("image/") -> "image"
            contentType.startsWith("video/") -> "video"
            else -> error("אפשר לפרסם רק תמונה או סרטון")
        }
        validateAudience(audienceMode, audienceUserIds)
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_").take(70).ifBlank { "status" }
        val path = "$userId/${UUID.randomUUID()}_$safeName"
        val bucket = client.storage["status-media"]
        bucket.upload(path, bytes) {
            this.contentType = io.ktor.http.ContentType.parse(contentType)
        }
        try {
            createRow(
                caption.trim().take(700),
                type,
                path,
                audienceMode = audienceMode,
                audienceUserIds = audienceUserIds
            )
        } catch (error: Exception) {
            runCatching { bucket.delete(path) }
            throw error
        }
    }

    private suspend fun createRow(
        text: String,
        mediaType: String,
        mediaPath: String?,
        recipientId: String? = null,
        forwardedFromId: String? = null,
        audienceMode: String = "contacts",
        audienceUserIds: List<String> = emptyList()
    ) {
        client.postgrest["status_updates"].insert(
            NewStatusUpdate(
                authorId = userId,
                textContent = text,
                mediaType = mediaType,
                mediaPath = mediaPath,
                expiresAt = Instant.now().plusSeconds(24 * 60 * 60).toString(),
                recipientId = recipientId,
                forwardedFromId = forwardedFromId,
                audienceMode = audienceMode,
                audienceUserIds = audienceUserIds
            )
        )
    }

    private fun validateAudience(mode: String, ids: List<String>) {
        require(mode in setOf("contacts", "contacts_except", "selected")) {
            "בחירת קהל הסטטוס אינה תקינה"
        }
        require(ids.size <= 500 && ids.distinct().size == ids.size) {
            "רשימת אנשי הקשר אינה תקינה"
        }
        require(mode != "selected" || ids.isNotEmpty()) {
            "צריך לבחור לפחות איש קשר אחד"
        }
        require(mode != "contacts" || ids.isEmpty()) {
            "אין צורך לבחור אנשי קשר במצב כל אנשי הקשר"
        }
    }

    suspend fun forwardStatus(status: StatusUpdate, recipientId: String) {
        require(recipientId != userId) { "אי אפשר להעביר סטטוס לעצמך" }
        require(status.expiresAt > Instant.now().toString()) { "הסטטוס כבר פג תוקף" }
        createRow(
            text = status.textContent,
            mediaType = status.mediaType,
            mediaPath = status.mediaPath,
            recipientId = recipientId,
            forwardedFromId = status.id
        )
    }

    suspend fun loadMutedAuthorIds(): Set<String> = client.postgrest["muted_status_authors"]
        .select(columns = Columns.list("muted_user_id")) {
            filter { eq("owner_id", userId) }
            limit(500)
        }.decodeList<MutedStatusAuthor>().map { it.mutedUserId }.toSet()

    suspend fun muteAuthor(authorId: String) {
        require(authorId != userId) { "אי אפשר להשתיק את עצמך" }
        val alreadyMuted = authorId in loadMutedAuthorIds()
        if (!alreadyMuted) {
            client.postgrest["muted_status_authors"].insert(
                MutedStatusAuthor(ownerId = userId, mutedUserId = authorId)
            )
        }
    }

    suspend fun unmuteAuthor(authorId: String) {
        client.postgrest["muted_status_authors"].delete {
            filter { eq("owner_id", userId); eq("muted_user_id", authorId) }
        }
    }

    suspend fun markViewed(statusId: String) {
        val existing = client.postgrest["status_views"].select(columns = Columns.list("status_id")) {
            filter { eq("status_id", statusId); eq("viewer_id", userId) }
            limit(1)
        }.decodeList<StatusView>()
        if (existing.isEmpty()) {
            client.postgrest["status_views"].insert(StatusView(statusId, userId))
        }
    }

    suspend fun deleteStatus(status: StatusUpdate) {
        client.postgrest["status_updates"].delete {
            filter { eq("id", status.id); eq("author_id", userId) }
        }
        val path = status.mediaPath
        if (path != null && path.substringBefore('/') == userId) {
            runCatching { client.storage["status-media"].delete(path) }
        }
    }

    private suspend fun signedMediaUrl(path: String): String =
        client.storage["status-media"].createSignedUrl(path, 60.minutes)
}
