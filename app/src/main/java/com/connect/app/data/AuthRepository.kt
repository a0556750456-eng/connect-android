package com.connect.app.data

import io.github.jan.supabase.gotrue.providers.builtin.Email
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AuthRepository {
    private val auth get() = SupabaseProvider.client.gotrue

    suspend fun signUp(displayName: String, email: String, password: String) {
        auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = password
            data = buildJsonObject {
                put("display_name", displayName.trim())
            }
        }
    }

    suspend fun signIn(email: String, password: String) {
        auth.loginWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    suspend fun signOut() {
        auth.logout()
    }

    fun currentEmail(): String? = auth.currentSessionOrNull()?.user?.email

    fun hasSession(): Boolean = auth.currentSessionOrNull() != null
}
