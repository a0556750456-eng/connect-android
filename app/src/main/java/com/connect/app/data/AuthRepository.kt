package com.connect.app.data

import android.content.Context
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.functions.functions
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AuthRepository {
    private val auth get() = SupabaseProvider.client.auth

    suspend fun signUp(displayName: String, username: String, email: String, password: String) {
        val cleanUsername = username.trim().removePrefix("@").lowercase()
        require(cleanUsername.matches(Regex("^[a-z0-9_]{3,24}$"))) {
            "שם המשתמש חייב להכיל 3–24 תווים באנגלית, מספרים או קו תחתון."
        }

        auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = password
            data = buildJsonObject {
                put("display_name", displayName.trim())
                put("username", cleanUsername)
            }
        }
    }

    suspend fun signIn(email: String, password: String) {
        auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    suspend fun signInWithGoogle() {
        auth.signInWith(Google)
    }

    suspend fun sendPasswordResetEmail(email: String) {
        require(email.trim().contains("@")) { "יש להזין כתובת אימייל תקינה" }
        auth.resetPasswordForEmail(email = email.trim())
    }

    suspend fun updatePasswordAfterRecovery(newPassword: String) {
        require(newPassword.length >= 8) { "הסיסמה חייבת להכיל לפחות 8 תווים" }
        auth.updateUser {
            password = newPassword
        }
    }

    suspend fun changePassword(currentPassword: String, newPassword: String) {
        auth.updateUser {
            password = newPassword
            this.currentPassword = currentPassword
        }
    }

    suspend fun deleteAccount(currentPassword: String? = null) {
        check(currentEmail() != null) { "לא נמצא חשבון מחובר" }
        SupabaseProvider.client.functions.invoke(
            function = "delete-account",
            body = buildJsonObject {
                if (!currentPassword.isNullOrBlank()) put("currentPassword", currentPassword)
            }
        )
        auth.signOut()
    }

    suspend fun signOut(context: Context) {
        val preferences = context.getSharedPreferences("connect_push_tokens", Context.MODE_PRIVATE)
        val pushyToken = preferences.getString("pushy_token", null)
        if (!pushyToken.isNullOrBlank()) {
            runCatching { PushTokenRepository().unregisterPushyDevice(pushyToken) }
                .onSuccess { preferences.edit().remove("pushy_token").apply() }
        }
        runCatching { PushTokenRepository().unregisterCurrentDevice() }
        auth.signOut()
    }

    fun currentEmail(): String? = auth.currentSessionOrNull()?.user?.email

    fun hasSession(): Boolean = auth.currentSessionOrNull() != null
}
