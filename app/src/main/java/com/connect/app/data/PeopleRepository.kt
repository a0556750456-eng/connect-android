package com.connect.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.auth.auth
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
                filter {
                    eq("id", userId)
                }
            }
            limit(1)
        }.decodeList<PublicProfile>().firstOrNull()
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
                filter {
                    eq("id", userId)
                }
            }
        }
    }

    suspend fun searchPeople(term: String): List<PublicProfile> {
        val query = term.trim()
        if (query.length < 2) return emptyList()
        val userId = currentUserId() ?: return emptyList()
        val byName = client.postgrest["profiles"].select(columns = profileColumns) {
            filter {
                filter {
                    ilike("display_name", "%$query%")
                    neq("id", userId)
                }
            }
            limit(25)
        }.decodeList<PublicProfile>()
        val byUsername = client.postgrest["profiles"].select(columns = profileColumns) {
            filter {
                filter {
                    ilike("username", "%$query%")
                    neq("id", userId)
                }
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
                filter {
                    eq("owner_id", userId)
                }
            }
                limit(200)
            }.decodeList<ContactLink>().map { it.contactId }
        if (ids.isEmpty()) return emptyList()
        return ids.mapNotNull { id ->
            client.postgrest["profiles"].select(columns = profileColumns) {
            filter {
                filter {
                    eq("id", id)
                }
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
                filter {
                    eq("owner_id", userId)
                    eq("contact_id", contactId)
                }
            }
        }
    }
}
