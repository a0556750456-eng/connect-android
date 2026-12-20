package com.connect.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.storage.storage
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import io.github.jan.supabase.postgrest.postgrest

@Serializable
data class PublicProfile(
    val id: String,
    val username: String? = null,
    @SerialName("display_name") val displayName: String = "",
    val bio: String = "",
    @SerialName("avatar_path") val avatarPath: String? = null
)

@Serializable
private data class ContactLink(
    @SerialName("owner_id") val ownerId: String = "",
    @SerialName("contact_id") val contactId: String
)

class PeopleRepository {
    private val client get() = SupabaseProvider.client
    private val auth get() = client.auth
    private val profileColumns = Columns.list("id, username, display_name, bio, avatar_path")

    fun currentUserId(): String? = auth.currentSessionOrNull()?.user?.id

    suspend fun myProfile(): PublicProfile? {
        val userId = currentUserId() ?: return null
        return client.postgrest["profiles"].select(columns = profileColumns) {
            filter {
eq("id", userId)
            }
            limit(1)
        }.decodeList<PublicProfile>().firstOrNull()
    }

    fun avatarUrl(path: String?): String? = path?.let {
        if (it.startsWith("http")) it else client.storage["avatars"].publicUrl(it)
    }

    suspend fun uploadMyAvatar(bytes: ByteArray, contentType: String) {
        require(bytes.isNotEmpty() && bytes.size <= 5 * 1024 * 1024) { "התמונה חייבת להיות עד 5MB" }
        require(contentType.startsWith("image/")) { "יש לבחור קובץ תמונה" }
        val userId = currentUserId() ?: error("צריך להתחבר מחדש לחשבון")
        val extension = when (contentType.substringAfter("/", "").lowercase()) {
            "png" -> "png"
            "webp" -> "webp"
            else -> "jpg"
        }
        val path = "$userId/avatar.$extension"
        client.storage["avatars"].upload(path, bytes) {
            upsert = true
            this.contentType = io.ktor.http.ContentType.parse(contentType)
        }
        client.postgrest["profiles"].update({
            set("avatar_path", path)
        }) {
            filter { eq("id", userId) }
        }
    }

    suspend fun saveContactPhone(phone: String) {
        val normalized = normalizePhone(phone)
        client.auth.updateUser {
            data = buildJsonObject {
                put("contact_phone", normalized)
                put("contact_phone_verified", false)
            }
        }
    }

    fun myContactPhone(): String? {
        return auth.currentSessionOrNull()
            ?.user
            ?.userMetadata
            ?.get("contact_phone")
            ?.jsonPrimitive
            ?.contentOrNull
    }

    suspend fun findByVerifiedPhone(phone: String): List<PublicProfile> {
        return client.postgrest.rpc(
            function = "find_profile_by_verified_phone",
            parameters = buildJsonObject { put("p_phone", normalizePhone(phone)) }
        ).decodeList<PublicProfile>()
    }

    private fun normalizePhone(raw: String): String {
        // Accept common Israeli input formats and always send E.164 to Supabase.
        val compact = raw.trim().replace(Regex("[\\s().-]"), "")
        val normalized = when {
            compact.startsWith("+") -> compact
            compact.startsWith("00") -> "+" + compact.drop(2)
            compact.startsWith("972") && compact.length in 11..12 -> "+$compact"
            compact.startsWith("0") && compact.length in 9..10 -> "+972" + compact.drop(1)
            compact.matches(Regex("^5[0-9]{8}$")) -> "+972" + compact
            else -> compact
        }
        require(normalized.matches(Regex("^\\+[1-9][0-9]{7,14}$"))) {
            "יש להזין מספר טלפון תקין, למשל 0501234567 או ‎+972501234567"
        }
        return normalized
    }

    suspend fun updateMyProfile(displayName: String, username: String, bio: String) {
        val userId = currentUserId() ?: error("צריך להתחבר מחדש לחשבון")
        val cleanName = displayName.trim()
        val cleanUsername = username.trim().removePrefix("@").lowercase()
        val cleanBio = bio.trim()

        require(cleanName.length in 1..40) { "השם לתצוגה חייב להכיל 1–40 תווים." }
        require(cleanUsername.matches(Regex("^[a-zA-Z0-9_]{3,24}$"))) {
            "שם המשתמש חייב להכיל 3–24 תווים באנגלית, מספרים או קו תחתון."
        }
        require(cleanBio.length <= 160) { "האודות יכולים להכיל עד 160 תווים." }

        client.postgrest["profiles"].update({
            set("display_name", cleanName)
            set("username", cleanUsername)
            set("bio", cleanBio)
        }) {
            filter {
eq("id", userId)
            }
        }
    }

    suspend fun searchPeople(term: String): List<PublicProfile> {
        val query = term.trim()
        if (query.length < 2) return emptyList()
        val userId = currentUserId() ?: return emptyList()
        val compact = query.trim().replace(Regex("[\\s()-]"), "")
        if (compact.matches(Regex("^\\+?[0-9]{8,15}$")) || compact.matches(Regex("^0[0-9]{9}$"))) {
            return findByVerifiedPhone(compact)
        }
        val byName = client.postgrest["profiles"].select(columns = profileColumns) {
            filter {
ilike("display_name", "%$query%")
                    neq("id", userId)
            }
            limit(25)
        }.decodeList<PublicProfile>()
        val byUsername = client.postgrest["profiles"].select(columns = profileColumns) {
            filter {
ilike("username", "%$query%")
                    neq("id", userId)
            }
            limit(25)
        }.decodeList<PublicProfile>()
        return (byName + byUsername).distinctBy { it.id }.take(30)
    }

    suspend fun contacts(): List<PublicProfile> {
        val userId = currentUserId() ?: return emptyList()
        val ids = client.postgrest["contact_links"]
            .select(columns = Columns.list("contact_id")) {
            filter {
eq("owner_id", userId)
            }
                limit(200)
            }.decodeList<ContactLink>().map { it.contactId }
        if (ids.isEmpty()) return emptyList()
        return ids.mapNotNull { id ->
            client.postgrest["profiles"].select(columns = profileColumns) {
            filter {
eq("id", id)
            }
                limit(1)
            }.decodeList<PublicProfile>().firstOrNull()
        }
    }

    suspend fun addContact(contactId: String) {
        val userId = currentUserId() ?: error("צריך להתחבר מחדש לחשבון")
        client.postgrest["contact_links"].insert(ContactLink(ownerId = userId, contactId = contactId))
    }

    suspend fun removeContact(contactId: String) {
        val userId = currentUserId() ?: error("צריך להתחבר מחדש לחשבון")
        client.postgrest["contact_links"].delete {
            filter {
eq("owner_id", userId)
                    eq("contact_id", contactId)
            }
        }
    }
}
