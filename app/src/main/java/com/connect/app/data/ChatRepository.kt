package com.connect.app.data

import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.storage.storage
import io.github.jan.supabase.realtime.PostgresAction
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import java.time.Instant
import java.util.UUID
import kotlin.time.Duration.Companion.minutes
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put

@Serializable
private data class DirectConversationParams(
    @SerialName("p_other_user_id") val otherUserId: String
)

@Serializable
data class ChatMessage(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("message_type") val messageType: String = "text",
    @SerialName("media_path") val mediaPath: String? = null,
    @SerialName("created_at") val createdAt: String
)

@Serializable
private data class NewChatMessage(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("message_type") val messageType: String = "text",
    @SerialName("media_path") val mediaPath: String? = null
)

@Serializable
private data class NewLiveLocationMessage(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("message_type") val messageType: String = "live_location"
)

@Serializable
private data class ConversationMemberRow(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("last_read_at") val lastReadAt: String? = null
)

@Serializable
private data class ConversationRow(
    val id: String,
    val kind: String,
    val title: String? = null,
    val description: String? = null
)

@Serializable
private data class LatestMessageRow(
    val body: String,
    @SerialName("created_at") val createdAt: String
)

@Serializable
private data class UnreadMessageRow(
    @SerialName("sender_id") val senderId: String
)

data class GroupMemberSummary(
    val userId: String,
    val displayName: String,
    val username: String?,
    val role: String
)

data class GroupDetails(val title: String, val description: String)

@Serializable
data class GroupInviteCreated(
    val token: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("max_uses") val maxUses: Int
)

@Serializable
data class GroupInviteSummary(
    val id: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("max_uses") val maxUses: Int,
    @SerialName("uses_count") val usesCount: Int,
    @SerialName("revoked_at") val revokedAt: String? = null
)

@Serializable
private data class GroupMemberRow(
    @SerialName("user_id") val userId: String,
    @SerialName("member_role") val role: String
)

@Serializable
private data class GroupDetailsRow(val title: String? = null, val description: String? = null)

@Serializable
private data class GroupPollRow(
    @SerialName("message_id") val messageId: String,
    @SerialName("created_by") val createdBy: String,
    val options: List<String>,
    @SerialName("is_closed") val isClosed: Boolean
)

@Serializable
private data class GroupPollVoteRow(
    @SerialName("user_id") val userId: String,
    @SerialName("option_index") val optionIndex: Int
)

data class GroupPollSummary(
    val messageId: String,
    val createdBy: String,
    val options: List<String>,
    val isClosed: Boolean,
    val voteCounts: List<Int>,
    val myOptionIndex: Int?
)

data class ConversationSummary(
    val conversationId: String,
    val displayName: String,
    val username: String?,
    val lastMessage: String,
    val lastMessageAt: String?,
    val unreadCount: Int = 0,
    val kind: String = "direct"
)

class ChatRepository {
    private val client get() = SupabaseProvider.client
    private val auth get() = client.auth

    fun currentUserId(): String =
        auth.currentSessionOrNull()?.user?.id ?: error("צריך להתחבר מחדש לחשבון")

    suspend fun openOrCreateDirectConversation(otherUserId: String): String {
        require(otherUserId != currentUserId()) { "אי אפשר לפתוח שיחה עם החשבון שלך" }
        return client.postgrest.rpc(
            function = "create_direct_conversation",
            parameters = buildJsonObject { put("p_other_user_id", otherUserId) }
        ).decodeAs<String>()
    }

