package com.connect.app.data

import kotlinx.serialization.Serializable

@Serializable
data class ProfileDto(
    val id: String,
    val username: String? = null,
    val display_name: String = "",
    val avatar_path: String? = null,
    val bio: String = ""
)

@Serializable
data class ContactLinkDto(
    val owner_id: String,
    val contact_id: String
)

class ProfileRepository {
    private val db get() = SupabaseProvider.client.postgrest

    suspend fun currentUserId(): String =
        SupabaseProvider.client.gotrue.currentSessionOrNull()?.user?.id
            ?: error("צריך להתחבר מחדש כדי להמשיך.")

    suspend fun getMyProfile(): ProfileDto {
        val userId = currentUserId()
        val rows = db["profiles"].select {
            eq("id", userId)
        }.decodeList<ProfileDto>()

        if (rows.isNotEmpty()) return rows.first()

        db["profiles"].insert(ProfileDto(id = userId))
        return db["profiles"].select {
            eq("id", userId)
        }.decodeSingle<ProfileDto>()
    }

    suspend fun updateMyProfile(displayName: String, username: String, bio: String) {
        val cleanUsername = username.trim().removePrefix("@").lowercase()
        require(cleanUsername.matches(Regex("^[a-zA-Z0-9_]{3,24}$"))) {
            "שם המשתמש חייב להכיל 3–24 אותיות באנגלית, מספרים או קו תחתון."
        }
        require(displayName.trim().length in 1..40) { "השם לתצוגה חייב להכיל 1–40 תווים." }
        require(bio.length <= 160) { "האודות יכולים להכיל עד 160 תווים." }

        db["profiles"].update({
            set("display_name", displayName.trim())
            set("username", cleanUsername)
            set("bio", bio.trim())
        }) {
            eq("id", currentUserId())
        }
    }

    suspend fun searchUsers(query: String): List<ProfileDto> {
        val term = query.trim().removePrefix("@").lowercase()
        if (term.length < 3) return emptyList()
        require(term.matches(Regex("^[a-zA-Z0-9_]+$"))) {
            "אפשר לחפש לפי שם משתמש באנגלית, מספרים או קו תחתון."
        }
        val myId = currentUserId()
        return db["profiles"].select {
            ilike("username", "$term%")
            neq("id", myId)
        }.decodeList<ProfileDto>().take(30)
    }

    suspend fun getContacts(): List<ProfileDto> {
        val myId = currentUserId()
        val links = db["contact_links"].select {
            eq("owner_id", myId)
        }.decodeList<ContactLinkDto>()

        return links.mapNotNull { link ->
            runCatching {
                db["profiles"].select {
                    eq("id", link.contact_id)
                }.decodeSingle<ProfileDto>()
            }.getOrNull()
        }
    }

    suspend fun addContact(contactId: String) {
        require(contactId != currentUserId()) { "אי אפשר להוסיף את עצמך לאנשי הקשר." }
        db["contact_links"].insert(
            ContactLinkDto(owner_id = currentUserId(), contact_id = contactId)
        )
    }

    suspend fun removeContact(contactId: String) {
        db["contact_links"].delete {
            eq("owner_id", currentUserId())
            eq("contact_id", contactId)
        }
    }
}
