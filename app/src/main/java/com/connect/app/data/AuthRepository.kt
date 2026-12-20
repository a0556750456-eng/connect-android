package com.connect.app.data

import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AuthRepository {
    private val auth get() = SupabaseProvider.client.auth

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
        auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    suspend fun changePassword(currentPassword: String, newPassword: String) {
        auth.updateUser {
            password = newPassword
            this.currentPassword = currentPassword
        }
    }

    suspend fun deleteAccount(currentPassword: String) {
        val email = currentEmail() ?: error("לא נמצא חשבון מחובר")
        // Re-authenticate before requesting irreversible server-side deletion.
        auth.signInWith(Email) {
            this.email = email
            this.password = currentPassword
        }
        SupabaseProvider.client.functions.invoke("delete-account")
        auth.signOut()
    }

    suspend fun signOut() {
        auth.signOut()
    }

    fun currentEmail(): String? = auth.currentSessionOrNull()?.user?.email

    fun hasSession(): Boolean = auth.currentSessionOrNull() != null
}