    suspend fun createGroupConversation(title: String, description: String, memberIds: List<String>): String {
        val cleanTitle = title.trim()
        require(cleanTitle.length in 1..60) { "שם הקבוצה חייב להכיל 1 עד 60 תווים" }
        require(description.trim().length <= 250) { "תיאור הקבוצה ארוך מדי" }
        require(memberIds.isNotEmpty()) { "צריך לבחור לפחות איש קשר אחד לקבוצה" }
        require(memberIds.size <= 49) { "אפשר לצרף עד 49 משתתפים לקבוצה" }
        return client.postgrest.rpc(
            function = "create_group_conversation",
            parameters = buildJsonObject {
                put("p_title", cleanTitle)
                put("p_description", description.trim())
                put("p_member_ids", buildJsonArray {
                    memberIds.distinct().forEach { add(JsonPrimitive(it)) }
                })
            }
        ).decodeAs<String>()
    }

    suspend fun loadGroupMembers(conversationId: String): List<GroupMemberSummary> {
        val rows = client.postgrest["conversation_members"].select(
            columns = Columns.list("user_id, member_role")
        ) {
            filter { eq("conversation_id", conversationId) }
            limit(50)
        }.decodeList<GroupMemberRow>()
        return rows.map { row ->
            val profile = client.postgrest["profiles"].select(
                columns = Columns.list("id, username, display_name, bio, avatar_path")
            ) {
                filter { eq("id", row.userId) }
                limit(1)
            }.decodeList<PublicProfile>().firstOrNull()
            GroupMemberSummary(
                userId = row.userId,
                displayName = profile?.displayName?.ifBlank { "משתמש Connect" } ?: "משתמש Connect",
                username = profile?.username,
                role = row.role
            )
        }
    }

    suspend fun loadGroupDetails(conversationId: String): GroupDetails {
        val row = client.postgrest["conversations"].select(
            columns = Columns.list("title, description")
        ) {
            filter { eq("id", conversationId); eq("kind", "group") }
            limit(1)
        }.decodeList<GroupDetailsRow>().firstOrNull() ?: error("הקבוצה לא נמצאה")
        return GroupDetails(row.title.orEmpty(), row.description.orEmpty())
    }

