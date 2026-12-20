package com.connect.app.data

import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
    @SerialName("created_at") val createdAt: String
)

@Serializable
private data class NewChatMessage(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("message_type") val messageType: String = "text"
)

class ChatRepository {
    private val client get() = SupabaseProvider.client
    private val auth get() = client.gotrue

    fun currentUserId(): String =
        auth.currentSessionOrNull()?.user?.id ?: error("צריך להתחבר מחדש לחשבון")

    suspend fun openOrCreateDirectConversation(otherUserId: String): String {
        require(otherUserId != currentUserId()) { "אי אפשר לפתוח שיחה עם החשבון שלך" }
        return client.postgrest.rpc(
            function = "create_direct_conversation",
            parameters = DirectConversationParams(otherUserId)
        ).decodeAs<String>()
    }

    suspend fun loadMessages(conversationId: String): List<ChatMessage> {
        return client.postgrest["messages"].select(
            columns = Columns.list("id, conversation_id, sender_id, body, message_type, created_at")
        ) {
            eq("conversation_id", conversationId)
            order("created_at")
            limit(100)
        }.decodeList<ChatMessage>()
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
}
