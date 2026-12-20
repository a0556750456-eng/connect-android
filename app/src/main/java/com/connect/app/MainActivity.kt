package com.connect.app

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import com.connect.app.data.AuthRepository
import com.connect.app.data.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (SupabaseProvider.isConfigured) {
            SupabaseProvider.client.handleDeeplinks(intent)
        }
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme {
                    ConnectApp()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (SupabaseProvider.isConfigured) {
            SupabaseProvider.client.handleDeeplinks(intent)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectApp() {
    val repository = remember { AuthRepository() }
    val scope = rememberCoroutineScope()
    var signedInEmail by remember { mutableStateOf<String?>(null) }
    var checkingSession by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        if (!SupabaseProvider.isConfigured) {
            checkingSession = false
            return@LaunchedEffect
        }

        // Wait for Supabase Auth to finish restoring its saved session before
        // deciding whether to show the login screen. A one-time synchronous
        // currentEmail() check can run too early and look like a logout.
        SupabaseProvider.client.auth.sessionStatus.collect { status ->
            when (status) {
                is SessionStatus.Authenticated -> {
                    signedInEmail = status.session.user?.email
                    checkingSession = false
                }
                SessionStatus.Initializing -> {
                    // Keep an already authenticated screen visible on resume.
                    if (signedInEmail == null) checkingSession = true
                }
                is SessionStatus.NotAuthenticated -> {
                    signedInEmail = null
                    checkingSession = false
                }
                is SessionStatus.RefreshFailure -> {
                    // A temporary network/refresh failure is not a user sign-out.
                    signedInEmail = repository.currentEmail()
                    checkingSession = false
                }
            }
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("קונקט", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(padding),
            color = MaterialTheme.colorScheme.background
        ) {
            when {
                !SupabaseProvider.isConfigured -> ConfigurationNotice()
                checkingSession -> Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) { CircularProgressIndicator() }
                signedInEmail != null -> SignedInHome(
                    email = signedInEmail.orEmpty(),
                    onSignOut = {
                        scope.launch {
                            runCatching { repository.signOut() }
                            signedInEmail = null
                        }
                    }
                )
                else -> AuthScreen(
                    onAuthenticated = { signedInEmail = repository.currentEmail() }
                )
            }
        }
    }
}

@Composable
private fun ConfigurationNotice() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Connect מתחברת לשרת", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text("כדי להפעיל הרשמה והתחברות, יש להוסיף את כתובת Supabase ואת המפתח הציבורי לקובץ local.properties. אין להכניס למאגר מפתח secret או service_role.")
    }
}

@Composable
private fun AuthScreen(onAuthenticated: () -> Unit) {
    val repository = remember { AuthRepository() }
    val scope = rememberCoroutineScope()
    var isRegister by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (isRegister) "פתיחת חשבון חדש" else "טוב לראות אותך",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (isRegister) "יוצרים חשבון כדי להתחיל לדבר" else "מתחברים לחשבון Connect",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(24.dp))

        if (isRegister) {
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it; message = null },
                label = { Text("שם לתצוגה") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it; message = null },
            label = { Text("כתובת אימייל") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; message = null },
            label = { Text("סיסמה") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(18.dp))

        Button(
            onClick = {
                val valid = email.contains("@") && password.length >= 8 &&
                    (!isRegister || displayName.isNotBlank())
                if (!valid) {
                    message = "בדוק את הפרטים. הסיסמה צריכה להכיל לפחות 8 תווים."
                    isError = true
                } else {
                    busy = true
                    message = null
                    scope.launch {
                        try {
                            if (isRegister) {
                                repository.signUp(displayName, email, password)
                                if (repository.hasSession()) {
                                    onAuthenticated()
                                } else {
                                    message = "החשבון נוצר, אבל לא נפתחה התחברות אוטומטית. אפשר לנסות להתחבר עם כתובת האימייל והסיסמה."
                                    isError = false
                                }
                            } else {
                                repository.signIn(email, password)
                                onAuthenticated()
                            }
                        } catch (error: Exception) {
                            message = error.message?.take(220) ?: "לא הצלחנו להשלים את הפעולה. נסה שוב."
                            isError = true
                        } finally {
                            busy = false
                        }
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (busy) CircularProgressIndicator()
            else Text(if (isRegister) "יצירת חשבון" else "התחברות")
        }

        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                busy = true
                message = null
                scope.launch {
                    try {
                        repository.signInWithGoogle()
                        message = "נפתח מסך Google. לאחר האישור תחזור לכאן אוטומטית."
                        isError = false
                    } catch (error: Exception) {
                        message = error.message?.take(220) ?: "לא הצלחנו להתחבר באמצעות Google. נסה שוב."
                        isError = true
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("המשך באמצעות Google")
        }

        TextButton(
            onClick = {
                isRegister = !isRegister
                message = null
            },
            enabled = !busy
        ) {
            Text(if (isRegister) "כבר יש לך חשבון? להתחברות" else "אין לך חשבון? הרשמה")
        }

        message?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                it,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun SignedInHome(email: String, onSignOut: () -> Unit) {
    com.connect.app.ui.PeopleScreen(onSignOut = onSignOut)
}