    suspend fun updateGroupDetails(conversationId: String, title: String, description: String) {
        require(title.trim().length in 1..60) { "שם הקבוצה חייב להכיל 1 עד 60 תווים" }
        require(description.trim().length <= 250) { "תיאור הקבוצה ארוך מדי" }
        client.postgrest.rpc("update_group_details", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_title", title.trim())
            put("p_description", description.trim())
        })
    }

    suspend fun addGroupMembers(conversationId: String, memberIds: List<String>): Int {
        require(memberIds.isNotEmpty() && memberIds.size <= 49) { "יש לבחור בין איש קשר אחד ל־49 אנשי קשר" }
        return client.postgrest.rpc("add_group_members", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_member_ids", buildJsonArray { memberIds.distinct().forEach { add(JsonPrimitive(it)) } })
        }).decodeAs<Int>()
    }

    suspend fun removeGroupMember(conversationId: String, userId: String) {
        client.postgrest.rpc("remove_group_member", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_user_id", userId)
        })
    }

    suspend fun setGroupMemberRole(conversationId: String, userId: String, role: String) {
        require(role == "admin" || role == "member") { "תפקיד לא תקין" }
        client.postgrest.rpc("set_group_member_role", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_user_id", userId)
            put("p_role", role)
        })
    }


    suspend fun createGroupInvite(
        conversationId: String,
        expiresInHours: Int = 168,
        maxUses: Int = 20
    ): GroupInviteCreated {
        require(expiresInHours in 1..720) { "תוקף הקישור חייב להיות בין שעה ל־30 ימים" }
        require(maxUses in 1..50) { "אפשר להגדיר בין 1 ל־50 הצטרפויות" }
        return client.postgrest.rpc("create_group_invite", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_expires_in_hours", expiresInHours)
            put("p_max_uses", maxUses)
        }).decodeAs<GroupInviteCreated>()
    }

    suspend fun loadGroupInvites(conversationId: String): List<GroupInviteSummary> =
        client.postgrest.rpc("list_group_invites", buildJsonObject {
            put("p_conversation_id", conversationId)
        }).decodeList<GroupInviteSummary>()

    suspend fun revokeGroupInvite(inviteId: String) {
        client.postgrest.rpc("revoke_group_invite", buildJsonObject {
            put("p_invite_id", inviteId)
        })
    }

    suspend fun joinGroupByInvite(token: String): String {
        val cleanToken = token.trim()
        require(cleanToken.matches(Regex("^[a-fA-F0-9]{64}$"))) { "קוד ההזמנה אינו תקין" }
        return client.postgrest.rpc("join_group_by_invite", buildJsonObject {
            put("p_token", cleanToken)
        }).decodeAs<String>()
    }

    suspend fun createGroupPoll(conversationId: String, question: String, options: List<String>): String {
        val cleanQuestion = question.trim()
        val cleanOptions = options.map { it.trim() }
        require(cleanQuestion.length in 1..180) { "השאלה חייבת להכיל 1 עד 180 תווים" }
        require(cleanOptions.size in 2..8) { "בסקר חייבות להיות 2 עד 8 אפשרויות" }
        require(cleanOptions.all { it.length in 1..60 }) { "כל אפשרות חייבת להכיל 1 עד 60 תווים" }
        require(cleanOptions.map { it.lowercase() }.distinct().size == cleanOptions.size) { "אין להוסיף אפשרויות כפולות" }
        return client.postgrest.rpc("create_group_poll", buildJsonObject {
            put("p_conversation_id", conversationId)
            put("p_question", cleanQuestion)
            put("p_options", buildJsonArray { cleanOptions.forEach { add(JsonPrimitive(it)) } })
        }).decodeAs<String>()
    }

    suspend fun loadGroupPolls(conversationId: String): List<GroupPollSummary> {
        val polls = client.postgrest["group_polls"].select(
            columns = Columns.list("message_id, created_by, options, is_closed")
        ) {
            filter { eq("conversation_id", conversationId) }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
            limit(100)
        }.decodeList<GroupPollRow>()
        val currentUser = currentUserId()
        return polls.map { poll ->
            val votes = client.postgrest["group_poll_votes"].select(
                columns = Columns.list("user_id, option_index")
            ) {
                filter { eq("message_id", poll.messageId) }
                limit(500)
            }.decodeList<GroupPollVoteRow>()
            val counts = MutableList(poll.options.size) { 0 }
            votes.forEach { vote ->
                if (vote.optionIndex in counts.indices) counts[vote.optionIndex]++
            }
            GroupPollSummary(
                messageId = poll.messageId,
                createdBy = poll.createdBy,
                options = poll.options,
                isClosed = poll.isClosed,
                voteCounts = counts,
                myOptionIndex = votes.firstOrNull { it.userId == currentUser }?.optionIndex
            )
        }
    }

    suspend fun castGroupPollVote(messageId: String, optionIndex: Int) {
        client.postgrest.rpc("cast_group_poll_vote", buildJsonObject {
            put("p_message_id", messageId)
            put("p_option_index", optionIndex)
        })
    }

    suspend fun closeGroupPoll(messageId: String) {
        client.postgrest.rpc("close_group_poll", buildJsonObject {
            put("p_message_id", messageId)
        })
    }

    suspend fun loadConversations(): List<ConversationSummary> {
        val userId = currentUserId()
        val memberships = client.postgrest["conversation_members"].select(
            columns = Columns.list("conversation_id, user_id, last_read_at")
        ) {
            filter {
                eq("user_id", userId)
            }
            limit(200)
        }.decodeList<ConversationMemberRow>()

        return memberships.mapNotNull { membership ->
            runCatching {
                val conversation = client.postgrest["conversations"].select(
                    columns = Columns.list("id, kind, title, description")
                ) {
                    filter {
eq("id", membership.conversationId)
                    }
                    limit(1)
                }.decodeList<ConversationRow>().firstOrNull() ?: return@runCatching null

                val displayName: String
                val username: String?
                if (conversation.kind == "group") {
                    displayName = conversation.title?.takeIf { it.isNotBlank() } ?: "קבוצה"
                    username = null
                } else {
                    if (conversation.kind != "direct") return@runCatching null
                    val otherMember = client.postgrest["conversation_members"].select(
                        columns = Columns.list("conversation_id, user_id")
                    ) {
                        filter {
                            eq("conversation_id", conversation.id)
                            neq("user_id", userId)
                        }
                        limit(1)
                    }.decodeList<ConversationMemberRow>().firstOrNull() ?: return@runCatching null

                    val person = client.postgrest["profiles"].select(
                        columns = Columns.list("id, username, display_name, bio, avatar_path")
                    ) {
                        filter {
                            eq("id", otherMember.userId)
                        }
                        limit(1)
                    }.decodeList<PublicProfile>().firstOrNull() ?: return@runCatching null
                    displayName = person.displayName.ifBlank { "משתמש Connect" }
                    username = person.username
                }

                val retentionCutoff = Instant.now().minusSeconds(48 * 60 * 60).toString()
                val latest = client.postgrest["messages"].select(
                    columns = Columns.list("body, created_at")
                ) {
                    filter {
                        eq("conversation_id", conversation.id)
                        gte("created_at", retentionCutoff)
                    }
                    order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
                    limit(1)
                }.decodeList<LatestMessageRow>().firstOrNull()

                val unread = if (membership.lastReadAt == null) {
                    client.postgrest["messages"].select(
                        columns = Columns.list("sender_id")
                    ) {
                        filter {
                            eq("conversation_id", conversation.id)
                            neq("sender_id", userId)
                            gte("created_at", retentionCutoff)
                        }
                        limit(200)
                    }.decodeList<UnreadMessageRow>().size
                } else {
                    client.postgrest["messages"].select(
                        columns = Columns.list("sender_id")
                    ) {
                        filter {
                            eq("conversation_id", conversation.id)
                            neq("sender_id", userId)
                            gt("created_at", membership.lastReadAt)
                            gte("created_at", retentionCutoff)
                        }
                        limit(200)
                    }.decodeList<UnreadMessageRow>().size
                }

                ConversationSummary(
                    conversationId = conversation.id,
                    displayName = displayName,
                    username = username,
                    lastMessage = latest?.body ?: "עדיין אין הודעות",
                    lastMessageAt = latest?.createdAt,
                    unreadCount = unread,
                    kind = conversation.kind
                )
            }.getOrNull()
        }.sortedByDescending { it.lastMessageAt.orEmpty() }
    }

    suspend fun loadMessages(conversationId: String): List<ChatMessage> {
        val newestFirst = client.postgrest["messages"].select(
            columns = Columns.list("id, conversation_id, sender_id, body, message_type, media_path, created_at")
        ) {
            filter {
                eq("conversation_id", conversationId)
                gte("created_at", Instant.now().minusSeconds(48 * 60 * 60).toString())
            }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(150)
        }.decodeList<ChatMessage>()
        return newestFirst.reversed()
    }

    suspend fun loadMessagesAfter(conversationId: String, afterCreatedAt: String): List<ChatMessage> {
        val cutoff = Instant.now().minusSeconds(48 * 60 * 60).toString()
        return client.postgrest["messages"].select(
            columns = Columns.list("id, conversation_id, sender_id, body, message_type, media_path, created_at")
        ) {
            filter {
                eq("conversation_id", conversationId)
                gte("created_at", cutoff)
                gte("created_at", afterCreatedAt)
            }
            order("created_at", io.github.jan.supabase.postgrest.query.Order.ASCENDING)
            limit(150)
        }.decodeList<ChatMessage>()
    }

    suspend fun otherMemberLastReadAt(conversationId: String): String? {
        val otherMember = client.postgrest["conversation_members"].select(
            columns = Columns.list("conversation_id, user_id, last_read_at")
        ) {
            filter {
                eq("conversation_id", conversationId)
                neq("user_id", currentUserId())
            }
            limit(1)
        }.decodeList<ConversationMemberRow>().firstOrNull()
        return otherMember?.lastReadAt
    }

    suspend fun markConversationRead(conversationId: String) {
        client.postgrest["conversation_members"].update({
            set("last_read_at", Instant.now().toString())
        }) {
            filter {
                eq("conversation_id", conversationId)
                eq("user_id", currentUserId())
            }
        }
    }

    suspend fun uploadAttachment(conversationId: String, fileName: String, contentType: String, bytes: ByteArray) {
        require(bytes.isNotEmpty()) { "הקובץ ריק" }
        require(bytes.size <= 20 * 1024 * 1024) { "הקובץ גדול מהמותר (20MB)" }
        val userId = currentUserId()
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\').replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "attachment" }
        val path = "$conversationId/$userId/${UUID.randomUUID()}_$safeName"
        val bucket = client.storage["chat-media"]
        bucket.upload(path, bytes) { this.contentType = io.ktor.http.ContentType.parse(contentType) }
        try {
            client.postgrest["messages"].insert(NewChatMessage(conversationId, userId, fileName.take(160), if (contentType.startsWith("image/")) "image" else "file", path))
        } catch (error: Exception) {
            runCatching { bucket.delete(path) }
            throw error
        }
    }

    suspend fun createAttachmentUrl(path: String): String =
        client.storage["chat-media"].createSignedUrl(path, 15.minutes)

    suspend fun sendLocationMessage(
        conversationId: String,
        latitude: Double,
        longitude: Double,
        live: Boolean
    ): String? {
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0) {
            "נתוני המיקום אינם תקינים"
        }
        val userId = currentUserId()
        val body = "$latitude,$longitude"
        if (!live) {
            client.postgrest["messages"].insert(
                NewChatMessage(
                    conversationId = conversationId,
                    senderId = userId,
                    body = body,
                    messageType = "location"
                )
            )
            return null
        }
        val messageId = UUID.randomUUID().toString()
        client.postgrest["messages"].insert(
            NewLiveLocationMessage(
                id = messageId,
                conversationId = conversationId,
                senderId = userId,
                body = body
            )
        )
        return messageId
    }

    suspend fun updateLiveLocationMessage(messageId: String, latitude: Double, longitude: Double) {
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0) {
            "נתוני המיקום אינם תקינים"
        }
        client.postgrest["messages"].update({
            set("body", "$latitude,$longitude")
            set("edited_at", Instant.now().toString())
        }) {
            filter {
                eq("id", messageId)
                eq("sender_id", currentUserId())
                eq("message_type", "live_location")
            }
        }
    }

    suspend fun endLiveLocationMessage(messageId: String) {
        client.postgrest["messages"].update({
            set("message_type", "live_location_ended")
            set("edited_at", Instant.now().toString())
        }) {
            filter {
                eq("id", messageId)
                eq("sender_id", currentUserId())
                eq("message_type", "live_location")
            }
        }
    }

    suspend fun sendTextMessage(conversationId: String, text: String) {
        val body = text.trim()
        require(body.isNotEmpty()) { "אי אפשר לשלוח הודעה ריקה" }
        require(body.length <= 4000) { "ההודעה ארוכה מדי" }
        client.postgrest["messages"].insert(
            NewChatMessage(
                conversationId = conversationId,
                senderId = currentUserId(),
                body = body
            )
        )
    }

    suspend fun observeNewMessages(conversationId: String, onChange: suspend () -> Unit) {
        val channel = client.realtime.channel("chat-$conversationId") {}
        val changes: Flow<PostgresAction.Insert> =
            channel.postgresChangeFlow(schema = "public") {
                table = "messages"
            }
        try {
            channel.subscribe()
            changes.collect { change ->
                val changedConversationId =
                    change.record["conversation_id"]?.toString()?.trim('"')
                if (changedConversationId == conversationId) onChange()
            }
        } finally {
            channel.unsubscribe()
        }
    }
}
